package ascendancy.simulation

import ascendancy.model.*

/** What is known about an assignment before it is accepted: the way, the enemy, the odds and what it brings. */
data class DutyOutlook(val travelHours: Int?, val fuel: Long, val ownShips: Int, val enemyShips: Int, val odds: IntRange?, val grant: Resources?) {
    val contact get() = enemyShips > 0

    companion object {
        fun of(w: WorldState, d: Duty): DutyOutlook {
            val fleet = d.fleet?.let { w.fleetsById[it] }
            val plan = if (fleet == null || d.kind == DutyKind.BUILDUP || fleet.systemId == d.system) null else (MilitaryRules.issueMission(w, w.playerId, fleet.id,
                if (d.kind == DutyKind.ESCORT || d.kind == DutyKind.PATROL) MissionKind.ESCORT else MissionKind.ATTACK, d.system) as? Quote.Available)?.value
            val enemies = if (d.kind != DutyKind.STRIKE) emptyList() else w.fleets.filter { it.systemId == d.system && it.voyage == null &&
                MilitaryRules.isHostileFaction(w, w.player.factionId, it.factionId) && !w.shipsByFleet[it.id].isNullOrEmpty() }
            val forecast = if (fleet == null || enemies.isEmpty()) null else CombatEngine.forecast(w, setOf(fleet.id), enemies.map { it.id }.toSet(), d.system)
            return DutyOutlook(plan?.hours, plan?.fuel ?: 0, fleet?.let { w.shipsByFleet[it.id].orEmpty().size } ?: 0, enemies.sumOf { w.shipsByFleet[it.id].orEmpty().size },
                forecast?.let { it.minWinPct..it.maxWinPct }, DutyGrants.full(w, d))
        }
    }
}
