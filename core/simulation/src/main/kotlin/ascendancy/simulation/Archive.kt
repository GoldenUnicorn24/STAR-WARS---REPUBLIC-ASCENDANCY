package ascendancy.simulation

import ascendancy.model.*

/**
 * Keeps old notices readable. Reports, fleets and units leave the world after some time, a notice about them stays.
 * As soon as its subject is gone, the notice points to the place where it happened, so that it can still be opened
 * and the saved world never refers to something that no longer exists.
 */
internal object Archive {
    /** What can disappear while a notice about it stays. */
    private val FLEETING: Map<String, (WorldState) -> Set<EntityId>> = mapOf(
        "battle" to { w -> (w.battles.map { it.id } + w.battleReports.map { it.battleId }).toSet() },
        "battle-report" to { w -> w.battleReports.map { it.id }.toSet() },
        "ground-op" to { w -> (w.groundOperations.map { it.id } + w.groundReports.map { it.operationId }).toSet() },
        "ground-report" to { w -> w.groundReports.map { it.id }.toSet() },
        "fleet" to { w -> w.fleetsById.keys },
        "formation" to { w -> w.formationsById.keys },
        "ship" to { w -> w.ships.map { it.id }.toSet() },
        "squadron" to { w -> w.squadronsById.keys },
        "order" to { w -> w.orders.map { it.id }.toSet() },
        "training" to { w -> w.trainingOrders.map { it.id }.toSet() },
        "mission" to { w -> w.missions.map { it.id }.toSet() },
        "journey" to { w -> w.journeys.map { it.id }.toSet() },
        "custody" to { w -> w.custody.map { it.id }.toSet() },
        "operation" to { w -> (w.jointOperations.map { it.id } + w.corridor.id).toSet() },
        "encounter" to { w -> w.encounters.map { it.id }.toSet() },
    )

    fun anchor(w: WorldState): WorldState {
        val known = HashMap<String, Set<EntityId>>()
        fun gone(id: EntityId): Boolean {
            val kind = id.value.substringBefore('.')
            val all = FLEETING[kind] ?: return false
            return id !in known.getOrPut(kind) { all(w) }
        }
        if (w.dispatches.none { gone(it.subjectId) }) return w
        return w.copy(dispatches = w.dispatches.map { if (gone(it.subjectId)) it.copy(subjectId = it.systemId ?: w.playerId) else it })
    }
}
