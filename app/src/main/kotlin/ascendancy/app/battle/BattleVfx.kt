package ascendancy.app.battle

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import ascendancy.model.WeaponType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** How much light the battle shows. The rules of the battle are the same on every level, and no salvo is ever left out. */
enum class BattleQuality(val label: String, val note: String) {
    LOW("Sparsam", "Geschosse und Treffer ohne Streulicht. Für ältere Geräte oder langen Akkubetrieb."),
    MEDIUM("Ausgewogen", "Leuchtende Geschosse, Schildwellen und Explosionen."),
    HIGH("Hoch", "Zusätzlich Streulicht, Rauch, Trümmer und volle Jägerformationen."),
}

enum class BoltTone(val r: Float, val g: Float, val b: Float) {
    BLUE(0.14f, 0.48f, 1f), RED(1f, 0.12f, 0.07f), GREEN(0.2f, 1f, 0.34f), ION(0.60f, 0.45f, 1f), AMBER(1f, 0.55f, 0.18f);
    val color = Color(r, g, b)
}

/** Every picture the effects need, drawn once per app start and shared by all battles. */
class BattleVfx private constructor(
    private val bolts: List<ImageBitmap>, private val glows: List<ImageBitmap>, val fire: List<ImageBitmap>, val ripple: ImageBitmap, val smoke: ImageBitmap,
) {
    fun bolt(tone: BoltTone) = bolts[tone.ordinal]
    fun glow(tone: BoltTone) = glows[tone.ordinal]

    companion object {
        val shared: BattleVfx by lazy {
            fun image(p: Pixels) = Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap()
            BattleVfx(BoltTone.entries.map { image(VfxPixels.bolt(it.r, it.g, it.b)) }, BoltTone.entries.map { image(VfxPixels.glow(it.r, it.g, it.b)) },
                List(VfxPixels.FRAMES) { image(VfxPixels.fire(it)) }, image(VfxPixels.ripple()), image(VfxPixels.smoke()))
                .also { ready = it }
        }
        @Volatile private var ready: BattleVfx? = null

        @Composable fun remembered(): BattleVfx? = produceState(ready) { if (value == null) value = withContext(Dispatchers.Default) { shared } }.value
    }
}

/** Draws one prepared picture around [at]. [angle] in degrees turns it, additive light adds up like real light. */
internal fun DrawScope.stamp(image: ImageBitmap, at: Offset, length: Float, width: Float, angle: Float = 0f, alpha: Float = 1f, add: Boolean = true) {
    if (alpha <= 0.01f || length < 0.5f) return
    val w = length.toInt().coerceAtLeast(1); val h = width.toInt().coerceAtLeast(1)
    val canvas = drawContext.canvas
    canvas.save()
    canvas.translate(at.x, at.y)
    if (angle != 0f) canvas.rotate(angle)
    drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset(-w / 2, -h / 2), IntSize(w, h), alpha.coerceAtMost(1f),
        blendMode = if (add) BlendMode.Plus else BlendMode.SrcOver, filterQuality = FilterQuality.Low)
    canvas.restore()
}

/** Look of one kind of weapon. Sizes in dp at normal zoom, light included. The visible core is about a quarter of [width]. */
private class Look(val length: Float, val width: Float, val flash: Float)

private val looks: Map<WeaponType, Look> = mapOf(
    WeaponType.HEAVY_TURBOLASER to Look(38f, 15f, 24f), WeaponType.TURBOLASER to Look(29f, 11.5f, 17f), WeaponType.LIGHT_TURBOLASER to Look(22f, 8.5f, 12f),
    WeaponType.HEAVY_ION to Look(24f, 18f, 24f), WeaponType.ION to Look(14f, 10f, 11f), WeaponType.HEAVY_LASER to Look(19f, 7f, 10f),
    WeaponType.POINT_DEFENSE to Look(11f, 5f, 7f), WeaponType.FIGHTER_LASER to Look(13f, 5f, 6f), WeaponType.TORPEDO to Look(15f, 9f, 13f), WeaponType.MISSILE to Look(11f, 7f, 10f),
)

private fun degrees(v: Offset) = Math.toDegrees(kotlin.math.atan2(v.y, v.x).toDouble()).toFloat()

