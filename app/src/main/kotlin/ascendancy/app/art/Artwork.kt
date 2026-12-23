package ascendancy.app.art

import ascendancy.app.ui.aside
import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import ascendancy.designsystem.republicMotion
import ascendancy.model.AssetId
import ascendancy.model.BodyKind
import ascendancy.model.CelestialBody
import ascendancy.model.CommanderPortrait
import ascendancy.model.EntityId
import ascendancy.model.Person
import ascendancy.model.WorldState
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ArtMeta(
    val id: String,
    val type: String,
    val variant: String,
    val path: String,
    val width: Int,
    val height: Int,
    val status: String,
)

data class ResolvedArt(
    val id: AssetId,
    val variant: String,
)

internal data class CharacterIdentity(val person: Person, val upload: CommanderPortrait?, val art: ResolvedArt?)

internal object CharacterIdentityResolver {
    fun resolve(world: WorldState, id: EntityId, catalog: ArtCatalog, hero: Boolean = false): CharacterIdentity? {
        val person = world.peopleById[id] ?: return null
        if (id == world.playerId) return CharacterIdentity(person, world.portrait, null)
        world.portraits[id]?.let { return CharacterIdentity(person, it, null) }
        // A newly available exact portrait supersedes a generic pool face on existing saves,
        // never the user's uploaded photograph or an already assigned individual portrait.
        val assigned = person.portrait
        val specific = if (assigned == null || assigned.value.startsWith("portrait.pool.")) {
            catalog.assignedPortrait(AssetId("portrait.${id.value.removePrefix("person.")}"), hero)
        } else null
        return CharacterIdentity(person, null, specific ?: assigned?.takeUnless { it.value.startsWith("portrait.pool.") && ascendancy.model.CanonRegister.forPerson(person.id) != null }?.let { catalog.assignedPortrait(it, hero) })
    }
}

class ArtCatalog private constructor(
    private val entries: Map<Pair<String, String>, ArtMeta>,
) {
    fun path(id: AssetId, variant: String): String? = entries[id.value to variant]?.path

    fun meta(id: AssetId, variant: String): ArtMeta? = entries[id.value to variant]

    fun count(): Int = entries.size

    fun countByType(type: String): Int = entries.values.count { it.type == type }

    fun distinctIdsByType(type: String): Int = entries.values.asSequence().filter { it.type == type }.map { it.id }.distinct().count()

    fun idsWithPrefix(prefix: String, variant: String): List<AssetId> = entries.values
        .asSequence()
        .filter { it.variant == variant && it.id.startsWith(prefix) }
        .map { AssetId(it.id) }
        .sortedBy { it.value }
        .toList()

    internal fun assignedPortrait(id: AssetId, preferHero: Boolean): ResolvedArt? {
        val variants = if (preferHero) listOf("hero", "thumbnail") else listOf("thumbnail", "hero")
        val variant = variants.firstOrNull { meta(id, it)?.type == "portrait" } ?: return null
        return ResolvedArt(id, variant)
    }

    /** Resolves an organization emblem, thumbnail, or hero banner; supports generic pool for custom orgs. */
    fun resolveOrganization(
        orgId: EntityId,
        artwork: AssetId? = null,
        variant: String = "emblem",
    ): ResolvedArt? {
        val fallbackOrder = when (variant) {
            "emblem" -> listOf("emblem", "thumbnail")
            "thumbnail" -> listOf("thumbnail", "emblem")
            else -> listOf(variant)
        }
        val ids = buildList {
            artwork?.let(::add)
            add(AssetId(orgId.value))
        }.distinct()
        for (id in ids) {
            for (v in fallbackOrder) {
                if (path(id, v) != null) return ResolvedArt(id, v)
            }
        }
        if (orgId.value.startsWith("org.custom.")) {
            val hash = stableHash(orgId.value)
            for (v in fallbackOrder) {
                val pool = idsWithPrefix("org.pool.", v)
                if (pool.isNotEmpty()) {
                    return ResolvedArt(pool[(hash % pool.size.toUInt()).toInt()], v)
                }
            }
        }
        return null
    }

    /** Resolves a planet/system illustration (`hero` or `thumbnail`). */
    fun resolvePlanet(systemId: EntityId, variant: String = "hero"): ResolvedArt? {
        val id = AssetId(systemId.value)
        val order = if (variant == "thumbnail") listOf("thumbnail", "hero") else listOf("hero", "thumbnail")
        for (v in order) {
            if (path(id, v) != null) return ResolvedArt(id, v)
        }
        return null
    }

    /**
     * Resolves a celestial body illustration by its real `body.id` (e.g. `body.yavin-iv`).
     * Moons and stars NEVER fall back to the parent system hero artwork.
     */
    fun resolveBody(body: CelestialBody, variant: String = "hero"): ResolvedArt? {
        val order = if (variant == "thumbnail") listOf("thumbnail", "hero") else listOf("hero", "thumbnail")
        val own = AssetId(body.id.value)
        for (v in order) {
            if (path(own, v) != null) return ResolvedArt(own, v)
        }
        if (body.kind == BodyKind.STATION || body.kind == BodyKind.ASTEROID_BELT) {
            for (v in order) {
                if (path(body.artwork, v) != null) return ResolvedArt(body.artwork, v)
            }
        }
        if (body.kind == BodyKind.PLANET) {
            val systemSlug = body.systemId.value.removePrefix("system.")
            if (body.id.value == "body.$systemSlug") {
                return resolvePlanet(body.systemId, variant)
            }
        }
        return null
    }

    /** Resolves a ground unit or vehicle asset (`unit.*`) with clean variant fallback. */
    fun resolveUnit(assetId: AssetId, variant: String = "hero"): ResolvedArt? {
        val order = when (variant) {
            "thumbnail" -> listOf("thumbnail", "cutout", "hero")
            "cutout" -> listOf("cutout", "hero", "thumbnail")
            else -> listOf("hero", "cutout", "thumbnail")
        }
        for (v in order) {
            if (meta(assetId, v)?.type == "unit") return ResolvedArt(assetId, v)
        }
        return null
    }

    /** Resolves a capital ship, fighter, or gunship asset (`ship.*`) with clean variant fallback. */
    fun resolveCraft(assetId: AssetId, variant: String = "cutout"): ResolvedArt? {
        val order = when (variant) {
            "hero" -> listOf("hero", "cutout", "thumbnail")
            "thumbnail" -> listOf("thumbnail", "cutout", "hero")
            "tactical" -> listOf("tactical", "cutout", "thumbnail")
            else -> listOf("cutout", "thumbnail", "hero")
        }
        for (v in order) {
            if (meta(assetId, v)?.type == "ship") return ResolvedArt(assetId, v)
        }
        return null
    }

    companion object {
        val Empty = ArtCatalog(emptyMap())
        val Opening = AssetId("scene.orbital-dawn")

        suspend fun load(context: Context): ArtCatalog = withContext(Dispatchers.IO) {
            val text = context.assets.open("art/manifest.json").bufferedReader().use { it.readText() }
            fromManifestJson(text)
        }

        fun fromManifestJson(jsonText: String): ArtCatalog {
            val root = JSONObject(jsonText)
            check(root.getInt("schema") == 1)
            val list = root.getJSONArray("entries")
            return ArtCatalog(buildMap {
                for (i in 0 until list.length()) {
                    val entry = list.getJSONObject(i)
                    val status = entry.getString("status")
                    val type = entry.getString("type")
                    if (status == "reviewed" || (status == "development" && type == "scene")) {
                        val id = entry.getString("id")
                        val variant = entry.getString("variant")
                        put(
                            id to variant,
                            ArtMeta(
                                id = id,
                                type = type,
                                variant = variant,
                                path = "art/${entry.getString("path")}",
                                width = entry.getInt("width"),
                                height = entry.getInt("height"),
                                status = status,
                            ),
                        )
                    }
                }
            })
        }

        internal fun stableHash(value: String): UInt {
            var hash = 0x811c9dc5u
            for (ch in value) {
                hash = hash xor ch.code.toUInt()
                hash *= 0x01000193u
            }
            return hash
        }

    }
}

