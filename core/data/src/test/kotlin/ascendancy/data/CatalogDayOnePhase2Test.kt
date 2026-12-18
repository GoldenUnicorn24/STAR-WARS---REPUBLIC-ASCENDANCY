package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class CatalogDayOnePhase2Test {
    private val supremeStart = OpeningScenario.create(
        CommanderDraft("Leon Stark", EntityId("system.coruscant"), 28, "", role = StartingRole.SUPREME),
    ).withoutCommands()

    @Test
    fun allRepublicSquadronsAndGroundUnitsAreAvailableOnDayOne() {
        assertEquals(0L, supremeStart.hour)
        val rich = supremeStart.copy(account = supremeStart.account.copy(balance = Resources(200_000, 5_000, 5_000)))
        val kuat = EntityId("facility.kuat")
        val tipoca = EntityId("facility.tipoca")
        val garLegion = EntityId("gar.legion-1")

        for (spec in SquadronCatalog.specs.values.filter { it.allegiance == Allegiance.REPUBLIC }) {
            assertEquals(0L, spec.unlockYear)
            val quote = MilitaryRules.buildSquadron(rich, rich.playerId, kuat, spec.id)
            assertTrue("Republic squadron ${spec.id} must be available on Day 1, got $quote", quote is Quote.Available)
        }
        for (spec in GroundUnitCatalog.specs.values.filter { it.allegiance == Allegiance.REPUBLIC }) {
            assertEquals(0L, spec.unlockYear)
            val quote = MilitaryRules.trainGroundUnit(rich, rich.playerId, tipoca, spec.id, garLegion)
            assertTrue("Republic ground unit ${spec.id} must be available on Day 1, got $quote", quote is Quote.Available)
        }
    }

    @Test
    fun costsYardTimesCrossFactionAndMandatesStillEnforced() {
        val poor = supremeStart.copy(account = supremeStart.account.copy(balance = Resources(10, 0, 0)))
        val kuat = EntityId("facility.kuat")
        val tipoca = EntityId("facility.tipoca")
        val garLegion = EntityId("gar.legion-1")

        // Cost check remains active
        assertEquals(
            Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES),
            MilitaryRules.buildSquadron(poor, poor.playerId, kuat, EntityId("craft.arc-170")),
        )
        assertEquals(
            Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES),
            MilitaryRules.trainGroundUnit(poor, poor.playerId, tipoca, EntityId("unit.clone-p2"), garLegion),
        )
        // Cross-faction remains blocked in Career
        assertTrue(MilitaryRules.buildSquadron(supremeStart, supremeStart.playerId, kuat, EntityId("craft.vulture")) is Quote.Blocked)
        assertTrue(MilitaryRules.trainGroundUnit(supremeStart, supremeStart.playerId, tipoca, EntityId("unit.b1"), garLegion) is Quote.Blocked)
    }
}
