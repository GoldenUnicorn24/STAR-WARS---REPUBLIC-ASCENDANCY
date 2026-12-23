package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The task and the orbit are two questions with two answers. What the report says was won is what was booked, and the first line on the battlefield is the most pressing one. */
class MissionV120Test {
    private fun session(kind: BattleTaskKind, seed: Long = 7): Pair<WorldState, TacticalSession> { val (w, s) = Skirmish.session(Skirmish.Side(listOf("arquitens", "arquitens")), Skirmish.Side(listOf("munificent", "munificent")), seed)
        val task = BattleTask(kind, Resources(0, 80, 40), 4, s.systemId, s.systemId, 900); val side = if (kind == BattleTaskKind.INTERCEPT) !s.playerAttacks else s.playerAttacks; val model = s.units.first { it.attacker == side && it.warship }
        val wards = if (kind == BattleTaskKind.HOLD) emptyList() else (0 until 4).map { model.copy(id = EntityId("ward.test.$it"), name = "Frachter ${it + 1}", ward = true, commanded = false, weapons = emptyList()) }
        return w to s.copy(task = task, units = s.units + wards) }
    private fun TacticalSession.end(own: Boolean, foe: Boolean, wards: (Int, TacticalUnit) -> TacticalUnit) : TacticalSession { var n = -1; return copy(units = units.map { u -> when { u.ward -> { n++; wards(n, u) }; u.warship && u.attacker == playerAttacks && !own -> u.copy(escaped = true); u.warship && u.attacker != playerAttacks && !foe -> u.copy(hull = 0); else -> u } }) }

    @Test fun aLostOrbitCanBeAFulfilledTask() {
        val (_, s) = session(BattleTaskKind.CONVOY); val through = s.end(own = false, foe = true) { i, u -> if (i < 3) u.copy(escaped = true) else u.copy(hull = 0) }; val r = BattleTasks.verdict(through)!!; assertTrue(r.success); assertEquals(3, r.saved); assertEquals(1, r.lost)
        val gone = s.end(own = false, foe = true) { _, u -> u }; assertFalse("the escort left and the freighters did not", BattleTasks.verdict(gone)!!.success)
        val victory = s.end(own = true, foe = false) { i, u -> if (i < 3) u.copy(hull = 0) else u.copy(escaped = true) }; assertFalse("a won orbit with a lost convoy", BattleTasks.verdict(victory)!!.success)
    }
    @Test fun destroyedSuppliesAreNotCapturedOnes() {
        val (_, s) = session(BattleTaskKind.INTERCEPT); assertTrue(BattleTasks.verdict(s.end(own = true, foe = false) { _, u -> u })!!.success); val shot = BattleTasks.verdict(s.end(own = true, foe = false) { _, u -> u.copy(hull = 0) })!!; assertFalse(shot.success); assertEquals(4, shot.lost)
        assertFalse("the escort still stands", BattleTasks.verdict(s.end(own = true, foe = true) { _, u -> u })!!.success)
    }
    /** Whoever leaves has captured nothing, even if the freighters are still in sight. */
    @Test fun theFiguresFollowTheVerdict() {
        val (_, s) = session(BattleTaskKind.INTERCEPT); val left = s.end(own = false, foe = true) { _, u -> u }; assertFalse(BattleTasks.verdict(left)!!.success); assertEquals("Nachschub: 0 aufgebracht, 0 zerstört, 4 entkommen.", BattleTasks.outcome(left))
        assertEquals("Nachschub: 3 aufgebracht, 1 zerstört, 0 entkommen.", BattleTasks.outcome(s.end(own = true, foe = false) { i, u -> if (i == 0) u.copy(hull = 0) else u }))
        val (_, c) = session(BattleTaskKind.CONVOY); assertEquals("Konvoi: 3 von 4 Frachtern durch, 1 verloren.", BattleTasks.outcome(c.end(own = false, foe = true) { i, u -> if (i < 3) u.copy(escaped = true) else u.copy(hull = 0) }))
    }
    @Test fun theDepotOnlyNeedsTime() { val (_, s) = session(BattleTaskKind.HOLD); assertTrue(BattleTasks.verdict(s.copy(held = true).end(own = false, foe = true) { _, u -> u })!!.success); assertFalse(BattleTasks.verdict(s.copy(tick = 300).end(own = false, foe = true) { _, u -> u })!!.success) }

    @Test fun theMostPressingComesFirst() {
        val (_, s) = session(BattleTaskKind.CONVOY); val own = s.units.filter { it.attacker == s.playerAttacks && it.warship && !it.ward }; assertEquals(BattleWatch.Level.INFO, BattleWatch.top(s).level)
        fun with(change: (TacticalUnit) -> TacticalUnit) = s.copy(units = s.units.map { if (it.id == own[0].id) change(it) else it }, log = listOf("Staffel gestartet"))
        val bare = BattleWatch.top(with { it.copy(shields = 0, hull = it.hullMax / 2) }); assertEquals(BattleWatch.Level.CAUTION, bare.level); assertTrue(bare.text, own[0].name in bare.text)
        val dying = with { it.copy(shields = 0, hull = it.hullMax / 5) }.let { x -> x.copy(units = x.units.map { if (it.id == own[1].id) it.copy(disrupted = 30) else it }) }; val top = BattleWatch.top(dying); assertEquals(BattleWatch.Level.DANGER, top.level); assertEquals(own[0].id, top.unit); assertTrue(top.text, "1 weitere" in top.text)
        assertTrue("whoever already leaves needs no advice", BattleWatch.all(with { it.copy(hull = it.hullMax / 5, order = TacticalOrderKind.RETREAT) }).none { it.level == BattleWatch.Level.DANGER })
    }

    /** What is told is what is booked. */
    @Test fun theReportNamesTheGoods() {
        val (w, s) = session(BattleTaskKind.CONVOY); val battle = w.battles.first { it.id == s.battleId }.copy(task = s.task); val r = BattleTasks.verdict(s.end(own = true, foe = false) { i, u -> if (i < 3) u.copy(escaped = true) else u.copy(hull = 0) })!!
        val told = BattleTasks.told(w, battle, r); println("MESSWERT | AUFTRAG | ${told.text} | ${told.effect}"); assertTrue(told.effect!!, "60 Legierung und 30 Treibstoff" in told.effect!! && w.system(s.systemId).name in told.effect!!)
    }
}
