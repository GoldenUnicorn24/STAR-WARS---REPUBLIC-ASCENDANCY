package ascendancy.app.battle

import ascendancy.model.Biome
import ascendancy.model.GroundSession
import ascendancy.model.Terrain
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The ground of one battle from above, calculated point by point from the fields of the rules: earth, roads, water, rubble, walls, houses,
 * rocks and trees, lit from the upper left. No picture and no map of anybody else is used. What looks closed is closed and what looks like
 * cover is cover: every edge that stops anybody lies on the border of its field, only soft things like grass and shores are irregular.
 *
 * Plain arithmetic without Android, so a test can look at the same picture the battle shows.
 */
object GroundPixels {
    private const val W = GroundSession.WIDTH
    private const val H = GroundSession.HEIGHT

    private class Look(val low: Int, val high: Int, val tuft: Int, val road: Int, val roof: Int, val roof2: Int, val wall: Int, val stone: Int, val water: Int, val leaf: Int, val leafLight: Int, val grass: Float)
    private val looks = mapOf(
        Biome.URBAN to Look(0x2B2F36, 0x3B4049, 0x4A505A, 0x353A42, 0x55606E, 0x6A5A52, 0x8C97A6, 0x6B727D, 0x1B4558, 0x22372C, 0x4C7255, 0.25f),
        Biome.PLAINS to Look(0x4A4329, 0x6B6138, 0x847843, 0x6E6246, 0x7A705C, 0x6C5E4A, 0xA89A80, 0x857B66, 0x245866, 0x2E3F22, 0x6E8342, 1f),
        Biome.FOREST to Look(0x1F2D22, 0x33472F, 0x476038, 0x474A38, 0x59645A, 0x4E554A, 0x8C988C, 0x6A746B, 0x19495A, 0x14291D, 0x467347, 1f),
        Biome.INDUSTRY to Look(0x34312D, 0x4A453E, 0x564C40, 0x3B3937, 0x66594C, 0x4F5A60, 0x9C8C78, 0x75695C, 0x35513A, 0x2A3020, 0x5E6438, 0.15f),
    )

    /** The dark colour of the ground, for the moment before its picture is there. */
    fun tone(biome: Biome): Int = looks.getValue(biome).low.let { c -> (0xFF shl 24) or ((c shr 16 and 255) * 6 / 10 shl 16) or ((c shr 8 and 255) * 6 / 10 shl 8) or ((c and 255) * 6 / 10) }

