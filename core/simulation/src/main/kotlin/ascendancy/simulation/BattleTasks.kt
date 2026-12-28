package ascendancy.simulation

import ascendancy.model.*

/**
 * Three things a battle can be about besides the orbit: a convoy, an evacuation, the supplies of the other side. Whether there is one follows from the depots
 * and the strength of both sides. The same booking is used after a led battle and after one the staff has resolved.
 */
object BattleTasks {
    private const val WAY = 900
    private const val FLIGHT = 1_000
    private const val CLEARING = 1_100
    private val FREIGHTER = EntityId("hull.cr90")

    /** Finds the task of a new battle and takes the goods out of the depot they come from. */
    fun assign(w: WorldState, b: SpaceBattle): Pair<WorldState, SpaceBattle> {
        val own = (b.attackerFleetIds + b.defenderFleetIds).mapNotNull { w.fleetsById[it] }.filter { it.factionId == w.player.factionId && w.attended(it) }
        if (own.isEmpty() || Math.floorMod(b.id.value.hashCode() xor w.seed.toInt(), 5) == 0) return w to b
        val place = w.system(b.systemId); val e = place.economy ?: return w to b; val mine = place.controllerId == w.player.factionId
        val attacking = own.any { it.id in b.attackerFleetIds }
        val ours = CombatEngine.fleetPower(w, if (attacking) b.attackerFleetIds else b.defenderFleetIds); val theirs = CombatEngine.fleetPower(w, if (attacking) b.defenderFleetIds else b.attackerFleetIds)
        fun neighbour(faction: EntityId) = w.routesBySystem[place.id].orEmpty().map { w.system(if (it.from == place.id) it.to else it.from) }.filter { it.controllerId == faction && it.economy != null && it.id !in w.blockades }.minByOrNull { it.id.value }
        val task = when {
            mine && theirs * 100 > ours * 118 && minOf(e.stock.alloy, e.stock.fuel) >= 60 -> (neighbour(w.player.factionId) ?: w.systems.filter { it.controllerId == w.player.factionId && it.id != place.id && it.economy != null && it.id !in w.blockades }.maxWithOrNull(compareBy({ it.strategicValue }, { it.id.value })))?.let { to -> cargo(e, 40).let { BattleTask(BattleTaskKind.HOLD, it, 4, place.id, to.id, CLEARING) } }
            mine -> w.systems.filter { it.controllerId == w.player.factionId && it.id != place.id && it.id !in w.blockades && it.economy != null && minOf(it.economy!!.stock.alloy, it.economy!!.stock.fuel) >= 160 }
                .maxWithOrNull(compareBy({ minOf(it.economy!!.stock.alloy, it.economy!!.stock.fuel) }, { it.id.value }))?.let { from -> BattleTask(BattleTaskKind.CONVOY, Resources(0, 80, 80), 4, from.id, place.id, WAY) }
            MilitaryRules.isHostileFaction(w, w.player.factionId, place.controllerId) && minOf(e.stock.alloy, e.stock.fuel) >= 40 -> cargo(e, 30).let { BattleTask(BattleTaskKind.INTERCEPT, it, 4, place.id, neighbour(place.controllerId)?.id ?: place.id, FLIGHT) }
            else -> null
        } ?: return w to b
        return w.stocked(task.fromId, -task.cargo.alloy, -task.cargo.fuel) to b.copy(task = task, roundLog = b.roundLog + "${task.kind.label}: ${task.cargo.alloy} Legierung und ${task.cargo.fuel} Treibstoff aus ${w.system(task.fromId).name}")
    }
    private fun cargo(e: LocalEconomy, percent: Int) = Resources(0, (e.stock.alloy * percent / 100).coerceIn(20, 120), (e.stock.fuel * percent / 100).coerceIn(20, 120))

