package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class IntegratedCampaignTest {
    private fun start(path: LifePath, rules: RuleProfile = RuleProfile(), companion: CompanionDraft? = null) = OpeningScenario.create(
        path.draft().copy(name = "Ari Sol", rules = rules, mode = rules.mode,
            circle = if (companion == null) CircleMode.DYNAMIC else CircleMode.PARTNER, companion = companion ?: CompanionDraft()).commander()).also(SaveCodec::validate)

    private var counter = 0
    private fun id() = EntityId("cmd.test-${++counter}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) {
        is OrderResult.Applied -> r.world.also(SaveCodec::validate)
        else -> throw AssertionError("$order -> $r")
    }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.on(hours: Int): WorldState { var w = this; val end = hour + hours
        while (w.hour < end) w = Simulation.advance(w, minOf(100, end - w.hour).toInt(), false).world
        SaveCodec.validate(w); return w }
    private val first = EntityId("fleet.first")
    private val regiment = EntityId("gar.expedition-1")
    private val kuat = EntityId("facility.kuat")
    private val tipoca = EntityId("facility.tipoca")
    private val arquitens = EntityId("hull.arquitens")
    private val clones = EntityId("unit.clone-p1")

    private fun military(w: WorldState, actor: EntityId = w.playerId) = listOf(
        Order.Move(id(), actor, first, EntityId("system.anaxes")),
        Order.Commission(id(), actor, kuat, arquitens),
        MilitaryOrder.BuildSquadron(id(), actor, kuat, EntityId("craft.v-19")),
        MilitaryOrder.TrainGroundUnit(id(), actor, tipoca, clones, regiment),
        MilitaryOrder.EmbarkFormation(id(), actor, regiment, first),
        MilitaryOrder.IssueMission(id(), actor, first, MissionKind.PATROL, EntityId("system.anaxes")),
        Maintain(id(), actor, EntityId("ship.meridian"), kuat),
        Reform(id(), actor, first, ReformKind.RENAME, name = "Aurora"),
    )

    @Test fun peopleWithoutCommandAreRefusedByEveryOrder() {
        for (path in listOf(LifePath.PADAWAN, LifePath.TROOPER, LifePath.CITIZEN, LifePath.WATCH, LifePath.YARD)) {
            val w = start(path)
            assertTrue("$path", w.responsibilities(w.playerId).none { it.military })
            military(w).forEach { assertEquals("$path $it", Rejection.AUTHORITY, w.refuses(it)) }
            assertNotNull(DutyDesk.current(w))
        }
    }

    @Test fun jediGeneralHoldsTwoOfficesAndCommandsOnlyTheAssignedUnits() {
        val w = start(LifePath.JEDI_GENERAL)
        val reference = start(LifePath.WATCH)
        assertEquals(reference.ships, w.ships)
        assertEquals(reference.groundFormations, w.groundFormations)
        assertEquals(setOf("position.jedi-knight", "position.joint-general"), w.appointmentsByPerson.getValue(w.playerId).map { it.positionId!!.value }.toSet())
        assertEquals(setOf("Jedi-Ritter", "General"), w.membershipsByPerson.getValue(w.playerId).map { w.ranksById.getValue(it.rankId!!).name }.toSet())
        military(w).forEach { assertTrue("$it ${Simulation.dispatch(w, it)}", Simulation.dispatch(w, it) is OrderResult.Applied) }
        assertEquals(Rejection.AUTHORITY, w.refuses(Order.Move(id(), w.playerId, EntityId("fleet.patrol"), EntityId("system.kuat"))))
        assertEquals(Rejection.AUTHORITY, w.refuses(Order.Commission(id(), w.playerId, EntityId("facility.corellia-yard"), arquitens)))
        assertEquals(Rejection.AUTHORITY, w.refuses(MilitaryOrder.TrainGroundUnit(id(), w.playerId, tipoca, clones, EntityId("gar.legion-1"))))
        assertFalse(w.hasMandate(w.playerId, JointCommand.jediOrder, Permission.APPOINT))
        assertEquals(Denial.OUT_OF_SCOPE, w.authorize(w.playerId, Permission.ISSUE_FLIGHT_ORDERS, EntityId("org.patrol"), EntityId("fleet.patrol")).denial)
        // The sector admiral above the same units has the same rights, whatever their profession.
        val navy = start(LifePath.SECTOR)
        military(navy).filterNot { it is MilitaryOrder.TrainGroundUnit }.forEach { assertTrue("$it", Simulation.dispatch(navy, it) is OrderResult.Applied) }
    }

    @Test fun fleetMandateAloneDoesNotCommandTroops() {
        val w = start(LifePath.COMMANDER)
        val role = EntityId("role.fleet-command")
        val fleetOnly = w.copy(roles = w.roles.map { if (it.id == role) it.copy(permissions = it.permissions - Permission.COMMAND_GROUND - Permission.TRAIN_TROOPS) else it })
        assertTrue(fleetOnly.canCommand(w.playerId, w.fleet(first)))
        assertFalse(fleetOnly.canCommandGround(w.playerId, w.formationsById.getValue(regiment)))
        assertEquals(Rejection.AUTHORITY, fleetOnly.refuses(MilitaryOrder.EmbarkFormation(id(), w.playerId, regiment, first)))
    }

    @Test fun losingTheCommandKeepsTheKnightAndRunningOrders() {
        var w = start(LifePath.JEDI_GENERAL).run(Order.Commission(id(), EntityId("person.commander"), kuat, arquitens))
        val office = w.appointmentsByPerson.getValue(w.playerId).single { it.positionId == JointCommand.general }
        val before = w
        w = w.run(SocietyOrder.EndAppointment(id(), w.playerId, office.id))
        military(w).forEach { assertEquals(Rejection.AUTHORITY, w.refuses(it)) }
        assertEquals(before.orders, w.orders)
        assertEquals(before.ships, w.ships)
        assertEquals(before.relationships, w.relationships)
        assertEquals("rank.jedi.knight", CareerRules.membership(w, w.playerId, JointCommand.jediOrder)!!.rankId!!.value)
        assertEquals(JointCommand.jediOrder, DutyDesk.current(w)!!.organization)
        val later = w.on(60)
        assertEquals(before.ships.size + 1, later.ships.count { s -> later.fleet(s.fleetId).factionId == later.player.factionId } +
            before.ships.count { s -> before.fleet(s.fleetId).factionId != before.player.factionId })
    }

    @Test fun generalBuildsTrainsSuppliesAndPaysFromTheMilitaryAccountOnly() {
        var w = start(LifePath.JEDI_GENERAL)
        val purse = w.accounts.single { it.id == w.player.accountId }
        val money = w.account.balance
        w = w.run(Order.Commission(id(), w.playerId, kuat, arquitens))
            .run(MilitaryOrder.TrainGroundUnit(id(), w.playerId, tipoca, clones, regiment))
        assertEquals(money - w.hull(arquitens).cost - GroundUnitCatalog.specs.getValue(clones).cost, w.account.balance)
        assertEquals(purse, w.accounts.single { it.id == w.player.accountId })
        val training = w.trainingOrders.single()
        assertTrue("transfer time from Kamino", training.readyHour > 36)
        val shipsBefore = w.ships.size
        val elements = w.formationsById.getValue(regiment).totalElements
        w = w.on(48)
        assertEquals(shipsBefore + 1, w.ships.count { it.commissionedHour == 0L || it.hullId == arquitens })
        assertEquals(first, w.ships.last().fleetId)
        assertEquals(elements, w.formationsById.getValue(regiment).totalElements)
        w = w.on((training.readyHour - w.hour).toInt())
        assertEquals(elements + 1, w.formationsById.getValue(regiment).totalElements)
        val expensive = w.copy(account = w.account.copy(balance = Resources(90_000, 900, 900)),
            positions = w.positions.map { if (it.id == JointCommand.general) it.copy(orderLimit = 10_000) else it })
        assertEquals(Rejection.MANDATE_LIMIT, expensive.refuses(Order.Commission(id(), w.playerId, kuat, EntityId("hull.venator"))))
    }

    @Test fun padawanMayServeAsCommanderOfOneRegimentOnly() {
        val pilot = CampaignPilot(start(LifePath.PADAWAN)) { _, _ -> DutyAction.CAREFUL }
        repeat(6) { pilot.play() }
        val offer = checkNotNull(CommissionBoard.offer(pilot.w))
        assertEquals(JointCommand.fieldCommander, offer.post.id)
        assertNull(offer.reason)
        val w = pilot.w.run(SocietyOrder.Commission(id(), pilot.w.playerId, offer.post.id, true))
        assertTrue(w.canCommandGround(w.playerId, w.formationsById.getValue(regiment)))
        assertFalse(w.canCommandGround(w.playerId, w.formationsById.getValue(EntityId("gar.legion-1"))))
        assertFalse(w.canCommand(w.playerId, w.fleet(first)))
        assertEquals(Rejection.AUTHORITY, w.refuses(Order.Commission(id(), w.playerId, kuat, arquitens)))
    }

    @Test fun ownJediBecomesKnightThenGeneralAndMayDecline() {
        val draft = OriginDraft(name = "Ari Sol", track = OriginTrack.JEDI, homeworldId = OriginTrack.JEDI.defaultHomeworld, catalog = 2)
        val pilot = CampaignPilot(OpeningScenario.create(draft.commander())) { _, _ -> DutyAction.CAREFUL }
        while (pilot.w.appointmentsByPerson.getValue(pilot.w.playerId).none { it.positionId == JointCommand.knight }) {
            check(pilot.w.hour < 6_000) { pilot.log.joinToString() + ServiceReview.next(pilot.w) }
            pilot.play()
            val review = ServiceReview.next(pilot.w)
            if (review?.reason == null && review != null) assertTrue(pilot.order(SocietyOrder.Review(pilot.id(), pilot.w.playerId, review.position.id)))
        }
        val knighted = pilot.w.hour
        while (CommissionBoard.offer(pilot.w)?.reason != null) { check(pilot.w.hour < 9_000) { "${CommissionBoard.offer(pilot.w)} ${pilot.log}" }; pilot.play() }
        val declined = pilot.w.run(SocietyOrder.Commission(id(), pilot.w.playerId, JointCommand.general, false))
        assertNotNull(CommissionBoard.offer(declined)!!.reason)
        assertTrue(declined.responsibilities(declined.playerId).none { it.military })
        val general = pilot.w.run(SocietyOrder.Commission(id(), pilot.w.playerId, JointCommand.general, true))
        assertEquals(2, general.appointmentsByPerson.getValue(general.playerId).size)
        assertTrue(general.canCommand(general.playerId, general.fleet(first)))
        assertNull(CommissionBoard.offer(general))
        println("Ritter bei $knighted h, Generalsangebot bei ${pilot.w.hour} h")
    }

    @Test fun routineJobUsesTheDeputysMandateAndStopsAtTheLimit() {
        var w = start(LifePath.JEDI_GENERAL)
        // The routine is for a fleet whose automatic supply is switched off.
        w = w.run(Order.SetSupply(id(), w.playerId, first, false))
        assertEquals(Rejection.INVALID, w.refuses(Order.SetSupply(id(), w.playerId, first, false)))
        w = w.copy(ships = w.ships.map { if (it.fleetId == first) it.copy(systems = it.systems.copy(supply = 40)) else it })
        val deputy = EntityId("person.reserve")
        fun assign(limit: Resources, who: EntityId = deputy) = SocietyOrder.Assign(id(), w.playerId, who, first, RoutineKind.SUPPLY, limit, 5)
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(assign(RoutineDesk.limits[0], EntityId("person.jedi-mentor"))))
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(assign(RoutineDesk.limits[0], EntityId("person.gar-general"))))
        val fuel = w.account.balance.fuel
        val running = w.run(assign(RoutineDesk.limits[1]))
        assertEquals(Rejection.ALREADY_EXISTS, running.refuses(assign(RoutineDesk.limits[1])))
        val done = running.on(24)
        assertEquals(RoutineStatus.DONE, done.standingOrders.single().status)
        assertTrue(done.ships.filter { it.fleetId == first }.all { it.systems.supply == 100 })
        assertEquals(Resources(0, 0, 180), done.standingOrders.single().spent)
        assertTrue(done.account.balance.fuel <= fuel - 180 + 8)
        assertTrue(done.acceptedCommands.none { it.value.startsWith("cmd.routine") })
        assertEquals(done.standingOrders, done.on(48).standingOrders)
        val small = w.run(assign(RoutineDesk.limits[0])).on(24)
        assertEquals(RoutineStatus.EXHAUSTED, small.standingOrders.single().status)
        val revoked = running.run(SocietyOrder.Revoke(id(), w.playerId, running.standingOrders.single().id)).on(24)
        assertTrue(revoked.ships.filter { it.fleetId == first }.all { it.systems.supply == 40 })
        val office = running.appointments.single { it.positionId == JointCommand.general }
        assertEquals(RoutineStatus.INVALID, running.run(SocietyOrder.EndAppointment(id(), w.playerId, office.id)).on(24).standingOrders.single().status)
    }

    private val civilian = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 27)

    @Test fun companionLivesInTheWorldAndIsMetOnceWhenPathsCross() {
        var w = start(LifePath.CITIZEN, companion = civilian)
        val mira = w.peopleById.getValue(Encounters.companion)
        assertEquals(setOf(mira.id), w.unmet)
        assertTrue(w.relationships.none { it.to == mira.id || it.from == mira.id })
        assertEquals(Rejection.RELATIONSHIP_REQUIRED, w.refuses(SocietyOrder.Interact(id(), w.playerId, mira.id, Interaction.TALK)))
        assertNull(EncounterDesk.open(w.on(20)))
        while (EncounterDesk.open(w) == null) { check(w.hour < 2_000); w = w.on(6) }
        val open = EncounterDesk.open(w)!!
        assertTrue(w.together(w.playerId, mira.id))
        val met = w.run(SocietyOrder.Meet(id(), w.playerId, open.id, MeetingAnswer.OPEN))
        assertTrue(met.unmet.isEmpty())
        assertEquals(2, met.relationships.count { setOf(it.from, it.to) == setOf(w.playerId, mira.id) })
        assertTrue(met.relationships.none { RelationshipType.PARTNER in it.types && it.to == mira.id })
        assertEquals(Rejection.INVALID, met.refuses(SocietyOrder.Meet(id(), w.playerId, open.id, MeetingAnswer.OPEN)))
        val later = SaveCodec.decode(SaveCodec.encode(met)).world.on(41 * 24)
        assertEquals(EncounterPhase.RECALLED, later.encounters.single().phase)
        assertEquals(1, later.dispatches.count { it.causeId == open.id && it.detail.orEmpty().contains("den Tag auf") })
        assertEquals(1, later.people.count { it.id == mira.id })
        val declined = w.run(SocietyOrder.Meet(id(), w.playerId, open.id, MeetingAnswer.DECLINE)).on(60 * 24)
        assertEquals(EncounterPhase.CLOSED, declined.encounters.single().phase)
        assertTrue(declined.relationships.none { it.to == mira.id })
    }

    @Test fun noMeetingAcrossDistanceAndTheCompanionMovesOnTheirOwn() {
        var w = start(LifePath.TROOPER, companion = civilian)
        val places = mutableSetOf<EntityId>()
        repeat(90) { w = w.on(24); places += w.peopleById.getValue(Encounters.companion).locationId }
        assertNull(EncounterDesk.open(w))
        assertTrue("$places", places.size > 1)
    }

    @Test fun setupProblemsAndAdultRule() {
        fun problems(path: LifePath, c: CompanionDraft) = Encounters.problems(path.draft().copy(circle = CircleMode.PARTNER, companion = c))
        assertTrue(problems(LifePath.CITIZEN, civilian).isEmpty())
        assertFalse(problems(LifePath.CITIZEN, civilian.copy(age = 17)).isEmpty())
        assertFalse(problems(LifePath.TROOPER, civilian.copy(meeting = MeetingKind.EXISTING)).isEmpty())
        assertFalse(problems(LifePath.TROOPER, civilian.copy(meeting = MeetingKind.CHILDHOOD)).isEmpty())
        assertFalse(problems(LifePath.COMMANDER, civilian.copy(career = CompanionCareer.SEPARATIST)).isEmpty())
        assertTrue(problems(LifePath.COMMANDER, civilian.copy(career = CompanionCareer.SEPARATIST, meeting = MeetingKind.ENEMY)).isEmpty())
        val clone = start(LifePath.TROOPER)
        val friend = clone.relationships.first { it.from == clone.playerId }.to
        assertEquals(Rejection.NOT_ADULT, clone.copy(people = clone.people.map { if (it.id == friend) it.copy(locationId = clone.player.locationId) else it })
            .refuses(SocietyOrder.Interact(id(), clone.playerId, friend, Interaction.PARTNERSHIP)))
        val childhood = start(LifePath.CITIZEN, companion = civilian.copy(meeting = MeetingKind.CHILDHOOD))
        val bond = childhood.relationships.single { it.from == childhood.playerId && it.to == Encounters.companion }
        assertEquals(0, bond.affection)
        assertEquals(setOf(RelationshipType.ACQUAINTANCE), bond.types)
        val couple = start(LifePath.CITIZEN, companion = civilian.copy(meeting = MeetingKind.EXISTING))
        assertTrue(couple.relationships.any { it.to == Encounters.companion && RelationshipType.PARTNER in it.types })
        val alone = OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        assertTrue(alone.encounters.isEmpty())
        val other = alone.relationships.first { it.from == alone.playerId }.to
        assertEquals(Rejection.INVALID, alone.refuses(SocietyOrder.Interact(id(), alone.playerId, other, Interaction.PARTNERSHIP)))
    }

    @Test fun personalTravelTakesTimeAndBlocksLocalWork() {
        var w = start(LifePath.CITIZEN)
        val money = w.accounts.single { it.id == w.player.accountId }.balance.credits
        w = w.run(SocietyOrder.Travel(id(), w.playerId, EntityId("system.naboo")))
        assertTrue(w.travelling(w.playerId))
        assertEquals(money - 20, w.accounts.single { it.id == w.player.accountId }.balance.credits)
        assertEquals(Rejection.IN_TRANSIT, w.refuses(SocietyOrder.Travel(id(), w.playerId, EntityId("system.kuat"))))
        assertEquals("system.corellia", w.on(23).player.locationId.value)
        val there = w.on(24)
        assertEquals("system.naboo", there.player.locationId.value)
        assertTrue(there.journeys.isEmpty())
    }

    @Test fun simpleLivesWorkForWagesWithoutPromotion() {
        for (path in listOf(LifePath.TROOPER, LifePath.CITIZEN)) {
            val pilot = CampaignPilot(start(path)) { d, _ -> if (d.serial % 2 == 0L) DutyAction.DIRECT else DutyAction.CAREFUL }
            while (pilot.w.hour < 2160) pilot.play()
            pilot.check()
            println("$path ${pilot.w.hour} h · ${pilot.w.service.successes} von ${pilot.w.service.serial - 1} · ${pilot.log}")
            assertTrue(pilot.w.responsibilities(pilot.w.playerId).none { it.military })
            val review = ServiceReview.next(pilot.w)
            assertNotNull(review)
            assertNull("${review!!.reason}", review.reason)
            assertTrue(pilot.order(SocietyOrder.Review(pilot.id(), pilot.w.playerId, review.position.id)))
            assertTrue(pilot.w.responsibilities(pilot.w.playerId).none { it.military })
            pilot.play()
        }
    }

    @Test fun activeCareersAcrossSeedsHaveDifferentMissionsAndSetbacks() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER)) for (seed in listOf(OpeningScenario.SEED, 77_031L, 51_502L)) for (weak in listOf(false, true)) {
            var world = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander(), seed)
            if (weak) world = world.copy(people = world.people.map { if (it.id == world.playerId) it.copy(skills = CharacterSkills(Skill.entries.associateWith { 28 })) else it })
            val pilot = CampaignPilot(world, lead = seed == OpeningScenario.SEED) { d, w ->
                if (DutyDesk.score(w, d, DutyAction.DIRECT) >= 0) DutyAction.DIRECT else if (d.serial % 3 == 0L && DutyDesk.canLeadTeam(w, d)) DutyAction.TEACH else DutyAction.CAREFUL }
            while (pilot.w.hour < 2160) pilot.play()
            pilot.check()
            val results = pilot.log.filter { it.first().isDigit() }
            println("$path seed=$seed weak=$weak ${pilot.w.hour} h · ${pilot.w.service.successes}/${results.size} · Gefechte ${pilot.w.battleReports.size} · Boden ${pilot.w.groundReports.size} · Konto ${pilot.w.account.balance} · ${pilot.refusals}\n   ${pilot.log}")
            assertTrue(results.map { it.split(':')[1] }.distinct().size >= 4)
            assertTrue(pilot.w.account.balance.covers(Resources(0, 0, 0)))
        }
    }
}