/**
 * One salvo: elongated bolts with a white-hot core that leave the muzzle the rules used and arrive in the step the damage is booked.
 * Several barrels fire in quick pairs. Torpedoes have a body, an engine and a trail, and they curve.
 */
internal fun DrawScope.energyVolley(vfx: BattleVfx, flight: Flight, part: Float, from: Offset, to: Offset, size: Float, tone: BoltTone, clock: Float, px: Float, zoom: Float, quality: BattleQuality, crowded: Boolean) {
    val type = flight.salvo.type
    val look = looks.getValue(type)
    val color = if (type.ion) BoltTone.ION else if (type.guided) BoltTone.AMBER else tone
    val delta = to - from
    val distance = delta.getDistance().coerceAtLeast(1f)
    val direction = delta / distance
    val normal = Offset(-direction.y, direction.x)
    val angle = degrees(direction)
    val fade = if (part <= 1f) 1f else 1f - (part - 1f) / (Bolt.MISS_END - 1f)
    val scale = px * zoom
    val many = flight.barrels > 2
    val length = look.length * scale
    val width = look.width * scale * if (many) 0.82f else 1f
    for (barrel in 0 until flight.barrels) {
        val hit = barrel < flight.hits
        // The second pair leaves a moment later and has caught up when the damage is booked.
        val pair = barrel / 2
        val along = part - pair * 0.09f * (1f - part.coerceAtMost(1f))
        if (along <= 0f || hit && part > 1f) continue
        val lane = if (flight.barrels == 1) 0f else (barrel % 2 - 0.5f) * width * 0.62f + if (many) (pair - (flight.barrels - 1) / 4f) * width * 0.16f else 0f
        val drift = if (hit) 0f else (size * 0.6f + 9 * px) * flight.side * part
        if (type.guided) { torpedo(vfx, flight, along, from, direction, normal, distance, lane + drift, scale, look, fade, clock, quality); continue }
        val way = distance * along
        val head = from + direction * way + normal * (lane + drift)
        // Short at the muzzle, full length as soon as it has flown that far.
        val shown = minOf(length, way + width * 0.4f, distance * 0.6f + width)
        if (type.ion) {
            val pulse = 0.85f + 0.15f * sin(clock * 2.3f + flight.salvo.id + barrel)
            stamp(vfx.bolt(color), head - direction * (shown * 0.36f), shown, width * 1.1f, angle, fade)
            stamp(vfx.glow(color), head, width * pulse, width * pulse, 0f, fade * 0.9f)
        } else stamp(vfx.bolt(color), head - direction * (shown * 0.36f), shown, width, angle, fade)
        if (quality == BattleQuality.HIGH && !crowded && type.antiShip && look.width >= 8f) stamp(vfx.glow(color), head - direction * (shown * 0.1f), width * 2.3f, width * 2.3f, 0f, 0.28f * fade)
    }
    val since = clock - flight.salvo.launched
    if (since in 0f..2.2f) {
        val rest = 1f - since / 2.2f
        val flash = look.flash * scale * (0.7f + 0.5f * (1f - rest))
        stamp(vfx.glow(color), from + direction * (flash * 0.12f), flash, flash, 0f, rest)
        // The flare points out of the barrel.
        if (quality != BattleQuality.LOW && !type.guided && look.width >= 7f) stamp(vfx.bolt(color), from + direction * (flash * 0.35f), flash * 1.1f, flash * 0.5f, angle + 180f, rest * 0.8f)
    }
}

