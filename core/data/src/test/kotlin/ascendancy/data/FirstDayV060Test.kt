package ascendancy.data

import ascendancy.model.*
import ascendancy.model.assignment.AssignmentStatus
import ascendancy.model.assignment.statusIn
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** From the role card to the review of the first day, through the same functions the form and the pages use. No draft is prepared by hand. */
class FirstDayV060Test {
    private var sequence = 0
    private fun id() = EntityId("cmd.first-${++sequence}")
    private val lina = Encounters.companion

    private fun draft(path: LifePath, role: CompanionRole, change: (OriginDraft) -> OriginDraft = { it }) = change(CompanionRoles.choose(path.draft().copy(name = "Ari Sol"), role)
        .let { it.copy(companion = it.companion.copy(name = "Lina Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) })
    private fun start(draft: OriginDraft): WorldState {
        assertEquals(emptyList<String>(), Encounters.problems(draft))
        return OpeningScenario.create(draft.commander()).also(SaveCodec::validate)
    }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) {
        is OrderResult.Applied -> r.world.also(SaveCodec::validate)
        else -> throw AssertionError("$order -> $r")
    }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private fun WorldState.on(hours: Int): WorldState = Simulation.advance(this, hours, false).world.also(SaveCodec::validate)
    private fun WorldState.plan(kind: ServiceDateKind, hour: Long = this.hour + 1, focus: MentoringFocus? = null) = run(ServiceOrder.Plan(id(), playerId, lina, kind, hour, focus))

    @Test fun everyCardThatFitsStartsACampaignAndKeepsItsPromise() {
        for (path in LifePath.entries) for (role in CompanionRole.entries) {
            val chosen = draft(path, role)
            val name = "${path.name} / $role"
            when (CompanionRoles.fit(path.draft(), role)) {
                CompanionRoles.Fit.Yes -> {
                    assertEquals(name, emptyList<String>(), Encounters.problems(chosen))
                    assertEquals(name, role, CompanionRoles.of(chosen))
                    val world = start(chosen)
                    assertEquals(name, role.official, world.officialAssignments.isNotEmpty())
                    assertEquals(name, role.official, chosen.companion.directAssignDayOne)
                    if (role.official) {
                        assertEquals(name, FirstDayStep.NOTICE, world.servicePlan.firstDay?.step)
                        assertTrue(name, world.together(world.playerId, lina))
                        assertNotNull(name, ServicePosts.current(world, lina))
                        assertNull(name, world.wish)
                    } else assertNull(name, world.servicePlan.firstDay)
                }
                is CompanionRoles.Fit.Later -> {
                    // A wish is a wish: no post, no document, no message.
                    val world = start(chosen)
                    assertNotNull(name, world.wish); assertTrue(name, world.officialAssignments.isEmpty()); assertNull(name, world.servicePlan.firstDay)
                }
                is CompanionRoles.Fit.No -> {
                    val instead = (CompanionRoles.fit(path.draft(), role) as CompanionRoles.Fit.No).instead
                    assertEquals("$name: die Alternative muss gehen", CompanionRoles.Fit.Yes, CompanionRoles.fit(path.draft(), instead))
                }
            }
        }
    }

    @Test fun changingRolesKeepsThePersonAndNeverLeavesAWrongPost() {
        var d = draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)
        assertEquals("rank.jedi.padawan", d.companion.grade.rank)
        d = d.copy(companion = d.companion.copy(age = 24, note = "Kommt aus dem Außenring"))
        for (role in listOf(CompanionRole.COMMANDER, CompanionRole.FRIEND, CompanionRole.ENEMY, CompanionRole.NONE, CompanionRole.COLLEAGUE, CompanionRole.PADAWAN)) {
            d = CompanionRoles.choose(d, role)
            assertEquals(role, CompanionRoles.of(d))
            assertEquals("Lina Vale", d.companion.name); assertEquals(24, d.companion.age); assertEquals("Kommt aus dem Außenring", d.companion.note)
        }
        // A rank by itself changes the post with it. Before, only the rank was stored and the assignment silently failed.
        val lower = CompanionRoles.settle(CompanionRoles.choose(d, CompanionRole.COMMANDER).let { it.copy(companion = it.companion.copy(rank = "rank.army.officer")) })
        assertEquals(ServicePosting.SUBORDINATE, lower.companion.posting)
        assertTrue(lower.companion.directAssignDayOne)
        assertEquals(1, start(lower).officialAssignments.size)
        // The own path changes afterwards: the promise is taken back visibly.
        val without = CompanionRoles.settle(CompanionRoles.choose(LifePath.WATCH.draft().copy(name = "Ari Sol"), CompanionRole.COMMANDER))
        assertFalse(without.companion.directAssignDayOne)
        assertTrue(CompanionRoles.fit(without, CompanionRole.COMMANDER) is CompanionRoles.Fit.Later)
    }

    @Test fun theCouncilEntrustsAPadawanAndTheFirstLessonCloses() {
        val world = start(draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN))
        val record = world.officialAssignments.single()
        assertEquals("Jedi-Rat", record.assigningInstitution)
        assertEquals("Der Jedi-Rat hat Lina Vale Eurer Ausbildung anvertraut. Ab heute übernehmt Ihr ihre Ausbildung und begleitet sie auf Einsätzen.", record.notes)
        assertEquals(world.playerId, record.superiorId)
        assertEquals(1, world.chronicle.recent.count { it.triggerId == record.id })
        val chat = world.chats.single { it.id == Chats.direct(lina) }
        assertEquals(1, chat.unread); assertTrue(chat.last!!.text, chat.last!!.text.startsWith("Meister Sol"))
        assertEquals(Agenda.Matter.FIRST_DAY, Agenda.of(world).first())

        val before = world.relationships.single { it.from == lina && it.to == world.playerId }
        assertEquals("Nur die eigene Figur führt den Plan", Rejection.AUTHORITY, world.refuses(ServiceOrder.CloseDay(id(), lina)))
        assertEquals(Rejection.INVALID, world.refuses(ServiceOrder.Postpone(id(), world.playerId, EntityId("servicedate.none"))))
        val met = world.run(ServiceOrder.Acknowledge(id(), world.playerId)).run(ServiceOrder.Receive(id(), world.playerId, Welcome.WARM))
        assertEquals(FirstDayStep.PLANNING, met.servicePlan.firstDay!!.step)
        val after = met.relationships.single { it.from == lina && it.to == world.playerId }
        assertTrue(after.sympathy > before.sympathy); assertEquals("Begrüßen ist keine Romanze", before.affection, after.affection)
        assertEquals(Rejection.INVALID, met.refuses(ServiceOrder.Receive(id(), world.playerId, Welcome.WARM)))

        assertTrue(ServiceDateKind.LESSON in ServiceDesk.kinds(met, lina))
        val planned = met.plan(ServiceDateKind.LESSON, focus = MentoringFocus.DIPLOMACY).reload()
        assertEquals(FirstDayStep.SERVICE, planned.servicePlan.firstDay!!.step)
        assertEquals(listOf("Ausbildungsstunde · Diplomatie & Vermittlung"), DayPlanner.entries(planned).filter { it.source == DayPlanner.Source.SERVICE }.map { it.title })
        assertTrue(TimeTargets.of(planned).any { it.hour == 3L })
        assertEquals("Nichts wird vor der Zeit gewertet", 1, planned.on(2).servicePlan.open.size)

        val done = planned.on(3)
        val date = done.servicePlan.dates.single()
        assertFalse(date.state.open); assertFalse(date.report.isNullOrBlank())
        assertEquals(FirstDayStep.REVIEW, done.servicePlan.firstDay!!.step)
        val sessions = done.mentorRelationships.single().plan.first { it.focus == MentoringFocus.DIPLOMACY }.completedSessions
        assertEquals(if (date.state == ServiceDateState.FAILURE) 0 else 1, sessions)
        assertEquals(if (date.state == ServiceDateState.FAILURE) 0 else 1, done.mentoringLog.size)
        assertEquals("genau einmal in der Chronik", 1, done.chronicle.recent.count { it.triggerId == date.id })
        assertEquals(listOf(date.id), DayPlanner.balance(done).dates.map { it.id })
        assertEquals(done, done.reload())
        val closed = done.run(ServiceOrder.CloseDay(id(), done.playerId))
        assertFalse(Agenda.Matter.FIRST_DAY in Agenda.of(closed))
        assertEquals(AssignmentStatus.ACTIVE, closed.officialAssignments.single().statusIn(closed))
        // One lesson a day, whatever the plan would like.
        val again = closed.refuses(ServiceOrder.Plan(id(), closed.playerId, lina, ServiceDateKind.LESSON, closed.hour + 1))
        assertEquals(if (date.state == ServiceDateState.FAILURE) null else Rejection.COOLDOWN, again)
    }

    @Test fun aCommanderReportsInspectsAndReportsBackAlone() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER)) {
            val world = start(draft(path, CompanionRole.COMMANDER))
            val record = world.officialAssignments.single()
            val post = ServicePosts.current(world, lina)!!
            assertEquals(PositionKind.DEPUTY, post.kind); assertEquals(world.playerId, record.superiorId)
            assertTrue(record.notes!!, record.notes!!.contains("unterstellt") && record.notes!!.contains("Ari Sol"))
            assertTrue(world.chats.single().last!!.text, "meldet sich zum Dienst" in world.chats.single().last!!.text)
            assertTrue(ChatDesk.staff(world).any { it.id == lina })
            val led = world.fleets.first { world.canCommand(world.playerId, it) }
            assertTrue(world.canCommand(lina, led))
            assertEquals("Ein Dienstposten ist kein Freibrief für das Budget", Rejection.AUTHORITY, world.refuses(Order.Commission(id(), lina, world.shipyards.first().id, EntityId("hull.arquitens"))))

            val ready = world.run(ServiceOrder.Receive(id(), world.playerId, Welcome.CLEAR))
            assertFalse(ServiceDateKind.LESSON in ServiceDesk.kinds(ready, lina))
            val planned = ready.plan(ServiceDateKind.INSPECTION)
            val date = planned.servicePlan.open.single()
            assertTrue(ServiceDesk.mayHandOver(planned, date))
            assertEquals(Rejection.COMMITTED, planned.refuses(ServiceOrder.Plan(id(), world.playerId, lina, ServiceDateKind.BRIEFING, date.hour + 1)))
            val alone = planned.run(ServiceOrder.HandOver(id(), world.playerId, date.id)).on(5)
            val result = alone.servicePlan.dates.single()
            assertTrue(result.state in setOf(ServiceDateState.SUCCESS, ServiceDateState.PARTIAL, ServiceDateState.FAILURE))
            assertEquals("Bericht kommt genau einmal", 1, alone.chats.single { it.id == Chats.direct(lina) }.messages.count { it.causeId == date.id })
            assertEquals(FirstDayStep.REVIEW, alone.servicePlan.firstDay!!.step)
            assertEquals(world.account, alone.account)
            // Released from the post: no more shared duty, and the record says so.
            val free = alone.run(SocietyOrder.Post(id(), world.playerId, lina, ServicePosting.INDEPENDENT))
            assertEquals(AssignmentStatus.TRANSFERRED, free.officialAssignments.single().statusIn(free))
            assertTrue(ServiceDesk.partners(free).none { it.id == lina })
        }
    }

    @Test fun datesCanBeMovedCancelledAndMissedWithoutSideEffects() {
        val world = start(draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }
        assertEquals(Rejection.INVALID, world.refuses(ServiceOrder.Plan(id(), world.playerId, lina, ServiceDateKind.BRIEFING, world.hour)))
        assertEquals(Rejection.RELATIONSHIP_REQUIRED, world.refuses(ServiceOrder.Plan(id(), world.playerId, CanonicalNpcCatalog.OBI_WAN, ServiceDateKind.BRIEFING, 4)))
        val planned = world.plan(ServiceDateKind.BRIEFING, 4)
        val date = planned.servicePlan.open.single()
        val moved = planned.run(ServiceOrder.Postpone(id(), world.playerId, date.id)).run(ServiceOrder.Postpone(id(), world.playerId, date.id))
        assertEquals(52L, moved.servicePlan.open.single().hour)
        assertEquals(Rejection.COMMITTED, moved.refuses(ServiceOrder.Postpone(id(), world.playerId, date.id)))
        val cancelled = planned.run(ServiceOrder.Cancel(id(), world.playerId, date.id))
        assertTrue(cancelled.servicePlan.open.isEmpty()); assertEquals(world.relationships, cancelled.relationships); assertEquals(world.people, cancelled.people)
        // The padawan is sent elsewhere: the date falls out, nobody is blamed, nobody teleports.
        val away = planned.copy(people = planned.people.map { if (it.id == lina) it.copy(aboard = null, locationId = EntityId("system.naboo")) else it }).on(4)
        assertEquals(ServiceDateState.MISSED, away.servicePlan.dates.single().state)
        assertEquals("system.naboo", away.peopleById.getValue(lina).locationId.value)
        assertEquals(planned.relationships.filter { it.to == lina }, away.relationships.filter { it.to == lina })
    }

    @Test fun meditationIsForTheOrderAndTheYoungAreNeverRomanced() {
        val young = start(draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN) { it.copy(companion = it.companion.copy(age = 16)) })
        assertEquals(FirstDayStep.NOTICE, young.servicePlan.firstDay!!.step)
        assertTrue(ServiceDateKind.MEDITATION in ServiceDesk.kinds(young, lina))
        assertEquals(Rejection.NOT_ADULT, young.refuses(CompanionCommand.PersonalInteraction(id(), young.playerId, lina, PersonalInteractionKind.DEEPEN_BOND)))
        val asked = draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN) { it.copy(companion = it.companion.copy(age = 17, meeting = MeetingKind.EXISTING)) }
        assertTrue(Encounters.problems(asked).any { "18" in it })
    }

    @Test fun olderCampaignsReceiveNoOpeningDayAfterwards() {
        val world = start(draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN))
        val old = world.copy(servicePlan = ServicePlan(), chats = emptyList(), officialAssignments = emptyList())
        for (version in listOf(15, 16)) {
            val bytes = SaveCodec.encode(old).decodeToString().replaceFirst("\"version\":16", "\"version\":$version").encodeToByteArray()
            val loaded = SaveCodec.decode(bytes).world
            assertNull(loaded.servicePlan.firstDay); assertTrue(loaded.chats.isEmpty()); assertEquals(old.chronicle, loaded.chronicle)
            assertEquals(loaded, SaveCodec.decode(SaveCodec.encode(loaded)).world)
            // The plan itself works in an old campaign as well, because it only needs the real post or mentorship.
            assertTrue(ServiceDesk.partners(loaded).any { it.id == lina })
        }
    }

    @Test fun theSameCampaignAlwaysGivesTheSameDay() {
        fun play() = start(draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)).let { w -> sequence = 0; w.run(ServiceOrder.Receive(id(), w.playerId, Welcome.FORMAL)).plan(ServiceDateKind.LESSON).on(24) }
        assertEquals(play(), play())
    }
}