    fun paint(biome: Biome, t: Int, terrain: (Int, Int) -> Terrain): Pixels {
        val look = looks.getValue(biome); val out = Pixels(W * t, H * t); val town = biome == Biome.URBAN || biome == Biome.INDUSTRY
        val grid = Array(H + 4) { y -> Array(W + 4) { x -> terrain((x - 2).coerceIn(0, W - 1), (y - 2).coerceIn(0, H - 1)) } }
        fun at(x: Int, y: Int) = grid[(y + 2).coerceIn(0, H + 3)][(x + 2).coerceIn(0, W + 3)]
        val trees = Array(H + 2) { y -> Array(W + 2) { x -> if (at(x - 1, y - 1) == Terrain.WOOD) List(5) { i -> Tree(x - 1 + 0.12f + rnd(x, y, 150 + i) * 0.76f, y - 1 + 0.12f + rnd(x, y, 160 + i) * 0.76f, 0.22f + rnd(x, y, 170 + i) * 0.20f, rnd(x, y, 180 + i)) } else null } }
        // Fields that touch are one house. It has one color of roof.
        val house = IntArray(W * H) { -1 }; var houses = 0
        for (start in house.indices) { if (house[start] >= 0 || at(start % W, start / W) != Terrain.BLOCK) continue
            val open = ArrayDeque(listOf(start)); house[start] = houses
            while (open.isNotEmpty()) { val f = open.removeLast(); for ((dx, dy) in SIDES) { val nx = f % W + dx; val ny = f / W + dy; if (nx in 0 until W && ny in 0 until H && house[ny * W + nx] < 0 && at(nx, ny) == Terrain.BLOCK) { house[ny * W + nx] = houses; open += ny * W + nx } } }
            houses++ }
        val tiny = 1f / t
        // Share of a kind of ground around a point. Between two fields it runs smoothly from 1 to 0, and the half lies on the border.
        fun share(u: Float, v: Float, kind: Terrain): Float {
            val x = u - 0.5f; val y = v - 0.5f; val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = smooth(x - ix); val fy = smooth(y - iy)
            fun g(a: Int, b: Int) = if (at(a, b) == kind) 1f else 0f
            return (g(ix, iy) * (1 - fx) + g(ix + 1, iy) * fx) * (1 - fy) + (g(ix, iy + 1) * (1 - fx) + g(ix + 1, iy + 1) * fx) * fy
        }
        fun block(u: Float, v: Float) = at(floor(u).toInt(), floor(v).toInt()) == Terrain.BLOCK
        // Every row stands alone, so all cores of the phone work on the picture.
        java.util.stream.IntStream.range(0, H * t).parallel().forEach { py -> for (px in 0 until W * t) {
            val u = (px + 0.5f) * tiny; val v = (py + 0.5f) * tiny; val x = u.toInt(); val y = v.toInt(); val fu = u - x; val fv = v - y
            val kind = at(x, y)
            val wide = fbm(u * 0.55f, v * 0.55f); val mid = fbm(u * 2.3f + 17f, v * 2.3f); val fine = noise(u * 11f, v * 11f); val grit = rnd(px, py, 3)
            // Bare earth and what grows on it.
            var c = mix(look.low, look.high, smooth((wide - 0.30f) / 0.45f) * 0.7f + mid * 0.3f)
            c = shade(c, 0.86f + fine * 0.18f + grit * 0.09f)
            if (look.grass > 0.5f) { val blade = noise(u * 26f + mid * 4f, v * 9f); if (blade > 0.70f && wide > 0.36f) c = mix(c, look.tuft, (blade - 0.70f) * 2.4f * look.grass) }
            else if (town) {
                // Slabs with joints, some of them broken.
                val slab = 0.5f; val gu = abs(((u / slab) - floor(u / slab)) - 0.5f); val gv = abs(((v / slab) - floor(v / slab)) - 0.5f)
                val worn = smooth((mid - 0.42f) / 0.2f); val joint = smooth((max(gu, gv) - 0.465f) / 0.03f) * 0.34f * (1f - worn)
                c = shade(c, 1f - joint + (rnd(floor(u / slab).toInt(), floor(v / slab).toInt(), 9) - 0.5f) * 0.10f * (1f - worn))
                if (biome == Biome.INDUSTRY) { val oil = smooth((fbm(u * 0.9f + 40f, v * 0.9f + 8f) - 0.66f) / 0.16f); c = shade(c, 1f - oil * 0.34f) }
            }
            // Roads: packed and worn, with two tracks in the middle and soft shoulders.
            val road = share(u, v, Terrain.ROAD)
            if (road > 0.02f) {
                val edge = smooth((road + (mid - 0.5f) * (if (town) 0.10f else 0.5f) - 0.38f) / (if (town) 0.08f else 0.26f))
                var r = shade(look.road, 0.88f + fine * 0.12f + grit * 0.07f + (wide - 0.5f) * 0.16f)
                val across = at(x - 1, y) == Terrain.ROAD || at(x + 1, y) == Terrain.ROAD; val along = at(x, y - 1) == Terrain.ROAD || at(x, y + 1) == Terrain.ROAD
                if (kind == Terrain.ROAD && across != along) {
                    val lane = if (across) v else u; val rut = abs(abs((lane - floor(lane)) - 0.5f) - 0.19f)
                    if (town) { val way = if (across) u else v; val line = abs((lane - floor(lane)) - 0.5f); if (line < 0.03f && way - floor(way) in 0.25f..0.7f) r = mix(r, look.wall, 0.5f) } else r = shade(r, 1f - 0.20f * (1f - smooth(rut / 0.08f)))
                }
                c = mix(c, r, edge)
            }
            // Water with a shore: wet sand, shallow, deep, and a few bright ripples.
            val water = share(u, v, Terrain.WATER)
            if (water > 0.05f) {
                val w = water + (mid - 0.5f) * 0.22f
                c = shade(c, 1f - 0.30f * smooth((w - 0.22f) / 0.2f))
                val deep = smooth((w - 0.5f) / 0.45f)
                if (w > 0.44f) {
                    val ripple = noise(u * 3.2f + noise(v * 5f, u) * 1.5f, v * 13f); val glint = smooth((ripple - 0.78f) / 0.12f) * 0.22f
                    var s = mix(shade(look.water, 1.45f), shade(look.water, 0.72f), deep); s = mix(s, 0xBFE4EE, glint * (0.4f + 0.6f * deep))
                    val foam = exp(-((w - 0.50f) / 0.035f).pow(2)) * 0.34f * (0.4f + fine)
                    c = mix(c, mix(s, 0xD8E8E6, foam), smooth((w - 0.44f) / 0.07f))
                }
            }
            // Loose stones, each with a light and a dark side.
            if (kind == Terrain.ROUGH || share(u, v, Terrain.ROUGH) > 0.35f) {
                c = shade(c, 0.90f)
                val s = 5.2f; val cx = floor(u * s).toInt(); val cy = floor(v * s).toInt(); var best = 9f; var ox = 0f; var oy = 0f; var size = 0f; var tone = 0f
                for (dy in -1..1) for (dx in -1..1) { val gx = cx + dx; val gy = cy + dy; if (rnd(gx, gy, 30) < 0.42f || at(floor((gx + 0.5f) / s).toInt(), floor((gy + 0.5f) / s).toInt()) != Terrain.ROUGH) continue
                    val qx = u * s - (gx + 0.2f + rnd(gx, gy, 31) * 0.6f); val qy = v * s - (gy + 0.2f + rnd(gx, gy, 32) * 0.6f); val r = 0.20f + rnd(gx, gy, 33) * 0.32f
                    val d = hypot(qx, qy * 1.25f) / r; if (d < best) { best = d; ox = qx / r; oy = qy / r; size = r; tone = rnd(gx, gy, 34) } }
                if (best < 1f) c = shade(look.stone, (0.62f + tone * 0.25f) * (1f + (-ox - oy) * 0.34f * best))
                else if (best < 1.5f && ox + oy > 0f) c = shade(c, 0.66f + (best - 1f) * 0.68f)
            }
            // Shadow of everything that stands up. Light comes from the upper left.
            var dark = 0f
            if (kind != Terrain.BLOCK) { for (k in 1..7) { val d = k * 0.075f; if (block(u - d, v - d)) { dark = max(dark, if (town) 0.58f else 0.5f); break } } }
            for (dy in -1..1) for (dx in -1..1) trees[(y + dy + 1).coerceIn(0, H + 1)][(x + dx + 1).coerceIn(0, W + 1)]?.let { if (x + dx in 0 until W && y + dy in 0 until H) for (b in it) { val d = hypot(u - b.x - 0.14f, v - b.y - 0.17f) / b.r; if (d < 1.1f) dark = max(dark, 0.46f * smooth((1.1f - d) / 0.3f)) } }
            if (dark > 0f) c = shade(c, 1f - dark)
            when (kind) {
                Terrain.BLOCK -> c = if (town) roof(look, ::at, x, y, fu, fv, u, v, fine, grit, biome, rnd(house[y * W + x], 5, 101)) else rock(look, ::at, x, y, u, v, fine, grit, c)
                Terrain.RUIN -> cover(look, x, y, fu, fv, fine, grit)?.let { c = if (it < 0) shade(c, 0.55f) else it }
                else -> Unit
            }
            // Crowns reach a little over the edge of their field and never over a wall.
            if (kind != Terrain.BLOCK) {
                var top = -1f; var leaf = 0
                for (dy in -1..1) for (dx in -1..1) { if (x + dx !in 0 until W || y + dy !in 0 until H) continue
                    trees[y + dy + 1][x + dx + 1]?.let { for (b in it) { val qx = (u - b.x) / b.r; val qy = (v - b.y) / b.r; val ragged = 1f + (noise(u * 9f + b.tone * 30f, v * 9f) - 0.5f) * 0.5f; val d = hypot(qx, qy) * ragged
                        if (d < 1f) { val h = sqrt(1f - d * d) * b.r + b.tone * 0.2f
                            if (h > top) { top = h; val sun = (0.62f - (qx + qy) * 0.40f + (noise(u * 17f, v * 17f) - 0.5f) * 0.7f).coerceIn(0f, 1.2f); leaf = shade(mix(look.leaf, look.leafLight, sun * (0.55f + b.tone * 0.45f)), 0.72f + 0.34f * sqrt(1f - d * d)) } } } } }
                if (top >= 0f) c = leaf
            }
            // A little darker towards the borders of the field of view, as in a picture taken from high above.
            val bx = u / W - 0.5f; val by = v / H - 0.5f; c = shade(c, 1.06f - (bx * bx + by * by) * 0.55f)
            out.argb[py * W * t + px] = c or (0xFF shl 24)
        } }
        return out
    }

