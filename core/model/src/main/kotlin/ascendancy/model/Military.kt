package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * V0.3 Military domain models for C1–C4:
 * - Multi-slot shipyard queue statuses
 * - Fighter & transport squadrons (`AirGroup`) with hangar capacity and era locks
 * - Strategic fleet orders (`FleetMission`)
 * - Deterministic multi-phase space combat (`SpaceBattle`, `BattleReport`)
 * - GAR & CIS ground formations (`GroundFormation`), training orders (`TrainingOrder`),
 *   and deterministic ground operations (`GroundOperation`, `GroundReport`)
 *
 * All numeric stats are explicit scenario game-balance values, not canonical measurements.
 */

@Serializable
enum class OrderStatus(val label: String) {
    QUEUED("Warteschlange"),
    ACTIVE("In Bearbeitung"),
}

// ---------------------------------------------------------------------------
// C3: Fighter & Transport Squadrons
// ---------------------------------------------------------------------------

data class SquadronSpec(
    val id: EntityId,
    val name: String,
    val role: String,
    val allegiance: Allegiance,
    val cost: Resources,
    val buildHours: Int,
    val hangarSlots: Int,
    val maxStrength: Int,
    val troopCapacity: Int,
    val heavyLift: Boolean,
    val attack: Int,
    val defense: Int,
    val unlockYear: Long, // 0 = 22 VSY, 1 = 21 VSY, 2 = 20 VSY
    val artwork: AssetId,
    val duty: SquadronRole = SquadronRole.SUPERIORITY,
) {
    /** Droids fly themselves. */
    val piloted get() = allegiance != Allegiance.SEPARATIST
    val eraLabel: String
        get() = when (unlockYear) {
            0L -> "22 VSY (Start)"
            1L -> "Ab 21 VSY"
            else -> "Ab ${22 - unlockYear} VSY"
        }
}

@Serializable
enum class SquadronRole(val label: String, val note: String) {
    SUPERIORITY("Raumüberlegenheit", "Sucht gegnerische Jäger und hält den Raum um die eigenen Schiffe frei."),
    INTERCEPTOR("Abfangjäger", "Schnell. Nimmt zuerst Bomber und Torpedoträger an."),
    ESCORT("Begleitjäger", "Große Reichweite. Deckt Bomber und greift mit Torpedos an."),
    BOMBER("Bomber", "Greift Großkampfschiffe an und kehrt zum Aufmunitionieren zurück."),
    TRANSPORT("Transport und Landung", "Bringt Truppen und Fahrzeuge zum Boden. Nimmt nicht am Raumgefecht teil."),
}

