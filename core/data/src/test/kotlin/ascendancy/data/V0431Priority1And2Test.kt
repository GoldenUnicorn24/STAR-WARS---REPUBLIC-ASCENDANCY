package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class V0431Priority1And2Test {

    @Test
    fun fiveRealSetupStepsAndAll13TemplatesPreserved() {
        assertEquals(
            listOf(SetupPage.IDENTITY, SetupPage.CAREER, SetupPage.CIRCLE, SetupPage.RULES, SetupPage.DOSSIER),
            SetupPage.entries,
        )
        assertEquals(
            listOf("Identität", "Laufbahn", "Begleitung", "Regeln", "Startakte"),
            SetupPage.entries.map { it.label },
        )
        val customDraft = OriginDraft(name = "Aelin Vos")
        assertEquals(5, customDraft.pages.size)
        assertEquals(SetupPage.DOSSIER, customDraft.pages.last())

        val templateDraft = LifePath.COMMANDER.draft().copy(name = "Kaelen Ordo")
        assertEquals(
            listOf(SetupPage.IDENTITY, SetupPage.CIRCLE, SetupPage.RULES, SetupPage.DOSSIER),
            templateDraft.pages,
        )
        // The thirteen from before and the political one of 1.0.0.
        assertEquals(14, LifePath.entries.size)
        assertEquals(5, OriginTrack.entries.size)
    }

    @Test
    fun jediMentorGetsPersistentDayOnePadawanWithLocationTrainingAndSaveReload() {
        val draft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Meisterin Sera Lin",
            age = 31,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Kira Sol",
                age = 17,
                career = CompanionCareer.JEDI,
                rank = "rank.jedi.padawan",
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.BRIEFING,
                directAssignDayOne = true,
            ),
        )
        assertTrue("Expected no setup problems: ${Encounters.problems(draft)}", Encounters.problems(draft).isEmpty())

        val world = OpeningScenario.create(draft.commander())
        val padawan = world.peopleById[Encounters.companion]
        assertNotNull("Individually created Padawan must exist", padawan)
        assertEquals("Kira Sol", padawan!!.name)
        assertNull("Approved Jedi mentor Padawan must be directly assigned, not a wish", world.wish)
        assertNotNull("Padawan must hold a real training/staff post", ServicePosts.current(world, Encounters.companion))
        assertEquals("Padawan must share mentor location at hour 0", world.player.locationId, padawan.locationId)

        val mentorRel = world.mentorRelationships.find { it.mentorId == world.playerId && it.studentId == Encounters.companion }
        assertNotNull("Persistent MentorRelationship must exist from hour 0", mentorRel)
        assertEquals(MentorStatus.ACTIVE, mentorRel!!.status)
        assertEquals("Padawan-Ausbildung", mentorRel.responsibility)
        assertTrue(mentorRel.plan.isNotEmpty())
        assertTrue(mentorRel.history.isNotEmpty())

        // Shared activity (mentoring) works at hour 0
        val res = LivingCompanionsDesk.handle(
            world,
            CompanionCommand.RunMentoring(
                id = EntityId("cmd.mentor.h0"),
                actor = world.playerId,
                partnerId = Encounters.companion,
                focus = MentoringFocus.DISCIPLINE,
                actorIsMentor = true,
            ),
        )
        assertTrue("Shared Padawan mentoring must succeed at hour 0: $res", res is OrderResult.Applied)

        // Save/reload preserves exact same entity IDs & mentorship
        val encoded = SaveCodec.encode((res as OrderResult.Applied).world)
        val reloaded = SaveCodec.decode(encoded).world
        assertEquals(Encounters.companion, reloaded.peopleById[Encounters.companion]?.id)
        val reloadedRel = reloaded.mentorRelationships.find { it.id == mentorRel.id }
        assertNotNull("MentorRelationship must survive save/reload with same ID", reloadedRel)
        assertEquals(MentorStatus.ACTIVE, reloadedRel!!.status)
    }

    @Test
    fun generalWithMandateGetsRealSubordinateAndOfficerWithoutMandateGetsOnlyWish() {
        val generalDraft = LifePath.COMMANDER.draft().copy(
            name = "General Tarik Dorn",
            age = 34,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Vela Nerr",
                age = 26,
                career = CompanionCareer.NAVY,
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.BRIEFING,
                directAssignDayOne = true,
            ),
        )
        assertTrue("Problems: ${Encounters.problems(generalDraft)}", Encounters.problems(generalDraft).isEmpty())
        val genWorld = OpeningScenario.create(generalDraft.commander())
        assertNull(genWorld.wish)
        assertNotNull("General subordinate must have real post", ServicePosts.current(genWorld, Encounters.companion))
        val reloaded = SaveCodec.decode(SaveCodec.encode(genWorld)).world
        assertEquals(Encounters.companion, reloaded.peopleById[Encounters.companion]?.id)
        assertNotNull(ServicePosts.current(reloaded, Encounters.companion))

        // Officer without command mandate (directAssignDayOne = false) gets ONLY a PostingWish, never assigned
        val officerDraft = LifePath.WATCH.draft().copy(
            name = "Leutnant Ryn Korr",
            age = 23,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Tala Ryn",
                age = 22,
                career = CompanionCareer.NAVY,
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.PROFESSIONAL,
                directAssignDayOne = false,
            ),
        )
        val offWorld = OpeningScenario.create(officerDraft.commander())
        assertNull("Without mandate, companion must NOT have a post", ServicePosts.current(offWorld, Encounters.companion))
        assertNotNull("Without mandate, only a PostingWish must exist", offWorld.wish)
        assertEquals(ServicePosting.SUBORDINATE, offWorld.wish?.posting)
    }
}