private fun DrawScope.torpedo(vfx: BattleVfx, flight: Flight, along: Float, from: Offset, direction: Offset, normal: Offset, distance: Float, lane: Float, scale: Float, look: Look, fade: Float, clock: Float, quality: BattleQuality) {
    val bow = minOf(distance * 0.09f, 30 * scale) * flight.side
    fun curve(p: Float) = sin(p.coerceIn(0f, 1f) * Math.PI.toFloat()) * bow
    fun spot(p: Float) = from + direction * (distance * p) + normal * (curve(p) + lane * p)
    val head = spot(along)
    val ahead = spot(along + 0.02f)
    val course = (ahead - head).let { if (it.getDistance() < 0.01f) direction else it / it.getDistance() }
    val steps = if (quality == BattleQuality.HIGH) 7 else 4
    val gap = (5.5f * scale / distance).coerceIn(0.004f, 0.08f)
    for (i in steps downTo 1) {
        val p = along - i * gap
        if (p <= 0f) continue
        val size = look.width * scale * (0.5f + i * 0.10f)
        val rest = 1f - i / (steps + 1f)
        if (quality == BattleQuality.HIGH) stamp(vfx.smoke, spot(p), size * 1.2f, size * 1.2f, i * 47f, 0.35f * rest * fade, add = false)
        stamp(vfx.glow(BoltTone.AMBER), spot(p), size, size, 0f, 0.55f * rest * rest * fade)
    }
    val body = look.length * 0.42f * scale
    val flame = 0.85f + 0.15f * sin(clock * 4f + flight.salvo.id)
    stamp(vfx.bolt(BoltTone.AMBER), head - course * (body * 1.15f), body * 2.2f * flame, look.width * 0.62f * scale, degrees(course), 0.95f * fade)
    drawLine(Color(0xFF39404C).copy(alpha = fade), head - course * body, head, look.width * 0.23f * scale, StrokeCap.Round)
    drawLine(Color(0xFFE9EDF4).copy(alpha = fade), head - course * (body * 0.8f), head, look.width * 0.11f * scale, StrokeCap.Round)
}

/** Edge of the shield of a ship in the direction of [toward]. The bubble follows the long hull. */
internal fun bubble(length: Float, aspect: Float, turn: Float, toward: Offset): Offset {
    val angle = Math.toRadians(turn - 90.0)
    val c = cos(angle).toFloat(); val s = sin(angle).toFloat()
    val u = toward.x * c + toward.y * s; val v = -toward.x * s + toward.y * c
    val a = length * 0.58f; val b = length * (aspect * 0.5f + 0.14f)
    val k = 1f / sqrt((u / a) * (u / a) + (v / b) * (v / b)).coerceAtLeast(0.0001f)
    return toward * k
}

/**
 * The part of the shield that was struck lights up: a short arc that follows the bubble around the hull, bright in the middle and thin at both ends.
 * Never the whole ring, that is only drawn when the shield breaks down.
 */
