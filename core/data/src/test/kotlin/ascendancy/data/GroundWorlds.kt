package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*

/** Campaigns that stand just before a landing. */
internal object GroundWorlds {
    val exp = EntityId("gar.expedition-1")
    val fleet = EntityId("fleet.first")
    val umbara = EntityId("system.umbara")

    fun general(circle: CircleMode = CircleMode.NONE) = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = circle).commander())

    fun apply(w: WorldState, order: Order): WorldState = when (val r = Simulation.dispatch(w, order)) {
        is OrderResult.Applied -> r.world
        is OrderResult.Refused -> throw AssertionError("$order refused: ${r.reason}")
        else -> throw AssertionError("$order already applied")
    }

    /** The task force with its regiment and the general on board in the open orbit above a garrison. */
    fun landed(units: Map<String, Int>, enemy: Map<String, Int>, base: WorldState = general()): WorldState {
        fun map(m: Map<String, Int>) = m.mapKeys { EntityId("unit.${it.key}") }
        val fleet = base.fleets.first { base.canCommand(base.playerId, it) && base.shipsByFleet[it.id].orEmpty().size > 1 }.id
        val gone = base.fleets.filter { it.systemId == umbara && it.factionId.value == "faction.cis" }.map { it.id }.toSet()
        val ships = base.ships.filter { it.fleetId == fleet }.map { it.id }.toSet()
        return base.copy(
            fleets = base.fleets.map { if (it.id == fleet) it.copy(systemId = umbara, voyage = null) else it },
            ships = base.ships.filterNot { it.fleetId in gone },
            squadrons = base.squadrons.map { if (it.carrierShipId in ships) it.copy(systemId = umbara) else it },
            people = base.people.map { if (it.id == base.playerId) it.copy(aboard = fleet, locationId = umbara) else if (it.aboard == fleet || base.ships.any { s -> s.id in ships && s.commanderId == it.id }) it.copy(locationId = umbara) else it },
            groundFormations = base.groundFormations.map { f -> when {
                f.id == exp -> f.copy(units = map(units), embarkedFleetId = fleet, systemId = umbara)
                f.systemId == umbara && f.factionId.value == "faction.cis" -> f.copy(units = map(enemy))
                else -> f
            } },
        )
    }
}