    private val SIDES = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private class Tree(val x: Float, val y: Float, val r: Float, val tone: Float)

    /** Houses: fields that belong together share one roof with a parapet, and carry vents, hatches and skylights. */
    private fun roof(look: Look, at: (Int, Int) -> Terrain, x: Int, y: Int, fu: Float, fv: Float, u: Float, v: Float, fine: Float, grit: Float, biome: Biome, part: Float): Int {
        var c = shade(if (part > 0.55f) look.roof2 else look.roof, 0.80f + fine * 0.10f + grit * 0.05f + (fbm(u * 1.4f, v * 1.4f) - 0.5f) * 0.28f)
        if (biome == Biome.INDUSTRY) { val rib = abs((u * 5f) - floor(u * 5f) - 0.5f); c = shade(c, 0.90f + 0.22f * smooth(rib / 0.3f)) }
        val e = 0.10f
        val up = at(x, y - 1) != Terrain.BLOCK && fv < e; val left = at(x - 1, y) != Terrain.BLOCK && fu < e; val down = at(x, y + 1) != Terrain.BLOCK && fv > 1 - e; val right = at(x + 1, y) != Terrain.BLOCK && fu > 1 - e
        if (up || left) return shade(look.wall, 1.02f + fine * 0.1f)
        if (down || right) return shade(look.wall, 0.50f + fine * 0.08f)
        // The parapet throws a narrow shadow onto the roof.
        if (at(x, y - 1) != Terrain.BLOCK && fv < e * 1.9f || at(x - 1, y) != Terrain.BLOCK && fu < e * 1.9f) c = shade(c, 0.68f)
        val k = rnd(x, y, 102); val qx = fu - 0.5f; val qy = fv - 0.5f
        when {
            k < 0.14f -> { val d = max(abs(qx), abs(qy)); val s = max(abs(qx - 0.05f), abs(qy - 0.06f)); if (d < 0.17f) c = shade(look.wall, if (d > 0.125f) (if (qx + qy < 0) 1f else 0.55f) else if (((fu * 22f).toInt() and 1) == 0) 0.34f else 0.48f) else if (s < 0.19f) c = shade(c, 0.58f) }
            k < 0.25f -> { val d = hypot(qx, qy); val s = hypot(qx - 0.05f, qy - 0.06f); if (d < 0.2f) c = if (d > 0.155f) shade(look.wall, 0.82f - (qx + qy) * 1.4f) else shade(0x20242A, 1f + 1.2f * max(0f, (if ((kotlin.math.atan2(qy, qx) * 2.55f).let { it - floor(it) } < 0.5f) 0.5f else 0f))) else if (s < 0.22f) c = shade(c, 0.58f) }
            k < 0.38f -> { if (abs(qx) < 0.32f && abs(qy) < 0.14f) { val pane = abs((fu * 6f) - floor(fu * 6f) - 0.5f) > 0.42f || abs(qy) > 0.115f; c = if (pane) shade(look.wall, 0.75f) else mix(0x2A4658, 0x9CC6DA, ((1f - fu) * 0.5f + (1f - fv) * 0.35f + (fine - 0.5f) * 0.2f).coerceIn(0f, 1f)) } else if (abs(qx - 0.03f) < 0.34f && abs(qy - 0.04f) < 0.16f) c = shade(c, 0.66f) }
            k < 0.44f -> if (abs(qx) < 0.035f || abs(qy - 0.1f) < 0.03f) c = shade(look.wall, 0.70f)
        }
        return c
    }