private fun DrawScope.shell(at: Offset, struck: Offset, length: Float, aspect: Float, turn: Float, share: Float, light: Float, px: Float) {
    if (light <= 0.02f) return
    val a = length * 0.58f; val b = length * (aspect * 0.5f + 0.14f)
    val angle = Math.toRadians(turn - 90.0); val c = cos(angle).toFloat(); val s = sin(angle).toFloat()
    // The struck point as the parameter of the ellipse, which is what an arc is measured in.
    val middle = Math.toDegrees(kotlin.math.atan2(((-struck.x * s + struck.y * c) / b).toDouble(), ((struck.x * c + struck.y * s) / a).toDouble())).toFloat()
    val canvas = drawContext.canvas
    canvas.save(); canvas.translate(at.x, at.y); canvas.rotate(turn - 90f)
    val box = androidx.compose.ui.geometry.Size(a * 2, b * 2); val corner = Offset(-a, -b); val half = 180f * share
    drawArc(Color(0.30f, 0.58f, 1f, 0.22f * light), middle - half, half * 2, false, corner, box, style = Stroke(6f * px, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    drawArc(Color(0.45f, 0.72f, 1f, 0.55f * light), middle - half * 0.72f, half * 1.44f, false, corner, box, style = Stroke(2.4f * px, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    drawArc(Color(0.86f, 0.95f, 1f, 0.9f * light), middle - half * 0.36f, half * 0.72f, false, corner, box, style = Stroke(1.1f * px, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    canvas.restore()
}

/** Place [i] of a random pattern, -0.5 to 0.5 in both directions. Same seed, same pattern, however short the name is it was made from. */
internal fun scatter(seed: Int, i: Int): Offset {
    var h = (seed + i * 7_919) * -1_640_531_535
    h = (h xor (h ushr 15)) * -2_048_144_789
    h = h xor (h ushr 13)
    return Offset((h and 1_023) / 1_023f - 0.5f, (h ushr 10 and 1_023) / 1_023f - 0.5f)
}

/** Hits, explosions and jumps. [at] is the ship it belongs to, [from] where the fire came from. */
internal fun DrawScope.energyImpact(vfx: BattleVfx, effect: Effect, age: Float, at: Offset, from: Offset, length: Float, aspect: Float, turn: Float, px: Float, quality: BattleQuality, tone: BoltTone) {
    val fade = 1f - age
    val delta = from - at
    val toward = delta / delta.getDistance().coerceAtLeast(1f)
    val rich = quality == BattleQuality.HIGH
    when (effect.kind) {
        EffectKind.SHIELD -> {
            // A wave runs over the surface of the shield around the point that was struck.
            val spread = (effect.seed * 13 % 21 - 10) * 0.035f
            val struck = Offset(toward.x - toward.y * spread, toward.y + toward.x * spread).let { it / it.getDistance() }
            val edge = at + bubble(length, aspect, turn, struck)
            val wide = (9f + 24f * effect.weight) * px * (0.45f + 0.75f * age) * (length / (70 * px)).coerceIn(0.6f, 1.6f)
            shell(at, edge - at, length, aspect, turn, (0.10f + 0.20f * effect.weight) * (0.35f + 0.9f * age), fade * (0.5f + 0.5f * effect.weight), px)
            if (age < 0.5f) stamp(vfx.glow(BoltTone.BLUE), edge, wide * 0.6f, wide * 0.6f, 0f, (1f - age * 2f) * effect.weight)
            if (rich && effect.weight > 0.5f) stamp(vfx.ripple, edge + (at - edge) * 0.06f, wide * 0.34f, wide * 1.2f, degrees(struck), 0.30f * fade * effect.weight)
        }
        EffectKind.HULL -> {
            val spot = at + toward * (length * 0.14f) + Offset((effect.seed * 7 % 11 - 5) * length * 0.022f, (effect.seed * 5 % 9 - 4) * length * 0.022f)
            val size = (9f + 15f * effect.weight) * px * (length / (70 * px)).coerceIn(0.6f, 1.4f)
            val frame = (age * (VfxPixels.FRAMES - 1)).toInt().coerceIn(0, VfxPixels.FRAMES - 1)
            stamp(vfx.fire[frame], spot, size, size, effect.seed * 41f, 1f, add = false)
            if (age < 0.4f) stamp(vfx.glow(BoltTone.AMBER), spot, size * 1.3f, size * 1.3f, 0f, 1f - age * 2.5f)
            if (quality != BattleQuality.LOW && effect.weight > 0.5f) sparks(spot, effect.seed, age, size * 0.9f, px, if (rich) 7 else 4)
        }
        EffectKind.OVERLOAD -> {
            // The whole bubble flares up, flickers and is gone.
            val flicker = if ((age * 22).toInt() % 3 == 0) 0.45f else 1f
            val wide = length * (aspect + 0.5f) * (1f + 0.12f * age); val long = length * 1.34f * (1f + 0.12f * age)
            stamp(vfx.ripple, at, wide, long, turn, fade * flicker)
            stamp(vfx.ripple, at, wide * 0.8f, long * 0.8f, turn, fade * fade * flicker * 0.7f)
            if (quality != BattleQuality.LOW) repeat(if (rich) 6 else 3) { i ->
                val a = (effect.seed * 31 + i * 61) % 360 * 0.01745f
                val ray = Offset(cos(a), sin(a))
                val p = at + bubble(length, aspect, turn, ray) * (0.7f + 0.4f * age)
                stamp(vfx.bolt(BoltTone.BLUE), p, 15 * px * fade, 5 * px, degrees(ray) + 70f * (i % 2 * 2 - 1), fade * flicker)
            }
        }
        EffectKind.INTERCEPT -> {
            // Close defense: short bursts run up to the torpedo, then it bursts.
            val way = at - from; val reach = way.getDistance().coerceAtLeast(1f); val line = way / reach
            if (age < 0.45f) repeat(3) { i ->
                val p = (age / 0.45f * 1.35f - i * 0.17f)
                if (p in 0.02f..1f) stamp(vfx.bolt(tone), from + way * p, 11 * px, 5 * px, degrees(line), 1f)
            }
            if (age > 0.25f) {
                val a = (age - 0.25f) / 0.75f
                stamp(vfx.fire[(a * (VfxPixels.FRAMES - 1)).toInt()], at, 17 * px, 17 * px, effect.seed * 29f, 1f, add = false)
                if (quality != BattleQuality.LOW) sparks(at, effect.seed, a, 12 * px, px, 5)
            }
        }
        EffectKind.EXPLOSION -> {
            // Small blasts run along the hull, then the reactor goes.
            if (age < 0.5f) repeat(if (quality == BattleQuality.LOW) 2 else 5) { i ->
                val a = (age - i * 0.055f) / 0.28f
                if (a !in 0f..1f) return@repeat
                val turnBy = Math.toRadians(turn - 90.0); val c = cos(turnBy).toFloat(); val s = sin(turnBy).toFloat()
                val spot = scatter(effect.seed, i); val f = spot.x * length * 0.8f; val side = spot.y * length * aspect * 0.6f
                stamp(vfx.fire[(a * (VfxPixels.FRAMES - 1)).toInt()], Offset(at.x + c * f - s * side, at.y + s * f + c * side), length * 0.36f, length * 0.36f, i * 77f, 1f, add = false)
            }
            if (age > 0.18f) {
                val a = (age - 0.18f) / 0.82f
                val size = length * (1.15f + 0.65f * a)
                stamp(vfx.fire[(a * (VfxPixels.FRAMES - 1)).toInt().coerceAtMost(VfxPixels.FRAMES - 1)], at, size, size, effect.seed % 360f, 1f, add = false)
                if (a < 0.35f) stamp(vfx.glow(BoltTone.AMBER), at, length * 3.2f, length * 3.2f, 0f, 1f - a / 0.35f)
                if (quality != BattleQuality.LOW) {
                    drawCircle(Color(0xFFFFE2B8).copy(alpha = 0.5f * (1f - a) * (1f - a)), length * (0.3f + 1.35f * a), at, style = Stroke((2.2f * (1f - a) + 0.4f) * px))
                    sparks(at, effect.seed, a, length * 1.1f, px, if (rich) 16 else 8)
                }
            }
        }
        EffectKind.LOSS, EffectKind.BLAST -> {
            stamp(vfx.fire[(age * (VfxPixels.FRAMES - 1)).toInt()], at, 20 * px, 20 * px, effect.seed * 17f, 1f, add = false)
            if (quality != BattleQuality.LOW) sparks(at, effect.seed, age, 13 * px, px, 6)
        }
        // Drawn with the craft of the squadron by the battlefield.
        EffectKind.DOCK -> Unit
        EffectKind.JUMP -> {
            val ahead = toward * -1f
            val run = length * (1f + 6f * age)
            stamp(vfx.bolt(BoltTone.BLUE), at + ahead * (run * 0.5f), run, (5f * fade + 2f) * px, degrees(ahead), fade)
            stamp(vfx.glow(BoltTone.BLUE), at + ahead * run, 26 * px * fade, 26 * px * fade, 0f, fade)
        }
    }
}

private fun DrawScope.sparks(at: Offset, seed: Int, age: Float, reach: Float, px: Float, count: Int) {
    val fade = 1f - age
    repeat(count) { i ->
        val angle = ((seed * 37 + i * 137) % 360 + 360) % 360 * 0.01745f
        val ray = Offset(cos(angle), sin(angle))
        val far = reach * (0.45f + ((seed ushr (i % 12)) and 7) / 10f)
        val run = 1f - fade * fade
        drawLine(Color(0xFFFFC470).copy(alpha = fade), at + ray * (far * run * 0.72f), at + ray * (far * run), (0.5f + 0.7f * fade) * px, StrokeCap.Round)
    }
}

/** Engines glow with the thrust that is left. A damaged drive stutters, a crippled one is dark. */
internal fun DrawScope.energyTrail(vfx: BattleVfx, stern: Offset, back: Offset, turn: Float, length: Float, thrust: Float, health: Float, clock: Float, seed: Int, tone: BoltTone, px: Float) {
    val stutter = if (health >= 0.6f) 1f else if (sin(clock * 3.1f + seed) > health * 2f - 0.6f) 0.35f else 1f
    val power = (0.25f + 0.75f * thrust) * (0.4f + 0.6f * health) * stutter
    if (power <= 0.05f) return
    val long = length * (0.26f + 0.5f * thrust) * (0.94f + 0.06f * sin(clock * 5f + seed))
    val wide = maxOf(length * 0.16f, 4f * px)
    stamp(vfx.bolt(tone), stern + back * (long * 0.36f), long, wide, turn - 90f, power)
    stamp(vfx.glow(tone), stern, wide * 1.15f, wide * 1.15f, 0f, power)
}