object SquadronCatalog {
    val specs: Map<EntityId, SquadronSpec> = listOf(
        SquadronSpec(
            id = EntityId("craft.v-19"),
            name = "V-19 Torrent",
            role = "Abfangjäger",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(900, 18, 0),
            buildHours = 12,
            hangarSlots = 1,
            maxStrength = 12,
            troopCapacity = 0,
            heavyLift = false,
            attack = 16,
            defense = 14,
            unlockYear = 0,
            artwork = AssetId("ship.v-19"),
            duty = SquadronRole.SUPERIORITY,
        ),
        SquadronSpec(
            id = EntityId("craft.laat-i"),
            name = "LAAT/i Kanonenboot",
            role = "Truppentransporter & Nahunterstützung",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1100, 22, 0),
            buildHours = 14,
            hangarSlots = 1,
            maxStrength = 6,
            troopCapacity = 180,
            heavyLift = false,
            attack = 12,
            defense = 18,
            unlockYear = 0,
            artwork = AssetId("ship.laat-i"),
            duty = SquadronRole.TRANSPORT,
        ),
        SquadronSpec(
            id = EntityId("craft.laat-c"),
            name = "LAAT/c Schwertransporter",
            role = "Fahrzeug- & AT-TE-Träger",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1250, 26, 0),
            buildHours = 16,
            hangarSlots = 1,
            maxStrength = 4,
            troopCapacity = 120,
            heavyLift = true,
            attack = 4,
            defense = 16,
            unlockYear = 0,
            artwork = AssetId("ship.laat-c"),
            duty = SquadronRole.TRANSPORT,
        ),
        SquadronSpec(
            id = EntityId("craft.arc-170"),
            name = "ARC-170",
            role = "Schwerer Langstreckenjäger",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1600, 30, 0),
            buildHours = 20,
            hangarSlots = 2,
            maxStrength = 12,
            troopCapacity = 0,
            heavyLift = false,
            attack = 26,
            defense = 22,
            unlockYear = 0,
            artwork = AssetId("ship.arc-170"),
            duty = SquadronRole.ESCORT,
        ),
        SquadronSpec(
            id = EntityId("craft.v-wing"),
            name = "V-Wing",
            role = "Hochgeschwindigkeits-Abfangjäger",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1400, 24, 0),
            buildHours = 16,
            hangarSlots = 1,
            maxStrength = 12,
            troopCapacity = 0,
            heavyLift = false,
            attack = 24,
            defense = 18,
            unlockYear = 0,
            artwork = AssetId("ship.v-wing"),
            duty = SquadronRole.INTERCEPTOR,
        ),
        SquadronSpec(
            id = EntityId("craft.vulture"),
            name = "Vulture-Droide",
            role = "Automatisierter Abfangjäger",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(650, 14, 0),
            buildHours = 10,
            hangarSlots = 1,
            maxStrength = 18,
            troopCapacity = 0,
            heavyLift = false,
            attack = 14,
            defense = 10,
            unlockYear = 0,
            artwork = AssetId("ship.vulture"),
            duty = SquadronRole.SUPERIORITY,
        ),
        SquadronSpec(
            id = EntityId("craft.hyena"),
            name = "Hyena-Bomber",
            role = "Droidenbomber",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(950, 20, 0),
            buildHours = 14,
            hangarSlots = 1,
            maxStrength = 12,
            troopCapacity = 0,
            heavyLift = false,
            attack = 22,
            defense = 12,
            unlockYear = 0,
            artwork = AssetId("ship.hyena"),
            duty = SquadronRole.BOMBER,
        ),
    ).associateBy { it.id }

    fun available(world: WorldState, yard: Shipyard, spec: SquadronSpec): Boolean {
        if (world.rules.mode == GameMode.CREATIVE) return true
        val allegiance = world.factions.singleOrNull { it.id == yard.factionId }?.allegiance ?: return false
        if (allegiance != spec.allegiance) return false
        // V0.4.3 Phase 2: All catalog units are unlocked from Day 1 (no era locks). Costs, yard, time & mandates remain.
        return true
    }
}

@Serializable
data class AirGroup(
    val id: EntityId,
    val name: String,
    val craftId: EntityId,
    val factionId: EntityId,
    val carrierShipId: EntityId? = null,
    val systemId: EntityId,
    val strength: Int,
    val maxStrength: Int,
    val readiness: Int = 100,
    val experience: Int = 10,
    /** Landed with damage. Not ready to fly until the hangar has repaired them. */
    val damaged: Int = 0,
    val pilots: Int = maxStrength,
    val fuel: Int = 100,
    val ammo: Int = 100,
    /** Craft destroyed since the squadron was raised. */
    val lost: Int = 0,
) {
    val spec get() = SquadronCatalog.specs.getValue(craftId)
    /** Places that are empty because the craft were destroyed. */
    val missing get() = (maxStrength - strength - damaged).coerceAtLeast(0)
    /** Craft that can start now: intact and with a pilot. */
    val flyable get() = if (spec.piloted) minOf(strength, pilots) else strength
    val canSortie get() = flyable > 0 && spec.duty != SquadronRole.TRANSPORT && fuel >= 20 && readiness >= 25
}

