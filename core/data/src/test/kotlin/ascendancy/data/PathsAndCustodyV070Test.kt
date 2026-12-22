package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The first weeks: a lesson that works and one that does not, a trial, a real shortage, an assessment. And a prisoner who is nobody's staff. */
class PathsAndCustodyV070Test {
    private var sequence = 0
    private fun id() = EntityId("cmd.path-${++sequence}")
    private val she = Encounters.companion

    private fun start(path: LifePath, role: CompanionRole): WorldState {
        val draft = CompanionRoles.choose(path.draft().copy(name = "Ari Sol"), role).let { it.copy(companion = it.companion.copy(name = "Lina Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        assertEquals("$path / $role", emptyList<String>(), Encounters.problems(draft)); assertEquals(role, CompanionRoles.of(draft))
        return OpeningScenario.create(draft.commander()).also(SaveCodec::validate)
    }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private fun WorldState.on(hours: Int): WorldState { var w = this; var left = hours; while (left > 0) { val step = minOf(left, 96); w = Simulation.advance(w, step, false).world; left -= step }; return w.also(SaveCodec::validate) }
    /** Runs to exactly this hour, however often something stops the clock. */
    private fun WorldState.to(hour: Long): WorldState { var w = this; while (w.hour < hour) w = Simulation.advance(w, (hour - w.hour).coerceAtMost(96).toInt(), false).world; return w.also(SaveCodec::validate) }
    private fun WorldState.person(change: (Person) -> Person) = copy(people = people.map { if (it.id == she) change(it) else it })
    private fun WorldState.able(value: Int, stress: Int = 5, morale: Int = 85) = person { it.copy(skills = CharacterSkills(Skill.entries.associateWith { value }), condition = it.condition.copy(stress = stress, morale = morale)) }
    private fun WorldState.duty(kind: ServiceDateKind, focus: MentoringFocus? = null): WorldState {
        val hour = checkNotNull(ServiceDesk.slot(this, she, kind, hour + 1)) { "kein Termin für $kind: ${ServiceDesk.check(this, she, kind, hour + 1)}" }
        val planned = run(ServiceOrder.Plan(id(), playerId, she, kind, hour, focus))
        return planned.to(planned.servicePlan.open.last().end)
    }
    private val WorldState.last get() = servicePlan.dates.last { it.personId == she }
    private val WorldState.path get() = checkNotNull(PathDesk.of(this, she))

    @Test fun aLessonSucceedsWithProgressAndFailsWithoutAnyByTheSameRules() {
        val first = start(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)
        fun plan(w: WorldState) = w.mentorRelationships.single().plan
        val good = first.able(85).duty(ServiceDateKind.LESSON, MentoringFocus.TACTICS)
        assertEquals(ServiceDateState.SUCCESS, good.last.state)
        assertEquals(1, plan(good).first { it.focus == MentoringFocus.TACTICS }.completedSessions)
        assertTrue(good.peopleById.getValue(she).skills[Skill.TACTICS] >= 85)
        assertTrue(good.last.report!!, "1 von" in good.last.report!!)
        assertEquals("ein Eintrag je Lektion", 1, good.mentoringLog.size)

        val bad = first.able(8, stress = 80, morale = 20).duty(ServiceDateKind.LESSON, MentoringFocus.TACTICS)
        assertEquals(ServiceDateState.FAILURE, bad.last.state)
        assertEquals(0, plan(bad).sumOf { it.completedSessions }); assertTrue(bad.mentoringLog.isEmpty())
        assertTrue(bad.last.report!!, "wiederholt" in bad.last.report!!)
        assertTrue("Misserfolg kostet Kraft", bad.peopleById.getValue(she).condition.stress > 80 - 8)
        // Nothing is decided anew by loading.
        val planned = first.able(85).run(ServiceOrder.Plan(id(), first.playerId, she, ServiceDateKind.LESSON, 1, MentoringFocus.TACTICS))
        assertEquals(planned.on(3).last, planned.reload().on(3).last)
    }

    @Test fun theApprenticeGoesFromLessonsOverTheTrialToTheAssessment() {
        var w = start(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN).able(80)
        assertNull("der erste Tag kommt zuerst", PathDesk.of(w, she))
        w = w.run(ServiceOrder.CloseDay(id(), w.playerId))
        assertEquals(PathStep.LESSONS, w.path.step)
        assertEquals("eine Prüfung gibt es erst nach den Lektionen", Rejection.QUALIFICATIONS, ServiceDesk.allowed(w, she, ServiceDateKind.TRIAL))
        w = w.duty(ServiceDateKind.LESSON); assertEquals(PathStep.LESSONS, w.path.step)
        w = w.duty(ServiceDateKind.LESSON); assertEquals(PathStep.TRIAL, w.path.step)
        assertTrue("sie bittet selbst darum", w.chats.first { it.id == Chats.direct(she) }.messages.last().let { it.author == she && "Prüfung" in it.text })
        // A failed trial leaves everything as it is and can be repeated.
        val failed = w.able(5, stress = 80, morale = 10).duty(ServiceDateKind.TRIAL)
        assertEquals(ServiceDateState.FAILURE, failed.last.state); assertEquals(PathStep.TRIAL, failed.path.step)
        w = failed.able(85).to(failed.hour + 24).duty(ServiceDateKind.TRIAL)
        assertEquals(ServiceDateState.SUCCESS, w.last.state); assertEquals(PathStep.ASSESSMENT, w.path.step)
        w = w.reload()
        val before = w.membershipsByPerson.getValue(she).first { it.organizationId.value == "org.jedi" }.assessment
        val order = ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.RECOMMEND)
        w = w.run(order)
        assertEquals(PathStep.DONE, w.path.step); assertEquals(1, w.path.completed)
        assertEquals(before + 8, w.membershipsByPerson.getValue(she).first { it.organizationId.value == "org.jedi" }.assessment)
        assertEquals("nur einmal", OrderResult.AlreadyApplied, Simulation.dispatch(w, order))
        assertEquals(Rejection.INVALID, w.refuses(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.PRAISE)))
        assertEquals("Abstand", Rejection.COOLDOWN, w.refuses(ServiceOrder.BeginPath(id(), w.playerId, she)))
        assertTrue("drei verschiedene Spieltage", w.servicePlan.dates.filter { it.personId == she }.map { it.hour / 24 }.distinct().size >= 3)
        assertEquals(PathStep.LESSONS, w.to(w.hour + 72).run(ServiceOrder.BeginPath(id(), w.playerId, she)).path.step)
    }

    @Test fun theOfficerFindsARealShortageAndEarnsTheOwnTask() {
        var w = start(LifePath.JEDI_GENERAL, CompanionRole.COMMANDER).able(80)
        w = w.run(ServiceOrder.CloseDay(id(), w.playerId))
        assertEquals(PathKind.OFFICER, w.path.kind)
        val fleet = StaffDesk.fleets(w).first { w.canCommand(she, it) }
        w = w.copy(ships = w.ships.map { if (it.fleetId == fleet.id) it.copy(systems = it.systems.copy(supply = 62)) else it }, account = w.account.copy(balance = w.account.balance + Resources(0, 0, 3_000)))
        w = w.duty(ServiceDateKind.INSPECTION)
        assertEquals(PathStep.SHORTAGE, w.path.step)
        assertTrue(PathDesk.shortages(w, she).first().startsWith(fleet.name))
        val told = w.chats.first { it.id == Chats.direct(she) }.messages.last { it.author == she }.text
        assertTrue(told, "% Vorrat" in told)
        assertEquals("ohne Abhilfe geht es nicht weiter", PathStep.SHORTAGE, w.on(6).path.step)
        for (ship in w.shipsByFleet.getValue(fleet.id).filter { it.stock < 80 }) w = w.run(Maintain(id(), w.playerId, ship.id, null))
        w = w.on(1); assertEquals("${PathDesk.shortages(w, she)}", PathStep.TASK, w.path.step)
        val target = StaffDesk.targets(w, fleet, StaffTaskKind.PATROL).first { s -> StaffDesk.check(w, StaffOrder.Assign(EntityId("cmd.look"), w.playerId, StaffTaskKind.PATROL, fleet.id, s.id, she, StaffApproach.SWIFT)) == null }
        w = w.run(StaffOrder.Assign(id(), w.playerId, StaffTaskKind.PATROL, fleet.id, target.id, she, StaffApproach.SWIFT))
        repeat(24 * 20) { if (w.staffTasks.last().phase != StaffPhase.DEBRIEF) w = Simulation.advance(w, 1, false).world }
        assertEquals("erst die Nachbesprechung schließt den Schritt", PathStep.TASK, w.path.step)
        w = w.run(StaffOrder.Debrief(id(), w.playerId, w.staffTasks.last().id, StaffFollowUp.PRAISE)).on(1)
        assertEquals(PathStep.ASSESSMENT, w.path.step)
        assertEquals(StaffOutcome.SUCCESS, w.staffTasks.last().report!!.outcome)
        w = w.run(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.RECOMMEND))
        assertEquals(1, w.path.completed)
    }

