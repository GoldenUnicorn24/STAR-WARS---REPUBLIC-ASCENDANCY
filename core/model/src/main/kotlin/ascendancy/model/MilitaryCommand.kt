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
enum class TaskForceStatus(val label: String) {
    ACTIVE("Einsatzbereit"),
    DEPLOYED("Im Einsatz"),
    STANDBY("Bereitschaft"),
    DISSOLVED("Aufgelöst"),
}

@Serializable
enum class TaskForceSpecialization(val label: String) {
    ASSAULT("Stoßverband"),
    RECON("Aufklärung"),
    ESCORT("Geleitschutz"),
    GARRISON("Sektorsicherung"),
    SPECIAL_OPS("Spezialoperationen"),
    LOGISTICS("Nachschub & Rettung"),
}

@Serializable
enum class TaskForceEmblem(val label: String) {
    REPUBLIC_CREST("Republik-Wappen"),
    WOLF_PACK("Wolfsrudel"),
    TORRENT_SHIELD("Torrent-Schild"),
    STAR_LANCE("Sternenlanze"),
    JEDI_COMPASS("Jedi-Kompass"),
    CITADEL_TOWER("Zitadellenturm"),
}

/** First-class persistent task force with stable identity, emblem, mandate-bound units and real personnel (no free soldiers). */
@Serializable
data class TaskForce(
    val id: EntityId,
    val name: String,
    val designation: String? = null,
    val factionId: EntityId,
    val homePortSystemId: EntityId,
    val commanderId: EntityId,
    val deputyId: EntityId? = null,
    val status: TaskForceStatus = TaskForceStatus.ACTIVE,
    val specialization: TaskForceSpecialization = TaskForceSpecialization.ASSAULT,
    val motto: String? = null,
    val emblem: TaskForceEmblem = TaskForceEmblem.REPUBLIC_CREST,
    val fleetIds: List<EntityId> = emptyList(),
    val formationIds: List<EntityId> = emptyList(),
    val coreMemberIds: List<EntityId> = emptyList(),
    val createdHour: Long = 0L,
)

@Serializable
enum class StationKind(val label: String, val credits: Long, val alloy: Long, val defenseRating: Int, val hasPlanetaryShield: Boolean, val buildHours: Long = 48L) {
    DEFENSE_PLATFORM("Orbital-Verteidigungsplattform", 6_500, 140, 45, false, 48L),
    ORBITAL_SHIPYARD("Orbitaler Werftring", 14_000, 280, 60, false, 120L),
    SECTOR_CITADEL("Sektor-Zitadelle", 18_500, 360, 85, true, 168L),
    SHIELD_RELAY("Planetarer Schildgenerator", 9_500, 190, 55, true, 72L),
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
    val constructionRemainingHours: Long = 0L,
    val constructionTotalHours: Long = 0L,
) {
    val underConstruction: Boolean get() = constructionRemainingHours > 0L
    val operational: Boolean get() = !underConstruction && hull >= 25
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

    /** Unit-scoped 6-trooper core cadre (within 4–12): canonical heroes of other legions (Cody, Bly, Fives, Echo, Kix, Hevy) are NOT all handed to the player. */
    fun defaultCoreClones(factionId: EntityId, formationId: EntityId?, flagshipId: EntityId?): List<CloneTrooper> = listOf(
        CloneTrooper(EntityId("clone.ct-7567"), "CT-7567", "Rex", CloneRole.CAPTAIN, "Captain", factionId, formationId, flagshipId, morale = 92, canonicalPersonId = CanonicalNpcCatalog.REX),
        CloneTrooper(EntityId("clone.ct-4102"), "CT-4102", "Vex", CloneRole.ARC, "Sergeant", factionId, formationId, flagshipId, morale = 86),
        CloneTrooper(EntityId("clone.ct-4118"), "CT-4118", "Kestrel", CloneRole.SCOUT, "Corporal", factionId, formationId, flagshipId, morale = 84),
        CloneTrooper(EntityId("clone.ct-4144"), "CT-4144", "Rook", CloneRole.HEAVY, "Trooper", factionId, formationId, flagshipId, morale = 85),
        CloneTrooper(EntityId("clone.ct-4179"), "CT-4179", "Patch", CloneRole.MEDIC, "Sanitäter", factionId, formationId, flagshipId, morale = 87),
        CloneTrooper(EntityId("clone.ct-4193"), "CT-4193", "Anvil", CloneRole.ENGINEER, "Pionier", factionId, formationId, flagshipId, morale = 85),
    )
}