fun WorldState.squadronsOn(shipId: EntityId): List<AirGroup> =
    squadrons.filter { it.carrierShipId == shipId }

fun WorldState.usedHangarSlots(shipId: EntityId): Int =
    squadronsOn(shipId).sumOf { it.spec.hangarSlots }

fun WorldState.fleetSquadrons(fleetId: EntityId): List<AirGroup> {
    val shipIds = shipsByFleet[fleetId].orEmpty().map { it.id }.toSet()
    return squadrons.filter { it.carrierShipId in shipIds }
}

fun WorldState.fleetTroopCapacity(fleetId: EntityId): Int {
    val shipCap = shipsByFleet[fleetId].orEmpty().sumOf { it.profile.cargo * 25 }
    val craftCap = fleetSquadrons(fleetId).sumOf { group ->
        if (group.maxStrength <= 0) 0 else group.spec.troopCapacity * group.strength / group.maxStrength
    }
    return shipCap + craftCap
}

fun WorldState.fleetHasHeavyLift(fleetId: EntityId): Boolean {
    val hasHeavyCarrier = shipsByFleet[fleetId].orEmpty().any {
        it.hullId.value in setOf("hull.acclamator", "hull.lucrehulk")
    }
    val hasHeavyTransport = fleetSquadrons(fleetId).any { it.spec.heavyLift && it.strength > 0 }
    return hasHeavyCarrier || hasHeavyTransport
}

// ---------------------------------------------------------------------------
// C3: Strategic Fleet Orders
// ---------------------------------------------------------------------------

@Serializable
enum class MissionKind(val label: String) {
    PATROL("Patrouille"),
    ESCORT("Eskorte"),
    DEFEND("Verteidigung"),
    BLOCKADE("Blockade"),
    INTERCEPT("Abfangen"),
    ATTACK("Angriff"),
    RETREAT("Rückzug"),
    TRANSPORT("Transport"),
    RESUPPLY("Nachschub"),
}

@Serializable
enum class MissionStatus(val label: String) {
    ACTIVE("Aktiv"),
    COMPLETED("Abgeschlossen"),
    CANCELLED("Abgebrochen"),
}

@Serializable
data class FleetMission(
    val id: EntityId,
    val fleetId: EntityId,
    val kind: MissionKind,
    val targetSystemId: EntityId,
    val targetFleetId: EntityId? = null,
    val issuedBy: EntityId,
    val startHour: Long,
    val status: MissionStatus = MissionStatus.ACTIVE,
    val notes: String = "",
)

// ---------------------------------------------------------------------------
// C3: Deterministic Multi-Phase Space Combat
// ---------------------------------------------------------------------------

@Serializable
enum class BattlePhase(val label: String) {
    CONTACT("Kontakt"),
    ENGAGEMENT("Gefecht"),
    RESOLUTION("Abschluss"),
}

@Serializable
enum class TacticalDirective(val label: String) {
    HOLD("Stellung halten"),
    PRESS("Druck erhöhen"),
    WITHDRAW("Rückzug einleiten"),
}

data class CombatForecast(
    val minWinPct: Int,
    val maxWinPct: Int,
    val attackerPower: Int,
    val defenderPower: Int,
    val factors: List<String>,
)

/** What a battle is about besides the orbit. The goods are real: they are taken from a real depot when the battle begins and end up somewhere when it is over. */
@Serializable
enum class BattleTaskKind(val label: String, val brief: String, val won: String, val lost: String) {
    CONVOY("Konvoi schützen", "Frachter ziehen hinter deiner Linie zum Sprungpunkt. Was durchkommt, füllt das Lager des Systems.", "Der Konvoi ist durch", "Der Konvoi ist verloren"),
    HOLD("Räumung decken", "Der Gegner ist stärker. Halte durch, bis das Depot geräumt ist. Danach darfst du dich absetzen.", "Die Räumung ist geglückt", "Das Depot fiel, bevor es geräumt war"),
    INTERCEPT("Nachschub abfangen", "Gegnerische Frachter wollen entkommen. Vertreibst du ihre Begleitung, bringst du sie auf. Zerstörte Fracht nützt niemandem.", "Der Nachschub ist aufgebracht", "Der Nachschub ist entkommen"),
}

