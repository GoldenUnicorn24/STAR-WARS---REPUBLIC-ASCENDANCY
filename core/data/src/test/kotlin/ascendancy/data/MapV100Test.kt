package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Turning back on the way, dated information and own notes. */
class MapV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.map-${serial++}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.on(hours: Int): WorldState { var w = this; val end = hour + hours; while (w.hour < end) w = Simulation.advance(w, (end - w.hour).coerceAtMost(96).toInt(), false).world; return w.also(SaveCodec::validate) }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { assertEquals(this, it) }
    private fun start(path: LifePath) = OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())

    @Test fun aFleetTurnsBackAndIsHomeAfterTheSameTime() {
        var w = start(LifePath.COMMANDER); val fleet = w.fleets.first { w.attended(it) && it.voyage == null }; val home = fleet.systemId
        val goal = w.systems.filter { it.id != home }.mapNotNull { s -> (Rules.flight(w, w.playerId, fleet.id, s.id) as? Quote.Available)?.let { s to it.value } }.filter { it.second.hours > 20 }.minBy { it.second.hours }
        w = w.run(Order.Move(id(), w.playerId, fleet.id, goal.first.id)); val paid = w.account.balance.fuel; val people = w.people.count { it.aboard == fleet.id }
        assertNotNull("erst unterwegs", RouteDesk.check(start(LifePath.COMMANDER), fleet.id)); w = w.on(8).reload()
        w = w.run(RouteOrder.TurnBack(id(), w.playerId, fleet.id)).reload(); val v = w.fleet(fleet.id).voyage!!; assertEquals(8L, v.arrivalHour - w.hour); assertEquals("der Treibstoff ist weg", paid, w.account.balance.fuel)
        assertNotNull("nur einmal", RouteDesk.check(w, fleet.id)); assertTrue(Simulation.dispatch(w, RouteOrder.TurnBack(id(), w.playerId, fleet.id)) is OrderResult.Refused)
        w = w.on(9).reload(); assertNull(w.fleet(fleet.id).voyage); assertEquals(home, w.fleet(fleet.id).systemId); assertEquals(people, w.people.count { it.aboard == fleet.id }); assertTrue(w.shipsByFleet.getValue(fleet.id).isNotEmpty())
        val foreign = w.fleets.first { !w.canCommand(w.playerId, it) }.id; assertTrue(Simulation.dispatch(w, RouteOrder.TurnBack(id(), w.playerId, foreign)) is OrderResult.Refused)
    }

    @Test fun aTravellerTurnsBackAndTheOrderIsCountedOnce() {
        var w = start(LifePath.CITIZEN); val home = w.player.locationId; val goal = w.systems.filter { it.id != home }.first { (TravelRules.quote(w, w.playerId, it.id) as? Quote.Available)?.value?.let { t -> t.hours > 12 } == true }
        w = w.run(SocietyOrder.Travel(id(), w.playerId, goal.id)).on(5); val turn = RouteOrder.TurnBack(id(), w.playerId); w = w.run(turn).reload(); assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(w, turn))
        w = w.on(6).reload(); assertFalse(w.travelling(w.playerId)); assertEquals(home, w.player.locationId); assertEquals("Du bist nicht unterwegs.", RouteDesk.check(w, null))
    }

    @Test fun aFleetOnAnAssignmentKeepsItsWay() {
        var w = start(LifePath.JEDI_GENERAL); val fleet = EntityId("fleet.first"); w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara"))).on(4)
        assertNotNull(w.fleet(fleet).voyage); assertTrue(RouteDesk.check(w, fleet)!!.contains("Einsatz gebunden"))
    }

    @Test fun whatIsKnownHasASourceAndAnAge() {
        var w = start(LifePath.CITIZEN).on(200); val own = w.systems.first { it.controllerId == w.player.factionId && it.economy != null }; val far = w.systems.first { it.controllerId.value == "faction.cis" && it.economy != null && it.id != w.player.locationId }
        assertTrue(Intel.of(w, own.id).exact); assertEquals("64 %", Intel.percent(w, own.id, 64)); assertEquals(Intel.Source.ENEMY, Intel.of(w, far.id).source); assertEquals("etwa 60 %", Intel.percent(w, far.id, 64)); assertTrue(Intel.of(w, far.id).hour <= w.hour)
        w = w.copy(visited = w.visited + (far.id to w.hour - 48)); assertEquals(Intel.Source.VISIT, Intel.of(w, far.id).source); assertEquals(w.hour - 48, Intel.of(w, far.id).hour)
        w = w.copy(systemNotes = mapOf(far.id to "Hier wartet der Schmuggler.\nNicht vor Tag 30.")).also(SaveCodec::validate).reload(); assertEquals(1, w.systemNotes.size)
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.validate(w.copy(systemNotes = mapOf(EntityId("system.nowhere") to "x"))) }
    }

    @Test fun anAttackOnAnEmptyOrbitIsOverOnArrival() {
        var w = start(LifePath.JEDI_GENERAL); val fleet = EntityId("fleet.first"); val umbara = EntityId("system.umbara"); w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, umbara)); val hours = (w.fleet(fleet).voyage!!.arrivalHour - w.hour).toInt()
        // The enemy has left in the meantime.
        val gone = w.fleets.filter { it.systemId == umbara && it.factionId.value == "faction.cis" }.map { it.id }.toSet(); w = w.copy(ships = w.ships.filterNot { it.fleetId in gone }, commands = emptyList()); val mission = w.missions.last().id
        while (w.fleet(fleet).voyage != null) w = Simulation.advance(w, hours.coerceAtMost(24), false).world
        assertEquals(umbara, w.fleet(fleet).systemId); assertTrue(w.battles.none { fleet in it.attackerFleetIds }); assertEquals(MissionStatus.COMPLETED, w.missions.first { it.id == mission }.status); assertTrue(w.chronicle.searchable().any { "keine feindlichen Schiffe" in it.effect })
    }
}
