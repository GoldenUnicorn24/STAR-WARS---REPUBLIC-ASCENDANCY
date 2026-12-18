package ascendancy.model

import kotlinx.serialization.Serializable

/** Scenario balance units, not historical or canonical specifications. */
data class ClassProfile(
    val hull: Hull, val allegiance: Allegiance, val crew: Int, val hangar: Int,
    val cargo: Int, val supplyPerLeg: Int, val shields: Int, val sensors: Int, val strength: Int,
)

object NavalCatalog {
    private fun profile(
        key: String, name: String, role: String, credits: Long, alloy: Long, hours: Int,
        crew: Int, hangar: Int, cargo: Int, use: Int, shields: Int, sensors: Int, strength: Int,
        side: Allegiance = Allegiance.REPUBLIC,
    ) = ClassProfile(
        Hull(EntityId("hull.$key"), name, role, Resources(credits, alloy, 0), hours, AssetId("ship.$key")),
        side, crew, hangar, cargo, use, shields, sensors, strength,
    )

    val profiles = listOf(
        profile("venator", "Venator", "Träger und Flaggschiff", 18000, 320, 120, 7400, 12, 8, 8, 90, 8, 86),
        profile("arquitens", "Arquitens", "Leichter Kreuzer für Geleitschutz", 4800, 90, 48, 720, 0, 2, 5, 40, 6, 40),
        profile("pelta", "Pelta", "Fregatte für Flottenversorgung", 3200, 65, 36, 380, 0, 12, 4, 36, 5, 22),
        profile("acclamator", "Acclamator", "Angriffstransporter", 11000, 210, 84, 2200, 4, 20, 7, 68, 6, 60),
        profile("consular", "Consular", "Diplomatischer Kurier", 1800, 30, 18, 60, 0, 1, 3, 18, 5, 8),
        profile("cr90", "CR90", "Korvette für schnellen Geleitschutz", 2600, 48, 24, 150, 0, 3, 4, 25, 7, 23),
        profile("providence", "Providence", "Führungsschiff", 20500, 350, 132, 5400, 10, 10, 8, 92, 9, 94, Allegiance.SEPARATIST),
        profile("munificent", "Munificent", "Kommunikationsfregatte", 5200, 90, 48, 620, 0, 4, 5, 44, 9, 48, Allegiance.SEPARATIST),
        profile("recusant", "Recusant", "Leichter Zerstörer", 8100, 155, 72, 980, 0, 4, 6, 60, 7, 66, Allegiance.SEPARATIST),
        profile("lucrehulk", "Lucrehulk", "Schwerer Träger", 28000, 480, 168, 8600, 24, 28, 10, 100, 8, 90, Allegiance.SEPARATIST),
    ).associateBy { it.hull.id }

    fun upgrade(world: WorldState): WorldState {
        val missing = profiles.values.map { it.hull }.filterNot { it.id in world.hullsById }
        return if (missing.isEmpty()) world else world.copy(hulls = world.hulls + missing)
    }

    fun permitted(world: WorldState, yard: Shipyard, hull: Hull): Boolean {
        val profile = profiles[hull.id] ?: return false
        if (world.rules.mode == GameMode.CREATIVE) return true
        if (world.factions.singleOrNull { it.id == yard.factionId }?.allegiance != profile.allegiance) return false
        return when (hull.id.value) {
            "hull.cr90" -> yard.systemId.value == "system.corellia"
            "hull.acclamator" -> yard.systemId.value in setOf("system.kuat", "system.rothana")
            "hull.consular" -> yard.systemId.value == "system.kuat"
            "hull.providence", "hull.lucrehulk" -> yard.systemId.value == "system.geonosis"
            "hull.munificent", "hull.recusant" -> yard.systemId.value in setOf("system.geonosis", "system.muunilinst", "system.cato-neimoidia")
            else -> true
        }
    }
    fun filter(
        world: WorldState,
        yard: Shipyard,
        allegiance: Allegiance? = null,
        query: String = "",
        onlyPermitted: Boolean = false,
    ): List<Hull> {
        val q = query.trim()
        return world.hulls.filter { hull ->
            val profile = profiles[hull.id] ?: return@filter false
            (allegiance == null || profile.allegiance == allegiance) &&
                (!onlyPermitted || permitted(world, yard, hull)) &&
                (q.isBlank() || hull.name.contains(q, true) || hull.specification.contains(q, true))
        }
    }
}

