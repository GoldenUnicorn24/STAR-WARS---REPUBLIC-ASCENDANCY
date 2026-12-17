package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class JointOperationTest {
    private val umbara = EntityId("system.umbara")
    private val exp = GroundWorlds.exp
    private var n = 0
    private fun id() = EntityId("cmd.joint-${n++}")

    private fun start(troops: Map<String, Int> = mapOf("clone-p1" to 6, "arc-trooper" to 1), garrison: Map<String, Int> = mapOf("b1" to 3)): Pair<WorldState, EntityId> {
        val w = GroundWorlds.general()
        fun map(m: Map<String, Int>) = m.mapKeys { EntityId("unit.${it.key}") }
        val fleet = w.fleets.first { w.canCommand(w.playerId, it) && w.shipsByFleet[it.id].orEmpty().size > 1 }.id
        return w.copy(account = w.account.copy(balance = Resources(20_000, 800, 2_000)), groundFormations = w.groundFormations.map { f -> when {
            f.id == exp -> f.copy(units = map(troops)); f.systemId == umbara && f.factionId.value == "faction.cis" -> f.copy(units = map(garrison)); else -> f } }) to fleet
    }
    private fun planned(delegated: Boolean, kind: OperationKind = OperationKind.CONQUEST, base: Pair<WorldState, EntityId> = start()): WorldState =
        GroundWorlds.apply(base.first, OperationOrder.Plan(id(), base.first.playerId, kind, umbara, setOf(base.second), setOf(exp), delegated))
    private fun own(w: WorldState) = w.jointOperations.single { it.campaignId == null }

    @Test fun theStaffLeadsAnApprovedOperationThroughEveryPhase() {
        var w = planned(true)
        val phases = linkedSetOf<OperationPhase>()
        var days = 0
        while (own(w).open && days++ < 60) {
            repeat(4) { w = Simulation.advance(w, 6, false).world; SaveCodec.validate(w); phases += own(w).phase }
            if (own(w).question != null) w = GroundWorlds.apply(w, OperationOrder.Proceed(id(), w.playerId, own(w).id))
        }
        val op = own(w); val report = checkNotNull(op.report)
        println("MESSWERT | OPERATION | ${report.outcome} ${report.cause} | $phases | ${report.hours} h | Schiffe ${report.shipsLost} Trupps ${report.elementsLost}")
        assertEquals(op.log.toString(), OperationOutcome.SUCCESS, report.outcome)
        assertTrue(phases.toString(), phases.containsAll(listOf(OperationPhase.MARCH, OperationPhase.SECURE)))
        assertTrue(op.battles.isNotEmpty()); assertTrue(op.landings.isNotEmpty())
        assertTrue(report.controlChanged); assertEquals(w.player.factionId, w.system(umbara).controllerId)
        // Paid once and never again.
        val grants = w.ledger.filter { it.sourceId == op.id && it.reason == LedgerReason.MISSION_GRANT }
        assertEquals(1, grants.size); assertEquals(report.reward, grants.single().change)
        var later = w; repeat(10) { later = Simulation.advance(later, 24, false).world }
        assertEquals(1, later.ledger.count { it.sourceId == op.id && it.reason == LedgerReason.MISSION_GRANT }); assertEquals(op.report, later.jointOperations.single { it.id == op.id }.report)
        assertTrue(Simulation.dispatch(later, OperationOrder.Proceed(id(), w.playerId, op.id)) is OrderResult.Refused)
    }

    @Test fun everyStepIsAnOrdinaryOrderAndWaitsForTheCommander() {
        var w = planned(false)
        assertEquals(OperationPhase.BRIEFING, own(w).phase)
        assertEquals(OperationDesk.StepKind.EMBARK, OperationDesk.next(w, own(w)).kind)
        // Without a decision nothing moves.
        assertNull(Simulation.advance(w, 72, false).world.formationsById.getValue(exp).embarkedFleetId)
        w = GroundWorlds.apply(w, OperationOrder.Proceed(id(), w.playerId, own(w).id))
        assertNotNull(w.formationsById.getValue(exp).embarkedFleetId)
        assertEquals(OperationDesk.StepKind.DEPART, OperationDesk.next(w, own(w)).kind)
        w = GroundWorlds.apply(w, OperationOrder.Proceed(id(), w.playerId, own(w).id))
        assertEquals(OperationPhase.MARCH, own(w).phase); assertTrue(own(w).spent.fuel > 0)
        assertTrue(Simulation.dispatch(w, OperationOrder.Proceed(id(), w.playerId, own(w).id)) is OrderResult.Refused)
        // The same force cannot be promised twice.
        val fleet = own(w).fleets.single()
        assertEquals(OrderResult.Refused(Rejection.IN_TRANSIT), Simulation.dispatch(w, OperationOrder.Plan(id(), w.playerId, OperationKind.CONQUEST, EntityId("system.geonosis"), setOf(fleet), setOf(exp), false)))
    }

    @Test fun savingInAnyPhaseChangesNothing() {
        var w = planned(true); var copy = w
        repeat(40) {
            w = Simulation.advance(w, 12, false).world
            // Read back after every step, as if the app had been closed each time.
            copy = SaveCodec.decode(SaveCodec.encode(Simulation.advance(Simulation.advance(copy, 5, false).world, 7, false).world)).world
            assertEquals(w, copy)
        }
    }

    @Test fun theStaffAsksBeforeADefeatAndAbortKeepsTheForce() {
        val base = start(troops = mapOf("clone-p1" to 1), garrison = mapOf("b1" to 8, "b2" to 6, "aat" to 4)).let { (w, f) -> w.copy(ships = w.ships.filterNot { s -> w.fleet(s.fleetId).let { it.systemId == umbara && it.factionId.value == "faction.cis" } }) to f }
        var w = planned(true, base = base)
        repeat(40) { if (own(w).open && own(w).question == null) w = Simulation.advance(w, 24, false).world }
        val op = own(w)
        assertTrue(op.log.toString(), op.question != null)
        assertTrue(w.dispatches.any { it.kind == DispatchKind.OPERATION })
        assertTrue(w.groundReports.none { it.id in op.landings })
        val quiet = Simulation.advance(w, 72, false).world
        assertEquals(op.question, own(quiet).question)
        val off = GroundWorlds.apply(quiet, OperationOrder.Abort(id(), w.playerId, op.id))
        assertEquals(OperationOutcome.ABORTED, own(off).report?.outcome); assertEquals(0, own(off).report!!.reputation)
        assertEquals(1, off.formationsById.getValue(exp).totalElements)
        assertNull(off.operationOf(exp))
    }

    @Test fun strangersCannotPlanOrCommand() {
        val (w, fleet) = start()
        val other = w.people.first { it.factionId == w.player.factionId && it.id != w.playerId && w.responsibilities(it.id).isEmpty() }.id
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(w, OperationOrder.Plan(id(), other, OperationKind.CONQUEST, umbara, setOf(fleet), setOf(exp), false)))
        val running = planned(false)
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(running, OperationOrder.Abort(id(), other, own(running).id)))
        assertEquals(OrderResult.Refused(Rejection.TRANSPORT_REQUIRED), Simulation.dispatch(w, OperationOrder.Plan(id(), w.playerId, OperationKind.CONQUEST, umbara, setOf(fleet), emptySet(), false)))
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(w, OperationOrder.Plan(id(), w.playerId, OperationKind.RESCUE, umbara, setOf(fleet), setOf(exp), false)))
    }

    @Test fun cutOffTroopsAreBroughtHome() {
        val base = GroundWorlds.landed(mapOf("clone-p1" to 6), mapOf("b1" to 3))
        val fleet = base.formationsById.getValue(exp).embarkedFleetId!!
        val home = EntityId("system.kuat")
        // The fleet is at home, the regiment on enemy ground.
        val w = base.copy(account = base.account.copy(balance = Resources(20_000, 800, 2_000)), fleets = base.fleets.map { if (it.id == fleet) it.copy(systemId = home) else it },
            people = base.people.map { if (it.aboard == fleet || base.ships.any { s -> s.fleetId == fleet && s.commanderId == it.id }) it.copy(locationId = home) else it }, squadrons = base.squadrons.map { s -> if (base.ships.any { it.id == s.carrierShipId && it.fleetId == fleet }) s.copy(systemId = home) else s },
            groundFormations = base.groundFormations.map { if (it.id == exp) it.copy(embarkedFleetId = null) else it })
        assertTrue(umbara in OperationDesk.targets(w, OperationKind.EVACUATION, w.player.factionId).map { it.id })
        var now = GroundWorlds.apply(w, OperationOrder.Plan(id(), w.playerId, OperationKind.EVACUATION, umbara, setOf(fleet), setOf(exp), true))
        repeat(50) { if (own(now).open) { now = Simulation.advance(now, 24, false).world; SaveCodec.validate(now); if (own(now).question != null) now = GroundWorlds.apply(now, OperationOrder.Proceed(id(), now.playerId, own(now).id)) } }
        println("MESSWERT | OPERATION | Evakuierung ${own(now).report} ${own(now).log}")
        assertFalse(own(now).open); assertTrue(own(now).report!!.outcome in setOf(OperationOutcome.SUCCESS, OperationOutcome.PARTIAL))
        assertEquals(home, now.fleet(fleet).systemId); assertEquals(fleet, now.formationsById.getValue(exp).embarkedFleetId)
        assertFalse(own(now).report!!.controlChanged)
    }

    @Test fun officersOfBothSidesUseTheSameRecord() {
        var w = GroundWorlds.general()
        val seen = mutableSetOf<EntityId>()
        repeat(150) { w = Simulation.advance(w, 24, false).world; w.jointOperations.mapTo(seen) { it.factionId } ; SaveCodec.validate(w) }
        val closed = w.jointOperations.filter { !it.open }
        println("MESSWERT | OPERATIONEN DER KOMMANDOS | ${w.jointOperations.size} | ${closed.groupingBy { it.kind to it.report!!.outcome }.eachCount()}")
        assertTrue("$seen", seen.size >= 2 && closed.isNotEmpty())
        // No success without something that really happened in the world.
        for (op in closed.filter { it.kind == OperationKind.CONQUEST && it.report!!.outcome == OperationOutcome.SUCCESS }) assertTrue(op.name, op.landings.isNotEmpty())
        assertTrue(closed.all { it.report!!.reward == Resources(0, 0, 0) })
    }

    /** Damaged transports, a lost mandate, orders sent twice: nothing is doubled, nothing is free, and somebody can always go on. */
    @Test fun whatGoesWrongStaysFair() {
        // A fleet that cannot jump does not carry anybody, and says why.
        val (base, fleet) = start()
        val broken = base.copy(ships = base.ships.map { if (it.fleetId == fleet) it.copy(systems = it.systems.copy(hyperdrive = 0)) else it })
        var w = planned(false, base = broken to fleet)
        w = GroundWorlds.apply(w, OperationOrder.Proceed(id(), w.playerId, own(w).id))
        val stuck = OperationDesk.next(w, own(w))
        assertEquals(OperationDesk.StepKind.DEPART, stuck.kind); assertNotNull("$stuck", stuck.obstacle)
        val fuel = w.account.balance.fuel
        assertTrue(Simulation.dispatch(w, OperationOrder.Proceed(id(), w.playerId, own(w).id)) is OrderResult.Refused)
        assertEquals(fuel, w.account.balance.fuel)
        // More troops than places: refused before anything is paid.
        val crowd = base.copy(groundFormations = base.groundFormations.map { if (it.id == exp) it.copy(units = mapOf(EntityId("unit.clone-p1") to 40)) else it })
        assertEquals(OrderResult.Refused(Rejection.TRANSPORT_REQUIRED), Simulation.dispatch(crowd, OperationOrder.Plan(id(), crowd.playerId, OperationKind.CONQUEST, umbara, setOf(fleet), setOf(exp), false)))
        // The same order twice moves the fleet once.
        var ok = planned(false)
        val go = OperationOrder.Proceed(id(), ok.playerId, own(ok).id)
        ok = GroundWorlds.apply(ok, go)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(ok, go))
        ok = GroundWorlds.apply(ok, OperationOrder.Proceed(id(), ok.playerId, own(ok).id))
        assertEquals(1, ok.missions.count { it.fleetId == own(ok).fleets.single() && it.status == MissionStatus.ACTIVE })
        // The commander loses the office on the way. The force does not vanish, and they cannot order it any more.
        val post = ok.responsibilities(ok.playerId).first { it.fleets.isNotEmpty() }.post.id
        val office = ok.appointmentsByPerson.getValue(ok.playerId).first { it.positionId == post }.id
        val out = GroundWorlds.apply(ok, SocietyOrder.EndAppointment(id(), ok.playerId, office))
        val later = (1..10).fold(out) { x, _ -> Simulation.advance(x, 24, false).world }
        SaveCodec.validate(later)
        assertTrue(later.ships.any { it.fleetId == own(ok).fleets.single() } || later.battleReports.any { own(ok).fleets.single() in it.attackerFleetIds })
        own(later).takeIf { it.open }?.let { if (!later.canCommand(later.playerId, later.fleet(it.fleets.single()))) assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(later, OperationOrder.Proceed(id(), later.playerId, it.id))) }
        assertTrue(later.ledger.count { it.sourceId == own(ok).id && it.reason == LedgerReason.MISSION_GRANT } <= 1)
    }
}
