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
import ascendancy.model.AssetId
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

class ArtCatalog private constructor(
    private val entries: Map<Pair<String, String>, ArtMeta>,
) {
    fun path(id: AssetId, variant: String): String? = entries[id.value to variant]?.path

    fun meta(id: AssetId, variant: String): ArtMeta? = entries[id.value to variant]

    fun count(): Int = entries.size

    companion object {
        val Empty = ArtCatalog(emptyMap())
        val Opening = AssetId("scene.orbital-dawn")

        suspend fun load(context: Context): ArtCatalog = withContext(Dispatchers.IO) {
            val root = JSONObject(context.assets.open("art/manifest.json").bufferedReader().use { it.readText() })
            check(root.getInt("schema") == 1)
            val list = root.getJSONArray("entries")
            ArtCatalog(buildMap {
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
fun hasArtwork(id: AssetId?, variant: String = "hero"): Boolean =
    id != null && LocalArt.current.path(id, variant) != null

@Composable
fun Artwork(
    id: AssetId,
    modifier: Modifier = Modifier,
    description: String? = null,
    variant: String = "hero",
    alignment: Alignment = Alignment.Center,
    contentScale: ContentScale = if (variant == "cutout" || variant == "tactical") ContentScale.Fit else ContentScale.Crop,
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
