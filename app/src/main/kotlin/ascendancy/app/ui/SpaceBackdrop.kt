package ascendancy.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ascendancy.app.art.Artwork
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
 * Three layers behind a battle in orbit: a computed sky with a faint band of light, the world they fight over, and the near stars that the
 * battlefield itself draws. Each moves a different way when the view is dragged. Everything stays dark enough for ships and bolts.
 */
@Composable
internal fun BoxScope.SpaceBackdrop(system: EntityId, view: BattleView) {
    val key = system.value.substringAfter('.')
    val art = AssetId(system.value)
    val photo = key in fromOrbit && hasArtwork(art)
    var sky by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    var globe by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key, photo) {
        sky = withContext(Dispatchers.Default) { image(VfxPixels.sky(key.hashCode())) }
        if (!photo) globe = withContext(Dispatchers.Default) { val (land, sea) = globes[key] ?: (0xFF8C96A4 to 0xFF4A5666); image(VfxPixels.globe(key.hashCode(), land.toInt(), sea.toInt())) }
    }
    // Read while drawing only: dragging the view composes nothing.
    fun shift(width: Float, height: Float, depth: Float) = view.drift().let { Offset((it.x * depth).coerceIn(-width * 0.1f, width * 0.1f), (it.y * depth).coerceIn(-height * 0.06f, height * 0.06f)) }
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
    if (photo) BoxWithConstraints(Modifier.matchParentSize().clipToBounds()) {
        val upright = maxHeight > maxWidth
        // On an upright screen the picture is larger than the screen and shows the limb of the planet in the upper half.
        val wide = if (upright) maxWidth * 1.8f else maxWidth * 1.06f
        Box(Modifier.align(Alignment.TopEnd).requiredSize(wide, wide * 9f / 16f).offsetRight(wide - maxWidth).graphicsLayer {
            val p = shift(size.width, size.height, 0.05f); translationX = p.x; translationY = p.y
            // The picture thins out towards the bottom and the left, so that the computed sky goes on without a seam.
            alpha = 0.6f; compositingStrategy = CompositingStrategy.Offscreen
        }) {
            Artwork(art, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.3f to Color.Black, 0.6f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color.Black), blendMode = BlendMode.DstIn)
            }
        }
    }
    // The player's own half stays calm: their ships are there and the orders are given there.
    Canvas(Modifier.matchParentSize()) { drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Republic.Oled.copy(alpha = 0.25f), 1f to Republic.Oled.copy(alpha = 0.75f))) }
}

/** A child wider than its parent keeps its right edge on the parent's right edge. */
private fun Modifier.offsetRight(over: androidx.compose.ui.unit.Dp) = offset(x = if (over > 0.dp) over / -2 else 0.dp)
