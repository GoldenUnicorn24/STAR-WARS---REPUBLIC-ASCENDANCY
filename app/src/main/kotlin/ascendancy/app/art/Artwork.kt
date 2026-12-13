package ascendancy.app.art

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import ascendancy.model.AssetId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ArtCatalog private constructor(private val paths: Map<Pair<String, String>, String>) {
    fun path(id: AssetId, variant: String) = paths[id.value to variant]

    companion object {
        val Empty = ArtCatalog(emptyMap())
        val Opening = AssetId("scene.orbital-dawn")

        suspend fun load(context: Context): ArtCatalog = withContext(Dispatchers.IO) {
            val root = JSONObject(context.assets.open("art/manifest.json").bufferedReader().use { it.readText() })
            check(root.getInt("schema") == 1)
            val entries = root.getJSONArray("entries")
            ArtCatalog(buildMap {
                for (i in 0 until entries.length()) {
                    val entry = entries.getJSONObject(i)
                    val status = entry.getString("status")
                    if (status == "reviewed" || (status == "development" && entry.getString("type") == "scene")) {
                        put(
                            entry.getString("id") to entry.getString("variant"),
                            "art/${entry.getString("path")}",
                        )
                    }
                }
            })
        }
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
) {
    val context = LocalContext.current
    val path = LocalArt.current.path(id, variant) ?: return
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            context.assets.open(path).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }
    }
    bitmap?.let {
        Image(it, description, modifier, alignment = alignment, contentScale = ContentScale.Crop)
    }
}
