package ascendancy.app.battle

import ascendancy.app.ui.aside
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.ArtworkMemoryCache
import ascendancy.app.art.currentArtCatalog
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Sizes and pictures of battle units. The class id leads to the asset id of the class model, nothing else does. */
object SpriteCatalog {
    fun length(classId: EntityId) = UnitSize.of(classId)

    // Civilian cargo objectives reuse a combat class internally. Keep its physics and
    // save identity intact; only the sprite lookup uses a distinct visual key.
    private val freightVisual = EntityId("visual.freighter")
    fun visualClass(classId: EntityId, ward: Boolean): EntityId = if (ward) freightVisual else classId
    fun visualClass(unit: TacticalUnit): EntityId = visualClass(unit.classId, unit.ward)

    fun asset(classId: EntityId): AssetId? = if (classId == freightVisual) AssetId("ship.freighter")
        else NavalCatalog.profiles[classId]?.hull?.artwork ?: SquadronCatalog.specs[classId]?.artwork ?: GroundUnitCatalog.specs[classId]?.artwork

    /** Only a reviewed top view counts. A perspective picture must never stand in for it. */
    fun path(catalog: ArtCatalog, classId: EntityId): String? = asset(classId)?.let { catalog.meta(it, "tactical") }?.takeIf { it.type == "ship" || it.type == "unit" }?.path
}

/** A top view cut to its visible pixels. [image] points up, the way all reviewed top views are drawn. */
class TacticalSprite(val image: ImageBitmap) {
    val aspect get() = image.width.toFloat() / image.height
}

object SpriteLoader {
    private const val VISIBLE = 12

    /** Decodes and trims once per class, off the main thread, into the app's bounded picture cache. */
    suspend fun load(context: Context, path: String): TacticalSprite? = withContext(Dispatchers.IO) {
        val key = "$path#trimmed"
        (ArtworkMemoryCache.get(key) ?: runCatching {
            val source = context.assets.open(path).use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
            trim(source).asImageBitmap().also { ArtworkMemoryCache.put(key, it) }
        }.getOrNull())?.let(::TacticalSprite)
    }

    fun trim(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
        var left = w; var right = -1; var top = h; var bottom = -1
        for (y in 0 until h) for (x in 0 until w) if (pixels[y * w + x] ushr 24 > VISIBLE) {
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        return if (right < left) source else Bitmap.createBitmap(source, left, top, right - left + 1, bottom - top + 1)
    }
}

/** Class id to picture. Absent: no reviewed top view exists. Null: still loading. */
@Composable
internal fun rememberTacticalSprites(classes: Set<EntityId>): Map<EntityId, TacticalSprite?> {
    val context = LocalContext.current
    val catalog = currentArtCatalog()
    val paths = remember(classes, catalog) { classes.mapNotNull { id -> SpriteCatalog.path(catalog, id)?.let { id to it } }.toMap() }
    val loaded = remember(paths) { mutableStateMapOf<EntityId, TacticalSprite?>().apply { paths.keys.forEach { put(it, null) } } }
    LaunchedEffect(paths) { paths.forEach { (id, path) -> aside(Dispatchers.IO) { SpriteLoader.load(context.applicationContext, path) }?.let { loaded[id] = it } } }
    return loaded
}

/** Draws a top view around its center. [rotation] comes from [BattleCamera.rotation], [length] is nose to stern in pixels. */
internal fun DrawScope.sprite(sprite: TacticalSprite, at: Offset, rotation: Float, length: Float, alpha: Float = 1f, filter: ColorFilter? = null, roll: Float = 1f) {
    val width = length * sprite.aspect * roll
    withTransform({ translate(at.x, at.y); rotate(rotation, Offset.Zero) }) {
        drawImage(sprite.image, IntOffset.Zero, IntSize(sprite.image.width, sprite.image.height), IntOffset((-width / 2).toInt(), (-length / 2).toInt()),
            IntSize(width.toInt().coerceAtLeast(1), length.toInt().coerceAtLeast(1)), alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.Medium)
    }
}

/** Own small marks for craft without a reviewed top view, one shape per class. Nose up, in a box from -1 to 1. */
private val marks: Map<String, List<Pair<Float, Float>>> = mapOf(
    "v-19" to listOf(0f to -1f, 0.22f to 0f, 0.95f to 0.75f, 0.25f to 0.6f, 0f to 0.85f, -0.25f to 0.6f, -0.95f to 0.75f, -0.22f to 0f),
    "v-wing" to listOf(0f to -1f, 0.25f to -0.1f, 0.8f to -0.3f, 0.8f to 0.9f, 0.3f to 0.5f, 0f to 0.8f, -0.3f to 0.5f, -0.8f to 0.9f, -0.8f to -0.3f, -0.25f to -0.1f),
    "laat-i" to listOf(-0.25f to -0.9f, 0.25f to -0.9f, 0.3f to -0.2f, 1f to -0.1f, 1f to 0.2f, 0.3f to 0.25f, 0.2f to 0.95f, -0.2f to 0.95f, -0.3f to 0.25f, -1f to 0.2f, -1f to -0.1f, -0.3f to -0.2f),
    "laat-c" to listOf(-0.35f to -0.9f, 0.35f to -0.9f, 0.4f to -0.2f, 1f to 0f, 1f to 0.35f, 0.4f to 0.3f, 0.4f to 0.95f, -0.4f to 0.95f, -0.4f to 0.3f, -1f to 0.35f, -1f to 0f, -0.4f to -0.2f),
    "vulture" to listOf(-0.75f to -1f, -0.35f to -0.1f, 0.35f to -0.1f, 0.75f to -1f, 0.85f to 0.9f, 0.4f to 0.35f, -0.4f to 0.35f, -0.85f to 0.9f),
    "hyena" to listOf(-0.95f to -0.6f, -0.3f to -0.25f, 0f to -0.7f, 0.3f to -0.25f, 0.95f to -0.6f, 0.95f to 0.7f, 0.35f to 0.45f, -0.35f to 0.45f, -0.95f to 0.7f),
)

internal fun DrawScope.mark(classId: EntityId, at: Offset, rotation: Float, length: Float, tint: Color) {
    val points = marks[classId.value.substringAfter('.')]
    if (points == null) { drawCircle(tint, length / 2, at, style = Stroke(1.5.dp.toPx())); return }
    withTransform({ translate(at.x, at.y); rotate(rotation, Offset.Zero) }) {
        val path = Path().apply { points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * length / 2, y * length / 2) else lineTo(x * length / 2, y * length / 2) }; close() }
        drawPath(path, lerp(Color(0xFF8C97A8), tint, 0.25f))
        drawPath(path, Color.Black.copy(alpha = 0.5f), style = Stroke(0.6.dp.toPx()))
    }
}
