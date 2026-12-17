package ascendancy.simulation

import ascendancy.model.*

/** Deterministic dice: the same numbers on every device, whatever the version of the standard library. */
internal class Dice(private var state: Long) {
    fun next(bound: Int): Int {
        state += -7046029254386353131L
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return Math.floorMod(z xor (z ushr 31), bound.toLong()).toInt()
    }
    fun between(low: Int, high: Int) = low + next(high - low + 1)
    fun chance(percent: Int) = next(100) < percent
}

/**
 * Own procedural maps, no copy of a place. The kind of country follows the system, everything else the seed. The attackers land at the
 * lower edge. Every position can be reached on foot and by vehicle.
 */
internal object GroundMaps {
    private const val W = GroundSession.WIDTH
    private const val H = GroundSession.HEIGHT

    /** An assumption of this game about where the fighting takes place. Systems without an entry get one that never changes. */
    private val known = mapOf(
        "coruscant" to Biome.URBAN, "corellia" to Biome.INDUSTRY, "anaxes" to Biome.URBAN, "alderaan" to Biome.PLAINS, "chandrila" to Biome.PLAINS,
        "naboo" to Biome.PLAINS, "ryloth" to Biome.PLAINS, "geonosis" to Biome.PLAINS, "tatooine" to Biome.PLAINS, "umbara" to Biome.FOREST, "kashyyyk" to Biome.FOREST,
        "felucia" to Biome.FOREST, "onderon" to Biome.FOREST, "dantooine" to Biome.PLAINS, "kuat" to Biome.INDUSTRY, "rothana" to Biome.INDUSTRY, "mygeeto" to Biome.URBAN,
        "christophsis" to Biome.URBAN, "cato-neimoidia" to Biome.URBAN, "mustafar" to Biome.INDUSTRY, "sullust" to Biome.INDUSTRY, "druckenwell" to Biome.INDUSTRY,
        "muunilinst" to Biome.URBAN, "saleucami" to Biome.PLAINS, "taris" to Biome.URBAN, "endor" to Biome.FOREST, "yavin" to Biome.FOREST,
    )
    fun biome(system: EntityId): Biome = known[system.value.removePrefix("system.")] ?: Biome.entries[Math.floorMod(system.value.hashCode(), Biome.entries.size)]

    class Plan(val tiles: String, val points: List<GroundPoint>)

    fun create(biome: Biome, goal: GroundGoal, seed: Long): Plan {
        val dice = Dice(seed xor 0x5DEECE66DL)
        val map = Array(H) { CharArray(W) { '.' } }
        when (biome) {
            Biome.URBAN -> urban(map, dice)
            Biome.PLAINS -> plains(map, dice)
            Biome.FOREST -> forest(map, dice)
            Biome.INDUSTRY -> industry(map, dice)
        }
        val points = points(goal, biome, dice)
        // Landing zone, the defenders' camp and every position stay open.
        clear(map, W / 2, H - 3, 5, 2); clear(map, W / 2, 2, 5, 2)
        for (p in points) { clear(map, p.x / 100, p.y / 100, 1, 1); shelter(map, p.x / 100, p.y / 100, dice) }
        for (p in points) connect(map, W / 2, H - 3, p.x / 100, p.y / 100)
        for (p in points) connect(map, W / 2, 2, p.x / 100, p.y / 100)
        return Plan(String(CharArray(W * H) { map[it / W][it % W] }), points)
    }