    @Test fun anAssessmentCannotClaimMoreThanTheResult() {
        var w = start(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }
        val half = ServiceDate(EntityId("servicedate.run.${w.nextId - 1}"), ServiceDateKind.TRIAL, she, 0, w.player.locationId, state = ServiceDateState.PARTIAL, report = "Mit Hilfe")
        w = w.copy(servicePlan = w.servicePlan.copy(dates = listOf(half), paths = listOf(w.path.copy(step = PathStep.ASSESSMENT))))
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.RECOMMEND)))
        assertEquals(0, w.run(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.REPEAT)).path.completed)
    }

    /** The fleet captain, the sector and the supreme command, and a clone officer: rank, post and rights belong together. */
    @Test fun navyAndArmyStartWithMatchingRankPostAndRights() {
        for (path in listOf(LifePath.COMMANDER, LifePath.SECTOR, LifePath.SUPREME, LifePath.JEDI_GENERAL)) {
            val w = start(path, CompanionRole.COMMANDER)
            val rank = w.ranksById.getValue(checkNotNull(w.membershipsByPerson.getValue(she).first().rankId))
            assertEquals("$path", if (path == LifePath.JEDI_GENERAL) ServiceTrack.ARMY else ServiceTrack.NAVY, rank.track)
            val record = w.officialAssignments.single(); val post = checkNotNull(ServicePosts.current(w, she))
            assertEquals("$path", PositionKind.DEPUTY, post.kind); assertEquals(w.playerId, record.superiorId)
            assertTrue("$path: Vorgesetzte stehen im Rang nicht unter ihr", w.membershipsByPerson.getValue(w.playerId).mapNotNull { w.ranksById[it.rankId] }.filter { it.track == rank.track }.all { it.level >= rank.level })
            assertTrue("$path", StaffDesk.officers(w).any { it.id == she })
            assertTrue("$path", w.together(w.playerId, she))
            println("MESSWERT | START | $path | ${rank.name} · ${post.name} · ${record.assigningInstitution}")
        }
        // Nobody without a command gets a prisoner, a student or a deputy.
        for (path in listOf(LifePath.TROOPER, LifePath.CITIZEN, LifePath.CIS)) assertTrue("$path", CompanionRoles.fit(path.draft(), CompanionRole.CAPTIVE) is CompanionRoles.Fit.No)
    }

    @Test fun aPrisonerIsHeldByTheRulesAndNeverServesOrLoves() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER, LifePath.SECTOR)) {
            var w = start(path, CompanionRole.CAPTIVE)
            val record = w.custody.single { it.personId == she }
            assertEquals(w.playerId, record.keeperId); assertEquals(w.player.locationId, record.systemId)
            assertTrue(w.officialAssignments.isEmpty()); assertNull(w.servicePlan.firstDay); assertNull(ServicePosts.current(w, she))
            assertFalse(w.together(w.playerId, she)); assertTrue(ServiceDesk.partners(w).none { it.id == she }); assertTrue(StaffDesk.staff(w).none { it.id == she }); assertNull(PathDesk.kind(w, she))
            assertTrue(w.relationships.filter { she in setOf(it.from, it.to) }.all { it.affection == 0 && it.types == setOf(RelationshipType.ACQUAINTANCE) })
            for (act in Interaction.entries) assertNotNull("$path $act", w.refuses(SocietyOrder.Interact(id(), w.playerId, she, act)))
            assertFalse(ChatDesk.reachable(w, she))
            assertTrue(w.ships.none { it.commanderId == she })

            val talk = SocietyOrder.Interview(id(), w.playerId, record.id)
            val talked = w.run(talk)
            assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(talked, talk))
            assertEquals(Rejection.COOLDOWN, talked.refuses(SocietyOrder.Interview(id(), w.playerId, record.id)))
            assertTrue(talked.relationships.first { it.from == she && it.to == w.playerId }.let { it.respect > w.relationships.first { r -> r.from == she && r.to == w.playerId }.respect && it.affection == 0 })

            // Three days on the way, then in another place under another officer.
            val goal = CustodyDesk.destinations(talked, record).first()
            var moved = talked.run(SocietyOrder.Relocate(id(), w.playerId, record.id, goal.id))
            assertEquals(CustodyStatus.TRANSFER, moved.custody.single { it.personId == she }.status)
            assertEquals("unterwegs ändert niemand den Befehl", Rejection.INVALID, moved.refuses(SocietyOrder.Free(id(), w.playerId, record.id)))
            moved = moved.reload().to(moved.hour + 96)
            assertEquals(goal.id, moved.custody.single { it.personId == she }.systemId); assertEquals(goal.id, moved.peopleById.getValue(she).locationId)
            assertEquals(Rejection.NOT_PRESENT, moved.refuses(SocietyOrder.Interview(id(), w.playerId, record.id)))

            w = w.run(SocietyOrder.Free(id(), w.playerId, record.id)).to(w.hour + 96)
            assertEquals(CustodyStatus.RELEASED, w.custody.single { it.personId == she }.status)
            assertEquals("faction.cis", w.system(w.peopleById.getValue(she).locationId).controllerId.value)
        }
    }

    /** Weeks without anybody touching the plan: nothing hangs, nothing piles up, nothing is told twice. */
    @Test fun sevenThirtyAndNinetyDaysKeepPlanPathsAndMessagesInOrder() {
        for (role in listOf(CompanionRole.PADAWAN, CompanionRole.COMMANDER, CompanionRole.CAPTIVE)) {
            var w = start(LifePath.JEDI_GENERAL, role)
            for (days in listOf(7, 30, 90)) {
                w = w.to(days * 24L)
                assertTrue(w.servicePlan.open.size <= ServicePlan.OPEN); assertTrue(w.servicePlan.open.all { it.end > w.hour })
                w.servicePlan.firstDay?.let { assertEquals(FirstDayStep.CLOSED, it.step) }
                val chat = w.chats.find { it.id == Chats.direct(she) }?.messages.orEmpty().filter { it.author == she }
                assertEquals("$role $days: dieselbe Nachricht zweimal hintereinander", 0, chat.zipWithNext().count { (a, b) -> a.text == b.text })
                assertTrue("$role $days: ${chat.size}", chat.size <= days * 2)
                assertEquals(w, w.reload())
                println("MESSWERT | $days TAGE | $role | Nachrichten ${chat.size} | Dienste ${w.servicePlan.dates.size} | Weg ${PathDesk.of(w, she)?.step} | ${SaveCodec.encode(w).size} Bytes")
            }
        }
    }

    /** A second goal needs its own proof. A trial from an earlier goal never counts, whatever else has fallen out of the plan. */
    @Test fun anOldTrialNeverCarriesANewRecommendation() {
        var w = start(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }
        fun trial(n: Long, hour: Long, state: ServiceDateState) = ServiceDate(EntityId("servicedate.run.$n"), ServiceDateKind.TRIAL, she, hour, w.player.locationId, state = state, report = "x")
        w = w.on(400)
        val old = trial(w.nextId - 2, 40, ServiceDateState.SUCCESS)
        val second = w.path.copy(step = PathStep.ASSESSMENT, startHour = 200, stepHour = 390, completed = 1)
        val only = w.copy(servicePlan = w.servicePlan.copy(dates = listOf(old), paths = listOf(second)))
        assertFalse("die Prüfung von Stunde 40 gehört zum ersten Ziel", PathDesk.recommendable(only, only.path))
        assertEquals(Rejection.QUALIFICATIONS, only.refuses(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.RECOMMEND)))
        val failed = only.copy(servicePlan = only.servicePlan.copy(dates = listOf(old, trial(w.nextId - 1, 380, ServiceDateState.PARTIAL))))
        assertFalse(PathDesk.recommendable(failed, failed.path))
        val passed = only.copy(servicePlan = only.servicePlan.copy(dates = listOf(old, trial(w.nextId - 1, 380, ServiceDateState.SUCCESS))))
        assertTrue("die aktuelle Prüfung zählt", PathDesk.recommendable(passed, passed.path))
        val before = w.peopleById.getValue(she).let { p -> w.membershipsByPerson.getValue(p.id).map { it.rankId } }
        val praised = passed.run(ServiceOrder.Assess(id(), w.playerId, she, PathVerdict.RECOMMEND))
        assertEquals("eine Empfehlung ist keine Beförderung", before, praised.membershipsByPerson.getValue(she).map { it.rankId })
    }

    /** Up, sideways, another career and down are told apart, and a lower post is never offered as progress. */
    @Test fun aFreePostSaysWhatItMeansForTheCareer() {
        for (path in listOf(LifePath.COMMANDER, LifePath.JEDI_GENERAL, LifePath.GAR, LifePath.CITIZEN)) {
            val w = start(path, CompanionRole.FRIEND); val ways = CareerMoves.ways(w)
            println("MESSWERT | LAUFBAHN | $path | ${ways.map { "${it.move.label}: ${it.post.name} (${it.rank?.name})" }}")
            val order = ways.map { it.move.ordinal }; assertEquals(order.sorted(), order)
            if (ways.any { it.move != PostMove.DOWN }) assertTrue(ways.none { it.move == PostMove.DOWN })
        }
        val captain = start(LifePath.COMMANDER, CompanionRole.FRIEND)
        val watch = captain.positions.first { it.name.startsWith("Wachoffizier") && captain.organizationsById[it.organizationId]?.factionId == captain.player.factionId }
        assertEquals("Wachoffizier ist für einen Flottenkapitän kein Aufstieg", PostMove.DOWN, CareerMoves.move(captain, captain.playerId, watch))
    }
}