@Serializable
data class BattleTask(
    val kind: BattleTaskKind, val cargo: Resources, val ships: Int,
    /** Where the goods came from and where they go if all works out. */
    val fromId: EntityId, val toId: EntityId,
    /** Ticks of a led battle: the way of the freighters, or the time the evacuation takes. */
    val ticks: Int,
)

/** [saved] of [total] parts of the cargo went the way the player wanted. [lost] parts are gone for both sides. */
@Serializable
data class BattleTaskResult(val kind: BattleTaskKind, val saved: Int, val total: Int, val lost: Int, val text: String,
    /** What was booked for it: goods, security, reputation. Null in reports of older versions. */
    val effect: String? = null) {
    val success get() = saved * 2 > total
}

@Serializable
data class SpaceBattle(
    val id: EntityId,
    val systemId: EntityId,
    val startHour: Long,
    val nextPhaseHour: Long,
    val phase: BattlePhase,
    val attackerFactionId: EntityId,
    val defenderFactionId: EntityId,
    val attackerFleetIds: Set<EntityId>,
    val defenderFleetIds: Set<EntityId>,
    val attackerDirective: TacticalDirective = TacticalDirective.HOLD,
    val defenderDirective: TacticalDirective = TacticalDirective.HOLD,
    val initialAttackerShips: Int,
    val initialDefenderShips: Int,
    val roundLog: List<String> = emptyList(),
    /** Ships and squadrons as they entered the battle, so that the report can show what each of them lost. */
    val roster: List<UnitRecord> = emptyList(),
    val task: BattleTask? = null,
)

@Serializable
data class BattleReport(
    val id: EntityId,
    val battleId: EntityId,
    val systemId: EntityId,
    val startHour: Long,
    val endHour: Long,
    val attackerFactionId: EntityId,
    val defenderFactionId: EntityId,
    val victorFactionId: EntityId? = null,
    val attackerShipsBefore: Int,
    val attackerShipsAfter: Int,
    val defenderShipsBefore: Int,
    val defenderShipsAfter: Int,
    val destroyedShips: List<String> = emptyList(),
    val damagedShips: List<String> = emptyList(),
    val squadronLosses: Int = 0,
    val orbitalControlChanged: Boolean = false,
    val summary: String,
    val roundLog: List<String> = emptyList(),
    /** Fought on the tactical view instead of being resolved by the staff. */
    val led: Boolean = false,
    val durationHours: Int = 0,
    val attackerFleetIds: Set<EntityId> = emptySet(),
    val defenderFleetIds: Set<EntityId> = emptySet(),
    val task: BattleTaskResult? = null,
    /** Measured values of a battle that was led in person since 0.3.5. The staff resolution has none, and invents none. */
    val record: BattleRecord? = null,
    /** State of every unit before and after a battle the staff resolved. */
    val staff: List<UnitRecord> = emptyList(),
    /** What became of the supply ships behind the line. */
    val rear: List<String> = emptyList(),
)

/** One ship or squadron before and after. Values are percent, for squadrons [before] and [after] are craft. */
@Serializable
data class UnitRecord(
    val id: EntityId, val classId: EntityId, val name: String, val attacker: Boolean, val carrier: EntityId? = null,
    val before: Int, val after: Int, val shields: Int = 0, val silenced: Int = 0, val weaponsLost: Int = 0, val enginesLost: Int = 0,
    val crewLost: Int = 0, val supplySpent: Int = 0, val escaped: Boolean = false,
    /** Squadrons: craft that came back damaged. They are part of the difference between [before] and [after], but not destroyed. */
    val damaged: Int = 0, val sorties: Int = 0,
    val shieldsLost: Int = 0, val hangarLost: Int = 0, val sensorsLost: Int = 0,
) {
    val lost get() = after <= 0
}

