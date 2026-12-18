package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class LivingCompanionsPhase5Test {
    private var seq = 1L
    private fun cmdId() = EntityId("cmd.phase5-${seq++}")

    private fun startWorld(): WorldState = OpeningScenario.create(
        CommanderDraft("Leon Stark", EntityId("system.coruscant"), 28, "er/ihm", gender = "Männlich"),
    ).withoutCommands().let { w ->
        w.copy(people = w.people.map { if (it.id == w.playerId) it.copy(locationId = EntityId("system.coruscant"), aboard = null) else it })
    }

    private fun apply(world: WorldState, order: Order): WorldState {
        val res = Simulation.dispatch(world, order)
        assertTrue("Expected Applied for $order, got $res", res is OrderResult.Applied)
        return (res as OrderResult.Applied).world
    }

    @Test
    fun canonicalNpcsInstallCleanlyAndParticipateInMentoringAndHoloNet() {
        var w = startWorld()
        // Canonical NPCs are automatically present in new campaigns
        assertTrue(CanonicalNpcCatalog.ALL_IDS.all { it in w.peopleById })
        // Duplicate install is refused cleanly
        assertEquals(OrderResult.Refused(Rejection.ALREADY_EXISTS), Simulation.dispatch(w, CompanionCommand.InstallCanonicalNpcs(cmdId(), w.playerId)))
        // Legacy saves without canonical NPCs receive them via SaveCodec migration without duplicates
        val stripped = w.copy(people = w.people.filter { it.id !in CanonicalNpcCatalog.ALL_IDS }, relationships = w.relationships.filter { it.from !in CanonicalNpcCatalog.ALL_IDS && it.to !in CanonicalNpcCatalog.ALL_IDS })
        val migrated = SaveCodec.decode(SaveCodec.encode(stripped)).world
        assertTrue(CanonicalNpcCatalog.ALL_IDS.all { it in migrated.peopleById })
        assertEquals(migrated.people.size, migrated.people.map { it.id }.distinct().size)
        // Explicit InstallCanonicalNpcs command also works on a stripped world
        val manual = apply(stripped, CompanionCommand.InstallCanonicalNpcs(cmdId(), w.playerId))
        assertTrue(CanonicalNpcCatalog.ALL_IDS.all { it in manual.peopleById })
        assertNotNull(w.peopleById[CanonicalNpcCatalog.OBI_WAN])
        assertNotNull(w.peopleById[CanonicalNpcCatalog.REX])
        assertNotNull(w.peopleById[CanonicalNpcCatalog.AHSOKA])
        assertNotNull(w.peopleById[CanonicalNpcCatalog.YULAREN])
        assertNotNull(w.peopleById[CanonicalNpcCatalog.PADME])
        assertNotNull(w.peopleById[CanonicalNpcCatalog.ANAKIN])
        assertTrue(w.holoBroadcasts.isNotEmpty())
        SaveCodec.validate(w)

        // Mentoring with Obi-Wan on Coruscant (player as student) raises player diplomacy & enforces 24h cooldown
        val dipBefore = w.player.skills[Skill.DIPLOMACY]
        w = apply(w, CompanionCommand.RunMentoring(cmdId(), w.playerId, CanonicalNpcCatalog.OBI_WAN, MentoringFocus.DIPLOMACY, actorIsMentor = false))
        assertTrue(w.player.skills[Skill.DIPLOMACY] > dipBefore)
        assertEquals(1, w.mentoringLog.size)
        assertEquals(
            OrderResult.Refused(Rejection.COOLDOWN),
            Simulation.dispatch(w, CompanionCommand.RunMentoring(cmdId(), w.playerId, CanonicalNpcCatalog.OBI_WAN, MentoringFocus.DIPLOMACY, actorIsMentor = false)),
        )

        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(w, reloaded)
    }

    @Test
    fun voluntaryRelationshipsAreSeparatedFromServiceAndRespectCircleModeAndAdultRule() {
        var w = startWorld()
        assertTrue(CanonicalNpcCatalog.ALL_IDS.all { it in w.peopleById })

        // Off-duty dinner with Padmé on Coruscant works without military authority & boosts sympathy/trust
        val beforeSym = w.relationships.firstOrNull { it.from == w.playerId && it.to == CanonicalNpcCatalog.PADME }?.sympathy ?: 30
        w = apply(w, CompanionCommand.PersonalInteraction(cmdId(), w.playerId, CanonicalNpcCatalog.PADME, PersonalInteractionKind.OFF_DUTY_DINNER))
        val afterSym = w.relationships.first { it.from == w.playerId && it.to == CanonicalNpcCatalog.PADME }.sympathy
        assertTrue(afterSym > beforeSym)

        // Romantic deepening with 16-year-old Ahsoka is strictly refused with NOT_ADULT
        assertEquals(
            OrderResult.Refused(Rejection.NOT_ADULT),
            Simulation.dispatch(w, CompanionCommand.PersonalInteraction(cmdId(), w.playerId, CanonicalNpcCatalog.AHSOKA, PersonalInteractionKind.DEEPEN_BOND)),
        )

        // Cooldown prevents immediate click-farming right after off-duty dinner
        assertEquals(
            OrderResult.Refused(Rejection.COOLDOWN),
            Simulation.dispatch(w, CompanionCommand.PersonalInteraction(cmdId(), w.playerId, CanonicalNpcCatalog.PADME, PersonalInteractionKind.DEEPEN_BOND)),
        )
        // After cooldown and established mutual trust/sympathy, adult voluntary deepening succeeds (even if started with CircleMode.NONE)
        w = w.copy(
            hour = w.hour + 13L,
            circle = CircleMode.NONE,
            relationships = w.relationships.map {
                if (it.from == CanonicalNpcCatalog.PADME && it.to == w.playerId) it.copy(trust = 60, sympathy = 65) else it
            },
        )
        w = apply(w, CompanionCommand.PersonalInteraction(cmdId(), w.playerId, CanonicalNpcCatalog.PADME, PersonalInteractionKind.DEEPEN_BOND))
        assertTrue(w.relationships.first { it.from == w.playerId && it.to == CanonicalNpcCatalog.PADME }.affection >= 10)

        // HoloNet expansion broadcast persists
        w = apply(w, CompanionCommand.PublishHoloBroadcast(cmdId(), w.playerId, HoloChannel.FRONT_DISPATCH, "Entsatz bei Cato Neimoidia", "Der 1. Einsatzverband meldet Rückkehr nach Kuat.", EntityId("system.kuat")))
        assertEquals(2, w.holoBroadcasts.size)
        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(w, reloaded)
    }
}
