package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class ServicePostingTest {
    private var counter = 0
    private fun id() = EntityId("cmd.post-${++counter}")
    private val mira = Encounters.companion
    private val regiment = EntityId("gar.expedition-1")
    private val first = EntityId("fleet.first")

    private fun draft(path: LifePath, companion: CompanionDraft) = path.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = companion.copy(name = "Mira Vale"))
    private fun start(path: LifePath, companion: CompanionDraft): WorldState {
        val draft = draft(path, companion)
        assertEquals(emptyList<String>(), Encounters.problems(draft))
        return OpeningScenario.create(draft.commander()).also(SaveCodec::validate)
    }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) {
        is OrderResult.Applied -> r.world.also(SaveCodec::validate)
        else -> throw AssertionError("$order -> $r")
    }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.on(hours: Int): WorldState { var w = this; val end = hour + hours
        while (w.hour < end) w = Simulation.advance(w, minOf(100, end - w.hour).toInt(), false).world
        SaveCodec.validate(w); return w }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private val commander = CompanionDraft(age = 27, career = CompanionCareer.GAR, rank = "rank.army.commander", posting = ServicePosting.FORMATION, meeting = MeetingKind.PROFESSIONAL)

    @Test fun garCommanderLeadsTheGeneralsRegiment() {
        val alone = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val w = start(LifePath.JEDI_GENERAL, commander)
        assertEquals(alone.ships, w.ships)
        assertEquals(alone.groundFormations, w.groundFormations.map { it.copy(commanderId = if (it.id == regiment) null else it.commanderId) })
        assertEquals(alone.account, w.account)
        assertEquals(mira, w.formationsById.getValue(regiment).commanderId)
        assertEquals(JointCommand.fieldCommander, ServicePosts.current(w, mira)!!.id)
        assertEquals("Commander", ServicePosts.rank(w, mira)!!.name)
        assertFalse(w.peopleById.getValue(mira).isClone)
        // Her rights come from the post: this regiment, nothing else.
        assertTrue(w.canCommandGround(mira, w.formationsById.getValue(regiment)))
        assertFalse(w.canCommandGround(mira, w.formationsById.getValue(EntityId("gar.legion-1"))))
        assertFalse(w.canCommand(mira, w.fleet(first)))
        assertEquals(Rejection.AUTHORITY, w.refuses(Order.Commission(id(), mira, EntityId("facility.kuat"), EntityId("hull.arquitens"))))
        assertTrue(w.canCommandGround(w.playerId, w.formationsById.getValue(regiment)))
        // Known from service, no more than that.
        assertTrue(w.unmet.isEmpty())
        val bond = w.relationships.single { it.from == w.playerId && it.to == mira }
        assertEquals(0, bond.affection)
        assertFalse(RelationshipType.PARTNER in bond.types)
        assertEquals(1, w.people.count { it.id == mira })
        assertEquals(w, w.reload())

        // A joint operation: she embarks with the troops and arrives with them.
        var op = w.run(SocietyOrder.Board(id(), w.playerId, first)).run(MilitaryOrder.EmbarkFormation(id(), w.playerId, regiment, first))
            .run(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.PATROL, EntityId("system.anaxes")))
        assertTrue(PostingDesk.check(op, op.playerId, mira, ServicePosting.INDEPENDENT) is PostingDesk.Answer.Blocked)
        op = op.reload().on(30)
        assertEquals("system.anaxes", op.peopleById.getValue(mira).locationId.value)
        assertTrue(op.together(op.playerId, mira))

        // Released: the regiment stays, her rights end, rank and acquaintance remain.
        val free = w.run(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.INDEPENDENT))
        assertNull(free.formationsById.getValue(regiment).commanderId)
        assertFalse(free.canCommandGround(mira, free.formationsById.getValue(regiment)))
        assertEquals("Commander", ServicePosts.rank(free, mira)!!.name)
        assertEquals(w.relationships, free.relationships)
        val office = w.appointments.single { it.personId == mira }
        assertNull(w.run(SocietyOrder.EndAppointment(id(), w.playerId, office.id)).formationsById.getValue(regiment).commanderId)
        // The general leaves. The commander was appointed, not favoured: she keeps her regiment.
        val general = w.appointments.single { it.positionId == JointCommand.general }
        val without = w.run(SocietyOrder.EndAppointment(id(), w.playerId, general.id))
        assertTrue(without.canCommandGround(mira, without.formationsById.getValue(regiment)))
        assertEquals(Rejection.QUALIFICATIONS, without.refuses(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.INDEPENDENT)))
    }

    @Test fun samePairMayMeetOnlyAtTheBriefing() {
        val w = start(LifePath.JEDI_GENERAL, commander.copy(meeting = MeetingKind.BRIEFING))
        assertEquals(setOf(mira), w.unmet)
        assertTrue("in the service file", w.hidden.isEmpty())
        assertTrue(w.relationships.none { it.to == mira })
        assertEquals(Rejection.RELATIONSHIP_REQUIRED, w.refuses(SocietyOrder.Interact(id(), w.playerId, mira, Interaction.TALK)))
        val open = w.on(2)
        val encounter = checkNotNull(EncounterDesk.open(open))
        val met = open.run(SocietyOrder.Meet(id(), w.playerId, encounter.id, MeetingAnswer.OPEN)).reload()
        assertTrue(met.unmet.isEmpty())
        assertTrue(met.relationships.none { RelationshipType.PARTNER in it.types })
        assertTrue(met.canCommandGround(mira, met.formationsById.getValue(regiment)))
    }

    @Test fun deputyRunsRoutineJobsInsideTheirMandate() {
        val w = start(LifePath.JEDI_GENERAL, commander.copy(posting = ServicePosting.DEPUTY))
        assertTrue(w.canCommand(mira, w.fleet(first)))
        assertFalse(w.canCommand(mira, w.fleet(EntityId("fleet.patrol"))))
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(SocietyOrder.Post(id(), mira, EntityId("person.oss"), ServicePosting.SUBORDINATE)))
        assertFalse(w.hasAuthority(mira, JointCommand.organization, Permission.APPOINT))
        val low = w.copy(ships = w.ships.map { if (it.fleetId == first) it.copy(systems = it.systems.copy(supply = 40)) else it })
        val job = SocietyOrder.Assign(id(), w.playerId, mira, first, RoutineKind.SUPPLY, RoutineDesk.limits[1], 5)
        assertEquals(RoutineStatus.DONE, low.run(job).reload().on(24).standingOrders.single().status)
        val dismissed = low.run(job).run(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.INDEPENDENT))
        assertFalse(dismissed.canCommand(mira, dismissed.fleet(first)))
        assertEquals(RoutineStatus.INVALID, dismissed.on(24).standingOrders.single().status)
        assertTrue(dismissed.positions.none { it.id.value.startsWith(ServicePosts.PREFIX) })
        assertTrue(w.peopleById.getValue(mira).aboard == first)
    }

    @Test fun navyCaptainTakesOverAnExistingShip() {
        val navy = CompanionDraft(age = 30, career = CompanionCareer.NAVY, rank = "rank.navy.captain", posting = ServicePosting.SHIP, meeting = MeetingKind.FRIENDS)
        val w = start(LifePath.COMMANDER, navy)
        assertEquals(4, w.withoutCommands().ships.count { w.fleet(it.fleetId).factionId == w.player.factionId })
        assertEquals(mira, w.ships.single { it.id.value == "ship.meridian" }.commanderId)
        assertEquals(1, w.ships.count { it.commanderId == mira })
        val mere = w.appointments.single { it.personId.value == "person.mere" }
        assertEquals("position.operations", mere.positionId!!.value)
        assertTrue(w.ships.none { it.commanderId?.value == "person.mere" })
        assertFalse(w.canCommand(mira, w.fleet(first)))
        val arrived = w.run(Order.Move(id(), w.playerId, first, EntityId("system.anaxes"))).on(24)
        assertEquals("system.anaxes", arrived.peopleById.getValue(mira).locationId.value)
        // Later, with every ship in good hands, nobody is pushed out.
        val sen = w.run(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.INDEPENDENT)).run(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.SHIP))
        assertEquals(mira, sen.ships.single { it.id.value == "ship.meridian" }.commanderId)
        assertTrue(PostingDesk.check(sen, sen.playerId, EntityId("person.mere"), ServicePosting.SHIP) is PostingDesk.Answer.Blocked)
        // Ship lost: the post ends with it.
        val lost = w.copy(ships = w.ships.filterNot { it.id.value == "ship.meridian" }, squadrons = w.squadrons).on(1)
        assertNull(ServicePosts.current(lost, mira))
    }

    @Test fun wishWaitsForARealCommand() {
        val w = start(LifePath.PADAWAN, commander.copy(meeting = MeetingKind.PROFESSIONAL))
        assertEquals(PostingWish(mira, ServicePosting.FORMATION), w.wish)
        assertNull(ServicePosts.current(w, mira))
        assertTrue(w.groundFormations.none { it.commanderId == mira })
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(SocietyOrder.Post(id(), w.playerId, mira, ServicePosting.FORMATION)))
        assertTrue(w.responsibilities(w.playerId).none { it.military })
        // Appointed later. Even then it takes an order, and she has to travel from Kamino.
        val general = JointCommand.commission(w.copy(memberships = w.memberships), w.playerId, JointCommand.general, EntityId("office.test"), EntityId("membership.test"))
        assertNull(ServicePosts.current(general.on(48), mira))
        val here = general.copy(people = general.people.map { if (it.id == mira) it.copy(locationId = EntityId("system.kamino")) else it }, journeys = emptyList())
        val ready = PostingDesk.check(here, here.playerId, mira, ServicePosting.FORMATION) as PostingDesk.Answer.Ready
        assertTrue(ready.travel > 0)
        val ordered = here.run(SocietyOrder.Post(id(), here.playerId, mira, ServicePosting.FORMATION)).reload()
        assertTrue(ordered.travelling(mira))
        assertNull(ServicePosts.current(ordered, mira))
        val there = ordered.on(ready.travel + 1)
        assertEquals(mira, there.formationsById.getValue(regiment).commanderId)
        assertNull(there.wish)
        assertEquals(1, there.appointments.count { it.personId == mira })
        assertEquals(here.groundFormations.sumOf { it.totalElements }, there.groundFormations.filter { f -> here.formationsById.containsKey(f.id) }.sumOf { it.totalElements })
    }

    @Test fun ownCompanyIsDetachedNotCreated() {
        val alone = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val w = start(LifePath.JEDI_GENERAL, commander.copy(posting = ServicePosting.OWN_FORCE))
        assertEquals(alone.groundFormations.sumOf { it.totalElements }, w.groundFormations.sumOf { it.totalElements })
        val company = w.groundFormations.single { it.commanderId == mira }
        assertTrue(w.canCommandGround(mira, company))
        assertFalse(w.canCommandGround(w.playerId, company))
    }

    @Test fun formAndCampaignAgreeOnEveryCombination() {
        var placed = 0; var later = 0; var refused = 0
        for (path in LifePath.entries) for (career in CompanionCareer.entries) for (grade in career.grades) for (posting in ServicePosting.entries) {
            val draft = draft(path, CompanionDraft(age = 34.coerceAtMost(grade.oldest), career = career, rank = grade.rank, posting = posting,
                meeting = if (career.faction == path.draft().startFile().factionId.value) MeetingKind.CHANCE else if (career == CompanionCareer.SEPARATIST && path != LifePath.TRANSIT) MeetingKind.ENEMY else MeetingKind.CHANCE))
            val label = "$path $career ${grade.label} $posting"
            val answer = Encounters.posting(draft, posting)
            if (answer is Encounters.Availability.No) {
                refused++
                assertTrue(label, Encounters.problems(draft).isNotEmpty())
                continue
            }
            if (Encounters.problems(draft).isNotEmpty()) continue
            val w = OpeningScenario.create(draft.commander())
            if (answer is Encounters.Availability.Later) { later++; assertNotNull(label, w.wish); assertNull(label, ServicePosts.current(w, mira)) }
            else if (posting != ServicePosting.INDEPENDENT) { placed++; assertNotNull(label, ServicePosts.current(w, mira)); assertNull(label, w.wish) }
            // Never a second holder, never a pushed out officer.
            assertEquals(label, w.appointments.size, w.appointments.distinctBy { it.personId to it.positionId }.size)
            assertTrue(label, w.appointments.filter { w.positionsById.getValue(it.positionId!!).kind == PositionKind.LEAD }.none { it.personId == mira })
            if (placed % 5 == 0) SaveCodec.validate(w)
        }
        println("POSTING placed=$placed later=$later refused=$refused")
        assertTrue(placed > 30 && later > 20 && refused > 100)
    }

    @Test fun hostileOfficersAndYoungRanksAreExplained() {
        assertTrue(Encounters.problems(draft(LifePath.JEDI_GENERAL, commander.copy(career = CompanionCareer.SEPARATIST, rank = "rank.navy.captain", posting = ServicePosting.DEPUTY, meeting = MeetingKind.ENEMY))).any { "Seitenwechsel" in it })
        // V0.4.3.1: companion ages >= 16 allowed in Career; romantic EXISTING requires both >= 18 (youth protection)
        assertTrue(Encounters.problems(draft(LifePath.JEDI_GENERAL, commander.copy(age = 19))).isEmpty())
        assertTrue(Encounters.problems(draft(LifePath.JEDI_GENERAL, commander.copy(age = 19)).copy(mode = GameMode.SANDBOX, rules = RuleProfile(GameMode.SANDBOX))).isEmpty())
        assertTrue(Encounters.problems(draft(LifePath.JEDI_GENERAL, commander.copy(age = 17, meeting = MeetingKind.EXISTING))).any { "18 Jahre" in it })
        assertTrue(Encounters.problems(draft(LifePath.JEDI_GENERAL, commander.copy(age = 18, meeting = MeetingKind.EXISTING))).isEmpty())
        assertTrue(Encounters.problems(draft(LifePath.CITIZEN, CompanionDraft(career = CompanionCareer.CIVIL, posting = ServicePosting.DEPUTY))).isNotEmpty())
        assertTrue(Encounters.problems(draft(LifePath.CITIZEN, CompanionDraft(career = CompanionCareer.CIVIL, posting = ServicePosting.SAME_UNIT))).isEmpty())
    }
}
