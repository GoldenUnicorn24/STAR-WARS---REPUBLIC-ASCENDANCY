package ascendancy.simulation

import ascendancy.model.*

/**
 * The last 24 hours as far as they concern the player: the own career, the people who are close, the own units, the place, and turns of the war on the own side.
 * A reading of the chronicle, never a source of its own. An empty list is an answer too: it was a quiet day.
 */
object DayReview {
    enum class Near(val label: String) { SELF("Du"), CLOSE("Dein Umfeld"), UNIT("Dein Kommando"), PLACE("Vor Ort"), WAR("Der Krieg") }
    data class Entry(val event: WorldEvent, val near: Near)

    fun of(w: WorldState, hours: Int = 24, limit: Int = 5): List<Entry> {
        val close = w.relationshipsByPerson[w.playerId].orEmpty().filter { it.trust + it.sympathy >= 110 || it.types.any { t -> t in CLOSE } }.map { it.to }.toSet()
        val units = w.fleets.filter { w.attended(it) }.map { it.id.value } + w.groundFormations.filter { w.canCommandGround(w.playerId, it) }.map { it.id.value }
        val names = w.fleets.filter { w.attended(it) }.map { it.name } + w.ships.filter { s -> w.fleetsById[s.fleetId]?.let { w.attended(it) } == true }.map { it.name }
        val here = if (w.travelling(w.playerId)) null else w.player.locationId
        return w.chronicle.recent.asSequence().filter { w.hour - it.hour < hours && it.people.none { p -> p in w.hidden } }.mapNotNull { e ->
            val near = when {
                w.playerId in e.people -> Near.SELF
                e.people.any { it in close } -> Near.CLOSE
                e.triggerId?.value in units || names.any { it in e.effect } -> Near.UNIT
                e.systemId != null && e.systemId == here && e.kind.prominent -> Near.PLACE
                e.kind == EventKind.TERRITORY -> Near.WAR
                else -> null
            }
            near?.let { Entry(e, it) }
        }.distinctBy { it.event.effect }.sortedWith(compareBy<Entry> { it.near.ordinal }.thenByDescending { it.event.hour }).take(limit).toList()
    }
    private val CLOSE = setOf(RelationshipType.PARTNER, RelationshipType.SPOUSE, RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.FAMILY)
}
