package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class MandateTest {
    private var n = 0
    private fun id() = EntityId("cmd.mandate-${n++}")
    private val deputy = EntityId("person.reserve")
    private fun rich(w: WorldState) = w.copy(account = w.account.copy(balance = Resources(12_000, 600, 900)))
    private fun days(w: WorldState, d: Int): WorldState { var x = w; repeat(d) { x = Simulation.advance(x, 24, false).world; SaveCodec.validate(x) }; return x }
    private fun own(w: WorldState) = MandateDesk.reach(w, w.playerId, deputy)
    private fun job(w: WorldState) = w.standingOrders.last { it.scope != null }

    @Test fun theDeputyDoesRealWorkInsideTheLimits() {
        var w = rich(GroundWorlds.general())
        val reach = own(w)
        assertTrue("${reach.fleets}", reach.fleets.isNotEmpty())
        w = w.copy(ships = w.ships.map { if (it.fleetId in reach.fleets) it.copy(systems = it.systems.copy(supply = 55)) else it })
        val scope = reach.copy(kinds = setOf(RoutineKind.SUPPLY, RoutineKind.REPAIR, RoutineKind.PATROL, RoutineKind.TRAINING, RoutineKind.GARRISON, RoutineKind.PRODUCTION), reserve = MandateDesk.reserves[1])
        val forecast = MandateDesk.forecast(w, deputy, scope)
        assertTrue(forecast.lines.toString(), forecast.now.fuel > 0)
        w = GroundWorlds.apply(w, SocietyOrder.Entrust(id(), w.playerId, deputy, scope, MandateDesk.limits[1], 30))
        val before = w
        w = days(w, 25)
        val done = job(w)
        println("MESSWERT | VOLLMACHT | ${done.completed} Maßnahmen, ${done.spent}, ${done.status} | ${done.scope!!.log}")
        assertTrue(done.completed >= 3); assertTrue(done.limit.covers(done.spent)); assertTrue(done.spent.fuel > 0)
        assertTrue(w.ships.filter { it.fleetId in reach.fleets }.all { it.systems.supply > 55 })
        assertTrue("voyages are real", w.missions.any { it.issuedBy == deputy } || w.fleets.any { it.id in reach.fleets && it.voyage != null })
        // Nothing for nothing, nobody promoted, nothing given away.
        assertEquals(before.ranks, w.ranks); assertTrue(w.fleets.map { it.id }.containsAll(reach.fleets))
        assertTrue(w.acceptedCommands.none { it.value.startsWith("cmd.routine") })
    }

    @Test fun reserveBudgetPauseAndRevokeHold() {
        // The automatic supply of the fleets would be faster than the deputy.
        val base = rich(GroundWorlds.general()).let { g -> own(g).fleets.fold(g) { x, f -> GroundWorlds.apply(x, Order.SetSupply(id(), x.playerId, f, false)) } }
        val w = base.copy(account = base.account.copy(balance = Resources(900, 10, 50)), ships = base.ships.map { it.copy(systems = it.systems.copy(supply = 40)) })
        val scope = own(w).copy(kinds = setOf(RoutineKind.SUPPLY), reserve = MandateDesk.reserves[1])
        val tight = days(GroundWorlds.apply(w, SocietyOrder.Entrust(id(), w.playerId, deputy, scope, MandateDesk.limits[0], 10)), 1)
        assertEquals(0, job(tight).completed); assertTrue(job(tight).report, "Reserve" in job(tight).report)
        val running = GroundWorlds.apply(rich(w), SocietyOrder.Entrust(id(), w.playerId, deputy, scope, MandateDesk.limits[0], 10))
        val paused = days(GroundWorlds.apply(running, SocietyOrder.Instruct(id(), w.playerId, job(running).id, paused = true)), 3)
        assertEquals(0, job(paused).completed)
        assertTrue(job(days(GroundWorlds.apply(paused, SocietyOrder.Instruct(id(), w.playerId, job(paused).id, paused = false)), 1)).completed > 0)
        val gone = GroundWorlds.apply(running, SocietyOrder.Revoke(id(), w.playerId, job(running).id))
        assertEquals(RoutineStatus.REVOKED, job(gone).status); assertEquals(0, job(days(gone, 3)).completed)
        assertEquals(RoutineStatus.DONE, job(days(running, 11)).status)
    }

    @Test fun rightsAreCheckedByTheRulesAndNotByTheScreen() {
        val w = rich(GroundWorlds.general())
        val stranger = w.people.first { it.factionId == w.player.factionId && it.id != w.playerId && MandateDesk.reach(w, w.playerId, it.id).fleets.isEmpty() }.id
        val scope = own(w).copy(kinds = setOf(RoutineKind.SUPPLY))
        assertEquals(OrderResult.Refused(Rejection.QUALIFICATIONS), Simulation.dispatch(w, SocietyOrder.Entrust(id(), w.playerId, stranger, scope, MandateDesk.limits[0], 10)))
        val foreign = w.fleets.first { it.factionId.value == "faction.cis" }.id
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(w, SocietyOrder.Entrust(id(), w.playerId, deputy, scope.copy(fleets = setOf(foreign)), MandateDesk.limits[0], 10)))
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(w, SocietyOrder.Entrust(id(), w.playerId, deputy, scope, Resources(999_999, 0, 0), 10)))
        val running = GroundWorlds.apply(w, SocietyOrder.Entrust(id(), w.playerId, deputy, scope, MandateDesk.limits[0], 10))
        assertEquals(OrderResult.Refused(Rejection.ALREADY_EXISTS), Simulation.dispatch(running, SocietyOrder.Entrust(id(), w.playerId, deputy, scope, MandateDesk.limits[0], 10)))
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(running, SocietyOrder.Instruct(id(), stranger, job(running).id, paused = true)))
    }

    @Test fun dangerBringsOneQuestionAndNoFlood() {
        var w = rich(GroundWorlds.general())
        val reach = own(w)
        val place = w.fleet(reach.fleets.first()).systemId
        w = GroundWorlds.apply(w, SocietyOrder.Entrust(id(), w.playerId, deputy, reach.copy(kinds = setOf(RoutineKind.SUPPLY, RoutineKind.PATROL)), MandateDesk.limits[1], 30))
        val enemy = w.fleets.filter { it.factionId.value == "faction.cis" }.maxBy { w.warships(it.id).size }
        val carried = w.ships.filter { it.fleetId == enemy.id }.map { it.id }.toSet(); val officers = w.ships.filter { it.id in carried }.mapNotNull { it.commanderId }.toSet()
        w = w.copy(fleets = w.fleets.map { if (it.id == enemy.id) it.copy(systemId = place, voyage = null) else it }, squadrons = w.squadrons.map { if (it.carrierShipId in carried) it.copy(systemId = place) else it }, people = w.people.map { if (it.aboard == enemy.id || it.id in officers) it.copy(locationId = place) else it },
            groundFormations = w.groundFormations.map { if (it.embarkedFleetId == enemy.id) it.copy(systemId = place) else it })
        val asked = days(w, 3)
        assertNotNull(job(asked).scope!!.question)
        assertEquals(1, asked.dispatches.count { it.kind == DispatchKind.ROUTINE && it.detail.orEmpty().startsWith("Rückfrage") })
        val on = days(GroundWorlds.apply(asked, SocietyOrder.Instruct(id(), w.playerId, job(asked).id, paused = false)), 2)
        assertNull(job(on).scope!!.question)
    }
}