    /** Rock that nobody crosses: broken faces, each tilted another way. Neighbouring fields form one mass. */
    private fun rock(look: Look, at: (Int, Int) -> Terrain, x: Int, y: Int, u: Float, v: Float, fine: Float, grit: Float, ground: Int): Int {
        // Only at an outer corner a little ground shows, so the edge stays where the rules have it.
        val fu = u - x; val fv = v - y; fun open(dx: Int, dy: Int) = at(x + dx, y + dy) != Terrain.BLOCK
        val cx = if (fu < 0.5f) -1 else 1; val cy = if (fv < 0.5f) -1 else 1; val ex = min(fu, 1 - fu); val ey = min(fv, 1 - fv)
        val rough = (noise(u * 7f, v * 7f) - 0.5f) * 0.10f
        if (open(cx, 0) && open(0, cy) && ex + ey < 0.26f + rough) return ground
        if (open(cx, 0) && ex < 0.03f + rough * 0.6f || open(0, cy) && ey < 0.03f + rough * 0.6f) return shade(ground, 0.7f)
        val s = 2.1f; val gx = floor(u * s).toInt(); val gy = floor(v * s).toInt(); var a = 9f; var b = 9f; var wx = 0; var wy = 0
        for (dy in -1..1) for (dx in -1..1) { val d = hypot(u * s - (gx + dx + rnd(gx + dx, gy + dy, 41)), v * s - (gy + dy + rnd(gx + dx, gy + dy, 42))); if (d < a) { b = a; a = d; wx = gx + dx; wy = gy + dy } else if (d < b) b = d }
        val tilt = (rnd(wx, wy, 43) - 0.5f) * 0.62f; var light = 0.80f + tilt + fine * 0.16f + grit * 0.07f
        light *= 0.62f + 0.38f * smooth((b - a) / 0.10f)
        val edge = min(if (open(-1, 0)) fu else 1f, if (open(0, -1)) fv else 1f); val lee = min(if (open(1, 0)) 1 - fu else 1f, if (open(0, 1)) 1 - fv else 1f)
        light += 0.34f * (1f - smooth(edge / 0.22f)) - 0.36f * (1f - smooth(lee / 0.26f))
        return shade(look.stone, light.coerceAtLeast(0.2f))
    }