    private fun points(goal: GroundGoal, biome: Biome, dice: Dice): List<GroundPoint> {
        fun at(name: String, kind: GroundPointKind, x: Int, y: Int, hold: Int = -1000) = GroundPoint(name, kind, x * 100 + 50, y * 100 + 50, hold)
        val names = when (biome) {
            Biome.URBAN -> listOf("Marktplatz", "Verwaltung", "Brückenkopf")
            Biome.PLAINS -> listOf("Vorposten", "Anhöhe", "Feldlager")
            Biome.FOREST -> listOf("Furt", "Lichtung", "Beobachtungsposten")
            Biome.INDUSTRY -> listOf("Verladehof", "Kraftwerk", "Lagerhalle")
        }
        val left = dice.between(3, 6); val right = dice.between(13, 16)
        val swap = dice.chance(50)
        return when (goal) {
            GroundGoal.SEIZE, GroundGoal.LIBERATE -> listOf(
                at(names[0], GroundPointKind.POSITION, if (swap) right else left, dice.between(17, 19)),
                at(names[1], GroundPointKind.POSITION, if (swap) left else right, dice.between(12, 15)),
                at(names[2], GroundPointKind.POSITION, dice.between(8, 11), dice.between(7, 9)))
            GroundGoal.RESCUE -> listOf(
                at(names[0], GroundPointKind.POSITION, if (swap) right else left, dice.between(16, 19)),
                at("Gefangenenlager", GroundPointKind.CAMP, dice.between(6, 13), dice.between(7, 10)),
                at("Landezone", GroundPointKind.ZONE, W / 2, H - 3, 1000))
            GroundGoal.SUPPORT -> listOf(
                at(names[0], GroundPointKind.POSITION, if (swap) right else left, dice.between(18, 20)),
                at("Relais", GroundPointKind.RELAY, dice.between(7, 12), dice.between(10, 13)))
            GroundGoal.EVACUATE -> listOf(at("Abholzone", GroundPointKind.ZONE, dice.between(6, 13), 4, 1000))
        }
    }

    private fun clear(map: Array<CharArray>, x: Int, y: Int, rx: Int, ry: Int) {
        for (j in y - ry..y + ry) for (i in x - rx..x + rx) if (j in 0 until H && i in 0 until W) map[j][i] = '.'
    }

