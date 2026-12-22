package ascendancy.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ascendancy.app.art.hasArtwork
import ascendancy.app.battle.Pixels
import ascendancy.app.battle.VfxPixels
import ascendancy.designsystem.Republic
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** World pictures that show the planet from orbit. The others are landscapes, and no fleet fights in front of a landscape. */
private val fromOrbit = setOf("alderaan", "anaxes", "bespin", "bothawui", "brentaal", "celanon", "chandrila", "christophsis", "columex", "concord-dawn", "corellia", "coruscant",
    "dantooine", "dathomir", "felucia", "geonosis", "ilum", "kamino", "kashyyyk", "kuat", "mandalore", "mon-cala", "muunilinst", "mygeeto", "naboo", "onderon", "ord-mantell",
    "ralltiir", "roche", "rothana", "ryloth", "saleucami", "serenno", "subterrel", "taris", "tatooine", "trandosha", "umbara", "vulpter", "wayland", "yavin")

/** Colors of the computed globes for worlds whose picture is a landscape: land, sea or haze. Taken from the mood of that picture. */
private val globes = mapOf(
    "anoat" to (0xFFB8C4D2 to 0xFF5B6B80), "atollon" to (0xFFC9826A to 0xFF6FA0C4), "bakura" to (0xFF6E9A5A to 0xFF2F6280), "cato-neimoidia" to (0xFF8FA58A to 0xFFC9D2D6),
    "druckenwell" to (0xFF7C8A66 to 0xFF3E6A86), "empress-teta" to (0xFFC79A6A to 0xFF8A5E6E), "endor" to (0xFF5E9A6C to 0xFF2F6A5A), "eriadu" to (0xFF77828E to 0xFF3E4A58),
    "formos" to (0xFFB07A52 to 0xFF7A4B34), "hoth" to (0xFFDCE8F2 to 0xFF8FB4D0), "jabiim" to (0xFF5E6A5E to 0xFF394650), "kalevala" to (0xFF9AA0A8 to 0xFF55606E),
    "kessel" to (0xFFB89A4E to 0xFF6E5526), "kothlis" to (0xFF8A9A66 to 0xFF2C6E9A), "malastare" to (0xFF6E8A58 to 0xFF3A5A52), "mimban" to (0xFF6A6E58 to 0xFF3C443C),
    "mustafar" to (0xFF4A2A22 to 0xFFE0561E), "nal-hutta" to (0xFF8A8A46 to 0xFF4E5A2E), "neimoidia" to (0xFF7FA07E to 0xFF4F8094), "ossus" to (0xFFC08A52 to 0xFF7A5240),
    "polis-massa" to (0xFF8A8C92 to 0xFF4A4C54), "rishi" to (0xFF4EA08A to 0xFF1E6E9A), "thyferra" to (0xFF4E8A4E to 0xFF2C5E5E), "tython" to (0xFF9A9A62 to 0xFF4E6E86), "utapau" to (0xFFA89A84 to 0xFF5E564C))

private fun image(p: Pixels) = Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap()

/**
 * Three layers behind a battle in orbit: a computed sky with a faint band of light, the world they fight over, and the near stars.
 * Each moves a different way when the view is dragged. Everything stays dark enough for ships and bolts.
 */