@Serializable
data class BattleRecord(
    val seconds: Int, val commands: Int, val playerAttacked: Boolean,
    val units: List<UnitRecord>, val tallies: List<WeaponTally>, val experience: Int = 0, val stress: Int = 0,
    val marks: List<BattleMark> = emptyList(), val curve: List<CurvePoint> = emptyList(),
)

fun WorldState.activeBattleForFleet(fleetId: EntityId): SpaceBattle? =
    battles.firstOrNull { fleetId in it.attackerFleetIds || fleetId in it.defenderFleetIds }

fun WorldState.inBattle(fleet: Fleet): Boolean = activeBattleForFleet(fleet.id) != null

// ---------------------------------------------------------------------------
// C4: GAR & CIS Ground Formations, Training & Ground Operations
// ---------------------------------------------------------------------------

data class GroundUnitSpec(
    val id: EntityId,
    val name: String,
    val role: String,
    val allegiance: Allegiance,
    val cost: Resources,
    val trainingHours: Int,
    val manpower: Int,
    val transportWeight: Int,
    val needsHeavyLift: Boolean,
    val attack: Int,
    val defense: Int,
    val unlockYear: Long,
    val artwork: AssetId,
) {
    val eraLabel: String
        get() = if (unlockYear == 0L) "22 VSY (Start)" else "Ab ${22 - unlockYear} VSY"
}

