package ascendancy.simulation

import ascendancy.model.*

/**
 * Who has the say in a system, kept apart: whom it belongs to, who stands on the ground, who holds the orbit, and whether traffic is cut off.
 * Everything is read from ships, troops and blockades that exist. Nothing here is stored.
 */
data class SystemControl(
    val owner: EntityId, val ground: EntityId, val orbit: Orbit, val orbitSide: EntityId?,
    /** Since when the orbit is closed, or null. A blockade is something else than an enemy ship in orbit. */
    val blockedSince: Long?,
    val garrison: Int, val invaders: Int,
    val kind: DefenceClass, /** Squads that are there and squads that should be there. */ val squads: Int, val wanted: Int,
) {
    enum class Orbit(val label: String) { NOBODY("niemand"), HELD("gehalten"), CONTESTED("umkämpft") }
    val occupied get() = owner != ground

    companion object {
        private val neutral = EntityId("faction.neutral")
        fun of(w: WorldState, id: EntityId): SystemControl {
            val system = w.system(id)
            val sides = w.fleets.filter { f -> f.systemId == id && f.voyage == null && w.shipsByFleet[f.id].orEmpty().any { it.condition > 0 } }.map { it.factionId }.filter { it != neutral }.toSet()
            val troops = w.groundFormations.filter { it.systemId == id && it.embarkedFleetId == null && it.totalElements > 0 }
            return SystemControl(system.ownerId, system.controllerId, when { sides.isEmpty() -> Orbit.NOBODY; sides.size > 1 -> Orbit.CONTESTED; else -> Orbit.HELD }, sides.singleOrNull(),
                w.blockades[id], troops.filter { it.factionId == system.controllerId }.sumOf { it.manpower }, troops.filter { it.factionId != system.controllerId && it.factionId != neutral }.sumOf { it.manpower },
                Defence.classOf(w, system), troops.filter { it.factionId == system.controllerId }.sumOf { it.totalElements }, Defence.wanted(w, system))
        }
    }
}
