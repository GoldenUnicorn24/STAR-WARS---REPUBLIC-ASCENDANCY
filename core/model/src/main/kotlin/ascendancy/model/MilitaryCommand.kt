package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class CloneRole(val label: String) {
    COMMANDER("Clone Commander"),
    CAPTAIN("Clone Captain"),
    ARC("ARC-Trooper"),
    HEAVY("Schwerer Schütze"),
    MEDIC("Sanitäter"),
    PILOT("Staffelpilot"),
    SCOUT("Aufklärer"),
    ENGINEER("Pionier"),
}

@Serializable
enum class CloneStatus(val label: String) {
    ACTIVE("Einsatzbereit"),
    WOUNDED("Verwundet"),
    KIA("Gefallen"),
    RESERVE("Reserve"),
}

/** Individual core clone trooper (4–12 core cadre) with CT-number, callsign, assignment, and real service record. */
@Serializable
data class CloneTrooper(
    val id: EntityId,
    val ctNumber: String,
    val callsign: String,
    val role: CloneRole,
    val rankLabel: String,
    val factionId: EntityId,
    val formationId: EntityId? = null,
    val shipId: EntityId? = null,
    val status: CloneStatus = CloneStatus.ACTIVE,
    val morale: Int = 85,
    val missions: Int = 0,
    val awards: List<EntityId> = emptyList(),
    val canonicalPersonId: EntityId? = null,
    val taskForceName: String? = null,
    val trust: Int = 70,
    val experience: Int = 0,
)

@Serializable
enum class StationKind(val label: String, val credits: Long, val alloy: Long, val defenseRating: Int, val hasPlanetaryShield: Boolean) {
    DEFENSE_PLATFORM("Orbital-Verteidigungsplattform", 6_500, 140, 45, false),
    ORBITAL_SHIPYARD("Orbitaler Werftring", 14_000, 280, 60, false),
    SECTOR_CITADEL("Sektor-Zitadelle", 18_500, 360, 85, true),
    SHIELD_RELAY("Planetarer Schildgenerator", 9_500, 190, 55, true),
}

@Serializable
data class OrbitalStation(
    val id: EntityId,
    val name: String,
    val systemId: EntityId,
    val factionId: EntityId,
    val kind: StationKind,
    val hull: Int = 100,
    val shieldGenerator: Int = 100,
    val planetaryShield: Boolean = kind.hasPlanetaryShield,
    val defenseRating: Int = kind.defenseRating,
) {
    val operational: Boolean get() = hull >= 25
    val shieldActive: Boolean get() = operational && planetaryShield && shieldGenerator >= 30
}

@Serializable
enum class OrbitalSupportKind(val label: String, val ammoCostPct: Int, val credits: Long) {
    PRECISION_STRIKE("Präzisions-Orbitalbeschuss", 15, 350),
    SHIELD_SUPPRESSION("Schildunterdrückung", 18, 450),
    SUPPLY_DROP("Orbitaler Nachschubabwurf", 8, 250),
    MEDEVAC("Orbital-Medevac", 5, 200),
}

@Serializable
enum class QuartersTier(val label: String, val comfort: Int, val costCredits: Long) {
    BARRACKS("Truppenquartier", 55, 0),
    OFFICER_CABIN("Offizierskajüte", 75, 400),
    FLAGSHIP_SUITE("Flaggschiff-Quartier", 90, 1_200),
    COMMAND_CITADEL("Kommando-Quartier", 95, 2_400),
}

@Serializable
data class QuartersAssignment(
    val personId: EntityId,
    val systemId: EntityId,
    val shipId: EntityId? = null,
    val tier: QuartersTier = QuartersTier.OFFICER_CABIN,
    val comfort: Int = tier.comfort,
)

@Serializable
enum class AwardKind(val label: String, val moraleBonus: Int) {
    CHANCELLORS_SERVICE_MEDAL("Kanzler-Verdienstmedaille", 12),
    REPUBLIC_VALOR_CROSS("Republikanisches Tapferkeitskreuz", 15),
    DEFENSE_OF_THE_CORE("Kernwelt-Verteidigungsspange", 10),
    CAMPAIGN_STAR("Feldzugstern", 8),
    CITADEL_COMMENDATION("Belobigung der Zitadelle", 6),
}

@Serializable
data class MilitaryAward(
    val id: EntityId,
    val recipientId: EntityId,
    val recipientName: String,
    val kind: AwardKind,
    val citation: String,
    val awardedHour: Long,
    val grantedBy: EntityId,
)

object MilitaryCommandCatalog {
    const val MIN_CORE_CLONES = 4
    const val MAX_CORE_CLONES = 12

    /** Initial 8 core clones (within 4–12 cadre) with authentic CT-numbers and callsigns. */
    fun defaultCoreClones(factionId: EntityId, formationId: EntityId?, flagshipId: EntityId?): List<CloneTrooper> = listOf(
        CloneTrooper(EntityId("clone.ct-7567"), "CT-7567", "Rex", CloneRole.CAPTAIN, "Captain", factionId, formationId, flagshipId, morale = 92, canonicalPersonId = CanonicalNpcCatalog.REX),
        CloneTrooper(EntityId("clone.ct-2224"), "CT-2224", "Cody", CloneRole.COMMANDER, "Marshal Commander", factionId, formationId, flagshipId, morale = 94),
        CloneTrooper(EntityId("clone.ct-5555"), "CT-5555", "Fives", CloneRole.ARC, "ARC-Trooper", factionId, formationId, flagshipId, morale = 90),
        CloneTrooper(EntityId("clone.ct-1409"), "CT-1409", "Echo", CloneRole.ARC, "ARC-Trooper", factionId, formationId, flagshipId, morale = 89),
        CloneTrooper(EntityId("clone.ct-5597"), "CT-5597", "Jesse", CloneRole.SCOUT, "Corporal", factionId, formationId, flagshipId, morale = 86),
        CloneTrooper(EntityId("clone.ct-6116"), "CT-6116", "Kix", CloneRole.MEDIC, "Sanitäter", factionId, formationId, flagshipId, morale = 88),
        CloneTrooper(EntityId("clone.ct-782"), "CT-782", "Hevy", CloneRole.HEAVY, "Trooper", factionId, formationId, flagshipId, morale = 85),
        CloneTrooper(EntityId("clone.ct-327"), "CT-327", "Bly", CloneRole.COMMANDER, "Commander", factionId, formationId, flagshipId, morale = 90),
    )
}