/** Bounded memory cache preventing redundant WebP decodes and flicker across recompositions. */
internal object ArtworkMemoryCache {
    private const val MAX_CACHE_KB = 36 * 1024 // 36 MB ceiling
    private val budgetKb = minOf(MAX_CACHE_KB, (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceAtLeast(8 * 1024))

    private val cache = object : LruCache<String, ImageBitmap>(budgetKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            maxOf(1, (value.width * value.height * 4) / 1024)
    }

    fun get(path: String): ImageBitmap? = cache.get(path)

    fun put(path: String, bitmap: ImageBitmap) {
        cache.put(path, bitmap)
    }
}

private val LocalArt = staticCompositionLocalOf { ArtCatalog.Empty }

@Composable
fun ProvideArt(catalog: ArtCatalog, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalArt provides catalog, content = content)
}

@Composable
fun currentArtCatalog(): ArtCatalog = LocalArt.current

@Composable
fun hasArtwork(id: AssetId?, variant: String = "hero"): Boolean =
    id != null && LocalArt.current.path(id, variant) != null

/** The file that is really on the screen. Nobody hears it read aloud; tests use it to tell the ordered picture from the one that stands in for it. */
val DrawnArt = androidx.compose.ui.semantics.SemanticsPropertyKey<String>("DrawnArt")
private var androidx.compose.ui.semantics.SemanticsPropertyReceiver.drawnArt by DrawnArt

@Composable
fun Artwork(
    id: AssetId,
    modifier: Modifier = Modifier,
    description: String? = null,
    variant: String = "hero",
    alignment: Alignment = Alignment.Center,
    fallback: @Composable () -> Unit = {},
    contentScale: ContentScale = if (variant == "cutout" || variant == "tactical" || variant == "emblem") {
        ContentScale.Fit
    } else {
        ContentScale.Crop
    },
) {
    val context = LocalContext.current
    val path = LocalArt.current.path(id, variant) ?: return fallback()
    val cached = remember(path) { ArtworkMemoryCache.get(path) }
    var bitmap by remember(path) { mutableStateOf(cached) }
    var loadedFromCache by remember(path) { mutableStateOf(cached != null) }

    LaunchedEffect(path) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = aside(Dispatchers.IO) {
            ArtworkMemoryCache.get(path) ?: try {
                context.assets.open(path).use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()?.also { ArtworkMemoryCache.put(path, it) }
                }
            } catch (_: java.io.IOException) {
                null
            }
        }
        bitmap = decoded
    }

    val targetAlpha = if (bitmap != null) 1f else 0f
    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = republicMotion(if (loadedFromCache) 0 else 180),
        label = "ArtworkFade",
    )

    bitmap?.let { image ->
        Image(
            bitmap = image,
            contentDescription = description,
            modifier = modifier.alpha(alpha).semantics { drawnArt = path },
            alignment = alignment,
            contentScale = contentScale,
        )
    } ?: run {
        // The place is taken from the start. Otherwise the page jumps when the picture arrives and a tap meets the wrong button.
        androidx.compose.foundation.layout.Box(modifier) { fallback() }
    }
}
