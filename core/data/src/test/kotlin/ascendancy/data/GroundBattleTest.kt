package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class GroundBattleTest {
    private val exp = EntityId("gar.expedition-1")
    private val umbara = EntityId("system.umbara")

    /** Jedi general in orbit of Umbara with a landing regiment, reached by ordinary orders. */
    internal fun ready(units: Map<String, Int> = mapOf("clone-p1" to 6, "at-te" to 1, "at-rt" to 1, "arc-trooper" to 1), enemy: Map<String, Int> = mapOf("b1" to 5, "b2" to 2, "droideka" to 1)): WorldState {
        val fit = mapOf("clone-p1" to 6)
        var w = GroundWorlds.landed(fit, enemy)
        assertNull(MilitaryRules.startGroundOp(w, w.playerId, exp, umbara))
        w = GroundWorlds.apply(w, MilitaryOrder.StartGroundOp(EntityId("cmd.land"), w.playerId, exp, umbara))
        // The balance looks at forces of any size, also at those one task force could not carry.
        return w.copy(groundFormations = w.groundFormations.map { f -> if (f.id == exp) f.copy(units = units.mapKeys { EntityId("unit.${it.key}") }) else f })
    }

    @Test fun oneStepAtATimeIsTheSameBattle() {
        val w = GroundWorlds.apply(ready(), GroundOrder.Begin(EntityId("cmd.begin"), ready().playerId, ready().groundOperations.single().id))
        val start = GroundBattle.delegate(checkNotNull(w.ground))
        var single = start
        repeat(600) { single = GroundBattle.advance(single, 1) }
        assertEquals(GroundBattle.advance(start, 600), single)
        assertEquals(GroundBattle.advance(GroundBattle.advance(start, 137), 463), single)
    }

    private fun begun(w: WorldState = ready()) = GroundWorlds.apply(w, GroundOrder.Begin(EntityId("cmd.begin"), w.playerId, w.groundOperations.single().id))

    @Test fun commandsDecideTheSameBattle() {
        val w = begun(ready(mapOf("clone-p1" to 6, "arc-trooper" to 1), mapOf("b1" to 5, "b2" to 2, "droideka" to 1)))
        val start = checkNotNull(w.ground)
        val own = start.squads.filter { it.attacker && it.active }.map { it.id }
        fun order(s: GroundSession, ids: Collection<String>, kind: SquadOrder, p: GroundPoint? = null): GroundSession =
            (GroundBattle.command(w, s, GroundCommand(w.playerId, ids.toSet(), kind, p?.x ?: 0, p?.y ?: 0)) as Quote.Available).value
        // One after the other into the strongest position.
        var apart = start
        for (id in own) { apart = order(apart, listOf(id), SquadOrder.MOVE, start.points[1]); apart = GroundBattle.advance(apart, 120) }
        apart = GroundBattle.advance(apart, 2_000)
        // Everybody together, one position after the other.
        var together = start
        for (p in listOf(start.points[0], start.points[1], start.points[2])) { if (!together.finished) together = GroundBattle.advance(order(together, together.squads.filter { it.attacker && it.active }.map { it.id }, SquadOrder.MOVE, p), 700) }
        together = GroundBattle.advance(together, 2_000)
        fun rest(s: GroundSession, attacker: Boolean) = s.squads.filter { it.attacker == attacker }.sumOf { it.strength }
        println("MESSWERT | BODEN BEFEHLE einzeln ${rest(apart, true)}/${rest(apart, false)} ${apart.outcome?.grade} | gemeinsam ${rest(together, true)}/${rest(together, false)} ${together.outcome?.grade}")
        assertTrue(rest(together, true) - rest(together, false) > rest(apart, true) - rest(apart, false) + 400)
        // Troops without an order stay where they are. Nobody acts for the player.
        val idle = GroundBattle.advance(start, 60)
        for (s in idle.squads.filter { it.attacker && it.active && !it.shaken }) { val before = start.squads.first { it.id == s.id }; assertTrue(kotlin.math.abs(s.x - before.x) + kotlin.math.abs(s.y - before.y) < 150) }
    }

    @Test fun foreignSquadsAndHiddenEnemiesCannotBeCommanded() {
        val w = begun(); val s = checkNotNull(w.ground)
        val enemy = s.squads.first { !it.attacker }; val own = s.squads.first { it.attacker && it.active }
        assertTrue(GroundBattle.command(w, s, GroundCommand(w.playerId, setOf(enemy.id), SquadOrder.HOLD)) is Quote.Blocked)
        assertFalse(GroundBattle.seen(s, enemy))
        assertTrue(GroundBattle.command(w, s, GroundCommand(w.playerId, setOf(own.id), SquadOrder.ATTACK, target = enemy.id)) is Quote.Blocked)
        assertTrue(GroundBattle.command(w, s, GroundCommand(w.people.first { it.factionId.value == "faction.cis" }.id, setOf(own.id), SquadOrder.HOLD)) is Quote.Blocked)
    }

    @Test fun aLedBattleIsBookedOnce() {
        val before = ready(); var w = begun(before)
        val op = w.groundOperations.single().id
        // Nothing else happens while the battle runs.
        assertEquals(w, Simulation.advance(w, 24, false).world)
        assertTrue(Simulation.dispatch(w, GroundOrder.Conclude(EntityId("cmd.early"), w.playerId, op)) is OrderResult.Refused)
        assertEquals(before.groundFormations, w.groundFormations)
        val done = GroundBattle.advance(GroundBattle.delegate(checkNotNull(w.ground)), GroundSession.MAX_TICKS + 1)
        w = w.copy(ground = done)
        val hours = GroundBattle.hours(done)
        val end = GroundWorlds.apply(w, GroundOrder.Conclude(EntityId("cmd.end"), w.playerId, op))
        assertNull(end.ground); assertTrue(end.groundOperations.none { it.id == op })
        assertEquals(before.hour + hours, end.hour)
        val report = end.groundReports.single { it.operationId == op }
        assertTrue(report.led); assertNotNull(report.record); assertEquals(GroundGrade.SUCCESS, report.grade)
        assertTrue(Simulation.dispatch(end, GroundOrder.Conclude(EntityId("cmd.again"), w.playerId, op)) is OrderResult.Refused)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(end, GroundOrder.Conclude(EntityId("cmd.end"), w.playerId, op)))
        // Every element is either still there, or lost, or on its way back. None appears twice.
        val force = end.formationsById.getValue(exp); val start = before.formationsById.getValue(exp)
        assertEquals(start.totalElements - report.attackerLosses, force.totalElements)
        assertEquals(EntityId("faction.republic"), end.system(umbara).controllerId)
        assertNull(force.embarkedFleetId); assertTrue(force.experience > start.experience); assertTrue(force.supply <= start.supply)
    }

    @Test fun officersFightTheSameBattleInCampaignTime() {
        val w = ready()
        val end = Simulation.advance(w, 24, false).world
        val report = end.groundReports.single()
        assertFalse(report.led); assertEquals(GroundGrade.SUCCESS, report.grade); assertTrue(report.record!!.squads.isNotEmpty())
        assertEquals(end, Simulation.advance(Simulation.advance(w, 7, false).world, 17, false).world)
    }

    @Test fun aRetreatBringsEverybodyOnBoard() {
        var w = begun(); val op = w.groundOperations.single().id
        val ids = w.ground!!.squads.filter { it.attacker && it.active }.map { it.id }.toSet()
        val s = (GroundBattle.command(w, w.ground!!, GroundCommand(w.playerId, ids, SquadOrder.RETREAT)) as Quote.Available).value
        val done = GroundBattle.advance(s, GroundSession.MAX_TICKS)
        assertEquals(GroundGrade.FAILED, done.outcome?.grade)
        val end = GroundWorlds.apply(w.copy(ground = done), GroundOrder.Conclude(EntityId("cmd.end"), w.playerId, op))
        assertEquals(w.formationsById.getValue(exp).units, end.formationsById.getValue(exp).units)
        assertNotNull(end.formationsById.getValue(exp).embarkedFleetId)
        assertNotEquals(EntityId("faction.republic"), end.system(umbara).controllerId)
        assertTrue(end.custody.isEmpty())
    }

    @Test fun lostTroopsAreMissingThenKnownThenBack() {
        var w = ready(mapOf("clone-p1" to 6), mapOf("b1" to 6, "b2" to 4, "aat" to 2))
        // The fleet has been driven off: nobody picks them up.
        val fleet = w.formationsById.getValue(exp).embarkedFleetId
        w = w.copy(groundFormations = w.groundFormations.map { if (it.id == exp) it.copy(embarkedFleetId = null) else it }, people = w.people.map { if (it.aboard == fleet) it.copy(aboard = null, locationId = EntityId("system.coruscant")) else it },
            fleets = w.fleets.map { if (it.id == fleet) it.copy(systemId = EntityId("system.coruscant")) else it })
        var end = Simulation.advance(w, 24, false).world
        assertEquals(GroundGrade.FAILED, end.groundReports.single().grade)
        val case = end.custody.single { it.formationId == exp }
        assertEquals(end.groundReports.single().missing.sumOf { it.men } * 7 / 10.0, case.men.toDouble(), case.men * 0.2)
        assertFalse(case.known(end.hour)); assertEquals(CustodyDesk.negotiable(end, end.playerId, case, NegotiationKind.MEDIATION), Rejection.NOT_PRESENT)
        val men = case.men
        repeat(130) { end = Simulation.advance(end, 24, false).world }
        val back = end.custody.singleOrNull { it.id == case.id }
        assertTrue(back == null || !back.open)
        val force = end.formationsById.getValue(exp)
        assertTrue("${force.units} ${force.returned}", (force.units[EntityId("unit.clone-p1")] ?: 0) * 500 + (force.returned[EntityId("unit.clone-p1")] ?: 0) >= men)
    }

    @Test fun rescueFreesWhoIsHeldAndNothingElse() {
        val base = GroundWorlds.landed(mapOf("clone-p1" to 6), mapOf("b1" to 3))
        assertEquals(Rejection.INVALID, MilitaryRules.startGroundOp(base, base.playerId, exp, umbara, GroundGoal.RESCUE))
        val officer = base.people.first { it.factionId == base.player.factionId && !it.knownCharacter && it.id != base.playerId && it.important }
        val held = base.copy(people = base.people.map { if (it.id == officer.id) it.copy(locationId = umbara, aboard = null) else it }, custody = listOf(CustodyRecord(EntityId("custody.run.1"), officer.id, name = officer.name, factionId = officer.factionId,
            holderId = EntityId("faction.cis"), systemId = umbara, cause = CustodyCause.SHIP_LOST, causeId = EntityId("battle.x"), hour = base.hour, knownHour = base.hour)))
        var w = GroundWorlds.apply(held, MilitaryOrder.StartGroundOp(EntityId("cmd.rescue"), held.playerId, exp, umbara, GroundGoal.RESCUE))
        w = Simulation.advance(w, 24, false).world
        assertEquals(GroundGrade.SUCCESS, w.groundReports.single().grade)
        assertEquals(CustodyStatus.RESCUED, w.custody.single().status); assertEquals(1, w.groundReports.single().freed)
        assertFalse("a raid does not conquer", w.groundReports.single().occupationChanged)
        assertNotNull(w.formationsById.getValue(exp).embarkedFleetId)
    }

    @Test fun runningOperationsOfOldCampaignsEndUnderTheirOwnRules() {
        val w = ready().let { it.copy(groundOperations = it.groundOperations.map { op -> op.copy(rules = 1) }) }
        assertEquals(Rejection.INVALID, GroundBattle.obstacle(w, w.playerId, w.groundOperations.single()))
        val end = Simulation.advance(w, 48, false).world
        assertTrue(end.groundOperations.isEmpty()); assertNull(end.groundReports.single().record)
    }

    /** Whoever was there remembers it, with place and result, once for each fight. */
    @Test fun theCompanionsRememberWhatHappened() {
        var w = begun()
        val before = w
        w = w.copy(ground = GroundBattle.advance(GroundBattle.delegate(w.ground!!), GroundSession.MAX_TICKS + 1))
        val end = GroundWorlds.apply(w, GroundOrder.Conclude(EntityId("cmd.end"), w.playerId, w.ground!!.operationId))
        val fleet = before.player.aboard!!
        val crew = before.shipsByFleet.getValue(fleet).mapNotNull { it.commanderId }.filter { it != w.playerId && it !in end.captivity }
        assertTrue(crew.isNotEmpty())
        for (id in crew) {
            val memory = end.peopleById.getValue(id).memories.single { it.note?.startsWith("Bodeneinsatz") == true }
            assertEquals(umbara, memory.placeId); assertEquals(end.playerId, memory.otherId); assertTrue(memory.note!!, memory.impact > 0)
            assertEquals(memory, ChatDesk.shared(end, id).first())
        }
        // Nobody who was elsewhere has this memory.
        assertTrue(end.people.filter { it.id !in crew && it.locationId != umbara }.none { p -> p.memories.any { it.note?.startsWith("Bodeneinsatz") == true } })
    }
}