    /** A few places of cover next to a position, so that holding it is worth something. */
    private fun shelter(map: Array<CharArray>, x: Int, y: Int, dice: Dice) {
        for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) if (dice.chance(70)) { val j = y + dy; val i = x + dx; if (j in 1 until H - 1 && i in 1 until W - 1) map[j][i] = 'r' }
    }

    private fun blob(map: Array<CharArray>, x: Int, y: Int, size: Int, code: Char, dice: Dice) {
        var i = x; var j = y
        repeat(size) {
            if (j in 0 until H && i in 0 until W) map[j][i] = code
            when (dice.next(4)) { 0 -> i++; 1 -> i--; 2 -> j++; else -> j-- }
            i = i.coerceIn(0, W - 1); j = j.coerceIn(5, H - 6)
        }
    }

    private fun urban(map: Array<CharArray>, dice: Dice) {
        var y = 5
        while (y < H - 7) {
            val depth = dice.between(2, 3)
            for (i in 0 until W) map[y - 1][i] = '-'
            var x = dice.between(0, 1)
            while (x < W - 1) {
                val width = dice.between(2, 4)
                for (j in y until minOf(y + depth, H - 6)) for (i in x until minOf(x + width, W)) map[j][i] = '#'
                // Some houses have been shot to pieces. They give cover instead of blocking the way.
                if (dice.chance(35)) for (j in y until minOf(y + depth, H - 6)) for (i in x until minOf(x + width, W)) map[j][i] = if (dice.chance(75)) 'r' else '~'
                for (j in y until minOf(y + depth, H - 6)) if (x + width < W) map[j][x + width] = '-'
                x += width + 1
            }
            y += depth + 1 + dice.next(2)
        }
        repeat(10) { val j = dice.between(5, H - 7); val i = dice.next(W); if (map[j][i] == '-') map[j][i] = 'r' }
    }

    private fun plains(map: Array<CharArray>, dice: Dice) {
        repeat(9) { blob(map, dice.next(W), dice.between(5, H - 7), dice.between(5, 11), '~', dice) }
        repeat(6) { blob(map, dice.next(W), dice.between(6, H - 8), dice.between(2, 5), '#', dice) }
        repeat(12) { val j = dice.between(6, H - 8); val i = dice.between(1, W - 3); map[j][i] = 'r'; if (dice.chance(60)) map[j][i + 1] = 'r' }
    }

    private fun forest(map: Array<CharArray>, dice: Dice) {
        repeat(15) { blob(map, dice.next(W), dice.between(5, H - 7), dice.between(8, 16), 'w', dice) }
        repeat(4) { blob(map, dice.next(W), dice.between(6, H - 8), dice.between(2, 4), '#', dice) }
        // A river with fords. Who holds them holds the way.
        var y = dice.between(21, 23)
        val fords = setOf(dice.between(3, 6), dice.between(13, 16))
        for (i in 0 until W) {
            if (i > 0 && dice.chance(30)) y = (y + if (dice.chance(50)) 1 else -1).coerceIn(20, 24)
            for (j in y..y + 1) map[j][i] = if (fords.any { i in it..it + 1 }) '~' else 'o'
            if (i in fords || i - 1 in fords) { map[y - 1][i] = '.'; map[y + 2][i] = '.' }
        }
        repeat(8) { val j = dice.between(6, 19); map[j][dice.next(W)] = 'r' }
    }

    private fun industry(map: Array<CharArray>, dice: Dice) {
        for (i in intArrayOf(dice.between(4, 6), dice.between(12, 15))) for (j in 4 until H - 4) map[j][i] = '-'
        for (j in intArrayOf(dice.between(9, 11), dice.between(17, 20))) for (i in 0 until W) map[j][i] = '-'
        repeat(7) {
            val w = dice.between(3, 5); val h = dice.between(2, 4); val x = dice.between(0, W - w); val y = dice.between(5, H - 8 - h)
            for (j in y until y + h) for (i in x until x + w) if (map[j][i] != '-') map[j][i] = '#'
        }
        repeat(8) { val y = dice.between(6, H - 8); val x = dice.between(0, W - 4); for (i in x..x + dice.between(1, 3)) if (map[y][i] == '.') map[y][i] = 'r' }
        repeat(2) { blob(map, dice.next(W), dice.between(7, H - 9), 5, 'o', dice) }
        repeat(4) { blob(map, dice.next(W), dice.between(6, H - 8), 4, '~', dice) }
    }

    /** Opens the cheapest way for a vehicle through whatever stands between two places. */
    private fun connect(map: Array<CharArray>, fromX: Int, fromY: Int, toX: Int, toY: Int) {
        val size = W * H
        val cost = IntArray(size) { Int.MAX_VALUE }
        val from = IntArray(size) { -1 }
        val queue = java.util.PriorityQueue<Long>()
        fun push(cell: Int, value: Int, origin: Int) { if (value < cost[cell]) { cost[cell] = value; from[cell] = origin; queue += value.toLong() shl 16 or cell.toLong() } }
        push(fromY * W + fromX, 0, -1)
        while (queue.isNotEmpty()) {
            val head = queue.remove(); val cell = (head and 0xFFFF).toInt()
            if ((head shr 16).toInt() != cost[cell]) continue
            if (cell == toY * W + toX) break
            val x = cell % W; val y = cell / W
            for ((dx, dy) in SIDES) {
                val i = x + dx; val j = y + dy
                if (i !in 0 until W || j !in 0 until H) continue
                val wheels = Terrain.of(map[j][i]).wheels
                push(j * W + i, cost[cell] + if (wheels == 0) 1_500 else wheels, cell)
            }
        }
        var cell = toY * W + toX
        while (cell >= 0) {
            val x = cell % W; val y = cell / W
            if (Terrain.of(map[y][x]).wheels == 0) map[y][x] = if (map[y][x] == 'o') '~' else '-'
            cell = from[cell]
        }
    }
    private val SIDES = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
}
