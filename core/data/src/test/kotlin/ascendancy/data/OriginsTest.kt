package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * V0.3.2 Interactive Origins Prologue Test Suite.
 * Verifies all 5 career tracks (Militia, Navy, Clone, Jedi, CIS & Neutral),
 * determinism, zero double-deltas, zero gender bonuses, clone chronological vs.
 * biological age, biography persistence, and full simulation playability.
 */
class OriginsTest {

    private fun completeDraft(
        track: OriginTrack,
        homeworldId: String = track.defaultHomeworld,
        pickIndex: (Int, OriginScene) -> Int = { _, _ -> 0 },
        gender: String = "weiblich",
        pronouns: String = "sie/ihr",
        seed: Long = OpeningScenario.SEED,
    ): OriginDraft {
        var draft = OriginDraft(
            name = "Mira Vale",
            pronouns = pronouns,
            gender = gender,
            track = track,
            homeworldId = homeworldId,
            seed = seed,
        )
        for (i in 0 until OriginsEngine.TOTAL_SCENES) {
            val scenes = OriginsEngine.scenesFor(draft)
            val scene = scenes[i]
            val idx = pickIndex(i, scene).coerceIn(0, scene.choices.lastIndex)
            draft = draft.copy(
                choices = draft.choices + (scene.id to scene.choices[idx].id),
                stepIndex = i + 1,
            )
        }
        return draft.copy(stepIndex = OriginsEngine.TOTAL_SCENES + 1)
    }

    private fun launchFromDraft(draft: OriginDraft): WorldState {
        val outcome = OriginsEngine.evaluate(draft)
        return OpeningScenario.create(
            CommanderDraft(
                name = draft.name,
                origin = outcome.homeworldId,
                age = outcome.chronologicalAge,
                pronouns = draft.pronouns,
                role = StartingRole.OFFICER,
                rules = draft.rules,
                gender = draft.gender,
                originOutcome = outcome,
            ),
            seed = draft.seed,
        )
    }

    @Test
    fun allFiveCareerTracksProduceValidPlayableWorlds() {
        val tracks = listOf(
            OriginTrack.MILITIA to "system.corellia",
            OriginTrack.NAVY to "system.anaxes",
            OriginTrack.CLONE to "system.kamino",
            OriginTrack.JEDI to "system.dantooine",
            OriginTrack.CIS_CIVIL to "system.geonosis",
            OriginTrack.CIS_CIVIL to "system.vulpter",
        )
        for ((track, home) in tracks) {
            val draft = completeDraft(
                track = track,
                homeworldId = home,
                pickIndex = { i, scene ->
                    if (track == OriginTrack.CIS_CIVIL && scene.id == "regional.c1") {
                        if (home == "system.geonosis") 0 else 1
                    } else 0
                },
            )
            val world = launchFromDraft(draft)
            SaveCodec.validate(world)
            assertEquals("Origin biography must have 8 entries", 8, world.player.biography.size)
            assertEquals(track.label, world.player.originTrack)
            assertTrue("Mentor relationship must be initialized", world.relationshipsByPerson[world.playerId].orEmpty().isNotEmpty())
            assertTrue("Origin milestone must appear in chronicle", world.chronicle.searchable().any { it.id.value == "event.origin.start" })

            // Verify real playable action (Training) succeeds and advances state
            val trained = Simulation.dispatch(world, SocietyOrder.Train(EntityId("cmd.train-1"), world.playerId, Skill.DISCIPLINE))
            assertTrue("Training must succeed for track $track ($home)", trained is OrderResult.Applied)

            // Verify simulation advances 72 hours cleanly (including multi-faction daily allocations)
            val advanced = Simulation.advance((trained as OrderResult.Applied).world, 72, pauseAtCrisis = false).world
            SaveCodec.validate(advanced)
            // Verify Format 6 Save/Load round-trip preserves biography & clone metadata
            val reloaded = SaveCodec.decode(SaveCodec.encode(advanced)).world
            assertEquals(advanced.player.biography, reloaded.player.biography)
            assertEquals(advanced.player.biologicalAge, reloaded.player.biologicalAge)
            assertEquals(advanced.player.isClone, reloaded.player.isClone)
        }
    }

    @Test
    fun cloneTrackSeparatesChronologicalAndBiologicalAgeOnKamino() {
        val draft = completeDraft(OriginTrack.CLONE)
        val outcome = OriginsEngine.evaluate(draft)
        assertTrue(outcome.isClone)
        assertEquals(EntityId("system.kamino"), outcome.homeworldId)
        assertEquals(10, outcome.chronologicalAge)
        assertEquals(20, outcome.biologicalAge)
        val world = launchFromDraft(draft)
        assertTrue(world.player.isClone)
        assertEquals(10, world.player.age)
        assertEquals(20, world.player.biologicalAge)
        assertTrue(world.player.biography.all { "chron." in it.ageLabel && "biol." in it.ageLabel })
    }