    /** Cover for soldiers: low walls, crates and barriers. -1 is the shadow beside it, null the open ground between. */
    private fun cover(look: Look, x: Int, y: Int, fu: Float, fv: Float, fine: Float, grit: Float): Int? {
        val lying = rnd(x, y, 130) > 0.5f; val a = if (lying) fu else fv; val b = if (lying) fv else fu; var shadow = false
        for (i in 0..2) {
            val ca = 0.22f + 0.28f * i; val cb = 0.28f + rnd(x, y, 131 + i) * 0.44f; val crate = rnd(x, y, 134 + i) > 0.6f
            val ha = if (crate) 0.10f else 0.125f; val hb = if (crate) 0.10f else 0.055f; val da = abs(a - ca); val db = abs(b - cb)
            if (da < ha && db < hb) {
                val qa = (a - ca) / ha; val qb = (b - cb) / hb; val lit = if (lying) -(qa * 0.10f + qb * 0.26f) else -(qa * 0.10f + qb * 0.26f)
                var s = shade(if (crate) mix(look.roof2, look.wall, 0.35f) else look.wall, 0.86f + lit + fine * 0.14f + grit * 0.05f)
                if (crate && (abs(abs(qa) - abs(qb)) < 0.16f || max(abs(qa), abs(qb)) > 0.80f)) s = shade(s, 0.74f)
                return s
            }
            if (abs(a - ca - 0.045f) < ha + 0.01f && abs(b - cb - 0.055f) < hb + 0.01f) shadow = true
        }
        return if (shadow) -1 else null
    }

    private fun smooth(v: Float): Float { val t = v.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    private fun mix(a: Int, b: Int, part: Float): Int { val p = (part.coerceIn(0f, 1f) * 256f).toInt(); val q = 256 - p
        return ((((a shr 16 and 255) * q + (b shr 16 and 255) * p) shr 8) shl 16) or ((((a shr 8 and 255) * q + (b shr 8 and 255) * p) shr 8) shl 8) or (((a and 255) * q + (b and 255) * p) shr 8) }
    private fun shade(c: Int, light: Float): Int { val l = (light * 256f).toInt().coerceAtLeast(0)
        return (min(255, (c shr 16 and 255) * l shr 8) shl 16) or (min(255, (c shr 8 and 255) * l shr 8) shl 8) or min(255, (c and 255) * l shr 8) }
    private fun rnd(x: Int, y: Int, salt: Int): Float { var h = x * 374_761_393 + y * 668_265_263 + salt * 974_634_617; h = (h xor (h ushr 13)) * 1_274_126_177; return ((h xor (h ushr 16)) and 0xFFFF) / 65_535f }
    private fun noise(x: Float, y: Float): Float { val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = smooth(x - ix); val fy = smooth(y - iy)
        val a = rnd(ix, iy, 1); val b = rnd(ix + 1, iy, 1); val c = rnd(ix, iy + 1, 1); val d = rnd(ix + 1, iy + 1, 1); return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy }
    private fun fbm(x: Float, y: Float) = noise(x, y) * 0.55f + noise(x * 2.07f + 5f, y * 2.07f) * 0.28f + noise(x * 4.3f, y * 4.3f + 7f) * 0.17f
}
