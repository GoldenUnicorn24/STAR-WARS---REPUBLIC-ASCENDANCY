package ascendancy.data

import ascendancy.model.*
import ascendancy.model.assignment.DayOneAssignments
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class ImmersionV050Test {
    private var sequence = 0
    private fun command() = EntityId("cmd.immersion-${++sequence}")
    private fun WorldState.apply(order: Order): WorldState {
        val result = Simulation.dispatch(this, order)
        check(result is OrderResult.Applied) { "$order: $result" }
        return result.world.also(SaveCodec::validate)
    }
    private fun base() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
    private fun WorldState.say(person: EntityId, text: String) = apply(SocietyOrder.Say(command(), playerId, Chats.direct(person), text))
    private fun captain(world: WorldState) = ChatDesk.staff(world).first { person -> world.ships.any { it.commanderId == person.id } }
    private fun launchProposal(world: WorldState, captain: Person) = world.chats.single { it.id == Chats.direct(captain.id) }.messages.last()

    private fun withPadawan(): WorldState {
        val draft = LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(
            name = "Lina Vale", age = 17, career = CompanionCareer.JEDI, rank = "rank.jedi.padawan",
            posting = ServicePosting.SUBORDINATE, meeting = MeetingKind.BRIEFING, directAssignDayOne = true,
        ))
        return OpeningScenario.create(draft.commander())
    }

    @Test fun promotionTrackBeginsWithAnActualMentorshipAndSurvivesLegacyMigration() {
        val world = withPadawan()
        val record = world.officialAssignments.single()
        assertEquals("Jedi-Rat", record.assigningInstitution)
        assertEquals(world.mentorRelationships.single().id, record.mentorshipId)
        assertEquals(0, record.assignedDay)
        assertTrue(world.chronicle.recent.any { it.triggerId == record.id })
        assertEquals(world, DayOneAssignments.install(world))
        assertTrue(base().officialAssignments.isEmpty())

        val old = world.copy(officialAssignments = emptyList())
        val current = SaveCodec.encode(old).decodeToString()
        val legacy = current.replaceFirst("\"version\":${SaveCodec.VERSION}", "\"version\":15").encodeToByteArray()
        val migrated = SaveCodec.decode(legacy)
        assertTrue(migrated.needsBackup)
        assertEquals(15, migrated.sourceVersion)
        assertEquals(listOf(record), migrated.world.officialAssignments)
        assertEquals(old.people, migrated.world.people)
        assertEquals(old.chronicle, migrated.world.chronicle)
        assertEquals(migrated.world, SaveCodec.decode(SaveCodec.encode(migrated.world)).world)
    }

    @Test fun padawanBecomesAKnightOnlyAfterTheTrainingAndServiceRequirements() {
        val world = withPadawan().let { w ->
            w.copy(hour = 42 * 24L,
                people = w.people.map {
                    if (it.id != Encounters.companion) it else
                        it.copy(skills = CharacterSkills(Skill.entries.associateWith { 70 }), condition = it.condition.copy(experience = 40))
                },
                memberships = w.memberships.map { if (it.personId == Encounters.companion) it.copy(assessment = 70) else it },
            )
        }
        assertEquals("rank.jedi.padawan", ServicePosts.rank(CareerDesk.day(world), Encounters.companion)?.id?.value)
        val ready = world.copy(mentorRelationships = world.mentorRelationships.map { mentorship ->
            mentorship.copy(status = MentorStatus.COMPLETED, plan = mentorship.plan.map { it.copy(completedSessions = it.requiredSessions) })
        })
        val promoted = CareerDesk.day(ready)
        assertEquals("rank.jedi.knight", ServicePosts.rank(promoted, Encounters.companion)?.id?.value)
        assertTrue(promoted.chronicle.recent.any { it.kind == EventKind.PROMOTION && Encounters.companion in it.people })
        assertEquals(world.appointments, promoted.appointments)
    }

    @Test fun publicContactRespondsWithoutCreatingAFriendship() {
        val world = base()
        val person = CanonicalNpcCatalog.OBI_WAN
        assertTrue(ChatDesk.viaDirectory(world, person))
        val chatId = Chats.direct(person)
        val sent = world.say(person, "Guten Tag, Obi-Wan.")
        assertEquals(1, sent.chats.single { it.id == chatId }.pending.size)
        val answered = Simulation.advance(sent, 8, false).world
        assertEquals(person, answered.chats.single { it.id == chatId }.last?.author)
        assertTrue(answered.relationshipsByPerson[world.playerId].orEmpty().none { it.to == person })
    }

    @Test fun fleetRequestIsConfirmedPersistsAndUsesNormalFleetRulesAtItsDueHour() {
        val world = base()
        val officer = captain(world)
        val text = "Bereite bitte die Flotte vor. Wir brechen morgen nach Anaxes auf."
        val requested = world.say(officer.id, text)
        val ready = launchProposal(requested, officer)
        assertEquals(32L, ready.proposal?.executeHour)
        assertTrue(requested.scheduledHoloMissions.isEmpty())

        val confirmed = requested.apply(SocietyOrder.Decide(command(), world.playerId, Chats.direct(officer.id), ready.id, true))
        val scheduled = confirmed.scheduledHoloMissions.single()
        assertEquals(requested.account, confirmed.account)
        assertNull(confirmed.fleetsById.getValue(scheduled.fleetId).voyage)
        assertEquals(confirmed, SaveCodec.decode(SaveCodec.encode(confirmed)).world)
        val before = Simulation.advance(confirmed, 31, false).world
        assertNull(before.fleetsById.getValue(scheduled.fleetId).voyage)
        val due = Simulation.advance(before, 1, false).world.also(SaveCodec::validate)
        assertTrue(due.scheduledHoloMissions.isEmpty())
        assertTrue("Nachrichten: ${due.chats.single { it.id == scheduled.chatId }.messages.map { it.text }}", due.missions.any {
            it.fleetId == scheduled.fleetId && it.targetSystemId == scheduled.systemId && it.startHour == due.hour
        })

        val cancelled = confirmed.apply(SocietyOrder.Decide(command(), world.playerId, Chats.direct(officer.id), ready.id, false))
        assertTrue(cancelled.scheduledHoloMissions.isEmpty())
    }

    @Test fun restUsesTheActiveQuartersAndSharesTheTrainingCooldown() {
        val world = base().let { w -> w.copy(people = w.people.map {
            if (it.id == w.playerId) it.copy(condition = it.condition.copy(stress = 45)) else it
        }) }
        val room = checkNotNull(PersonalQuarters.current(world, world.playerId))
        val rested = world.apply(SocietyOrder.Rest(command(), world.playerId))
        assertEquals(45 - room.recovery, rested.player.condition.stress)
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), Simulation.dispatch(rested, SocietyOrder.Train(command(), world.playerId, Skill.DIPLOMACY)))
    }
}
