package ascendancy.app.ui

import ascendancy.model.AssetId
import ascendancy.model.BuildOrder
import ascendancy.model.SquadronCatalog
import ascendancy.model.WorldState

internal data class ShipyardOrderDisplay(val name: String, val artwork: AssetId?)

internal fun shipyardOrderDisplay(world: WorldState, order: BuildOrder): ShipyardOrderDisplay {
    // Squadron orders carry a placeholder hull ID for save compatibility.
    order.squadronClassId?.let { classId ->
        val squadron = SquadronCatalog.specs[classId]
        return ShipyardOrderDisplay(squadron?.name ?: "Staffelauftrag", squadron?.artwork)
    }
    val hull = world.hull(order.hullId)
    return ShipyardOrderDisplay(hull.name, hull.artwork)
}
