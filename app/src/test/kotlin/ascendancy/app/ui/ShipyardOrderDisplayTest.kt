package ascendancy.app.ui

import ascendancy.model.AssetId
import ascendancy.model.BuildOrder
import ascendancy.model.CommanderDraft
import ascendancy.model.EntityId
import ascendancy.model.OpeningScenario
import ascendancy.model.OrderStatus
import ascendancy.model.Resources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShipyardOrderDisplayTest {
    private val world = OpeningScenario.create(
        CommanderDraft("Test", EntityId("system.kuat"), 30, "er/ihm"),
    )
    private val order = BuildOrder(
        id = EntityId("order.test"),
        shipyardId = EntityId("facility.kuat"),
        hullId = EntityId("hull.venator"),
        paid = Resources(0, 0, 0),
        startHour = 0,
        readyHour = 5,
    )

    @Test
    fun separatistSquadronUsesItsOwnNameAndImageInsteadOfPlaceholderHull() {
        val display = shipyardOrderDisplay(world, order.copy(squadronClassId = EntityId("craft.hyena")))
        assertEquals("Hyena-Bomber", display.name)
        assertEquals(AssetId("ship.hyena"), display.artwork)
    }

    @Test
    fun queuedRepublicSquadronUsesItsOwnNameAndImageInsteadOfPlaceholderHull() {
        val display = shipyardOrderDisplay(
            world,
            order.copy(status = OrderStatus.QUEUED, squadronClassId = EntityId("craft.arc-170")),
        )
        assertEquals("ARC-170", display.name)
        assertEquals(AssetId("ship.arc-170"), display.artwork)
    }

    @Test
    fun unknownSquadronDoesNotLookLikeARealVenatorOrder() {
        val display = shipyardOrderDisplay(world, order.copy(squadronClassId = EntityId("craft.unknown")))
        assertEquals("Staffelauftrag", display.name)
        assertNull(display.artwork)
    }

    @Test
    fun realShipConstructionStillUsesItsOwnHull() {
        val display = shipyardOrderDisplay(world, order.copy(hullId = EntityId("hull.arquitens")))
        assertEquals("Arquitens", display.name)
        assertEquals(AssetId("ship.arquitens"), display.artwork)
    }
}
