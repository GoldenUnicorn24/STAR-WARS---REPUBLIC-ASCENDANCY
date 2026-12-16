package ascendancy.data

import ascendancy.model.*

/**
 * Format 10 was written with two weapon catalogs: first with batteries, later with single hardpoints. A battle saved with batteries
 * continues with the hardpoints that replaced them. Nothing is repaired, reloaded or lost on the way: silenced weapons stay silent,
 * reload times go on, spent torpedoes stay spent and salvos in flight still arrive exactly once.
 */
internal object HardpointMigration {
    fun apply(world: WorldState): WorldState {
        val session = world.tactical ?: return world
        if (session.rules < TacticalSession.BATTERIES) return world
        val units = session.units.map(::unit)
        return if (units == session.units) world else world.copy(tactical = session.copy(units = units))
    }

    private fun unit(unit: TacticalUnit): TacticalUnit {
        val points = WeaponCatalog.of(unit.classId).hardpoints
        if (unit.weapons.isEmpty() || unit.weapons.map { it.id }.toSet() == points.map { it.id }.toSet() && unit.weapons.all { it.step == 0 }) return unit
        val load = points.sumOf { it.ammo }.coerceAtLeast(1)
        val left = unit.weapons.sumOf { it.ammo.coerceAtLeast(0) }
        return unit.copy(weapons = points.map { point ->
            val old = source(unit.weapons, point)
            // A salvo that was still being fired counts as fired.
            val wait = if (old == null) unit.weapons.maxOf { it.cooldown } else if (old.step > 0) point.cooldown else old.cooldown
            BatteryState(point.id, wait.coerceIn(0, point.cooldown), (point.ammo.toLong() * left / load).toInt().coerceIn(0, point.ammo),
                old?.out ?: unit.weapons.all { it.out }, target = old?.target)
        })
    }

    /** The battery that stood for this hardpoint: same kind of weapon, then the nearest side. */
    private fun source(old: List<BatteryState>, point: Hardpoint): BatteryState? {
        old.find { it.id == point.id }?.let { return it }
        val place = point.id.split('.').map { PLACES[it] ?: it }
        return old.filter { point.weaponType in kinds(it.id) }.maxByOrNull { battery ->
            val side = battery.id.substringAfterLast('.').let { PLACES[it] ?: it }
            place.indexOf(side).let { if (it < 0) 0 else if (it == place.lastIndex && place.size > 2) 1 else 2 }
        }
    }

    private val PLACES = mapOf("stern" to "aft", "prow" to "bow", "fwd" to "bow", "top" to "dorsal")

    private fun kinds(battery: String): Set<WeaponType> = when {
        battery.startsWith("ion.pd") -> setOf(WeaponType.ION)
        else -> when (battery.substringBefore('.')) {
            "heavy", "prow" -> setOf(WeaponType.HEAVY_TURBOLASER)
            "medium", "turbolaser" -> setOf(WeaponType.TURBOLASER, WeaponType.LIGHT_TURBOLASER)
            "twin", "single", "dual", "bow", "stern" -> setOf(WeaponType.LIGHT_TURBOLASER)
            "quad", "laser" -> setOf(WeaponType.HEAVY_LASER, WeaponType.FIGHTER_LASER)
            "ion" -> setOf(WeaponType.HEAVY_ION)
            "torpedo", "missile" -> setOf(WeaponType.TORPEDO, WeaponType.MISSILE)
            "pd" -> setOf(WeaponType.POINT_DEFENSE)
            else -> emptySet()
        }
    }
}