/** Free text that asks for shared duty: a preview first, the plan only after a yes, and never from a no or from talk about it. */
class ServiceChatV060Test {
    private var sequence = 0
    private fun id() = EntityId("cmd.talk-${++sequence}")
    private val lina = Encounters.companion
    private fun start(role: CompanionRole) = OpeningScenario.create(CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), role)
        .let { it.copy(companion = it.companion.copy(name = "Lina Vale", gender = "Weiblich")) }.commander())
        .let { (Simulation.dispatch(it, ServiceOrder.CloseDay(id(), it.playerId)) as OrderResult.Applied).world }
    private fun WorldState.run(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Applied ?: error("$order")).world.also(SaveCodec::validate)
    private fun WorldState.say(text: String) = run(SocietyOrder.Say(id(), playerId, Chats.direct(lina), text))
    private fun WorldState.last() = chats.single { it.id == Chats.direct(lina) }.last!!
    private fun WorldState.answer(yes: Boolean) = run(SocietyOrder.Decide(id(), playerId, Chats.direct(lina), last().id, yes))

    @Test fun aLessonIsAgreedInWordsAndEntersThePlanOnlyAfterAYes() {
        val world = start(CompanionRole.PADAWAN)
        val asked = world.say("Lass uns morgen um 9 Uhr Taktik trainieren")
        val offer = asked.last().proposal!!
        assertEquals(ProposalKind.SERVICE, offer.kind); assertEquals(ServiceDateKind.LESSON, offer.service); assertEquals(MentoringFocus.TACTICS, offer.focus); assertEquals(33L, offer.hour)
        assertTrue("Ohne Ja geschieht nichts", asked.servicePlan.dates.isEmpty())
        val agreed = asked.answer(true)
        val date = agreed.servicePlan.open.single()
        assertEquals(33L, date.hour); assertEquals(MentoringFocus.TACTICS, date.focus)
        assertEquals(agreed, SaveCodec.decode(SaveCodec.encode(agreed)).world)
        assertTrue(asked.answer(false).servicePlan.dates.isEmpty())
        // The hour is taken now. The next wish gets another one and says so.
        val second = agreed.say("Können wir morgen um 9 Uhr eine Lagebesprechung machen?").last().proposal!!
        assertEquals(ServiceDateKind.BRIEFING, second.service); assertEquals(35L, second.hour)
    }

    @Test fun aNoAndTalkAboutTrainingPlanNothing() {
        val world = start(CompanionRole.PADAWAN)
        for (text in listOf("Lass uns morgen nicht trainieren", "Wie läuft deine Ausbildung?", "Heute bitte kein Training")) {
            val after = world.say(text)
            assertNotEquals(text, ProposalKind.SERVICE, after.last().proposal?.kind); assertTrue(text, after.servicePlan.dates.isEmpty())
        }
    }

    @Test fun theDeputyUnderstandsInspectionsAndRefusesLessonsOfTheOrder() {
        val world = start(CompanionRole.COMMANDER)
        assertEquals(ServiceDateKind.INSPECTION, world.say("Lassen Sie uns morgen den Verband inspizieren").last().proposal?.service)
        assertNull(world.say("Wollen wir zusammen meditieren?").last().proposal)
        // An unknown public figure gets no duty from the player.
        val obi = CanonicalNpcCatalog.OBI_WAN
        val far = world.run(SocietyOrder.Say(id(), world.playerId, Chats.direct(obi), "Lass uns morgen trainieren"))
        assertTrue(Simulation.advance(far, 10, false).world.chats.single { it.id == Chats.direct(obi) }.messages.none { it.proposal?.kind == ProposalKind.SERVICE })
    }

    @Test fun peopleOfTheServiceBringTheirOwnProposals() {
        for (role in listOf(CompanionRole.PADAWAN, CompanionRole.COMMANDER)) {
            var world = start(role)
            repeat(8) { if (world.chats.single { it.id == Chats.direct(lina) }.messages.none { it.proposal?.kind == ProposalKind.SERVICE }) world = Simulation.advance(world, 24, false).world }
            val message = world.chats.single { it.id == Chats.direct(lina) }.messages.first { it.proposal?.kind == ProposalKind.SERVICE }
            assertEquals(lina, message.author); assertTrue(role.name, world.servicePlan.dates.isEmpty())
        }
    }
}