@Serializable
enum class FormationTier(val label: String) {
    SECTOR_FLEET("Sektorflotte"),
    TASK_FORCE("Einsatzverband"),
    FLOTILLA("Flottille"),
    RESERVE("Reserve"),
}

@Serializable
data class ShipSystems(
    val engines: Int = 100, val hyperdrive: Int = 100, val shields: Int = 100,
    val weapons: Int = 100, val sensors: Int = 100, val hangar: Int? = null,
    val crew: Int,
    /** Provisions and spare parts in percent. */
    val supply: Int = 100,
    val ammo: Int = 100,
    val fuel: Int = 100,
) {
    companion object {
        fun initial(hullId: EntityId, condition: Int): ShipSystems {
            val profile = NavalCatalog.profiles[hullId]
            return ShipSystems(
                engines = condition, hyperdrive = condition, shields = condition, weapons = condition, sensors = condition,
                hangar = condition.takeIf { (profile?.hangar ?: 0) > 0 }, crew = profile?.crew ?: 1,
            )
        }
    }
}

val Ship.profile get() = NavalCatalog.profiles.getValue(hullId)
val Ship.readiness: Int get() = with(systems) {
    listOfNotNull(condition, engines, hyperdrive, shields, weapons, sensors, hangar, 100 * crew / profile.crew.coerceAtLeast(1), minOf(supply, ammo, fuel))
        .average().toInt()
}
val Ship.rangeInLegs get() = systems.fuel / profile.supplyPerLeg
val Ship.fuelPerLeg get() = 4L + (100 - readiness) / 20 + if (wear >= 80) 2 else if (wear >= 50) 1 else 0
/** What only a yard can repair. Shields are not part of it, they come back by themselves. */
val Ship.damage get() = with(systems) {
    listOfNotNull(condition, engines, hyperdrive, weapons, sensors, hangar).sumOf { 100 - it }
}
val Ship.repairHours get() = 2 + (damage + 3) / 4
val Ship.repairCost get() = Resources(20L * damage, (damage + 3L) / 4L, 0)
val Ship.missingCrew get() = (profile.crew - systems.crew).coerceAtLeast(0)
fun Ship.crewReplacementCost(atFriendlyYard: Boolean): Resources =
    Resources(missingCrew.toLong() * if (atFriendlyYard) 2L else 3L, 0, 0)
/**
 * Hyperspace jump capability is strictly separated from combat capability.
 * Damaged hangars, weapons, shields, or sensors do NOT block normal travel.
 */
val Ship.minJumpCrew get() = (profile.crew + JumpThresholds.MIN_CREW_DIVISOR - 1) / JumpThresholds.MIN_CREW_DIVISOR
val Ship.hasJumpCrew get() = systems.crew * JumpThresholds.MIN_CREW_DIVISOR >= profile.crew
val Ship.canJump get() = condition >= JumpThresholds.MIN_HULL &&
    systems.engines >= JumpThresholds.MIN_ENGINES &&
    systems.hyperdrive >= JumpThresholds.MIN_HYPERDRIVE
val Ship.canFight get() = condition >= JumpThresholds.COMBAT_MIN_HULL &&
    systems.weapons >= JumpThresholds.COMBAT_MIN_WEAPONS &&
    systems.engines >= JumpThresholds.COMBAT_MIN_ENGINES &&
    hasJumpCrew
val Ship.canOperateHangar get() = systems.hangar == null || systems.hangar >= 25
fun WorldState.activeEmergencyOrderFor(shipId: EntityId): EmergencyOrder? =
    emergencyOrders.firstOrNull { it.status == EmergencyOrderStatus.ACTIVE && (it.shipId == shipId || it.helperShipId == shipId) }
fun WorldState.inRepair(ship: Ship) = orders.any { it.repairOf == ship.id } || activeEmergencyOrderFor(ship.id) != null
