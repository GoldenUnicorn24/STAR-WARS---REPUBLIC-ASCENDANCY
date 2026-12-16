package ascendancy.app.battle

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** A picture as plain colors, row by row. */
class Pixels(val width: Int, val height: Int) { val argb = IntArray(width * height) }

/**
 * The light of weapons, shields and explosions, calculated once and then only moved around.
 * Pure arithmetic without Android, so a test can look at the same pixels the battle shows. Nothing is taken from a film or a game.
 */
object VfxPixels {
    const val BOLT_WIDTH = 160
    const val BOLT_HEIGHT = 48
    const val FRAMES = 12

    private fun pack(alpha: Float, r: Float, g: Float, b: Float): Int {
        fun part(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (part(alpha) shl 24) or (part(r) shl 16) or (part(g) shl 8) or part(b)
    }

    /** White in the middle, the color of the weapon around it, then only light. [core] near 1 means a white-hot center. */
    private fun energy(core: Float, body: Float, halo: Float, r: Float, g: Float, b: Float): Int {
        val light = (core + body * 0.9f + halo * 0.42f).coerceAtMost(1f)
        val white = (core * 1.05f + body * 0.12f).coerceIn(0f, 1f)
        return pack(light, r + (1f - r) * white, g + (1f - g) * white, b + (1f - b) * white)
    }

    /** A bolt that flies to the right: round, bright head, long tail that thins out. */
    fun bolt(r: Float, g: Float, b: Float): Pixels = Pixels(BOLT_WIDTH, BOLT_HEIGHT).also { out ->
        val mid = (BOLT_HEIGHT - 1) / 2f
        val head = BOLT_WIDTH - 26f
        val tail = 24f
        for (y in 0 until BOLT_HEIGHT) for (x in 0 until BOLT_WIDTH) {
            val along = ((x - tail) / (head - tail)).coerceIn(0f, 1f)
            val nearest = tail + (head - tail) * along
            // The tail is thinner and weaker than the head.
            val girth = 0.7f + 0.3f * along.pow(0.7f)
            val d = hypot((x - nearest) * if (x > head) 1f else 0.8f, y - mid) / girth
            val strength = 0.35f + 0.65f * along.pow(0.9f)
            val core = exp(-(d / 2.5f).pow(2)) * strength
            val body = exp(-(d / 4.9f).pow(2)) * strength
            val halo = exp(-(d / 11f).pow(2)) * strength
            out.argb[y * BOLT_WIDTH + x] = energy(core, body, halo, r, g, b).faded(edge(x, y, BOLT_WIDTH, BOLT_HEIGHT))
        }
    }

    /** Round light: muzzle, engine, ion charge, flash. */
    fun glow(r: Float, g: Float, b: Float, size: Int = 64): Pixels = Pixels(size, size).also { out ->
        val mid = (size - 1) / 2f
        for (y in 0 until size) for (x in 0 until size) {
            val d = hypot(x - mid, y - mid) / mid
            out.argb[y * size + x] = energy(exp(-(d / 0.16f).pow(2)), exp(-(d / 0.34f).pow(2)), exp(-(d / 0.52f).pow(2)), r, g, b).faded(((1f - d) * 4f).coerceIn(0f, 1f))
        }
    }

    /** A wave on the surface of a shield, seen from above. The struck point is in the middle, broken light runs outwards. */
    fun ripple(size: Int = 128): Pixels = Pixels(size, size).also { out ->
        val mid = (size - 1) / 2f
        for (y in 0 until size) for (x in 0 until size) {
            val dx = (x - mid) / mid; val dy = (y - mid) / mid
            val d = hypot(dx, dy)
            val cell = hexagon(dx * 5.2f, dy * 5.2f)
            val ring = exp(-((d - 0.72f) / 0.075f).pow(2)) + 0.55f * exp(-((d - 0.47f) / 0.06f).pow(2))
            val veil = exp(-(d / 0.6f).pow(2)) * (0.18f + 0.5f * cell)
            val light = ((ring * (0.65f + 0.35f * cell) + veil) * ((1f - d) * 5f).coerceIn(0f, 1f)).coerceAtMost(1f)
            val white = (ring * 0.45f).coerceAtMost(0.7f)
            out.argb[y * size + x] = pack(light * 0.95f, 0.36f + 0.64f * white, 0.66f + 0.34f * white, 1f)
        }
    }

    /** 1 on the borders of a honeycomb, 0 inside its cells. */
    private fun hexagon(x: Float, y: Float): Float {
        val s = 1.7320508f
        fun cell(px: Float, py: Float): Float { val qx = abs(px - floor(px + 0.5f)); val qy = abs(py - s * floor(py / s + 0.5f)); return 0.5f - max(qx, qx * 0.5f + qy * s / 2f) }
        val edge = max(cell(x, y), cell(x + 0.5f, y + s / 2f))
        return exp(-(edge / 0.07f).pow(2))
    }

    /** One moment of an explosion, 0 is the flash and [FRAMES] - 1 the last smoke. */
    fun fire(frame: Int, size: Int = 112): Pixels = Pixels(size, size).also { out ->
        val t = frame / (FRAMES - 1f)
        val mid = (size - 1) / 2f
        val radius = 0.34f + 0.56f * sqrt(t)
        val heat = (1f - t).pow(1.25f)
        for (y in 0 until size) for (x in 0 until size) {
            val dx = (x - mid) / mid; val dy = (y - mid) / mid
            val d = hypot(dx, dy)
            // The cloud grows out of its center, so the noise is read closer to the center as time goes on.
            val spread = 1f + 1.6f * t
            val cloud = fbm(dx * 4.2f / spread + 11.3f, dy * 4.2f / spread + 5.7f + t * 0.6f)
            val fine = fbm(dx * 9f / spread + 31.1f, dy * 9f / spread + 17.9f - t)
            val density = smooth((radius - d) / 0.34f + (cloud - 0.5f) * 1.5f + (fine - 0.5f) * 0.6f)
            val temperature = (density * (0.35f + 0.65f * (1f - d / radius.coerceAtLeast(0.01f)).coerceIn(0f, 1f)) * (0.55f + heat) * (0.45f + 1.1f * fine) + (cloud - 0.5f) * 0.5f * density).coerceIn(0f, 1f) * (0.25f + 0.85f * heat)
            val alpha = density * (1f - t.pow(2.2f)) * ((1f - d) * 6f).coerceIn(0f, 1f)
            out.argb[y * size + x] = ember(temperature, alpha)
        }
    }

    private fun ember(heat: Float, alpha: Float): Int {
        val r = min(1f, 0.16f + heat * 2.6f)
        val g = min(1f, 0.10f + max(0f, heat - 0.12f) * 1.75f)
        val b = min(1f, 0.10f + max(0f, heat - 0.45f) * 1.9f)
        return pack(alpha, r, g, b)
    }

    /** Soft grey cloud behind a burning ship. */
    fun smoke(size: Int = 64): Pixels = Pixels(size, size).also { out ->
        val mid = (size - 1) / 2f
        for (y in 0 until size) for (x in 0 until size) {
            val dx = (x - mid) / mid; val dy = (y - mid) / mid
            val d = hypot(dx, dy)
            val alpha = smooth((0.75f - d) / 0.5f + (fbm(dx * 3f + 3f, dy * 3f + 8f) - 0.5f) * 1.2f) * ((1f - d) * 4f).coerceIn(0f, 1f)
            out.argb[y * size + x] = pack(alpha * 0.75f, 0.20f, 0.20f, 0.23f)
        }
    }

    private fun Int.faded(by: Float): Int = if (by >= 1f) this else (((this ushr 24) * by.coerceAtLeast(0f)).toInt() shl 24) or (this and 0xFFFFFF)
    private fun edge(x: Int, y: Int, w: Int, h: Int) = min(min(x, w - 1 - x) / 10f, min(y, h - 1 - y) / 6f).coerceIn(0f, 1f)
    private fun smooth(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun hash(x: Int, y: Int): Float {
        var h = x * 374_761_393 + y * 668_265_263
        h = (h xor (h ushr 13)) * 1_274_126_177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65_535f
    }

    private fun noise(x: Float, y: Float): Float {
        val ix = floor(x).toInt(); val iy = floor(y).toInt()
        val fx = smooth(x - ix); val fy = smooth(y - iy)
        val top = hash(ix, iy) + (hash(ix + 1, iy) - hash(ix, iy)) * fx
        val low = hash(ix, iy + 1) + (hash(ix + 1, iy + 1) - hash(ix, iy + 1)) * fx
        return top + (low - top) * fy
    }

    private fun fbm(x: Float, y: Float): Float = noise(x, y) * 0.53f + noise(x * 2.03f, y * 2.03f) * 0.27f + noise(x * 4.1f, y * 4.1f) * 0.2f
}
