package ascendancy.app.art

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
import ascendancy.model.Allegiance
import ascendancy.model.AssetId
import ascendancy.model.EntityId
import ascendancy.model.Person
import ascendancy.model.ServiceTrack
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

    /**
     * Resolves a reviewed portrait asset for [person] with deterministic, permanent fallback:
     * 1. Explicit [Person.portrait] AssetId if reviewed.
     * 2. Individual named AssetId (`portrait.<slug>`) if reviewed.
     * 3. Deterministic pool asset (`portrait.pool.<track>.<gender>.*` -> broader pools) selected
     *    via stable FNV-1a hash of [person.id], ensuring NPC faces never change between opens.
     */
    fun resolvePortrait(
        person: Person,
        allegiance: Allegiance,
        track: ServiceTrack? = null,
        preferHero: Boolean = false,
    ): ResolvedArt? {
        val variants = if (preferHero) listOf("hero", "thumbnail") else listOf("thumbnail", "hero")
        val directCandidates = buildList {
            person.portrait?.let(::add)
            add(AssetId("portrait.${person.id.value.removePrefix("person.")}"))
        }.distinct()
        for (candidate in directCandidates) {
            for (variant in variants) {
                if (path(candidate, variant) != null) return ResolvedArt(candidate, variant)
            }
        }
        val genderKey = inferGenderPoolKey(person)
        val trackKey = when (track) {
            ServiceTrack.NAVY -> "navy"
            ServiceTrack.ARMY -> "army"
            ServiceTrack.CIVIL -> "civil"
            ServiceTrack.CORPORATE -> "corporate"
            null -> null
        }
        val factionKey = when (allegiance) {
            Allegiance.REPUBLIC -> "republic"
            Allegiance.SEPARATIST -> "cis"
            Allegiance.NEUTRAL -> "neutral"
        }
        val prefixes = buildList {
            if (allegiance == Allegiance.SEPARATIST) {
                add("portrait.pool.cis.$genderKey.")
                add("portrait.pool.cis.")
            } else {
                if (trackKey != null) {
                    add("portrait.pool.$trackKey.$genderKey.")
                    add("portrait.pool.$trackKey.")
                }
                add("portrait.pool.$factionKey.$genderKey.")
                add("portrait.pool.$factionKey.")
            }
            add("portrait.pool.$genderKey.")
            add("portrait.pool.")
        }.distinct()

        val hash = stableHash(person.id.value)
        for (prefix in prefixes) {
            for (variant in variants) {
                val pool = idsWithPrefix(prefix, variant)
                if (pool.isNotEmpty()) {
                    val chosen = pool[(hash % pool.size.toUInt()).toInt()]
                    return ResolvedArt(chosen, variant)
                }
            }
        }
        return null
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

        private fun inferGenderPoolKey(person: Person): String {
            val cue = "${person.gender} ${person.pronouns}".lowercase()
            return when {
                "sie" in cue || "weib" in cue || "female" in cue || "frau" in cue -> "female"
                "er/" in cue || "ihm" in cue || "männ" in cue || "male" in cue || "mann" in cue -> "male"
                else -> "neutral"
            }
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

@Composable
fun Artwork(
    id: AssetId,
    modifier: Modifier = Modifier,
    description: String? = null,
    variant: String = "hero",
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = if (variant == "cutout" || variant == "tactical" || variant == "emblem") {
        ContentScale.Fit
    } else {
        ContentScale.Crop
    },
) {
    val context = LocalContext.current
    val path = LocalArt.current.path(id, variant) ?: return
    val cached = remember(path) { ArtworkMemoryCache.get(path) }
    var bitmap by remember(path) { mutableStateOf(cached) }
    var loadedFromCache by remember(path) { mutableStateOf(cached != null) }

    LaunchedEffect(path) {
        if (bitmap != null) return@LaunchedEffect
        val decoded = withContext(Dispatchers.IO) {
            ArtworkMemoryCache.get(path) ?: context.assets.open(path).use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()?.also {
                    ArtworkMemoryCache.put(path, it)
                }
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
            modifier = modifier.alpha(alpha),
            alignment = alignment,
            contentScale = contentScale,
        )
    }
}
