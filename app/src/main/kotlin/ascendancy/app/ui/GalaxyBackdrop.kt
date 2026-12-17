package ascendancy.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import ascendancy.app.art.currentArtCatalog
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

/** The disc of the galaxy behind the chart. Own computation from a fixed seed, made once and kept. It shows no data. */
internal object GalaxyDisc {
    private const val W = 300; private const val H = 400
    @Volatile private var made: ImageBitmap? = null

    suspend fun get(): ImageBitmap = made ?: withContext(Dispatchers.Default) { make().also { made = it } }
    fun ready() = made

    private fun make(): ImageBitmap {
        val pixels = IntArray(W * H)
        val cx = W * 0.47f; val cy = H * 0.46f
        for (y in 0 until H) for (x in 0 until W) {
            // The chart is taller than it is wide, so the disc is seen slightly from the side.
            val dx = (x - cx) / (W * 0.5f); val dy = (y - cy) / (H * 0.5f)
            val r = sqrt(dx * dx + dy * dy)
            val angle = atan2(dy, dx)
            val arms = (0.5f + 0.5f * cos(2f * (angle - 3.1f * ln(r + 0.12f)))).pow(2.2f) * exp(-((r - 0.42f) / 0.34f).pow(2))
            val dust = noise(x * 0.045f, y * 0.045f) * 0.6f + noise(x * 0.13f + 9f, y * 0.13f) * 0.4f
            val core = exp(-(r / 0.2f).pow(2))
            val haze = exp(-(r / 0.62f).pow(2)) * 0.35f
            val light = (arms * (0.35f + 0.9f * dust) * 0.62f + haze * (0.5f + 0.5f * dust)).coerceIn(0f, 1f)
            val red = light * 62 + core * 120; val green = light * 92 + core * 96; val blue = light * 156 + core * 84
            val alpha = ((light * 0.85f + core * 0.75f).coerceIn(0f, 1f) * 255).toInt()
            pixels[y * W + x] = (alpha shl 24) or (red.toInt().coerceIn(0, 255) shl 16) or (green.toInt().coerceIn(0, 255) shl 8) or blue.toInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    private fun hash(x: Int, y: Int): Float { var n = x * 374_761_393 + y * 668_265_263; n = (n xor (n shr 13)) * 1_274_126_177; return ((n xor (n shr 16)) and 0x7fff) / 32_767f }
    private fun noise(x: Float, y: Float): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy
        val sx = fx * fx * (3 - 2 * fx); val sy = fy * fy * (3 - 2 * fy)
        return (hash(ix, iy) * (1 - sx) + hash(ix + 1, iy) * sx) * (1 - sy) + (hash(ix, iy + 1) * (1 - sx) + hash(ix + 1, iy + 1) * sx) * sy
    }
}

/**
 * Who holds which part of the chart, in the coordinates of the chart (0 to 1000). Every world holds the space around it, a strong one a little more,
 * and where two sides meet there is a border. Computed from the controllers of this moment, so it moves with the war.
 */
internal object Influence {
    const val W = 220; const val H = 292
    fun image(world: WorldState): ImageBitmap {
        val n = world.systems.size
        val xs = FloatArray(n) { world.systems[it].mapX.toFloat() }; val ys = FloatArray(n) { world.systems[it].mapY.toFloat() }
        val reach = FloatArray(n) { 1f / (1f + world.systems[it].strategicValue * 0.004f) }
        val order = world.factions.map { it.id }; val side = IntArray(n) { order.indexOf(world.systems[it].controllerId) }
        val tint = IntArray(order.size) { i -> world.factions[i].allegiance.let { if (it == Allegiance.NEUTRAL) 0 else allegianceColor(it).toArgb() and 0xFFFFFF } }
        val pixels = IntArray(W * H)
        for (cy in 0 until H) for (cx in 0 until W) {
            val x = (cx + 0.5f) / W * 1000f; val y = (cy + 0.5f) / H * 1000f
            var best = Float.MAX_VALUE; var who = -1; var other = Float.MAX_VALUE
            for (i in 0 until n) {
                val d = hypot(x - xs[i], y - ys[i]) * reach[i]
                if (d < best) { if (side[i] != who) other = best; best = d; who = side[i] } else if (side[i] != who && d < other) other = d
            }
            if (who < 0 || tint[who] == 0 || best > REACH) continue
            // How far it is to the edge: to the next side, or to empty space. The line is soft on both sides, so that it stays smooth at every zoom.
            val gap = minOf((other - best) / 2f, REACH - best, minOf(minOf(x, 1000f - x), minOf(y, 1000f - y)))
            val line = exp(-((gap - 3.5f) / 2.6f).pow(2)) * 0.42f
            val fill = 0.14f * (gap / 5f).coerceAtMost(1f) * (1f - (best / REACH).pow(2) * 0.5f)
            pixels[cy * W + cx] = tint[who] or (((line + fill).coerceIn(0f, 1f) * 255).toInt() shl 24)
        }
        return Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    private const val REACH = 78f
}

private val discs = android.util.LruCache<String, ImageBitmap>(80)

/** The picture of a world as a small round. Read in an eighth of its size, so that all seventy together cost less than one large picture. */
@Composable
internal fun WorldDisc(system: StarSystem, size: Dp, modifier: Modifier = Modifier, missing: @Composable () -> Unit) {
    val path = currentArtCatalog().path(system.artwork ?: AssetId(system.id.value), "hero") ?: return missing()
    val assets = LocalContext.current.assets
    var picture by remember(path) { mutableStateOf(discs.get(path)) }
    LaunchedEffect(path) {
        if (picture == null) picture = withContext(Dispatchers.IO) {
            discs.get(path) ?: try { assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 }) }?.asImageBitmap()?.also { discs.put(path, it) } } catch (_: java.io.IOException) { null }
        }
    }
    val ready = picture
    if (ready == null) missing() else Image(ready, null, modifier.size(size).clip(CircleShape), contentScale = ContentScale.Crop)
}
