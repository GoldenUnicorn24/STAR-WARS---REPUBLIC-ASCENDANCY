package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** A convoy, an evacuation, the supplies of the other side: three things a battle is about, with different ends and one set of books. */
class BattleTasksV110Test {
    private var serial = 0
    private fun id() = EntityId("cmd.task-${serial++}")
    private fun WorldState.does(o: Order): WorldState = when (val r = Simulation.dispatch(this, o)) { is OrderResult.Applied -> r.world; else -> throw AssertionError("$o -> $r") }
    private val umbara = EntityId("system.umbara")

    /** A real battle over Umbara whose task is found by the rules themselves. */
    private fun stage(kind: BattleTaskKind, own: Skirmish.Side, foe: Skirmish.Side): WorldState {
        for (seed in 1L..40L) {
            val (world, battle) = Skirmish.world(own, foe, seed)
            val mine = kind != BattleTaskKind.INTERCEPT
            var w = world.copy(systems = world.systems.map { s -> if (s.id == umbara) s.copy(controllerId = if (mine) world.player.factionId else EntityId("faction.cis"), orbitalControllerId = null, economy = s.economy!!.copy(stock = Resources(0, 200, 200)))
                else if (s.controllerId == world.player.factionId && s.economy != null) s.copy(economy = s.economy!!.copy(stock = Resources(0, 400, 400))) else s }, battles = emptyList())
            val (supplied, tasked) = BattleTasks.assign(w, if (mine) battle.copy(attackerFactionId = battle.defenderFactionId, defenderFactionId = battle.attackerFactionId, attackerFleetIds = battle.defenderFleetIds, defenderFleetIds = battle.attackerFleetIds) else battle)
            if (tasked.task?.kind != kind) continue
            w = supplied.copy(battles = listOf(tasked)); return w
        }
        error("$kind kommt nicht zustande")
    }
    private fun goods(w: WorldState) = w.systems.sumOf { it.economy?.stock?.alloy ?: 0 } + w.account.balance.alloy
    private fun lead(start: WorldState, lead: (WorldState, TacticalSession) -> TacticalSession): Pair<WorldState, BattleReport> {
        var w = start.does(TacticalOrder.Begin(id(), start.playerId, start.battles.single().id)); var s = w.tactical!!
        while (!s.finished) s = TacticalEngine.advance(lead(w, s), 5)
        w = w.copy(tactical = s); SaveCodec.validate(w); val saved = SaveCodec.decode(SaveCodec.encode(w)).world; assertEquals(w.tactical, saved.tactical)
        val done = saved.does(TacticalOrder.Conclude(id(), saved.playerId, s.battleId)); return done to done.battleReports.last()
    }
    private val strong = Skirmish.Side(listOf("venator", "arquitens", "arquitens"), listOf("v-19", "v-19")); private val weak = Skirmish.Side(listOf("arquitens", "arquitens"))
    private val foe = Skirmish.Side(listOf("munificent", "munificent")); private val horde = Skirmish.Side(listOf("munificent", "munificent", "recusant", "providence"), listOf("vulture"))
    private val officers = { _: WorldState, s: TacticalSession -> if (s.autopilot) s else TacticalEngine.delegate(s) }
    private fun flee(w: WorldState, s: TacticalSession, at: Int): TacticalSession = if (s.tick < at || s.units.none { it.commanded && it.active && it.warship && it.order != TacticalOrderKind.RETREAT }) s else
        (TacticalEngine.command(w, s, TacticalCommand(w.playerId, s.units.filter { it.commanded && it.active && it.warship }.map { it.id }.toSet(), TacticalOrderKind.RETREAT)) as Quote.Available).value

