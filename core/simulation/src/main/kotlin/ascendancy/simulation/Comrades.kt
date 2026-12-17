package ascendancy.simulation

import ascendancy.model.*

/**
 * Who was there together remembers it: officers and companions on the fleet that the player was aboard of. Only what has really
 * happened is kept, with place, day and result. A lost battle is no grudge against the player.
 */
internal object Comrades {
    private fun crew(w: WorldState, fleet: EntityId) = (w.shipsByFleet[fleet].orEmpty().mapNotNull { it.commanderId } + w.people.filter { it.aboard == fleet }.map { it.id })
        .toSet() - w.playerId - w.captivity.keys

    private fun shared(w: WorldState, people: Set<EntityId>, place: EntityId, note: String, won: Boolean): WorldState {
        if (people.isEmpty()) return w
        return w.copy(
            people = w.people.map { p -> if (p.id !in people) p else p.remembering(CharacterMemory(w.hour, w.playerId, EventKind.OFFENSIVE, if (won) 3 else 1, place, note)) },
            relationships = w.relationships.map { b -> if (b.from !in people || b.to != w.playerId) b else b.copy(trust = (b.trust + 1).coerceAtMost(100), respect = (b.respect + if (won) 2 else 0).coerceAtMost(100)) })
    }

    fun afterBattle(before: WorldState, w: WorldState, report: BattleReport): WorldState {
        val fleet = before.player.aboard ?: return w
        if (fleet !in report.attackerFleetIds + report.defenderFleetIds) return w
        val won = report.victorFactionId == w.player.factionId
        // Whoever was taken or is on another ship now was there all the same, as long as they are free.
        val people = crew(before, fleet).filter { it in w.peopleById && it !in w.captivity }.toSet()
        return shared(w, people, report.systemId, "Raumgefecht über ${w.system(report.systemId).name}, ${if (won) "der Orbit war unser" else "wir mussten weichen"}", won)
    }

    fun afterGround(before: WorldState, w: WorldState, report: GroundReport): WorldState {
        val own = report.attackerFactionId == w.player.factionId
        val troops = report.formations.mapNotNull { before.formationsById[it] }
        val fleet = before.player.aboard?.takeIf { id -> before.fleetsById[id]?.systemId == report.systemId && troops.any { it.embarkedFleetId == id } }
        if (!report.led && fleet == null) return w
        val people = (troops.mapNotNull { it.commanderId } + fleet?.let { crew(before, it) }.orEmpty()).filter { it != w.playerId && it in w.peopleById && it !in w.captivity && w.peopleById.getValue(it).factionId == w.player.factionId }.toSet()
        val won = (report.grade == GroundGrade.SUCCESS) == own
        return shared(w, people, report.systemId, "Bodeneinsatz auf ${w.system(report.systemId).name}, ${if (won) "das Ziel war erreicht" else "es hat nicht gereicht"}", won)
    }
}