    /** The freighters of a led battle. They cross behind the line of their own side, in two staggered rows, so that none hides another. The last one starts where it always did. */
    internal fun wards(b: SpaceBattle, playerAttacks: Boolean, width: Int, height: Int, edge: Int, scale: Int): List<TacticalUnit> {
        val t = b.task ?: return emptyList(); if (t.kind == BattleTaskKind.HOLD) return emptyList()
        val attacker = if (t.kind == BattleTaskKind.CONVOY) playerAttacks else !playerAttacks
        val fleet = (if (attacker) b.attackerFleetIds else b.defenderFleetIds).minBy { it.value }
        val rear = (edge * 45 / 100).coerceAtLeast(700); val x = if (attacker) rear else width - rear
        val top = height * 10 / 100; val goal = height * 92 / 100; val speed = ((goal - top) / t.ticks + 1).coerceAtLeast(4)
        return (0 until t.ships).map { i -> TacticalUnit(EntityId("ward.${b.id.value}.$i"), fleet, FREIGHTER, "Frachter ${i + 1}", attacker, false, x = x + (i % 2) * 620 * (if (attacker) -1 else 1), y = (top + 900 - i * 470).coerceAtLeast(120),
            hull = 620 * scale, hullMax = 620 * scale, shields = 90 * scale, shieldsMax = 90 * scale, damage = 0, range = 0, speed = speed, reload = 0, canJump = true, headingX = 0, headingY = 100, heading = 900, turn = 24,
            order = TacticalOrderKind.MOVE, goalX = x, goalY = goal, ward = true) }
    }

    /** The same answer the report will give, for the page that ends the battle. */
    fun verdict(s: TacticalSession): BattleTaskResult? = result(s, s.units.any { it.attacker == s.playerAttacks && it.warship && it.active } && s.units.none { it.attacker != s.playerAttacks && it.warship && it.active })

    /** The figures under the headline of a battle that is over. They come from the same count as the verdict, so that page and report never say two things. */
    fun outcome(s: TacticalSession): String? { val r = verdict(s) ?: return null; val rest = (r.total - r.saved - r.lost).coerceAtLeast(0)
        return when (r.kind) {
            BattleTaskKind.CONVOY -> "Konvoi: ${r.saved} von ${r.total} Frachtern durch, ${r.lost} verloren."
            BattleTaskKind.INTERCEPT -> "Nachschub: ${r.saved} aufgebracht, ${r.lost} zerstört, $rest entkommen."
            BattleTaskKind.HOLD -> if (r.saved == r.total) "Das Depot ist geräumt." else "Räumung: ${r.saved} von ${r.total} Transporten fort, der Rest blieb zurück."
        } }

    /** What has become of the task, read from the end of the session. */
    internal fun result(s: TacticalSession, victory: Boolean): BattleTaskResult? {
        val t = s.task ?: return null; val wards = s.units.filter { it.ward }; val total = t.ships
        val own = s.units.any { it.attacker == s.playerAttacks && it.warship && it.active }; val foe = s.units.any { it.attacker != s.playerAttacks && it.warship && it.active }
        return when (t.kind) {
            BattleTaskKind.CONVOY -> { val lost = wards.count { it.destroyed || !it.escaped && !own }; tell(t.kind, total - lost, total, lost) }
            BattleTaskKind.INTERCEPT -> { val lost = wards.count { it.destroyed }; val taken = wards.count { !it.destroyed && !it.escaped && own && !foe }; tell(t.kind, taken, total, lost) }
            BattleTaskKind.HOLD -> if (s.held || victory) tell(t.kind, total, total, 0) else { val part = (s.tick * total / t.ticks).coerceIn(0, total - 1); tell(t.kind, part, total, total - part) }
        }
    }
    /** The staff resolves a battle without a clock. Whoever wins gets most of it, whoever breaks off early little. */
    internal fun result(w: WorldState, b: SpaceBattle, victor: EntityId?): BattleTaskResult? { val t = b.task ?: return null
        val won = victor == w.player.factionId; val draw = victor == null; val dice = Math.floorMod(b.id.value.hashCode() * 31 xor w.seed.toInt(), 2)
        val saved = if (won) t.ships - dice else if (draw) t.ships / 2 else if (t.kind == BattleTaskKind.HOLD && b.phase == BattlePhase.RESOLUTION) t.ships / 2 else dice
        return tell(t.kind, saved, t.ships, if (t.kind == BattleTaskKind.INTERCEPT) dice.coerceAtMost(t.ships - saved) else t.ships - saved) }
    private fun tell(kind: BattleTaskKind, saved: Int, total: Int, lost: Int) = BattleTaskResult(kind, saved, total, lost, "${if (saved * 2 > total) kind.won else if (saved > 0) "Nur zum Teil geglückt" else kind.lost}, $saved von $total ${if (kind == BattleTaskKind.HOLD) "Transporten" else "Frachtern"}" + if (kind == BattleTaskKind.INTERCEPT && lost > 0) ", $lost zerstört" else "")

