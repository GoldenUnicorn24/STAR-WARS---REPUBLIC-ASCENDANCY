package ascendancy.simulation

import ascendancy.model.*

/**
 * The one sentence a commander should read first. It looks at the state of the own side and not at the newest line of the log: a ship that is about to be lost
 * stays on top while fighters come and go. Nothing here changes the battle.
 */
object BattleWatch {
    enum class Level { INFO, CAUTION, DANGER }
    data class Warning(val level: Level, val text: String, val unit: EntityId? = null)

    /** Everything that needs attention, the most pressing first. */
    fun all(s: TacticalSession): List<Warning> {
        val own = s.units.filter { it.attacker == s.playerAttacks && it.active && !it.ward }; val ships = own.filter { it.warship }; val wings = own.filter { it.squadron }
        fun leaving(u: TacticalUnit) = u.order == TacticalOrderKind.RETREAT
        return ships.filter { it.hullPct < 35 && !leaving(it) }.sortedBy { it.hullPct }.map { Warning(Level.DANGER, "${it.name}: Hülle ${it.hullPct} %. Rückzug ${if (it.canJump) "erwägen" else "nicht möglich"}.", it.id) } +
            ships.filter { it.hullPct in 35..69 && it.shieldPct == 0 }.sortedBy { it.hullPct }.map { Warning(Level.CAUTION, "${it.name} ohne Schilde, Hülle ${it.hullPct} %", it.id) } +
            wings.filter { w -> !w.docked && w.carrierId != null && s.unitsById[w.carrierId]?.active != true }.map { Warning(Level.CAUTION, "${it.name} hat kein Deck mehr", it.id) } +
            ships.filter { it.disrupted > 0 && it.hullPct >= 35 }.map { Warning(Level.CAUTION, "Ionenstörung auf ${it.name}", it.id) } +
            wings.filter { !it.docked && it.hullPct < 40 && it.hull > 0 }.sortedBy { it.hullPct }.map { Warning(Level.CAUTION, "${it.name}: noch ${TacticalEngine.crafts(it)} Maschinen", it.id) }
    }

    fun top(s: TacticalSession): Warning { val found = all(s); val first = found.firstOrNull() ?: return Warning(Level.INFO, s.log.lastOrNull().orEmpty()); val rest = found.map { it.unit }.distinct().size - 1
        return if (rest > 0) first.copy(text = "${first.text} · $rest weitere") else first }
}
