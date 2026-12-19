package ascendancy.simulation

import ascendancy.model.EntityId
import ascendancy.model.LifePath
import ascendancy.model.WorldState
import ascendancy.model.assignment.AssignmentFactory
import ascendancy.model.assignment.OfficialAssignment

/**
 * Creates and attaches official Day-1 assignments before the first normal day cycle.
 * Prevents duplicate events on load. Existing saves can receive a one-time migration later.
 */
object DayOneAssignments {

    fun install(world: WorldState, path: LifePath?): WorldState {
        if (world.officialAssignments.isNotEmpty()) return world // already present
        val playerId = world.playerId
        val assignments = mutableListOf<OfficialAssignment>()

        when (path) {
            LifePath.JEDI_GENERAL -> {
                // Prefer an existing padawan-like companion or create a reference to a canonical one if present
                val padawan = world.people.firstOrNull { it.id != playerId && (it.duty.contains("Padawan", true) || it.name.contains("Ahsoka", true)) }
                    ?: world.people.firstOrNull { it.id != playerId && it.age in 16..25 }
                if (padawan != null) {
                    assignments += AssignmentFactory.forJediGeneral(playerId, padawan.id)
                }
            }
            LifePath.FLEET_CAPTAIN, LifePath.SECTOR_ADMIRAL, LifePath.COMMANDER -> {
                val commander = world.people.firstOrNull { it.id != playerId && (it.duty.contains("Commander", true) || it.duty.contains("Offizier", true)) }
                    ?: world.people.firstOrNull { it.id != playerId && it.age >= 25 }
                if (commander != null) {
                    assignments += AssignmentFactory.forRepublicGeneral(playerId, commander.id)
                }
            }
            else -> {
                // Unqualified path: no invalid assignment; leave empty or add a note-style entry later
            }
        }

        return if (assignments.isEmpty()) world else world.copy(officialAssignments = assignments)
    }

    /** One-time migration helper for existing saves that lack assignments but have suitable companions. */
    fun migrateIfNeeded(world: WorldState, path: LifePath?): WorldState =
        if (world.officialAssignments.isEmpty() && path != null) install(world, path) else world
}
