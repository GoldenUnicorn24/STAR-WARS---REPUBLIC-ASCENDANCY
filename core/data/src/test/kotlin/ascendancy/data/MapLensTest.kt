package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class MapLensTest {
    @Test fun everyLensAnswersItsQuestionFromTheWorld() {
        var w = GroundWorlds.general()
        val umbara = GroundWorlds.umbara
        for (lens in MapLens.entries) assertTrue("$lens", w.systemsById.keys.containsAll(lens.systems(w)))
        assertEquals(w.systems.size, MapLens.ALL.systems(w).size)
        val home = w.fleets.first { w.attended(it) }.systemId
        assertTrue(home in MapLens.MINE.systems(w) && home in MapLens.FLEETS.systems(w) && home in MapLens.SUPPLY.systems(w))
        // Before anything is accepted these are the places of the offers.
        assertEquals(DutyDesk.offers(w).map { it.system }.toSet(), MapLens.ORDERS.systems(w) - w.corridor.systemId)
        val fleet = w.fleets.first { w.canCommand(w.playerId, it) && w.shipsByFleet[it.id].orEmpty().size > 1 }.id
        w = GroundWorlds.apply(w, OperationOrder.Plan(EntityId("cmd.lens"), w.playerId, OperationKind.CONQUEST, umbara, setOf(fleet), setOf(GroundWorlds.exp), false))
        assertTrue(umbara in MapLens.ORDERS.systems(w))
        // The war goes on for some months: each lens still only shows a part, and the fight is on the right map.
        w = GroundWorlds.general(); repeat(120) { w = Simulation.advance(w, 24, false).world
            assertTrue((w.battles.map { it.systemId } + w.blockades.keys).all { id -> id in MapLens.CONTESTED.systems(w) })
            assertEquals(w.systems.filter { Recovery.yield(it) < 100 }.map { it.id }.toSet(), MapLens.REBUILD.systems(w).filter { Recovery.yield(w.system(it)) < 100 }.toSet()) }
        for (lens in MapLens.entries - MapLens.ALL) assertTrue("$lens ${lens.systems(w).size}", lens.systems(w).size < w.systems.size * 2 / 3)
    }

    /** A citizen has no fleet, so the map says so instead of showing somebody else's. */
    @Test fun whoHasNoCommandSeesNone() {
        val w = OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol").commander())
        assertTrue(MapLens.MINE.systems(w).isEmpty()); assertTrue(MapLens.MINE.none.isNotBlank())
    }
}
