package ascendancy.simulation

import ascendancy.model.*

/** One question to the galaxy map. Only the systems that answer it stay, so that the map never shows everything at once. */
enum class MapLens(val label: String, val none: String, val about: String) {
    ALL("Alles", "", ""),
    CONTESTED("Umkämpft", "Zurzeit wird nirgends gekämpft.", "wo gekämpft wird, der Orbit gesperrt oder eine Welt besetzt ist"),
    MINE("Meine Verbände", "Dir untersteht kein Verband.", "wo deine Verbände und Truppen stehen oder hinfliegen"),
    TRAVEL("Reisen", "Niemand von deinen Leuten ist unterwegs.", "wo du oder deine Leute unterwegs sind"),
    FLEETS("Flotten", "Keine eigene Flotte im Orbit.", "mit Schiffen der eigenen Seite im Orbit"),
    GROUND("Bodenoperationen", "Keine Bodenoperation und keine eigenen Truppen am Boden.", "mit Bodengefechten oder eigenen Truppen"),
    ORDERS("Aufträge", "Kein Auftrag und keine offene Operation.", "Ziele deiner Aufträge, Angebote und Operationen"),
    SUPPLY("Nachschub", "Kein eigener Stützpunkt erreichbar.", "wo eigene Schiffe versorgt werden können"),
    ALLIES("Verbündete", "Kein verbündetes Kommando in eigenen Systemen.", "mit Verbänden verbündeter Kommandos"),
    REBUILD("Wiederaufbau", "Keine Welt wird wieder aufgebaut.", "die nach Kämpfen wieder aufgebaut werden"),
    ;

    fun systems(w: WorldState): Set<EntityId> {
        val side = w.player.factionId
        fun manned(f: Fleet) = w.shipsByFleet[f.id].orEmpty().isNotEmpty()
        return when (this) {
            ALL -> w.systems.map { it.id }
            CONTESTED -> w.battles.map { it.systemId } + w.groundOperations.map { it.systemId } + w.blockades.keys + w.systems.filter { it.occupied }.map { it.id }
            MINE -> w.fleets.filter { w.attended(it) && manned(it) }.flatMap { f -> f.voyage?.let { listOf(it.legs.first(), it.legs.last()) } ?: listOf(f.systemId) } +
                w.groundFormations.filter { !it.garrison && it.totalElements > 0 && w.canCommandGround(w.playerId, it) && w.commands.none { c -> c.organizationId == it.organizationId && w.independent(c) } }.map { it.systemId }
            TRAVEL -> w.fleets.filter { w.attended(it) }.mapNotNull { it.voyage }.flatMap { it.legs } + w.journeys.filter { it.personId == w.playerId || w.relationshipsByPerson[w.playerId].orEmpty().any { b -> b.to == it.personId } && it.personId !in w.hidden }.flatMap { it.legs }
            FLEETS -> w.fleets.filter { it.voyage == null && it.factionId == side && manned(it) }.map { it.systemId }
            GROUND -> w.groundOperations.map { it.systemId } + w.groundFormations.filter { !it.garrison && it.factionId == side && it.embarkedFleetId == null && it.totalElements > 0 }.map { it.systemId }
            ORDERS -> listOfNotNull(w.service.active?.takeUnless { it.phase.terminal }?.system) + (if (w.service.active == null) DutyDesk.offers(w).map { it.system } else emptyList()) +
                w.jointOperations.filter { it.open && it.commanderId == w.playerId }.map { it.target } + listOfNotNull(w.corridor.systemId.takeIf { w.corridor.status == CorridorStatus.DISRUPTED })
            SUPPLY -> w.systems.filter { LogisticsDesk.base(w, it.id, side) && it.id !in w.blockades }.map { it.id }
            ALLIES -> w.fleets.filter { it.voyage == null && it.factionId == side && manned(it) && !w.attended(it) && w.system(it.systemId).controllerId == side }.map { it.systemId }
            REBUILD -> w.systems.filter { it.economy?.rebuild != null }.map { it.id }
        }.toSet()
    }
}
