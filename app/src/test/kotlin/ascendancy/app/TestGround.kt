package ascendancy.app

import ascendancy.model.*
import ascendancy.simulation.*

/** Campaigns that stand just before a landing, for tests of the screen. The battle itself comes from ordinary orders. */
internal object TestGround {
    val umbara = EntityId("system.umbara")
    val troops = EntityId("gar.expedition-1")

    fun apply(w: WorldState, order: Order) = when (val r = Simulation.dispatch(w, order)) {
        is OrderResult.Applied -> r.world
        is OrderResult.Refused -> throw AssertionError("$order refused: ${r.reason}")
        else -> throw AssertionError("$order already applied")
    }

    fun general() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())

    /** The task force with troops and the general on board above a garrison whose fleet has left. */
    fun orbit(base: WorldState = general(), place: EntityId = umbara, units: Map<String, Int> = mapOf("clone-p1" to 6, "at-te" to 1, "at-rt" to 1, "arc-trooper" to 1), enemy: Map<String, Int> = mapOf("b1" to 5, "b2" to 2, "droideka" to 1, "aat" to 1)): WorldState {
        fun map(m: Map<String, Int>) = m.mapKeys { EntityId("unit.${it.key}") }
        val fleet = base.fleets.first { base.canCommand(base.playerId, it) && base.shipsByFleet[it.id].orEmpty().size > 1 }.id
        val gone = base.fleets.filter { it.systemId == place && it.factionId.value == "faction.cis" }.map { it.id }.toSet()
        val ships = base.ships.filter { it.fleetId == fleet }.map { it.id }.toSet()
        val officers = base.ships.filter { it.id in ships }.mapNotNull { it.commanderId }.toSet()
        var garrison = false
        return base.copy(
            fleets = base.fleets.map { if (it.id == fleet) it.copy(systemId = place, voyage = null) else it }, ships = base.ships.filterNot { it.fleetId in gone },
            squadrons = base.squadrons.map { if (it.carrierShipId in ships) it.copy(systemId = place) else it },
            people = base.people.map { if (it.id == base.playerId) it.copy(aboard = fleet, locationId = place) else if (it.aboard == fleet || it.id in officers) it.copy(locationId = place) else it },
            groundFormations = base.groundFormations.map { f -> when {
                f.id == troops -> f.copy(units = map(units), embarkedFleetId = fleet, systemId = place)
                !garrison && f.factionId.value == "faction.cis" && (f.systemId == place || place != umbara) && f.embarkedFleetId == null -> { garrison = true; f.copy(units = map(enemy), systemId = place) }
                else -> f
            } })
    }

    fun battle(w: WorldState = orbit(), goal: GroundGoal = GroundGoal.SEIZE, place: EntityId = umbara): Pair<WorldState, GroundSession> {
        // What one task force cannot carry at once is of no interest here.
        val light = w.copy(groundFormations = w.groundFormations.map { if (it.id == troops) it.copy(units = mapOf(EntityId("unit.clone-p1") to 2)) else it })
        val landing = apply(light, MilitaryOrder.StartGroundOp(EntityId("cmd.land"), w.playerId, troops, place, goal)).copy(groundFormations = w.groundFormations)
        val begun = apply(landing, GroundOrder.Begin(EntityId("cmd.begin"), w.playerId, landing.groundOperations.last().id))
        return begun to checkNotNull(begun.ground)
    }
}
