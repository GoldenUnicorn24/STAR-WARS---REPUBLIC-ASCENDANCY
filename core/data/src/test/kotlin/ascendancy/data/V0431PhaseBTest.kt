package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class V0431PhaseBTest {
    private var seq = 1
    private fun cmdId() = EntityId("cmd.v0431b-${seq++}")

    @Test
    fun completelyImmobileFleetWithoutPeltaOrLocalTugHasCallableShipyardRecovery() {
        val base = OpeningScenario.create(
            LifePath.JEDI_GENERAL.draft().copy(name = "Leon Stark", age = 22, circle = CircleMode.NONE).commander(),
        )
        val fleet = base.fleets.first { it.factionId == base.player.factionId }
        val ship = base.shipsByFleet.getValue(fleet.id).first()
        // Move fleet to Cato Neimoidia, remove all other faction ships so no local or remote faction tug exists,
        // and drain onboard supply to 0 so onboard repair is impossible.
        val stranded = base.copy(
            fleets = base.fleets.filter { it.factionId != base.player.factionId || it.id == fleet.id }
                .map { if (it.id == fleet.id) it.copy(systemId = EntityId("system.cato-neimoidia")) else it },
            ships = base.ships.filter { it.id == ship.id || base.fleet(it.fleetId).factionId != base.player.factionId }
                .map {
                    if (it.id == ship.id) it.copy(
                        condition = 18,
                        systems = it.systems.copy(engines = 10, hyperdrive = 8, supply = 0),
                    ) else it
                },
            squadrons = base.squadrons.filter { it.carrierShipId != ship.id },
            people = base.people.map { if (it.aboard == fleet.id) it.copy(locationId = EntityId("system.cato-neimoidia")) else it },
            groundFormations = base.groundFormations.filter { it.embarkedFleetId != fleet.id },
        )
        // Onboard repair is blocked (no supply), Pelta repair is blocked (no Pelta)
        assertTrue(EmergencyRepairDesk.quoteOnboardRepair(stranded, stranded.playerId, ship.id) is Quote.Blocked)
        assertTrue(EmergencyRepairDesk.quotePeltaRepair(stranded, stranded.playerId, ship.id) is Quote.Blocked)

        // Callable shipyard recovery mandate is available with real ETA & cost!
        val towQuote = EmergencyRepairDesk.quoteTowSalvage(stranded, stranded.playerId, ship.id) as Quote.Available
        assertNull(towQuote.value.helperShipId)
        assertTrue(towQuote.value.hours >= 8)
        assertTrue(towQuote.value.cost.credits > 0)

        val started = (Simulation.dispatch(
            stranded,
            EmergencyCommand.StartTow(cmdId(), stranded.playerId, ship.id, null, towQuote.value.targetSystemId),
        ) as OrderResult.Applied).world
        // Mid-rescue save/reload preserves active tow order & no teleportation
        val reloaded = SaveCodec.decode(SaveCodec.encode(started)).world
        val mid = Simulation.advance(reloaded, towQuote.value.hours / 2, pauseAtCrisis = false).world
        assertEquals(EntityId("system.cato-neimoidia"), mid.fleet(mid.ships.single { it.id == ship.id }.fleetId).systemId)

        // Full completion arrives at friendly shipyard
        val done = Simulation.advance(mid, towQuote.value.hours - (towQuote.value.hours / 2) + 1, pauseAtCrisis = false).world
        assertEquals(towQuote.value.targetSystemId, done.fleet(done.ships.single { it.id == ship.id }.fleetId).systemId)
        SaveCodec.validate(done)
    }

    @Test
    fun age16JediGeneralAnd16PadawanDirectAssignDayOneNonRomantic() {
        val draft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Ari Sol",
            age = 16,
            gender = CharacterGender.FEMALE.label,
            pronouns = CharacterGender.FEMALE.pronouns,
            mode = GameMode.CAREER,
            rules = RuleProfile(GameMode.CAREER),
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Kael Vos",
                age = 16,
                gender = CharacterGender.MALE.label,
                pronouns = CharacterGender.MALE.pronouns,
                career = CompanionCareer.JEDI,
                rank = "rank.jedi.padawan",
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.PROFESSIONAL,
                directAssignDayOne = true,
            ),
        )
        assertNull(StartAge.problem(draft))
        assertTrue(Encounters.problems(draft).isEmpty())

        val world = OpeningScenario.create(draft.commander())
        val comp = world.peopleById.getValue(Encounters.companion)
        assertEquals(16, world.player.age)
        assertEquals(16, comp.age)
        // Truly placed in a real service post and synced to the same system at hour 0
        assertNotNull(ServicePosts.current(world, comp.id))
        assertNull(world.wish)
        assertEquals(world.player.locationId, comp.locationId)
        // Strictly non-romantic for minors
        assertTrue(world.relationships.filter { it.from == comp.id || it.to == comp.id }.none { RelationshipType.PARTNER in it.types })
        SaveCodec.validate(world)
    }

    @Test
    fun youthProtectionBlocksExistingRomanceUnder18() {
        val minorDraft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Ari Sol",
            age = 17,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Mira Vale",
                age = 18,
                career = CompanionCareer.NAVY,
                rank = "rank.navy.ensign",
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.EXISTING,
            ),
        )
        assertTrue(Encounters.problems(minorDraft).any { "18 Jahre" in it })
    }
}
