package ascendancy.model

import java.util.concurrent.atomic.AtomicReferenceArray

/**
 * The lookup tables of a world, kept as long as the list they were made from is the same object. One step of the clock makes dozens of copies of the world and
 * most of them change a single list. Without this every copy sorted all people, ships and offices again, on the clock and once more for the page that shows it.
 * It never answers for another list: the list itself is the key. All copies are equal in the eyes of a comparison, because nothing in here is content.
 */
class SharedIndexes {
    enum class Slot { COMMANDS_BY_ORGANIZATION, PEOPLE_BY_ID, ORGANIZATIONS_BY_ID, POSITIONS_BY_ID, ROLES_BY_ID, RANKS_BY_ID, SYSTEMS_BY_ID, FLEETS_BY_ID, YARDS_BY_ID, HULLS_BY_ID, SHIPS_BY_FLEET, MEMBERSHIPS_BY_PERSON, APPOINTMENTS_BY_PERSON, RELATIONSHIPS_BY_PERSON, ORDERS_LIST_BY_YARD, FORMATIONS_BY_ID, FACILITIES_BY_ID, SQUADRONS_BY_ID, CAPTIVITY, ROUTES_BY_SYSTEM }
    private class Kept(val key: Any, val value: Any)
    private val kept = AtomicReferenceArray<Kept?>(Slot.entries.size)

    @Suppress("UNCHECKED_CAST")
    fun <K : Any, V : Any> of(slot: Slot, key: K, make: (K) -> V): V {
        val old = kept.get(slot.ordinal)
        if (old != null && old.key === key) return old.value as V
        return make(key).also { kept.set(slot.ordinal, Kept(key, it)) }
    }

    private data class Seats(val seats: List<List<EntityId>>)
    @Volatile private var land: Triple<Seats, List<Route>, Map<EntityId, Map<EntityId, EntityId>>>? = null

    /** Which command answers for which system. It follows from homes and routes alone, not from what the commands are doing. */
    internal fun areas(w: WorldState): Map<EntityId, Map<EntityId, EntityId>> {
        val now = Seats(w.commands.map { listOf(it.id, it.home, it.organizationId, w.organizationsById.getValue(it.organizationId).factionId) })
        land?.let { (seats, routes, map) -> if (routes === w.routes && seats == now) return map }
        return areas_(w).also { land = Triple(now, w.routes, it) }
    }
    private fun areas_(w: WorldState) = ascendancy.model.areas(w)

    override fun equals(other: Any?) = other is SharedIndexes
    override fun hashCode() = 0
    override fun toString() = "SharedIndexes"
}
