package ascendancy.app.ui

import android.graphics.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ascendancy.model.Biome
import ascendancy.model.GroundSession
import ascendancy.model.Terrain

/**
 * Draws the map of one battle once, from above. Everything is made of simple shapes from the fields of the rules, no picture of a real or
 * known place. What looks like cover is cover, and what looks closed is closed.
 */
internal object GroundMapImage {
    private class Look(val ground: Int, val light: Int, val dark: Int, val road: Int, val roof: Int, val edge: Int, val rough: Int, val water: Int)

    private val looks = mapOf(
        Biome.URBAN to Look(0xFF2A2E35.toInt(), 0xFF353A43.toInt(), 0xFF1F2329.toInt(), 0xFF3A4049.toInt(), 0xFF48505C.toInt(), 0xFF6B7686.toInt(), 0xFF59606B.toInt(), 0xFF183A4C.toInt()),
        Biome.PLAINS to Look(0xFF47402C.toInt(), 0xFF574E35.toInt(), 0xFF373222.toInt(), 0xFF5A523C.toInt(), 0xFF5E5846.toInt(), 0xFF8A806A.toInt(), 0xFF766C50.toInt(), 0xFF1D4552.toInt()),
        Biome.FOREST to Look(0xFF222F26.toInt(), 0xFF2B3B2F.toInt(), 0xFF1A251E.toInt(), 0xFF3A4236.toInt(), 0xFF454E48.toInt(), 0xFF6F7B72.toInt(), 0xFF4C5A4C.toInt(), 0xFF153B44.toInt()),
        Biome.INDUSTRY to Look(0xFF2E2B28.toInt(), 0xFF3A3631.toInt(), 0xFF23211F.toInt(), 0xFF45413B.toInt(), 0xFF564F47.toInt(), 0xFF8A7D6C.toInt(), 0xFF625A50.toInt(), 0xFF2A3F2E.toInt()),
    )
    private const val W = GroundSession.WIDTH
    private const val H = GroundSession.HEIGHT

    /** A fixed number for a place. The same map always looks the same. */
    private fun noise(x: Int, y: Int, salt: Int): Float {
        var h = x * 374_761_393 + y * 668_265_263 + salt * 974_634_617
        h = (h xor (h ushr 13)) * 1_274_126_177
        return ((h xor (h ushr 16)) and 0xFFFF) / 65_535f
    }