object GroundUnitCatalog {
    val specs: Map<EntityId, GroundUnitSpec> = listOf(
        GroundUnitSpec(
            id = EntityId("unit.clone-p1"),
            name = "Klonsoldaten Phase I",
            role = "Linieninfanterie",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(800, 15, 0),
            trainingHours = 36,
            manpower = 500,
            transportWeight = 100,
            needsHeavyLift = false,
            attack = 18,
            defense = 20,
            unlockYear = 0,
            artwork = AssetId("unit.clone-p1"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.clone-p2"),
            name = "Klonsoldaten Phase II",
            role = "Verbesserte Linieninfanterie",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1050, 22, 0),
            trainingHours = 42,
            manpower = 500,
            transportWeight = 100,
            needsHeavyLift = false,
            attack = 24,
            defense = 25,
            unlockYear = 0,
            artwork = AssetId("unit.clone-p2"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.arc-trooper"),
            name = "ARC-Trooper",
            role = "Spezialeinheit & Aufklärung",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1400, 24, 0),
            trainingHours = 54,
            manpower = 100,
            transportWeight = 40,
            needsHeavyLift = false,
            attack = 32,
            defense = 28,
            unlockYear = 0,
            artwork = AssetId("unit.arc-trooper"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.at-rt"),
            name = "AT-RT Läufer",
            role = "Leichter Aufklärungsläufer",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(700, 24, 0),
            trainingHours = 24,
            manpower = 80,
            transportWeight = 60,
            needsHeavyLift = false,
            attack = 16,
            defense = 14,
            unlockYear = 0,
            artwork = AssetId("unit.at-rt"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.at-te"),
            name = "AT-TE Kampfläufer",
            role = "Schwerer Panzerläufer",
            allegiance = Allegiance.REPUBLIC,
            cost = Resources(1800, 48, 0),
            trainingHours = 48,
            manpower = 120,
            transportWeight = 120,
            needsHeavyLift = true,
            attack = 36,
            defense = 38,
            unlockYear = 0,
            artwork = AssetId("unit.at-te"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.b1"),
            name = "B1-Kampfdroiden",
            role = "Masseninfanterie",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(450, 14, 0),
            trainingHours = 18,
            manpower = 800,
            transportWeight = 100,
            needsHeavyLift = false,
            attack = 12,
            defense = 10,
            unlockYear = 0,
            artwork = AssetId("unit.b1"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.b2"),
            name = "B2-Superkampfdroiden",
            role = "Schwere Droideninfanterie",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(850, 26, 0),
            trainingHours = 28,
            manpower = 400,
            transportWeight = 100,
            needsHeavyLift = false,
            attack = 22,
            defense = 22,
            unlockYear = 0,
            artwork = AssetId("unit.b2"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.droideka"),
            name = "Droideka",
            role = "Schild-Kampfdroide",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(1150, 32, 0),
            trainingHours = 36,
            manpower = 150,
            transportWeight = 60,
            needsHeavyLift = false,
            attack = 28,
            defense = 30,
            unlockYear = 0,
            artwork = AssetId("unit.droideka"),
        ),
        GroundUnitSpec(
            id = EntityId("unit.aat"),
            name = "AAT Kampfpanzer",
            role = "Schwerer Repulsorpanzer",
            allegiance = Allegiance.SEPARATIST,
            cost = Resources(1600, 44, 0),
            trainingHours = 42,
            manpower = 100,
            transportWeight = 120,
            needsHeavyLift = true,
            attack = 34,
            defense = 34,
            unlockYear = 0,
            artwork = AssetId("unit.aat"),
        ),
    ).associateBy { it.id }

    fun available(world: WorldState, facility: Facility, spec: GroundUnitSpec): Boolean {
        val org = world.organizationsById[facility.organizationId] ?: return false
        val allegiance = world.factions.singleOrNull { it.id == org.factionId }?.allegiance ?: return false
        if (world.rules.mode == GameMode.CREATIVE) return true
        // Clone academies only train clones; droid foundries only produce droids in Career/Sandbox!
        if (facility.kind == FacilityKind.ACADEMY && spec.allegiance != Allegiance.REPUBLIC) return false
        if (facility.kind == FacilityKind.FOUNDRY && spec.allegiance != Allegiance.SEPARATIST) return false
        if (allegiance != spec.allegiance) return false
        // V0.4.3 Phase 2: All catalog units are unlocked from Day 1 (no era locks). Costs, facility, time & mandates remain.
        return true
    }
}

@Serializable
enum class GroundTier(val label: String) {
    ARMY("Armee"),
    CORPS("Korps"),
    LEGION("Legion"),
    REGIMENT("Regiment"),
    BATTALION("Bataillon"),
    COMPANY("Kompanie"),
}

@Serializable
data class GroundFormation(
    val id: EntityId,
    val name: String,
    val factionId: EntityId,
    val organizationId: EntityId,
    val parentFormationId: EntityId? = null,
    val tier: GroundTier = GroundTier.REGIMENT,
    val systemId: EntityId,
    val commanderId: EntityId? = null,
    val embarkedFleetId: EntityId? = null,
    val units: Map<EntityId, Int> = emptyMap(), // unitTypeId -> count of companies/elements
    val readiness: Int = 95,
    val morale: Int = 90,
    val supply: Int = 100,
    val wounded: Int = 0,
    /** Elements, mostly vehicles, that came back badly damaged. They belong to [units] and fight at half strength until the next refit. */
    val damaged: Map<EntityId, Int> = emptyMap(),
    /** 0 to 100, gained in battles. */
    val experience: Int = 10,
    /** People who came back from captivity and are not enough for a whole element yet. */
    val returned: Map<EntityId, Int> = emptyMap(),
    /** Stationed on this world. It is trained and refitted like every other unit but never boards a fleet. */
    val garrison: Boolean = false,
) {
    val totalElements: Int get() = units.values.sum()
    val manpower: Int get() = units.entries.sumOf { (id, count) ->
        (GroundUnitCatalog.specs[id]?.manpower ?: 0) * count
    }
    val transportWeight: Int get() = units.entries.sumOf { (id, count) ->
        (GroundUnitCatalog.specs[id]?.transportWeight ?: 0) * count
    }
    val needsHeavyLift: Boolean get() = units.entries.any { (id, count) ->
        count > 0 && GroundUnitCatalog.specs[id]?.needsHeavyLift == true
    }
    val leadUnitArtwork: AssetId? get() = units.entries
        .filter { it.value > 0 }
        .maxByOrNull { (id, count) -> (GroundUnitCatalog.specs[id]?.attack ?: 0) * count }
        ?.key?.let { GroundUnitCatalog.specs[it]?.artwork }
}

@Serializable
data class TrainingOrder(
    val id: EntityId,
    val facilityId: EntityId,
    val unitTypeId: EntityId,
    val targetFormationId: EntityId,
    val factionId: EntityId,
    val paid: Resources,
    val startHour: Long,
    val readyHour: Long,
    val status: OrderStatus = OrderStatus.ACTIVE,
    val accountId: EntityId? = null,
    /** Training plus transfer to the formation. Zero in saves before format 8: training time only. */
    val totalHours: Int = 0,
)

@Serializable
enum class GroundOpPhase(val label: String) {
    LANDING("Landung"),
    ASSAULT("Bodengefecht"),
    RESOLUTION("Besetzung"),
}

@Serializable
data class GroundOperation(
    val id: EntityId,
    val systemId: EntityId,
    val startHour: Long,
    val nextPhaseHour: Long,
    val phase: GroundOpPhase,
    val attackerFactionId: EntityId,
    val defenderFactionId: EntityId,
    val attackerFormationIds: Set<EntityId>,
    val defenderFormationIds: Set<EntityId>,
    val attackerDirective: TacticalDirective = TacticalDirective.HOLD,
    val initialAttackerElements: Int,
    val initialDefenderElements: Int,
    val roundLog: List<String> = emptyList(),
    val goal: GroundGoal = GroundGoal.SEIZE,
    val defenderDirective: TacticalDirective = TacticalDirective.HOLD,
    /** 1: begun before format 13, three rounds of attrition. 2: the tactical map decides, led in person or by the officers. */
    val rules: Int = 1,
) {
    val formations get() = attackerFormationIds + defenderFormationIds

    companion object { const val MAP = 2 }
}

@Serializable
data class GroundReport(
    val id: EntityId,
    val operationId: EntityId,
    val systemId: EntityId,
    val startHour: Long,
    val endHour: Long,
    val attackerFactionId: EntityId,
    val defenderFactionId: EntityId,
    val victorFactionId: EntityId? = null,
    val attackerLosses: Int,
    val attackerWounded: Int,
    val defenderLosses: Int,
    val occupationChanged: Boolean,
    val summary: String,
    val roundLog: List<String> = emptyList(),
    val goal: GroundGoal = GroundGoal.SEIZE,
    val grade: GroundGrade? = null,
    val led: Boolean = false,
    val cause: String = "",
    val formations: Set<EntityId> = emptySet(),
    val defenderWounded: Int = 0,
    /** Vehicles and heavy elements that need a refit, per side. */
    val attackerDamaged: Int = 0,
    val defenderDamaged: Int = 0,
    /** People who are missing after the battle. Droids are not counted. */
    val attackerMissing: Int = 0,
    val defenderMissing: Int = 0,
    val freed: Int = 0,
    val missing: List<MissingTroops> = emptyList(),
    val durationHours: Int = 0,
    val record: GroundRecord? = null,
)

@Serializable
data class MissingTroops(val formationId: EntityId, val type: EntityId, val men: Int)

fun WorldState.activeGroundOpFor(formationId: EntityId): GroundOperation? =
    groundOperations.firstOrNull { formationId in it.attackerFormationIds || formationId in it.defenderFormationIds }