    /** The same figures [settle] books, in words. A report that says what was won must not leave the reader to look for it. */
    fun told(w: WorldState, b: SpaceBattle, r: BattleTaskResult): BattleTaskResult {
        val t = b.task ?: return r; val alloy = t.cargo.alloy * r.saved / r.total; val fuel = t.cargo.fuel * r.saved / r.total; val goods = "$alloy Legierung und $fuel Treibstoff"
        val first = when (t.kind) {
            BattleTaskKind.INTERCEPT -> if (alloy + fuel == 0L) "Nichts davon kommt bei dir an." else if (w.rules.unlimitedResources) "Aufgebracht: $goods." else "$goods gehen auf dein Dienstkonto."
            else -> if (alloy + fuel == 0L) "Das Lager von ${w.system(t.toId).name} geht leer aus." else "$goods liegen jetzt im Lager von ${w.system(t.toId).name}."
        }
        val place = w.system(if (t.kind == BattleTaskKind.INTERCEPT) b.systemId else t.toId).name
        val then = when { t.kind == BattleTaskKind.INTERCEPT && r.success -> "Die Sicherheit auf $place sinkt."; t.kind == BattleTaskKind.INTERCEPT -> null; r.success -> "Die Sicherheit auf $place steigt."; else -> "Die Sicherheit auf $place sinkt." }
        return r.copy(effect = listOfNotNull(first, then, if (r.success) "Dein Ansehen wächst." else "Die Dienststelle vermerkt es.").joinToString(" "))
    }

    /** Books the goods once. Nothing is created: what is saved, taken, lost and escaped adds up to what was loaded. */
    internal fun settle(w: WorldState, b: SpaceBattle, r: BattleTaskResult?): WorldState {
        val t = b.task ?: return w; if (r == null) return w
        fun share(parts: Int) = t.cargo.alloy * parts / r.total to t.cargo.fuel * parts / r.total
        val (alloy, fuel) = share(r.saved); val place = b.systemId
        val booked = when (t.kind) {
            BattleTaskKind.CONVOY, BattleTaskKind.HOLD -> w.stocked(t.toId, alloy, fuel)
            BattleTaskKind.INTERCEPT -> { val (a, f) = share(r.total - r.saved - r.lost); w.spendService(Resources(0, alloy, fuel), b.id, LedgerReason.SEIZED).stocked(t.toId, a, f) }
        }
        return booked.better(if (t.kind == BattleTaskKind.INTERCEPT) place else t.toId, security = if (t.kind == BattleTaskKind.INTERCEPT) (if (r.success) -4 else 0) else if (r.success) 3 else -3).assessed(if (r.success) 2 else -1).renowned(if (r.success) 1 else 0)
            .recordEvent(EventKind.CONFLICT, b.id, t.kind.label, "${w.system(place).name}: ${r.text}", setOf(w.playerId), systemId = place)
    }
}