    @Test fun aConvoyIsDeliveredOrLost() {
        val start = stage(BattleTaskKind.CONVOY, strong, foe); val task = start.battles.single().task!!; val before = start.system(umbara).economy!!.stock.alloy
        val (won, report) = lead(start, officers); println("MESSWERT | KONVOI | gehalten | ${report.task!!.text} | Lager $before → ${won.system(umbara).economy!!.stock.alloy}")
        assertTrue(report.task!!.saved > 0); assertTrue(won.system(umbara).economy!!.stock.alloy > before)
        val (lost, away) = lead(start) { w, s -> flee(w, s, 30) }; println("MESSWERT | KONVOI | geflohen | ${away.task!!.text}"); assertTrue(away.task!!.saved < report.task!!.saved); assertTrue(lost.system(umbara).economy!!.stock.alloy < won.system(umbara).economy!!.stock.alloy)
        // Whoever is saved cannot be booked again.
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(won, TacticalOrder.Conclude(id(), won.playerId, start.battles.single().id)))
        assertEquals(task.cargo.alloy, 80L)
    }

    @Test fun anEvacuationNeedsTimeAndThenYouMayGo() {
        val start = stage(BattleTaskKind.HOLD, Skirmish.Side(listOf("venator", "arquitens", "acclamator"), listOf("v-19", "v-19")), horde); val ticks = start.battles.single().task!!.ticks
        val (early, first) = lead(start) { w, s -> flee(w, s, 100) }; val (held, second) = lead(start) { w, s -> if (s.held) flee(w, s, 0) else if (s.tick % 100 == 0) (TacticalEngine.command(w, s, TacticalCommand(w.playerId, s.units.filter { it.commanded && it.active && it.warship }.map { it.id }.toSet(), TacticalOrderKind.FREE, stance = Stance.DISTANCE)) as? Quote.Available)?.value ?: s else s }
        println("MESSWERT | RÄUMUNG | zu früh fort: ${first.task!!.text} | gehalten: ${second.task!!.text}, Dauer $ticks Schritte, eigene Schiffe ${second.defenderShipsAfter} von ${second.defenderShipsBefore}")
        assertFalse(first.task!!.success); assertTrue(second.task!!.success); assertTrue("nach der Räumung darf man gehen", second.defenderShipsAfter > 0); assertTrue(goods(early) < goods(held))
    }

    @Test fun suppliesAreTakenOnlyWhenTheirEscortIsGone() {
        val start = stage(BattleTaskKind.INTERCEPT, strong, foe); val account = start.account.balance.alloy
        val (won, report) = lead(start, officers); println("MESSWERT | ABFANGEN | ${report.task!!.text} | Dienstkonto Legierung $account → ${won.account.balance.alloy}")
        val shoot = lead(start) { w, s -> if (s.tick % 40 != 0) s else { val prey = s.units.firstOrNull { it.ward && it.active }; val own = s.units.filter { it.commanded && it.active && it.warship }.map { it.id }.toSet(); if (prey == null || own.isEmpty()) TacticalEngine.delegate(s) else (TacticalEngine.command(w, s, TacticalCommand(w.playerId, own, TacticalOrderKind.ATTACK, target = prey.id)) as? Quote.Available)?.value ?: s } }
        println("MESSWERT | ABFANGEN | auf Frachter geschossen: ${shoot.second.task!!.text}"); assertTrue(listOf(report.task!!, shoot.second.task!!).distinct().size == 2)
        assertTrue(goods(won) <= goods(start) + start.battles.single().task!!.cargo.alloy); val r = report.task!!; assertTrue(r.saved + r.lost <= r.total)
    }

    @Test fun theStaffBooksTheSameWay() {
        for (kind in BattleTaskKind.entries) { val start = stage(kind, strong, if (kind == BattleTaskKind.HOLD) horde else foe); var w = start; var guard = 0
            while (w.battles.isNotEmpty() && guard++ < 40) w = Simulation.advance(w, 1, false).world
            val r = w.battleReports.last().task!!; println("MESSWERT | STAB | $kind | ${r.text}"); assertEquals(4, r.total); assertTrue(w.chronicle.recent.any { it.cause == kind.label }) }
    }
}