@Composable
internal fun BoxScope.SpaceBackdrop(system: EntityId, view: BattleView) {
    val key = system.value.substringAfter('.')
    val art = AssetId(system.value)
    val photo = key in fromOrbit && hasArtwork(art)
    var sky by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    var globe by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    var planet by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val path = ascendancy.app.art.currentArtCatalog().path(art, "hero")
    LaunchedEffect(key, photo) {
        sky = withContext(Dispatchers.Default) { image(VfxPixels.sky(key.hashCode())) }
        if (photo && path != null) planet = withContext(Dispatchers.IO) { thinned(context, path) }
        if (!photo) globe = withContext(Dispatchers.Default) { val (land, sea) = globes[key] ?: (0xFF8C96A4 to 0xFF4A5666); image(VfxPixels.globe(key.hashCode(), land.toInt(), sea.toInt())) }
    }
    // Read while drawing only: dragging the view composes nothing.
    fun shift(width: Float, height: Float, depth: Float) = view.drift().let { Offset((it.x * depth).coerceIn(-width * 0.1f, width * 0.1f), (it.y * depth).coerceIn(-height * 0.06f, height * 0.06f)) }
    // One picture for all of it. It is painted when the view moves, not for every bolt in front of it.
    Box(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }) {
    Canvas(Modifier.matchParentSize().clipToBounds()) {
        val s = shift(size.width, size.height, 0.02f)
        sky?.let { drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), IntOffset((-size.width * 0.1f + s.x).toInt(), (-size.height * 0.06f + s.y).toInt()),
            IntSize((size.width * 1.2f).toInt(), (size.height * 1.12f).toInt()), filterQuality = FilterQuality.Low) }
        globe?.let {
            val d = size.maxDimension * 0.62f; val p = shift(size.width, size.height, 0.05f)
            val at = if (size.height > size.width) Offset(size.width * 0.34f, -d * 0.34f) else Offset(size.width - d * 0.72f, -d * 0.42f)
            drawImage(it, IntOffset.Zero, IntSize(it.width, it.height), IntOffset((at.x + p.x).toInt(), (at.y + p.y).toInt()), IntSize(d.toInt(), d.toInt()), alpha = 0.62f, filterQuality = FilterQuality.Medium)
        }
    }
    // The world is thinned out once and kept as one picture. A layer of its own for the mask would cost a whole screen in every frame.
    planet?.let { world -> Canvas(Modifier.matchParentSize().clipToBounds()) {
        val wide = if (size.height > size.width) size.width * 1.8f else size.width * 1.06f; val high = wide * 9f / 16f
        val p = shift(size.width, size.height, 0.05f)
        drawImage(world, IntOffset.Zero, IntSize(world.width, world.height), IntOffset((size.width - wide + p.x).toInt(), p.y.toInt()), IntSize(wide.toInt(), high.toInt()), filterQuality = FilterQuality.Low)
    } }
    // The player's own half stays calm: their ships are there and the orders are given there.
    Canvas(Modifier.matchParentSize()) { drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Republic.Oled.copy(alpha = 0.25f), 1f to Republic.Oled.copy(alpha = 0.75f))) }
    Canvas(Modifier.matchParentSize()) {
        val moved = view.drift(); val px = 1.dp.toPx()
        // Three calls for all of them. One circle for each star was a large part of the time a slow device needed.
        for ((k, group) in nearStars.withIndex()) {
            val points = ArrayList<Offset>(group.size)
            for (star in group) {
                val x = (((star.x * size.width + moved.x * star.depth) % size.width) + size.width) % size.width
                val y = (((star.y * size.height + moved.y * star.depth) % size.height) + size.height) % size.height
                // In front of the planet there are hardly any.
                if (y > size.height * (0.22f + 0.24f * star.light)) points += Offset(x, y)
            }
            drawPoints(points, PointMode.Points, StarTints[k], (0.9f + k * 0.55f) * px, StrokeCap.Round)
        }
    }
    }
}

private class Star(val x: Float, val y: Float, val light: Float, val depth: Float)
private val StarTints = listOf(Color(0xFFCFE0FF).copy(alpha = 0.26f), Color.White.copy(alpha = 0.42f), Color(0xFFFFE7CF).copy(alpha = 0.6f))
private val nearStars by lazy { kotlin.random.Random(22).let { r -> List(190) { Star(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.04f + r.nextFloat() * 0.16f) } }.let { all -> listOf(all.filter { it.light < 0.45f }, all.filter { it.light in 0.45f..0.8f }, all.filter { it.light > 0.8f }) } }

/** The picture of the world with its fading edges, half the size of the original. The sky is computed, so it goes on without a seam. */
private fun thinned(context: android.content.Context, path: String): ImageBitmap? = runCatching {
    val source = context.assets.open(path).use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = 1 }) } ?: return null
    val w = 1_120; val h = 630
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val canvas = android.graphics.Canvas(out); val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(source, null, android.graphics.Rect(0, 0, w, h), paint.apply { alpha = 153 }); source.recycle()
    val mask = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
    fun black(alpha: Float) = (alpha * 255).toInt() shl 24
    mask.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(black(0.85f), black(1f), black(0.7f), 0), floatArrayOf(0f, 0.3f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), mask)
    mask.shader = android.graphics.LinearGradient(0f, 0f, w * 0.3f, 0f, 0, black(1f), android.graphics.Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), mask)
    out.asImageBitmap()
}.getOrNull()
