package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

class LivingGalaxyTest {
    private val first = EntityId("fleet.first")
    private val patrol = EntityId("fleet.patrol")
    private val kuat = EntityId("facility.kuat")
    private val corellia = EntityId("facility.corellia-yard")
    private val firstOrg = EntityId("org.first")
    private val deputy = EntityId("position.deputy")
    private val anaxes = EntityId("system.anaxes")
    private val candidate = EntityId("person.vey")

    private fun start(role: StartingRole = StartingRole.COMMANDER, rules: RuleProfile = RuleProfile()) =
        OpeningScenario.create(CommanderDraft("Lina Sol", EntityId("system.kuat"), 34, "sie/ihr", role = role, rules = rules))

    private fun id(name: String) = EntityId("cmd.$name")
    private fun applied(world: WorldState, command: Order) = (Simulation.dispatch(world, command) as OrderResult.Applied).world

    @Test
    fun fleetAndYardAuthorityFollowActualPostAndHierarchy() {
        val commander = start()
        val captain = commander.playerId
        assertTrue(commander.canCommand(captain, commander.fleet(first)))
        assertFalse(commander.canCommand(captain, commander.fleet(patrol)))
        assertTrue(commander.canCommission(captain, commander.yardsById.getValue(kuat)))
        assertFalse(commander.canCommission(captain, commander.yardsById.getValue(corellia)))
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY),
            Simulation.dispatch(commander, Order.Move(id("denied"), captain, patrol, anaxes)))
        val high = start(StartingRole.SUPREME)
        val repFaction = high.player.factionId
        assertTrue(high.fleets.filter { it.factionId == repFaction }.all { high.canCommand(high.playerId, it) })
        assertTrue(high.fleets.filter { it.factionId != repFaction }.none { high.canCommand(high.playerId, it) })
        assertTrue(high.shipyards.filter { it.factionId == repFaction }.all { high.canCommission(high.playerId, it) })
        assertTrue(high.shipyards.filter { it.factionId != repFaction }.none { high.canCommission(high.playerId, it) })
        val officer = start(StartingRole.OFFICER)
        assertTrue(officer.fleets.none { officer.canCommand(officer.playerId, it) })
        val vacant = commander.copy(appointments = commander.appointments.filterNot { it.personId == captain })
        assertEquals(commander.membershipsByPerson[captain], vacant.membershipsByPerson[captain])
        assertFalse(vacant.canCommand(captain, vacant.fleet(first)))
    }

    @Test
    fun separateYardOrdersBuildForTheRightOrganizations() {
        val world = start(StartingRole.ADMIRAL)
        val hull = EntityId("hull.pelta")
        val ordered = applied(applied(world, Order.Commission(id("a"), world.playerId, kuat, hull)),
            Order.Commission(id("b"), world.playerId, corellia, hull))
        val completed = Simulation.advance(ordered, 36, false).world
        assertEquals(2, completed.orders.size + completed.ships.size - world.ships.size)
        assertTrue(completed.orders.isEmpty())
        assertEquals(world.shipsByFleet.getValue(first).size + 1, completed.shipsByFleet.getValue(first).size)
        assertEquals(world.shipsByFleet.getValue(patrol).size + 1, completed.shipsByFleet.getValue(patrol).size)
    }

    @Test
    fun applicationPromotionAndDelegationHaveIndependentRequirements() {
        val start = start()
        val world = start.copy(people = start.people.map {
            if (it.id == candidate) it.copy(condition = it.condition.copy(experience = 0)) else it
        })
        val player = world.playerId
        val application = SocietyOrder.Apply(id("apply"), candidate, deputy)
        val appointment = SocietyOrder.Appoint(id("appoint"), player, candidate, deputy, endsHour = 216)
        assertEquals(OrderResult.Refused(Rejection.QUALIFICATIONS), Simulation.dispatch(world, application))
        val ready = world.copy(people = world.people.map {
            if (it.id == candidate) it.copy(condition = it.condition.copy(experience = 30)) else it
        })
        assertEquals(OrderResult.Refused(Rejection.APPLICATION_REQUIRED), Simulation.dispatch(ready, appointment))
        val applied = applied(ready, application)
        val appointed = applied(applied, appointment)
        assertTrue(appointed.chronicle.recent.any { it.kind == EventKind.PROMOTION && candidate in it.people })
        assertFalse(appointed.canCommand(candidate, appointed.fleet(first)))
        val grant = SocietyOrder.Grant(id("grant"), player, candidate, firstOrg, Permission.ISSUE_FLIGHT_ORDERS, 48)
        val delegated = applied(appointed, grant)
        assertTrue(delegated.canCommand(candidate, delegated.fleet(first)))
        assertFalse(delegated.canCommand(candidate, delegated.fleet(patrol)))
        val expired = Simulation.advance(delegated, 48, false).world
        assertFalse(expired.canCommand(candidate, expired.fleet(first)))
        assertTrue(expired.delegations.isEmpty())
        val resigned = applied(delegated, SocietyOrder.EndAppointment(id("resign"), candidate,
            delegated.appointmentsByPosition.getValue(deputy).id))
        assertFalse(resigned.canCommand(candidate, resigned.fleet(first)))
        assertEquals(OrderResult.Refused(Rejection.POSITION_OCCUPIED),
            Simulation.dispatch(appointed, appointment.copy(id = id("again"))))
    }

    @Test
    fun autonomousCareerUsesVacanciesAndSharedRules() {
        val world = start()
        val fixed = world.copy(people = world.people.map {
            if (it.id == candidate) it.copy(
                condition = it.condition.copy(experience = 30),
                goals = listOf(CharacterGoal(GoalKind.ADVANCE, 100)),
            ) else it
        })
        var fast = fixed
        repeat(20) { fast = Simulation.advance(fast, 72, false).world }
        var slow = fixed
        repeat(60) { slow = Simulation.advance(slow, 24, false).world }
        assertEquals(fast, slow)
        assertTrue(fast.chronicle.recent.any { it.kind == EventKind.APPLICATION && candidate in it.people })
        assertTrue(fast.chronicle.recent.any { it.kind == EventKind.APPOINTMENT })
        assertEquals(fast.appointments.size, fast.appointments.map { it.positionId }.distinct().size)
        val repFaction = world.player.factionId
        assertEquals(
            // Only the shields have charged in the meantime.
            // The independent commands build and fight with theirs, see LivingCommandsTest.
            world.ships.filter { world.fleet(it.fleetId).factionId == repFaction && world.autonomous(world.fleet(it.fleetId).organizationId) == null }.map { it.copy(systems = it.systems.copy(shields = 100)) },
            fast.ships.filter { fast.fleet(it.fleetId).factionId == repFaction && fast.autonomous(fast.fleet(it.fleetId).organizationId) == null },
        )
    }

    @Test
    fun contactsCanDeclineAndCooldownIsSharedAcrossBothDirections() {
        val world = start()
        val nervous = world.copy(people = world.people.map {
            if (it.id == candidate) it.copy(personality = it.personality.copy(empathy = 0), condition = it.condition.copy(stress = 100)) else it
        })
        val command = SocietyOrder.Interact(id("talk"), world.playerId, candidate, Interaction.TALK)
        val refused = applied(nervous, command)
        assertEquals(EventKind.CONFLICT, refused.chronicle.recent.last().kind)
        assertEquals(2, refused.relationships.size)
        assertTrue(refused.relationships.all { it.trust == 0 && it.types.isEmpty() })
        assertTrue(refused.peopleById.getValue(candidate).memories.last().impact < 0)
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), Simulation.dispatch(refused, command.copy(id = id("spam"))))
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), Simulation.dispatch(refused,
            SocietyOrder.Interact(id("reverse"), candidate, world.playerId, Interaction.TALK)))
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(refused, command))
    }

    @Test
    fun founderPaysOnceAndAnIndependentLeadershipMentionPersists() {
        val world = start(StartingRole.ADMIRAL)
        val founder = world.player
        val command = SocietyOrder.Found(id("found"), founder.id, "Sternenlogistik Sol")
        val founded = applied(world, command)
        val organization = founded.organizations.last()
        assertEquals(founder.id, organization.ownerPersonId)
        assertEquals(2_000, founded.accounts.single { it.id == founder.accountId }.balance.credits)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(founded, command))
        val candidateLocal = founded.copy(people = founded.people.map {
            if (it.id == candidate) it.copy(personality = it.personality.copy(empathy = 90)) else it
        })
        val admitted = applied(candidateLocal, SocietyOrder.Admit(id("admit"), founder.id, candidate, organization.id))
        val withPosition = applied(admitted, SocietyOrder.CreatePosition(id("newpost"), founder.id, organization.id, "Ko-Leitung", PositionKind.LEAD))
        val post = withPosition.positions.last()
        val applicant = applied(withPosition, SocietyOrder.Apply(id("bid"), candidate, post.id))
        val coLeads = applied(applicant, SocietyOrder.Appoint(id("colead"), founder.id, candidate, post.id))
        assertEquals(2, coLeads.positions.count { it.organizationId == organization.id && it.kind == PositionKind.LEAD })
        assertEquals(candidate, coLeads.appointmentsByPosition.getValue(post.id).personId)
        assertFalse(coLeads.canCommand(candidate, coLeads.fleet(first)))
    }

    @Test
    fun calendarHandlesYearTransitionAndBirthdaysAtAcceleratedSpeed() {
        val world = start()
        val birthday = GalacticCalendar.YEAR
        val near = world.copy(hour = birthday - 50, corridor = world.corridor.copy(status = CorridorStatus.DISRUPTED))
        val next = Simulation.advance(near, 100, false).world
        assertEquals(35, GalacticCalendar.age(next.player, next.hour))
        assertEquals(1, next.chronicle.recent.count { it.kind == EventKind.BIRTHDAY && world.playerId in it.people })
        assertEquals(GalacticCalendar.Date(1, 1, 1, 0), GalacticCalendar.date(birthday))
        assertEquals(12, GalacticCalendar.date(birthday - 1).month)
        assertEquals(31, GalacticCalendar.date(birthday - 1).day)
        assertEquals("0 NSY", GalacticCalendar.date(22 * GalacticCalendar.YEAR).eraYear)
        assertSame(next, Simulation.advance(next, 0, false).world)
    }

    @Test
    fun creativeResourcesAreExplicitAndSandboxReservesDoNotRelaxCareerRules() {
        val hull = EntityId("hull.venator")
        val career = start()
        assertTrue(Rules.commission(career, career.playerId, kuat, hull) is Quote.Blocked)
        val sandbox = start(rules = RuleProfile(GameMode.SANDBOX, reserveBudget = true))
        assertEquals(24_000, sandbox.account.balance.credits)
        assertFalse(sandbox.rules.freeAppointments)
        val creative = start(rules = RuleProfile(GameMode.CREATIVE, freeAppointments = true, unlimitedResources = true))
        val built = applied(creative, Order.Commission(id("free"), creative.playerId, kuat, hull))
        assertEquals(creative.account.balance, built.account.balance)
        val edit = SocietyOrder.EditPerson(id("edit"), creative.playerId, candidate, "Ilyra Sol", "sie/ihr", "")
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(career, edit))
        assertEquals("Ilyra Sol", applied(built, edit).peopleById.getValue(candidate).name)
        assertEquals("Ilyra Vey", career.peopleById.getValue(candidate).name)
        assertEquals(Resources(0, 0, 0), built.orders.single().paid)
        assertThrows(IllegalArgumentException::class.java) {
            start(rules = RuleProfile(GameMode.CAREER, freeAppointments = true))
        }
    }
}