    /** [tile] is the width of one field in pixels. */
    fun render(session: GroundSession, tile: Int): ImageBitmap {
        val look = looks.getValue(session.biome)
        val t = tile.toFloat()
        val bitmap = Bitmap.createBitmap(W * tile, H * tile, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun at(x: Int, y: Int) = session.terrain(x, y)
        fun fill(color: Int, alpha: Int = 255) { p.shader = null; p.style = Paint.Style.FILL; p.color = color; p.alpha = alpha }

        canvas.drawColor(look.ground)
        for (i in 0 until 90) {
            val cx = noise(i, 1, 5) * W * t; val cy = noise(i, 2, 6) * H * t; val r = (1.5f + noise(i, 3, 7) * 3.5f) * t
            val tone = if (i % 2 == 0) look.light else look.dark
            fill(tone)
            p.shader = RadialGradient(cx, cy, r, Color.argb(110, Color.red(tone), Color.green(tone), Color.blue(tone)), Color.argb(0, Color.red(tone), Color.green(tone), Color.blue(tone)), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, p)
        }
        fill(look.light, 70)
        for (i in 0 until W * H * 3) canvas.drawCircle(noise(i, 11, 1) * W * t, noise(i, 12, 2) * H * t, t * (0.012f + noise(i, 13, 3) * 0.03f), p)

        // Flat things first: roads, loose ground, water.
        for (y in 0 until H) for (x in 0 until W) {
            val l = x * t; val o = y * t
            when (at(x, y)) {
                Terrain.ROAD -> {
                    fill(look.road, 210); canvas.drawRect(l, o, l + t, o + t, p)
                    val across = at(x - 1, y) == Terrain.ROAD && at(x + 1, y) == Terrain.ROAD; val along = at(x, y - 1) == Terrain.ROAD && at(x, y + 1) == Terrain.ROAD
                    fill(look.edge, 70)
                    if (across && !along) canvas.drawRect(l + t * 0.28f, o + t * 0.48f, l + t * 0.72f, o + t * 0.52f, p)
                    if (along && !across) canvas.drawRect(l + t * 0.48f, o + t * 0.28f, l + t * 0.52f, o + t * 0.72f, p)
                }
                Terrain.ROUGH -> repeat(9) { i ->
                    val sx = l + noise(x, y, 20 + i) * t; val sy = o + noise(x, y, 40 + i) * t; val r = t * (0.04f + noise(x, y, 60 + i) * 0.08f)
                    fill(Color.BLACK, 70); canvas.drawOval(sx - r + t * 0.02f, sy - r * 0.7f + t * 0.03f, sx + r + t * 0.02f, sy + r * 0.7f + t * 0.03f, p)
                    fill(look.rough, 230); canvas.drawOval(sx - r, sy - r * 0.8f, sx + r, sy + r * 0.8f, p)
                }
                Terrain.WATER -> {
                    fill(look.water); canvas.drawRect(l - 0.5f, o - 0.5f, l + t + 0.5f, o + t + 0.5f, p)
                    fill(Color.WHITE, 26)
                    for (i in 0..2) { val wx = l + noise(x, y, 80 + i) * t * 0.6f; val wy = o + t * (0.2f + 0.28f * i); canvas.drawRoundRect(wx, wy, wx + t * 0.35f, wy + t * 0.035f, t * 0.02f, t * 0.02f, p) }
                    fill(look.light, 220)
                    if (at(x, y - 1) != Terrain.WATER) canvas.drawRect(l, o, l + t, o + t * 0.09f, p)
                    if (at(x, y + 1) != Terrain.WATER) canvas.drawRect(l, o + t * 0.91f, l + t, o + t, p)
                    if (at(x - 1, y) != Terrain.WATER) canvas.drawRect(l, o, l + t * 0.09f, o + t, p)
                    if (at(x + 1, y) != Terrain.WATER) canvas.drawRect(l + t * 0.91f, o, l + t, o + t, p)
                }
                else -> Unit
            }
        }
        // Shadows of everything that stands up fall to the lower right.
        fill(Color.BLACK, 105)
        for (y in 0 until H) for (x in 0 until W) if (at(x, y) == Terrain.BLOCK) canvas.drawRect(x * t + t * 0.16f, y * t + t * 0.16f, x * t + t * 1.18f, y * t + t * 1.2f, p)
        for (y in 0 until H) for (x in 0 until W) {
            val l = x * t; val o = y * t
            when (at(x, y)) {
                Terrain.BLOCK -> if (session.biome == Biome.URBAN || session.biome == Biome.INDUSTRY) {
                    fill(look.roof); canvas.drawRect(l, o, l + t + 0.5f, o + t + 0.5f, p)
                    fill(Color.BLACK, 40); if (noise(x, y, 100) > 0.5f) canvas.drawRect(l + t * 0.08f, o + t * 0.08f, l + t * 0.92f, o + t * 0.92f, p)
                    // Things on the roof: a vent, a hatch or a row of panels.
                    val kind = noise(x, y, 101)
                    fill(look.edge, 150)
                    when {
                        kind < 0.25f -> { canvas.drawRoundRect(l + t * 0.3f, o + t * 0.3f, l + t * 0.62f, o + t * 0.62f, t * 0.05f, t * 0.05f, p); fill(look.dark); canvas.drawRect(l + t * 0.36f, o + t * 0.36f, l + t * 0.56f, o + t * 0.56f, p) }
                        kind < 0.42f -> for (i in 0..2) canvas.drawRect(l + t * 0.18f, o + t * (0.2f + i * 0.22f), l + t * 0.82f, o + t * (0.3f + i * 0.22f), p)
                        kind < 0.52f -> { canvas.drawCircle(l + t * 0.5f, o + t * 0.5f, t * 0.24f, p); fill(look.dark); canvas.drawCircle(l + t * 0.5f, o + t * 0.5f, t * 0.16f, p) }
                    }
                    val e = t * 0.07f
                    fill(look.edge, 235)
                    if (at(x, y - 1) != Terrain.BLOCK) canvas.drawRect(l, o, l + t, o + e, p)
                    if (at(x - 1, y) != Terrain.BLOCK) canvas.drawRect(l, o, l + e, o + t, p)
                    fill(look.dark, 235)
                    if (at(x, y + 1) != Terrain.BLOCK) canvas.drawRect(l, o + t - e, l + t, o + t, p)
                    if (at(x + 1, y) != Terrain.BLOCK) canvas.drawRect(l + t - e, o, l + t, o + t, p)
                } else {
                    val path = Path()
                    for (i in 0 until 9) {
                        val angle = i / 9f * 2 * Math.PI.toFloat(); val r = t * (0.50f + noise(x, y, 110 + i) * 0.18f)
                        val px = l + t / 2 + kotlin.math.cos(angle) * r; val py = o + t / 2 + kotlin.math.sin(angle) * r
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    fill(look.roof); p.shader = LinearGradient(l, o, l + t, o + t, look.edge, look.roof, Shader.TileMode.CLAMP); canvas.drawPath(path, p)
                    p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = t * 0.03f; p.color = look.dark; p.alpha = 120
                    canvas.drawLine(l + t * 0.3f, o + t * 0.25f, l + t * 0.55f, o + t * 0.6f, p); canvas.drawLine(l + t * 0.55f, o + t * 0.6f, l + t * 0.8f, o + t * 0.55f, p)
                }
                Terrain.RUIN -> {
                    val flat = noise(x, y, 130) > 0.5f
                    repeat(3) { i ->
                        val cx = l + t * (0.25f + 0.25f * i); val cy = o + t * (0.3f + noise(x, y, 131 + i) * 0.4f)
                        val w = t * if (flat) 0.30f else 0.12f; val h = t * if (flat) 0.12f else 0.30f
                        fill(Color.BLACK, 90); canvas.drawRoundRect(cx - w / 2 + t * 0.05f, cy - h / 2 + t * 0.06f, cx + w / 2 + t * 0.05f, cy + h / 2 + t * 0.06f, t * 0.03f, t * 0.03f, p)
                        fill(look.edge, 245); canvas.drawRoundRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, t * 0.03f, t * 0.03f, p)
                        fill(Color.WHITE, 45); canvas.drawRect(cx - w / 2, cy - h / 2, cx + w / 2, cy - h / 2 + t * 0.025f, p)
                    }
                }
                else -> Unit
            }
        }
        // Trees last. Their crowns reach over the edge of their field.
        for (y in 0 until H) for (x in 0 until W) if (at(x, y) == Terrain.WOOD) repeat(4) { i ->
            val cx = x * t + t * (0.2f + noise(x, y, 150 + i) * 0.6f); val cy = y * t + t * (0.2f + noise(x, y, 160 + i) * 0.6f); val r = t * (0.26f + noise(x, y, 170 + i) * 0.16f)
            fill(Color.BLACK, 70); canvas.drawCircle(cx + t * 0.1f, cy + t * 0.12f, r, p)
            val green = noise(x, y, 180 + i)
            val light = Color.rgb(58 + (green * 26).toInt(), 88 + (green * 22).toInt(), 62); val deep = Color.rgb(26, 46, 34)
            fill(deep); p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.3f, light, deep, Shader.TileMode.CLAMP); canvas.drawCircle(cx, cy, r, p)
        }
        p.shader = null
        return bitmap.asImageBitmap()
    }
}
