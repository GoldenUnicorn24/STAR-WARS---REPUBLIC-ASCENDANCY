package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class TacticalBattleTest {
    private val first = EntityId("fleet.first")
    private val umbara = EntityId("system.umbara")
    private var counter = 0
    private fun id() = EntityId("cmd.battle-${++counter}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) {
        is OrderResult.Applied -> r.world.also(SaveCodec::validate)
        else -> throw AssertionError("$order -> $r")
    }

    /** A real campaign order, flown to the enemy. Nothing about the battle is set up by hand. */
    private fun contact(path: LifePath = LifePath.JEDI_GENERAL, aboard: Boolean = true, companion: CompanionDraft? = null, change: (WorldState) -> WorldState = { it }): WorldState {
        val draft = path.draft().copy(name = "Ari Sol", circle = if (companion == null) CircleMode.NONE else CircleMode.PARTNER, companion = companion ?: CompanionDraft())
        var w = change(OpeningScenario.create(draft.commander()).withoutCommands())
        if (aboard) w = w.run(SocietyOrder.Board(id(), w.playerId, first))
        w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.ATTACK, umbara))
        while (w.battles.isEmpty()) w = Simulation.advance(w, 100).world
        SaveCodec.validate(w)
        return w
    }

    private fun begin(w: WorldState) = w.run(TacticalOrder.Begin(id(), w.playerId, w.battles.single().id))
    private fun ships(s: TacticalSession) = s.units.filter { it.commanded && !it.squadron && it.active }.map { it.id }.toSet()
    private fun TacticalSession.ordered(w: WorldState, command: TacticalCommand) = (TacticalEngine.command(w, this, command) as Quote.Available).value
    private fun attack(w: WorldState, start: TacticalSession): TacticalSession {
        var s = start
        while (!s.finished) {
            s.units.filter { !it.commanded && it.active && !it.squadron }.minByOrNull { it.hull }?.let { enemy ->
                s = s.ordered(w, TacticalCommand(w.playerId, ships(s), TacticalOrderKind.ATTACK, target = enemy.id)) }
            s = TacticalEngine.advance(s, 40)
        }
        return s
    }

    @Test fun ledBattleChangesTheSameFleetsOnceAndMovesTheClock() {
        val w = begin(contact())
        val battle = w.battles.single()
        assertSame(w, Simulation.advance(w, 24).world)
        val open = checkNotNull(w.tactical)
        assertTrue(open.units.any { it.squadron } && open.units.filter { !it.squadron }.map { it.classId }.distinct().size >= 3)
        assertTrue("the Pelta waits behind the line", open.units.none { it.classId == Logistics.TENDER } && w.tenders(first).size == 1)
        assertTrue(Simulation.dispatch(w, TacticalOrder.Conclude(id(), w.playerId, battle.id)) is OrderResult.Refused)
        val finished = w.copy(tactical = attack(w, open))
        SaveCodec.validate(finished)
        val conclude = TacticalOrder.Conclude(id(), w.playerId, battle.id)
        val after = finished.run(conclude)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(after, conclude))
        assertTrue(Simulation.dispatch(after, conclude.copy(id = id())) is OrderResult.Refused)
        val report = after.battleReports.single()
        assertTrue(report.led)
        assertEquals(w.hour + report.durationHours, after.hour)
        assertEquals(TacticalEngine.hours(finished.tactical!!), report.durationHours)
        assertTrue(after.battles.isEmpty() && after.tactical == null)
        assertEquals(after.player.factionId, after.system(umbara).orbitalControllerId)
        assertTrue(after.ships.filter { it.fleetId == first }.any { s -> s.condition < w.ships.single { it.id == s.id }.condition || s.systems.shields < 90 })
        for (ship in after.ships) w.ships.find { it.id == ship.id && it.fleetId == first }?.let { assertTrue(ship.condition <= it.condition) }
        assertEquals(after, SaveCodec.decode(SaveCodec.encode(after)).world)
        assertTrue(after.dispatches.count { it.causeId == battle.id && it.kind == DispatchKind.BATTLE } == 2)
        println("${report.summary} · ${report.durationHours} h · ${report.roundLog}")
    }

    @Test fun sameCommandsRepeatExactlyAndOtherCommandsDiffer() {
        val w = begin(contact())
        val s = w.tactical!!
        val aggressive = attack(w, s)
        assertEquals(aggressive, attack(w, s))
        val far = TacticalEngine.advance(s.ordered(w, TacticalCommand(w.playerId, ships(s), TacticalOrderKind.MOVE, 1_000, 8_000)), 400)
        val near = TacticalEngine.advance(s.ordered(w, TacticalCommand(w.playerId, ships(s), TacticalOrderKind.MOVE, 11_000, 4_500)), 400)
        fun hulls(x: TacticalSession) = x.units.map { it.hull + it.shields }
        assertNotEquals(hulls(far), hulls(near))
        val saved = TacticalEngine.advance(s, 137)
        val reloaded = SaveCodec.decode(SaveCodec.encode(w.copy(tactical = saved))).world
        assertEquals(TacticalEngine.advance(saved, 300), TacticalEngine.advance(reloaded.tactical!!, 300))
        assertEquals(TacticalEngine.advance(s, 437), TacticalEngine.advance(saved, 300))
    }

    @Test fun retreatSavesTheFleetAndLosesTheOrbit() {
        val w = begin(contact())
        var s = w.tactical!!.ordered(w, TacticalCommand(w.playerId, ships(w.tactical!!), TacticalOrderKind.RETREAT))
        while (!s.finished) s = TacticalEngine.advance(s, 50)
        val after = w.copy(tactical = s).run(TacticalOrder.Conclude(id(), w.playerId, s.battleId))
        assertEquals(3, after.shipsByFleet.getValue(first).size)
        assertNotEquals(umbara, after.fleet(first).systemId)
        assertEquals(after.fleet(first).systemId, after.player.locationId)
        assertEquals(EntityId("faction.cis"), after.battleReports.single().victorFactionId)
        assertTrue(after.squadrons.filter { it.carrierShipId == EntityId("ship.vigilance") }.all { it.systemId == after.fleet(first).systemId })
    }

    @Test fun unauthorizedAbsentAndForeignCommandsAreRefused() {
        val remote = contact(aboard = false)
        val battle = remote.battles.single()
        assertEquals(Rejection.NOT_PRESENT, TacticalEngine.obstacle(remote, remote.playerId, battle))
        assertTrue(Simulation.dispatch(remote, TacticalOrder.Begin(id(), remote.playerId, battle.id)) is OrderResult.Refused)
        val resolved = Simulation.advance(remote, 24).world
        assertFalse(resolved.battleReports.single().led)
        // Until 0.3.4 the strategic resolver let one frigate destroy a task force three times its strength.
        assertEquals(3, resolved.shipsByFleet.getValue(first).size)
        val w = begin(contact())
        val s = w.tactical!!
        val enemy = s.units.first { !it.attacker && !it.squadron }
        assertEquals(Quote.Blocked(Rejection.AUTHORITY), TacticalEngine.command(w, s, TacticalCommand(w.playerId, setOf(enemy.id), TacticalOrderKind.HOLD)))
        assertEquals(Quote.Blocked(Rejection.AUTHORITY), TacticalEngine.command(w, s, TacticalCommand(EntityId("person.jedi-mentor"), ships(s), TacticalOrderKind.HOLD)))
        assertEquals(Quote.Blocked(Rejection.INVALID), TacticalEngine.command(w, s, TacticalCommand(w.playerId, ships(s), TacticalOrderKind.ATTACK, target = ships(s).first())))
        val dismissed = w.copy(appointments = w.appointments.filterNot { it.positionId == JointCommand.general })
        assertEquals(Quote.Blocked(Rejection.AUTHORITY), TacticalEngine.command(dismissed, s, TacticalCommand(w.playerId, ships(s), TacticalOrderKind.HOLD)))
        val staff = TacticalEngine.delegate(s).let { var x = it; while (!x.finished) x = TacticalEngine.advance(x, 100); x }
        dismissed.copy(tactical = staff).run(TacticalOrder.Conclude(id(), w.playerId, s.battleId))
    }

    @Test fun lostCarrierTakesItsSquadronsAndScattersTheTroops() {
        val w = contact { start ->
            start.copy(ships = start.ships.map { if (it.fleetId == first) it.copy(condition = 16, systems = it.systems.copy(shields = 0, weapons = 10, crew = it.systems.crew / 3)) else it })
        }.let { it }
        val loaded = w.copy(groundFormations = w.groundFormations.map { if (it.id.value == "gar.expedition-1") it.copy(embarkedFleetId = first, systemId = umbara) else it })
        val open = begin(loaded)
        var s = open.tactical!!
        while (!s.finished) {
            s.units.firstOrNull { !it.commanded && it.active && !it.squadron }?.let { enemy ->
                if (ships(s).isNotEmpty()) s = s.ordered(open, TacticalCommand(open.playerId, ships(s), TacticalOrderKind.ATTACK, target = enemy.id)) }
            s = TacticalEngine.advance(s, 50)
        }
        val after = open.copy(tactical = s).run(TacticalOrder.Conclude(id(), open.playerId, s.battleId))
        println(after.battleReports.single().summary)
        assertTrue(after.warships(first).isEmpty())
        val tender = after.tenders(first).singleOrNull()
        assertTrue("the fate of the supply ship is in the report", after.battleReports.single().rear.single().let { if (tender == null) "aufgebracht" in it else "abgesetzt" in it })
        assertTrue(after.squadrons.none { it.factionId == after.player.factionId })
        val regiment = after.formationsById.getValue(EntityId("gar.expedition-1"))
        assertNull(regiment.embarkedFleetId)
        assertTrue(regiment.totalElements < loaded.formationsById.getValue(regiment.id).totalElements)
        assertEquals("survivors of the staff are on the supply ship, if there still is one", first.takeIf { tender != null }, after.player.aboard)
        Simulation.advance(after, 100, false).world.let(SaveCodec::validate)
    }

    @Test fun enemyCaptainIsMetOnlyAfterABattleBothSurvive() {
        val captain = CompanionDraft(name = "Vela Torr", pronouns = "sie/ihr", age = 31, career = CompanionCareer.SEPARATIST, meeting = MeetingKind.ENEMY)
        val w = begin(contact(companion = captain))
        assertEquals(Encounters.companion, w.ships.single { it.id.value == "ship.cis-shadow" }.commanderId)
        var s = w.tactical!!.ordered(w, TacticalCommand(w.playerId, ships(w.tactical!!), TacticalOrderKind.RETREAT))
        while (!s.finished) s = TacticalEngine.advance(s, 50)
        val after = w.copy(tactical = s).run(TacticalOrder.Conclude(id(), w.playerId, s.battleId))
        val open = checkNotNull(EncounterDesk.open(after))
        assertEquals(after.battleReports.single().id, open.causeId)
        val met = after.run(SocietyOrder.Meet(id(), w.playerId, open.id, MeetingAnswer.RESERVED))
        assertEquals("faction.cis", met.peopleById.getValue(Encounters.companion).factionId.value)
        assertTrue(met.relationships.any { it.to == Encounters.companion })
        val absent = contact(companion = captain, aboard = false)
        assertNull(EncounterDesk.open(Simulation.advance(absent, 30).world))
    }
}
