package ascendancy.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ascendancy.app.battle.GroundPixels
import ascendancy.model.GroundSession

/** The map of one battle as a picture. Painted once when the battle opens, afterwards it is only moved. See [GroundPixels] for how it is made. */
internal object GroundMapImage {
    /** Rough and there at once, so that nobody looks at an empty field while the fine picture is being painted. */
    const val FIRST = 10

    /** [tile] is the width of one field in pixels. */
    fun render(session: GroundSession, tile: Int): ImageBitmap {
        val p = GroundPixels.paint(session.biome, tile) { x, y -> session.terrain(x, y) }
        return Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun tone(biome: ascendancy.model.Biome): Int = GroundPixels.tone(biome)

    /** How much larger than the field the surroundings are. */
    const val BEYOND = 2.4f

    /** The ground around the field: the outer fields go on, everything dark and soft. A small picture, it is never looked at closely. */
    fun surroundings(session: GroundSession): ImageBitmap {
        val w = GroundSession.WIDTH; val h = GroundSession.HEIGHT; val t = 6
        fun mirror(v: Int, n: Int): Int { val m = ((v % (2 * n)) + 2 * n) % (2 * n); return if (m < n) m else 2 * n - 1 - m }
        // The field in the middle is mirrored outwards, so woods, roads and water meet its border.
        val source = GroundPixels.paint(session.biome, t) { x, y -> session.terrain(x, y) }
        val outW = (w * BEYOND * 2).toInt(); val outH = (h * BEYOND * 2).toInt(); val out = IntArray(outW * outH)
        for (y in 0 until outH) for (x in 0 until outW) {
            val fx = (x + 0.5f) / outW * BEYOND - (BEYOND - 1) / 2; val fy = (y + 0.5f) / outH * BEYOND - (BEYOND - 1) / 2
            var r = 0; var g = 0; var b = 0
            for (dy in -1..1) for (dx in -1..1) { val c = source.argb[mirror((fy * h * t).toInt() + dy * 3, h * t) * source.width + mirror((fx * w * t).toInt() + dx * 3, w * t)]; r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255 }
            val away = maxOf(maxOf(-fx, fx - 1f), maxOf(-fy, fy - 1f), 0f); val light = (0.58f - away * 0.6f).coerceAtLeast(0.14f) / 9f
            out[y * outW + x] = (0xFF shl 24) or ((r * light).toInt() shl 16) or ((g * light).toInt() shl 8) or (b * light * 1.08f).toInt().coerceAtMost(255)
        }
        return Bitmap.createBitmap(out, outW, outH, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