    @Test
    fun militiaGetsNoFreeFleetAndNavyGetsNoFreeAdmiral() {
        val militiaWorld = launchFromDraft(completeDraft(OriginTrack.MILITIA))
        assertTrue("Militia start must not grant a free fleet", militiaWorld.fleets.none { militiaWorld.canCommand(militiaWorld.playerId, it) })
        assertEquals(EntityId("org.militia"), militiaWorld.membershipsByPerson[militiaWorld.playerId]?.first()?.organizationId)

        val navyWorld = launchFromDraft(completeDraft(OriginTrack.NAVY))
        val rank = navyWorld.ranksById[navyWorld.membershipsByPerson[navyWorld.playerId]?.first()?.rankId]
        assertEquals("Leutnant", rank?.name)
        assertTrue("Navy Origin must not start as Admiral", (rank?.level ?: 99) == 1)
    }

    @Test
    fun jediTrackStartsAsPadawanWithPlayableMentorAndTrainingActions() {
        val jediWorld = launchFromDraft(completeDraft(OriginTrack.JEDI))
        val membership = jediWorld.membershipsByPerson[jediWorld.playerId]?.first()
        assertEquals(EntityId("org.jedi"), membership?.organizationId)
        assertEquals(EntityId("rank.jedi.padawan"), membership?.rankId)

        val mentorId = EntityId("person.jedi-mentor")
        assertNotNull(jediWorld.peopleById[mentorId])
        val talk = Simulation.dispatch(
            jediWorld,
            SocietyOrder.Interact(EntityId("cmd.mentor-talk"), jediWorld.playerId, mentorId, Interaction.TALK),
        )
        assertTrue("Jedi Padawan must be able to interact with mentor", talk is OrderResult.Applied)
    }

    @Test
    fun cisAndNeutralTracksHaveIndependentFactionsAndAccounts() {
        val cisDraft = completeDraft(
            OriginTrack.CIS_CIVIL,
            homeworldId = "system.geonosis",
            pickIndex = { _, s -> if (s.id == "regional.c1") 0 else 0 },
        )
        val cisWorld = launchFromDraft(cisDraft)
        assertEquals(Allegiance.SEPARATIST, cisWorld.playerFaction.allegiance)
        assertEquals(EntityId("faction.cis"), cisWorld.account.factionId)
        val afterDay = Simulation.advance(cisWorld, 24, pauseAtCrisis = false).world
        // CIS receives exactly one daily allocation (not double-booked)
        val supplied = afterDay.ledger.filter { it.reason == LedgerReason.RESUPPLY }.fold(Resources(0, 0, 0)) { sum, it -> sum + it.change }
        assertTrue("$supplied", supplied.credits in -200..0)
        assertEquals(cisWorld.account.balance + Resources(320, 10, 8) + supplied, afterDay.account.balance)
        assertEquals(1, afterDay.ledger.count { it.reason == LedgerReason.DAILY_ALLOCATION })

        val neutralDraft = completeDraft(
            OriginTrack.CIS_CIVIL,
            homeworldId = "system.vulpter",
            pickIndex = { _, s -> if (s.id == "regional.c1") 1 else 0 },
        )
        val neutralWorld = launchFromDraft(neutralDraft)
        assertEquals(Allegiance.NEUTRAL, neutralWorld.playerFaction.allegiance)
        assertEquals(EntityId("faction.neutral"), neutralWorld.account.factionId)
    }

    @Test
    fun deterministicEvaluationZeroDoubleDeltaAndZeroGenderBonus() {
        val a = completeDraft(OriginTrack.MILITIA, pickIndex = { _, _ -> 0 }, gender = "weiblich", pronouns = "sie/ihr")
        val b = completeDraft(OriginTrack.MILITIA, pickIndex = { _, _ -> 0 }, gender = "männlich", pronouns = "er/ihm")
        val c = completeDraft(OriginTrack.MILITIA, pickIndex = { _, _ -> 1 }, gender = "weiblich", pronouns = "sie/ihr")

        val outA1 = OriginsEngine.evaluate(a)
        val outA2 = OriginsEngine.evaluate(a)
        val outB = OriginsEngine.evaluate(b)
        val outC = OriginsEngine.evaluate(c)

        // Identical choices + seed = identical start values (even when evaluated repeatedly after Back/Forward)
        assertEquals(outA1, outA2)
        // Zero blanket gender/pronouns bonus
        assertEquals(outA1.skills, outB.skills)
        assertEquals(outA1.personality, outB.personality)
        assertEquals(outA1.condition, outB.condition)
        assertEquals(outA1.personalCredits, outB.personalCredits)
        // Different choices produce measurably different outcomes
        assertNotEquals(outA1.skills, outC.skills)
        assertNotEquals(outA1.biography, outC.biography)

        // Back-and-forth choice overwrite never accumulates deltas
        val scene0 = OriginsEngine.scenesFor(a).first()
        val bounced = a
            .copy(choices = a.choices + (scene0.id to scene0.choices[1].id))
            .copy(choices = a.choices + (scene0.id to scene0.choices[0].id))
        assertEquals(outA1, OriginsEngine.evaluate(bounced))
    }

    @Test
    fun originDraftSerializesSeparatelyFromWorldState() {
        val draft = completeDraft(OriginTrack.JEDI).copy(stepIndex = 4)
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val encoded = json.encodeToString(OriginDraft.serializer(), draft)
        val decoded = json.decodeFromString(OriginDraft.serializer(), encoded)
        assertEquals(draft, decoded)
    }
}
