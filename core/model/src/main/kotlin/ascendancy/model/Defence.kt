package ascendancy.model

/**
 * How a world is defended. The class follows from what the world is in this campaign: its yards and schools, its weight and its people.
 * All figures are values of this game, not canon.
 */
enum class DefenceClass(val label: String, val squads: Int) {
    CAPITAL("Regierungssitz", 8), BASE("Werft oder Stützpunkt", 4), TRADE("Handelszentrum", 3), RIM("Randwelt", 2), UNINHABITED("unbewohnt", 0),
}

object Defence {
    private const val TRADE_PEOPLE = 2_000_000_000L
    private const val LOSSES = 90 * 24L

    fun classOf(w: WorldState, system: StarSystem): DefenceClass {
        val people = system.economy?.population?.let { it.civilian + it.industrial + it.service } ?: 0L
        val base = w.shipyards.any { it.systemId == system.id } || w.facilities.any { it.systemId == system.id && it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY, FacilityKind.BASE) }
        return when {
            base -> DefenceClass.BASE
            system.strategicValue >= 98 -> DefenceClass.CAPITAL
            people == 0L -> DefenceClass.UNINHABITED
            people >= TRADE_PEOPLE || system.strategicValue >= 85 -> DefenceClass.TRADE
            else -> DefenceClass.RIM
        }
    }

    /** Squads a world should have. Neutral worlds keep order themselves and are no part of the war. */
    fun wanted(w: WorldState, system: StarSystem): Int = reasons(w, system).sumOf { it.squads }.coerceIn(0, 12)

    data class Reason(val label: String, val squads: Int)

    /** Why a world needs the garrison it needs, so that the player can follow the number. */
    fun reasons(w: WorldState, system: StarSystem): List<Reason> {
        val side = w.factions.find { it.id == system.controllerId }?.allegiance
        if (side == null || side == Allegiance.NEUTRAL) return emptyList()
        val kind = classOf(w, system); if (kind.squads == 0) return emptyList()
        return buildList {
            add(Reason(kind.label, kind.squads))
            if ((system.economy?.security ?: 75) < 50) add(Reason("unruhige Lage", 1))
            val enemy = w.routesBySystem[system.id].orEmpty().map { if (it.from == system.id) it.to else it.from }.any { id ->
                val other = w.factions.find { it.id == w.system(id).controllerId }?.allegiance
                other != null && other != side && other != Allegiance.NEUTRAL }
            if (enemy) add(Reason("Feind an der nächsten Route", 1))
            if (w.groundReports.any { it.systemId == system.id && w.hour - it.endHour < LOSSES }) add(Reason("Kämpfe der letzten 90 Tage", 1))
            // A ruined world cannot feed and house a full garrison.
            if ((system.economy?.infrastructure ?: 75) < 50) add(Reason("zerstörte Infrastruktur", -1))
        }
    }

    /** The garrison of a world: troops that stay there. A landing regiment passing through is none. */
    fun of(w: WorldState, system: EntityId, side: EntityId? = w.systemsById[system]?.controllerId): GroundFormation? = w.groundFormations.firstOrNull { it.garrison && it.systemId == system && it.factionId == side }

    /** Which command answers for the garrison of this world. */
    fun command(w: WorldState, system: StarSystem, side: EntityId = system.controllerId): SectorCommand? = w.areas[side]?.get(system.id)?.let { id -> w.commands.find { it.id == id } }

    fun unit(allegiance: Allegiance, number: Int): EntityId = EntityId("unit." + if (allegiance == Allegiance.REPUBLIC) (if (number % 4 == 3) "at-rt" else "clone-p1") else if (number % 3 == 2) "b2" else "b1")

    fun shell(w: WorldState, system: StarSystem, id: EntityId): GroundFormation? {
        val command = command(w, system) ?: return null
        return GroundFormation(id, "Garnison ${system.name}", system.controllerId, command.organizationId, tier = GroundTier.COMPANY, systemId = system.id, garrison = true)
    }

    /**
     * A new campaign begins with the garrisons that the war of two years has left there. Old campaigns get none for free:
     * their commands raise them one after the other, from training and from their own budget.
     */
    fun install(start: WorldState): WorldState {
        if (start.commands.isEmpty() || start.groundFormations.any { it.garrison }) return start
        // Troops that have always been stationed on a world already are its garrison.
        val settled = start.groundFormations.filter { it.id.value.startsWith("cis.garrison") || it.id.value.startsWith("cis.army") }.map { it.systemId }.toSet()
        val made = start.systems.filter { it.id !in settled }.mapNotNull { system ->
            val count = wanted(start, system); val side = start.factions.first { it.id == system.controllerId }.allegiance
            if (count == 0) null else shell(start, system, EntityId("garrison.${system.id.value.removePrefix("system.")}"))?.copy(units = (0 until count).groupingBy { unit(side, it) }.eachCount(), readiness = 82, morale = 80, supply = 85)
        }
        return start.copy(groundFormations = start.groundFormations + made)
    }
}
