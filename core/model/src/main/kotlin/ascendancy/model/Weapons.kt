package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * The single source of truth for everything that fires: ship dossier blueprints, class comparison,
 * live 2D tactical hardpoints, firing-sector visuals, and battle simulation all read the same [Hardpoint] catalog.
 *
 * Weapon counts are grounded in docs/V0.3.5_WEAPON_CATALOG.md; range, cooldown, damage, and firing sectors
 * are deterministic game values in battlefield units and ticks (10 ticks = 1.0 s).
 */
@Serializable
enum class WeaponType(
    val label: String,
    val short: String,
    /** Base reach in battlefield units. */
    val range: Int,
    /** Flight speed per tick (determines travel time of bolts/torpedoes). */
    val velocity: Int,
    /** Base hit chance (%) at point blank against a capital ship and against a squadron. Zero means never targeted. */
    val versusShip: Int,
    val versusCraft: Int,
    /** Effectiveness (%) against shields and hull. */
    val shield: Int,
    val hull: Int,
) {
    HEAVY_TURBOLASER("Schwerer Turbolaser", "Schwer", 8_500, 290, 74, 3, 100, 100),
    TURBOLASER("Mittlerer Turbolaser", "Mittel", 6_200, 340, 78, 8, 100, 100),
    LIGHT_TURBOLASER("Leichter Turbolaser", "Leicht", 4_000, 385, 82, 20, 100, 100),
    HEAVY_ION("Schwere Ionenkanone", "Ionen", 7_500, 260, 72, 0, 230, 15),
    ION("Leichte Ionenkanone", "Ionen", 2_200, 420, 70, 46, 200, 25),
    HEAVY_LASER("Schwerer Laser", "Laser", 2_900, 445, 84, 34, 90, 100),
    POINT_DEFENSE("Punktverteidigung", "Nahabwehr", 1_850, 540, 80, 54, 50, 60),
    TORPEDO("Protonentorpedo", "Torpedo", 5_500, 115, 88, 0, 55, 170),
    MISSILE("Erschütterungsrakete", "Rakete", 3_000, 170, 78, 50, 70, 130),
    FIGHTER_LASER("Jägerlaser", "Laser", 1_200, 430, 88, 46, 70, 80);

    val guided get() = this == TORPEDO || this == MISSILE
    val ion get() = this == HEAVY_ION || this == ION
    val antiShip get() = this != POINT_DEFENSE && this != ION
}

/** High-level tactical category of a hardpoint for visual language, filtering, and firing cadence. */
@Serializable
enum class HardpointCategory(val id: String, val label: String, val short: String) {
    HEAVY_TURBOLASER("heavy_turbolaser", "Schwerer Turbolaser", "Schwer"),
    MEDIUM_TURBOLASER("medium_turbolaser", "Mittlerer Turbolaser", "Mittel"),
    POINT_DEFENSE("point_defense", "Punktverteidigung", "Nahabwehr"),
    ION("ion", "Ionenkanone", "Ionen"),
    TORPEDO("torpedo", "Torpedo / Rakete", "Torpedo"),
}

/** Structural hull location of a fixed weapon emplacement. */
@Serializable
enum class MountPosition(val id: String, val label: String) {
    DORSAL("dorsal", "Dorsal"),
    VENTRAL("ventral", "Ventral"),
    PORT("port", "Backbord"),
    STARBOARD("starboard", "Steuerbord"),
    FORE("fore", "Bug"),
    AFT("aft", "Heck"),
}

/** Target doctrine enforced directly by the tactical targeting engine. */
@Serializable
enum class TargetType(val id: String, val label: String) {
    CAPITAL("capital", "Großkampfschiffe"),
    FIGHTER("fighter", "Jäger & Torpedos"),
    MIXED("mixed", "Schiffe & Jäger"),
}

/**
 * A fixed weapon hardpoint mounted on a ship or craft hull.
 *
 * [normalizedX] and [normalizedY] locate the emplacement on the trimmed 2D top-down sprite
 * (`0f..1f` from port to starboard, `0f..1f` from bow to stern).
 * [arcStartDeg]..[arcEndDeg] define the clockwise firing sector relative to the bow (`0°`),
 * with positive degrees toward starboard and `arcEndDeg > arcStartDeg`.
 */
data class Hardpoint(
    val id: String,
    val name: String,
    val weaponType: WeaponType,
    val category: HardpointCategory,
    val mountPosition: MountPosition,
    val normalizedX: Float,
    val normalizedY: Float,
    val arcStartDeg: Int,
    val arcEndDeg: Int,
    val range: Int,
    /** Reload interval in simulation ticks (10 ticks = 1.0 s). */
    val cooldown: Int,
    /** Damage per bolt before shield/hull modifiers, calibrated to class strength. */
    val damage: Int = 0,
    /** Finite ammunition reserve at full supply. Zero means unlimited energy weapon. */
    val ammo: Int = 0,
    val targetTypes: TargetType,
    /** Simultaneous bolts fired per salvo from this hardpoint. */
    val barrels: Int = 2,
    /** Number of lore weapons/mounts represented by this tactical hardpoint. */
    val represents: Int = 1,
    /** Relative firepower weight used by [WeaponCatalog] calibration. */
    val weight: Int = 0,
) {
    val arcSpanDeg: Int get() = (arcEndDeg - arcStartDeg).coerceIn(1, 360)
    val arcCenterDeg: Int get() = angle(arcStartDeg + arcSpanDeg / 2)
    val isDefensive: Boolean get() = targetTypes == TargetType.FIGHTER || weaponType == WeaponType.POINT_DEFENSE || weaponType == WeaponType.ION
    val isAntiShip: Boolean get() = targetTypes != TargetType.FIGHTER && weaponType.antiShip

    /** Nominal bolts fired per 10 seconds (100 ticks) of sustained fire. */
    fun rate(): Int = barrels * 100 / cooldown.coerceAtLeast(1)

    /** True if [relativeDeg] (target bearing minus ship heading) falls inside `[arcStartDeg, arcEndDeg]`. */
    fun bears(relativeDeg: Int): Boolean {
        if (arcSpanDeg >= 360) return true
        return Math.floorMod(relativeDeg - arcStartDeg, 360) <= arcSpanDeg
    }

    /** Compact human-readable German label of the firing arc. */
    fun sectorLabel(): String {
        if (arcSpanDeg >= 360) return "360° rundum"
        val center = arcCenterDeg
        val direction = when {
            kotlin.math.abs(center) <= 24 -> "Bug"
            kotlin.math.abs(center) >= 156 -> "Heck"
            center < 0 -> "Backbord"
            else -> "Steuerbord"
        }
        return "$direction · $arcSpanDeg°"
    }

    companion object {
        /** Folds any angle in degrees into -179..180. */
        fun angle(degrees: Int): Int = Math.floorMod(degrees + 179, 360) - 179
    }
}

@Serializable
enum class CombatRole(val label: String) {
    LINE("Linienschiff"), CARRIER("Träger"), ESCORT("Geleitschutz"), SUPPORT("Unterstützung"),
    INTERCEPTOR("Abfangjäger"), BOMBER("Bomber"), STRIKE("Jagdbomber"), TRANSPORT("Transporter"),
}

/**
 * Full tactical combat profile of a warship or squadron class.
 * [aspect] matches the trimmed 2D top-down sprite width/height ratio so world-space muzzle coordinates
 * and 2D blueprint overlays align identically to the hull silhouette.
 */
data class WarshipProfile(
    val classId: EntityId,
    val variant: String,
    val role: CombatRole,
    val speed: Int,
    val turn: Int,
    val keep: Int,
    val aspect: Float,
    val hardpoints: List<Hardpoint>,
) {
    val byId: Map<String, Hardpoint> = hardpoints.associateBy { it.id }

    /** Nose-to-stern length in battlefield units. */
    val length: Int = lengths[classId.value.removePrefix("hull.")] ?: 300

    /** Port-to-starboard hull width in battlefield units derived from the trimmed sprite [aspect]. */
    val width: Int = StrictMath.round(length * aspect).toInt().coerceAtLeast(100)

    /** Maximum range of primary anti-ship non-guided hardpoints. */
    val mainRange: Int = hardpoints.filter { it.isAntiShip && !it.weaponType.guided }.maxOfOrNull { it.range }
        ?: hardpoints.maxOfOrNull { it.range } ?: 0

    /** Maximum range of point-defense / close-in anti-fighter hardpoints. */
    val closeRange: Int = hardpoints.filter { it.isDefensive }.maxOfOrNull { it.range } ?: 0

    /** Preferred relative bearing to the enemy where anti-ship firepower peaks (broadside vs. prow). */
    val bestBearing: Int = (0..90 step 10).maxByOrNull {
        (output(it) * 2 + minOf(output(it - 10), output(it + 10)) * 3) * 20 - it
    } ?: 0

    /** Nominal anti-ship damage per 10 seconds on [bearing], assuming all bolts hit. */
    fun output(bearing: Int): Int = hardpoints.filter { it.isAntiShip && it.bears(bearing) }.sumOf { it.damage * it.rate() }

    private companion object {
        val lengths = mapOf(
            "lucrehulk" to 1_550, "venator" to 1_400, "providence" to 1_400, "recusant" to 1_300,
            "munificent" to 1_150, "acclamator" to 1_100, "arquitens" to 800, "pelta" to 740,
            "cr90" to 620, "consular" to 600,
        )
    }
}

object WeaponCatalog {
    /** Damage per 10 seconds and point of class strength on the optimal bearing. Keeps tactical and strategic combat aligned. */
    const val OUTPUT = 46
    /**
     * The same for a squadron. Up to 1.1.0 this was 24, half of what a ship got for a point of strength, although a squadron only fires on the way in: measured over a whole battle a V-19 uses
     * 32 of 100 possible laser salvos, an ARC-170 14, a Venator 54 to 81. Carriers paid for a hangar that brought half its price. See CarrierV120Test.
     */
    const val CRAFT_OUTPUT = 40

    private fun hp(
        id: String,
        name: String,
        type: WeaponType,
        category: HardpointCategory,
        position: MountPosition,
        nx: Float,
        ny: Float,
        arcStart: Int,
        arcEnd: Int,
        cooldown: Int,
        target: TargetType,
        barrels: Int = 2,
        represents: Int = 1,
        weight: Int = 0,
        rangePct: Int = 100,
        ammo: Int = 0,
    ) = Hardpoint(
        id = id,
        name = name,
        weaponType = type,
        category = category,
        mountPosition = position,
        normalizedX = nx,
        normalizedY = ny,
        arcStartDeg = arcStart,
        arcEndDeg = arcEnd,
        range = type.range * rangePct / 100,
        cooldown = cooldown,
        ammo = ammo,
        targetTypes = target,
        barrels = barrels,
        represents = represents,
        weight = weight,
    )

    /**
     * Defines a symmetric port + starboard pair of hardpoints.
     * Starboard parameters `(stbdX, ny, stbdStart..stbdEnd)` are mirrored mathematically across the hull axis
     * to port `(1f - stbdX, ny, -stbdEnd..-stbdStart)` so neither flank has an unintended blind spot.
     */
    private fun pair(
        id: String,
        name: String,
        type: WeaponType,
        category: HardpointCategory,
        stbdPosition: MountPosition,
        stbdX: Float,
        ny: Float,
        stbdArcStart: Int,
        stbdArcEnd: Int,
        cooldown: Int,
        target: TargetType,
        barrels: Int = 2,
        representsEach: Int = 1,
        weightEach: Int = 0,
        rangePct: Int = 100,
        ammoEach: Int = 0,
        portPosition: MountPosition = when (stbdPosition) {
            MountPosition.STARBOARD -> MountPosition.PORT
            MountPosition.PORT -> MountPosition.STARBOARD
            else -> stbdPosition
        },
        portSuffix: String = "Backbord",
        stbdSuffix: String = "Steuerbord",
    ): List<Hardpoint> = listOf(
        hp(
            "$id.port", "$name $portSuffix", type, category, portPosition,
            1f - stbdX, ny, -stbdArcEnd, -stbdArcStart, cooldown, target,
            barrels, representsEach, weightEach, rangePct, ammoEach,
        ),
        hp(
            "$id.starboard", "$name $stbdSuffix", type, category, stbdPosition,
            stbdX, ny, stbdArcStart, stbdArcEnd, cooldown, target,
            barrels, representsEach, weightEach, rangePct, ammoEach,
        ),
    )

    private fun ship(
        key: String,
        variant: String,
        role: CombatRole,
        speed: Int,
        turn: Int,
        keep: Int,
        aspect: Float,
        vararg groups: List<Hardpoint>,
    ): WarshipProfile {
        val id = EntityId("hull.$key")
        val strength = NavalCatalog.profiles.getValue(id).strength
        return scaled(WarshipProfile(id, variant, role, speed, turn, keep, aspect, groups.toList().flatten()), strength * OUTPUT)
    }

    private fun craft(
        key: String,
        variant: String,
        role: CombatRole,
        speed: Int,
        aspect: Float,
        vararg hardpoints: Hardpoint,
    ): WarshipProfile {
        val id = EntityId("craft.$key")
        return scaled(WarshipProfile(id, variant, role, speed, 120, 60, aspect, hardpoints.toList()), SquadronCatalog.specs.getValue(id).attack * CRAFT_OUTPUT)
    }

    /** Calibrates per-bolt damage from relative weights so the optimal firing arc matches class strength. */
    private fun scaled(raw: WarshipProfile, output: Int): WarshipProfile {
        fun weightAt(bearing: Int) = raw.hardpoints
            .filter { it.isAntiShip && it.bears(bearing) }
            .sumOf { if (it.weaponType == WeaponType.HEAVY_LASER) it.weight / 3 else it.weight }
        val hold = (0..90 step 10).maxByOrNull { (weightAt(it) * 2 + minOf(weightAt(it - 10), weightAt(it + 10)) * 3) * 20 - it } ?: 0
        val best = weightAt(hold).coerceAtLeast(1)
        return raw.copy(hardpoints = raw.hardpoints.map { hp ->
            if (!hp.isAntiShip) {
                hp.copy(damage = (StrictMath.sqrt(hp.represents.toDouble()) * 11 * 60 / hp.weaponType.hull).toInt().coerceAtLeast(2))
            } else {
                hp.copy(damage = StrictMath.round(output.toDouble() * hp.weight / best / hp.rate().coerceAtLeast(1)).toInt().coerceAtLeast(1))
            }
        })
    }

    /**
     * All 10 capital ship classes with distinct, silhouette-verified hardpoint layouts.
     * Coordinates `(normalizedX, normalizedY)` were validated directly against the trimmed `*-tactical.webp` masks.
     */
    val ships: Map<EntityId, WarshipProfile> = listOf(
        // ------------------------------------------------------------------ REPUBLIC (6)
        // Venator: 18 hardpoints — 8 heavy DBY-827 flank turrets on the twin-bridge terrace,
        // 2 forward-wing medium turbolasers, 2 deliberate ventral torpedo launchers, 6 outer-edge PD mounts.
        ship(
            "venator", "Sternenzerstörer der Klonkriege", CombatRole.CARRIER, 14, 9, 72, 0.517f,
            pair("heavy.1", "DBY-827 Zwillingsturm I", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.65f, 0.53f, -15, 140, 38, TargetType.CAPITAL, barrels = 2, representsEach = 1, weightEach = 11),
            pair("heavy.2", "DBY-827 Zwillingsturm II", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.66f, 0.60f, -5, 150, 40, TargetType.CAPITAL, barrels = 2, representsEach = 1, weightEach = 11),
            pair("heavy.3", "DBY-827 Zwillingsturm III", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.67f, 0.67f, 5, 155, 42, TargetType.CAPITAL, barrels = 2, representsEach = 1, weightEach = 11),
            pair("heavy.4", "DBY-827 Zwillingsturm IV", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.68f, 0.74f, 12, 165, 44, TargetType.CAPITAL, barrels = 2, representsEach = 1, weightEach = 11),
            pair("medium", "Mittlerer Flankenturbolaser", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.DORSAL, 0.71f, 0.42f, -18, 120, 24, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 8),
            pair("torpedo", "Schwerer Protonentorpedowerfer", WeaponType.TORPEDO, HardpointCategory.TORPEDO,
                MountPosition.VENTRAL, 0.63f, 0.24f, -20, 48, 92, TargetType.CAPITAL, barrels = 2, representsEach = 2, weightEach = 6, ammoEach = 32),
            pair("pd.bow", "Punktverteidigung Bugkante", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.FORE, 0.59f, 0.13f, -35, 130, 9, TargetType.FIGHTER, barrels = 2, representsEach = 8),
            pair("pd.flank", "Punktverteidigung Hangarflanke", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.STARBOARD, 0.76f, 0.48f, 5, 165, 9, TargetType.FIGHTER, barrels = 2, representsEach = 10),
            pair("pd.aft", "Punktverteidigung Heckflügel", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.AFT, 0.86f, 0.78f, 65, 215, 9, TargetType.FIGHTER, barrels = 2, representsEach = 8),
        ),

        // Acclamator: 9 hardpoints — visibly simpler assault-transport layout (no heavy DBY-827 batteries).
        // 4 medium quad turbolasers on wedge flanks, 2 bow torpedo tubes, 3 perimeter PD emplacements.
        ship(
            "acclamator", "Acclamator I", CombatRole.SUPPORT, 15, 11, 70, 0.634f,
            pair("quad.1", "Vierlingsturbolaser Vorn", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.70f, 0.36f, -15, 138, 32, TargetType.MIXED, barrels = 4, representsEach = 3, weightEach = 22),
            pair("quad.2", "Vierlingsturbolaser Achtern", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.80f, 0.56f, 8, 162, 34, TargetType.MIXED, barrels = 4, representsEach = 3, weightEach = 22),
            pair("torpedo", "Bug-Torpedorohre", WeaponType.TORPEDO, HardpointCategory.TORPEDO,
                MountPosition.FORE, 0.60f, 0.20f, -25, 42, 84, TargetType.CAPITAL, barrels = 1, representsEach = 2, weightEach = 7, ammoEach = 24),
            pair("pd.wing", "Punktverteidigung Flanke", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.STARBOARD, 0.88f, 0.67f, 10, 170, 10, TargetType.FIGHTER, barrels = 2, representsEach = 8),
            listOf(
                hp("pd.aft", "Punktverteidigung Heckbrücke", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                    MountPosition.AFT, 0.50f, 0.78f, 95, 265, 10, TargetType.FIGHTER, barrels = 2, represents = 8),
            ),
        ),

        // Arquitens: 8 hardpoints — split-prow light cruiser with 4 dorsal twin turbolasers, 2 flank quad lasers, 2 prow PD.
        ship(
            "arquitens", "Leichter Kreuzer der Republik", CombatRole.ESCORT, 24, 24, 70, 0.450f,
            pair("tl.fwd", "Zwillingsturbolaser Bug-Deck", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.DORSAL, 0.65f, 0.43f, -5, 140, 20, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 22, rangePct = 110),
            pair("tl.aft", "Zwillingsturbolaser Achtern-Deck", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.DORSAL, 0.64f, 0.72f, 12, 170, 20, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 20, rangePct = 110),
            pair("quad", "Vierlingslaser Flanke", WeaponType.HEAVY_LASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.83f, 0.52f, -15, 155, 13, TargetType.MIXED, barrels = 4, representsEach = 2, weightEach = 10),
            pair("pd.prow", "Punktverteidigung Bugsporn", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.FORE, 0.63f, 0.22f, -40, 140, 9, TargetType.FIGHTER, barrels = 2, representsEach = 4),
        ),

        // Pelta: 5 hardpoints — light support frigate with 2 forward flank light turbolasers & 3 defensive laser batteries.
        ship(
            "pelta", "Kampfausführung der Fregatte", CombatRole.SUPPORT, 20, 18, 80, 0.967f,
            pair("tl", "Leichter Zwillingsturbolaser", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.60f, 0.45f, -30, 135, 22, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 50),
            listOf(
                hp("pd.dorsal", "Abwehrlaser Oberdeck", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                    MountPosition.DORSAL, 0.50f, 0.34f, -140, 140, 9, TargetType.FIGHTER, barrels = 2, represents = 4),
            ),
            pair("pd.wing", "Abwehrlaser Stabilisatorflügel", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.STARBOARD, 0.83f, 0.72f, 45, 235, 9, TargetType.FIGHTER, barrels = 2, representsEach = 4),
        ),

        // Consular (Charger c70): 6 hardpoints — agile diplomatic retrofit with nose, mid-flank, and aft twin turbolasers + dorsal PD.
        ship(
            "consular", "Umrüstung Charger c70", CombatRole.ESCORT, 30, 34, 70, 0.642f,
            listOf(
                hp("tl.bow", "Zwillingsturbolaser Bugturm", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                    MountPosition.FORE, 0.50f, 0.09f, -100, 100, 16, TargetType.MIXED, barrels = 2, represents = 1, weight = 26),
            ),
            pair("tl.mid", "Zwillingsturbolaser Rumpf", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.63f, 0.42f, -15, 155, 16, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 22),
            pair("tl.aft", "Zwillingsturbolaser Achtern", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.AFT, 0.68f, 0.73f, 50, 230, 17, TargetType.MIXED, barrels = 2, representsEach = 1, weightEach = 18),
            listOf(
                hp("pd.dorsal", "Dorsaler Laserturm", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                    MountPosition.DORSAL, 0.50f, 0.69f, -180, 180, 7, TargetType.FIGHTER, barrels = 2, represents = 2),
            ),
        ),

        // CR90: 7 hardpoints — iconic dorsal/ventral H9 dual turbolasers, 4 circular side single-turbolaser blisters, bow PD.
        ship(
            "cr90", "Standardausführung", CombatRole.ESCORT, 32, 36, 70, 0.333f,
            listOf(
                hp("h9.dorsal", "H9-Zwillingsturbolaser Dorsal", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                    MountPosition.DORSAL, 0.50f, 0.27f, -150, 150, 15, TargetType.MIXED, barrels = 2, represents = 1, weight = 30),
                hp("h9.ventral", "H9-Zwillingsturbolaser Ventral", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                    MountPosition.VENTRAL, 0.50f, 0.64f, -150, 150, 15, TargetType.MIXED, barrels = 2, represents = 1, weight = 30),
            ),
            pair("single.1", "Einzelturbolaser Vorn", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.70f, 0.35f, -20, 150, 13, TargetType.MIXED, barrels = 1, representsEach = 1, weightEach = 12, rangePct = 90),
            pair("single.2", "Einzelturbolaser Achtern", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.70f, 0.43f, 10, 165, 13, TargetType.MIXED, barrels = 1, representsEach = 1, weightEach = 12, rangePct = 90),
            listOf(
                hp("pd.bow", "Bug-Laserabwehr", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                    MountPosition.FORE, 0.50f, 0.08f, -135, 135, 7, TargetType.FIGHTER, barrels = 2, represents = 2),
            ),
        ),

        // ------------------------------------------------------------------ SEPARATIST (4)
        // Providence: 16 hardpoints — heavy broadside dreadnought with 6 heavy quad-turbolaser broadsides,
        // 2 prow heavy ion cannons, 2 heavy close-in laser broadsides, 2 flank torpedo bays, 4 ion point-defense mounts.
        ship(
            "providence", "Dreadnought", CombatRole.CARRIER, 13, 8, 74, 0.238f,
            pair("heavy.1", "Schwere Vierlingsturbolaser I", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.74f, 0.30f, -5, 155, 42, TargetType.CAPITAL, barrels = 4, representsEach = 2, weightEach = 16, rangePct = 98),
            pair("heavy.2", "Schwere Vierlingsturbolaser II", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.78f, 0.48f, 10, 165, 44, TargetType.CAPITAL, barrels = 4, representsEach = 3, weightEach = 18, rangePct = 98),
            pair("heavy.3", "Schwere Vierlingsturbolaser III", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.82f, 0.68f, 15, 172, 46, TargetType.CAPITAL, barrels = 4, representsEach = 2, weightEach = 16, rangePct = 98),
            pair("ion.prow", "Schwere Bug-Ionenkanone", WeaponType.HEAVY_ION, HardpointCategory.ION,
                MountPosition.FORE, 0.62f, 0.16f, -25, 35, 58, TargetType.CAPITAL, barrels = 1, representsEach = 1, weightEach = 8),
            pair("laser", "Schwere Zwillingslaser", WeaponType.HEAVY_LASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.76f, 0.58f, 10, 170, 14, TargetType.MIXED, barrels = 2, representsEach = 17, weightEach = 12),
            pair("torpedo", "Breitseiten-Torpedowerfer", WeaponType.TORPEDO, HardpointCategory.TORPEDO,
                MountPosition.STARBOARD, 0.70f, 0.39f, 10, 140, 92, TargetType.CAPITAL, barrels = 2, representsEach = 51, weightEach = 14, ammoEach = 44),
            pair("ionpd.fwd", "Ionen-Nahabwehr Bugflanke", WeaponType.ION, HardpointCategory.ION,
                MountPosition.STARBOARD, 0.68f, 0.23f, -20, 155, 10, TargetType.FIGHTER, barrels = 2, representsEach = 3),
            pair("ionpd.aft", "Ionen-Nahabwehr Heckflanke", WeaponType.ION, HardpointCategory.ION,
                MountPosition.AFT, 0.74f, 0.80f, 55, 225, 10, TargetType.FIGHTER, barrels = 2, representsEach = 3),
        ),

        // Munificent: 11 hardpoints — long-range prow sniper frigate. Twin heavy prow turbolasers + twin heavy prow ions
        // on the split armored bow; 4 twin turbolasers on solid forward/aft decks (skipping the skeletal waist); 3 PD.
        ship(
            "munificent", "Fregatte des Bankenclans", CombatRole.LINE, 17, 13, 82, 0.265f,
            pair("prow", "Schwerer Bugturbolaser", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.FORE, 0.70f, 0.10f, -18, 26, 44, TargetType.CAPITAL, barrels = 1, representsEach = 1, weightEach = 24, rangePct = 108),
            pair("ion.prow", "Schwere Bug-Ionenkanone", WeaponType.HEAVY_ION, HardpointCategory.ION,
                MountPosition.FORE, 0.68f, 0.20f, -20, 30, 54, TargetType.CAPITAL, barrels = 1, representsEach = 1, weightEach = 10, rangePct = 105),
            pair("twin.fwd", "Leichte Zwillingsturbolaser Vorn", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.82f, 0.29f, -25, 145, 24, TargetType.MIXED, barrels = 2, representsEach = 7, weightEach = 10),
            pair("twin.aft", "Leichte Zwillingsturbolaser Achtern", WeaponType.LIGHT_TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.82f, 0.77f, 25, 215, 24, TargetType.MIXED, barrels = 2, representsEach = 6, weightEach = 8),
            listOf(
                hp("pd.dorsal", "Punktverteidigung Brückendeck", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                    MountPosition.DORSAL, 0.50f, 0.35f, -140, 140, 9, TargetType.FIGHTER, barrels = 2, represents = 14),
            ),
            pair("pd.aft", "Punktverteidigung Heckausleger", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.AFT, 0.74f, 0.85f, 45, 230, 9, TargetType.FIGHTER, barrels = 2, representsEach = 12),
        ),

        // Recusant: 13 hardpoints — aggressive forward-firing light destroyer with heavy centerline prow cannon,
        // 4 forward heavy flank batteries, 2 dorsal spine medium batteries, 2 aft heavy lasers, 4 dense PD mounts.
        ship(
            "recusant", "Leichter Zerstörer der Handelsgilde", CombatRole.LINE, 19, 13, 78, 0.319f,
            listOf(
                hp("prow", "Schwere Bugkanone", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                    MountPosition.FORE, 0.50f, 0.09f, -20, 20, 44, TargetType.CAPITAL, barrels = 2, represents = 1, weight = 34, rangePct = 106),
            ),
            pair("heavy.1", "Schwere Turbolaser Bugflanke", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.66f, 0.19f, -25, 130, 34, TargetType.CAPITAL, barrels = 1, representsEach = 3, weightEach = 14, rangePct = 90),
            pair("heavy.2", "Schwere Turbolaser Rumpfflanke", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER,
                MountPosition.STARBOARD, 0.69f, 0.30f, -15, 150, 36, TargetType.CAPITAL, barrels = 1, representsEach = 2, weightEach = 12, rangePct = 90),
            listOf(
                hp("medium.fwd", "Mittlere Turbolaser Oberdeck", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                    MountPosition.DORSAL, 0.50f, 0.34f, -110, 110, 24, TargetType.MIXED, barrels = 2, represents = 3, weight = 10),
                hp("medium.aft", "Mittlere Turbolaser Achtern", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                    MountPosition.DORSAL, 0.50f, 0.72f, 70, 290, 24, TargetType.MIXED, barrels = 1, represents = 2, weight = 8),
            ),
            pair("laser", "Zwillingslaser Heckflügel", WeaponType.HEAVY_LASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.78f, 0.75f, 10, 200, 14, TargetType.MIXED, barrels = 2, representsEach = 21, weightEach = 8),
            pair("pd.fwd", "Punktverteidigung Bugpanzerung", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.FORE, 0.64f, 0.14f, -35, 135, 9, TargetType.FIGHTER, barrels = 2, representsEach = 15),
            pair("pd.aft", "Punktverteidigung Triebwerksdeck", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.AFT, 0.86f, 0.83f, 50, 230, 9, TargetType.FIGHTER, barrels = 2, representsEach = 15),
        ),

        // Lucrehulk: 16 hardpoints — ALL mounted strictly on the circular outer ring, central core sphere, and rear bridge
        // (zero markers in the hollow interior ring gap!).
        ship(
            "lucrehulk", "Umbau der Klonkriege", CombatRole.CARRIER, 8, 5, 76, 1.002f,
            pair("ring.1", "Ring-Vierlingsturbolaser I", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.76f, 0.14f, -25, 135, 38, TargetType.CAPITAL, barrels = 4, representsEach = 6, weightEach = 12, rangePct = 118),
            pair("ring.2", "Ring-Vierlingsturbolaser II", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.90f, 0.30f, 5, 155, 40, TargetType.CAPITAL, barrels = 4, representsEach = 6, weightEach = 12, rangePct = 118),
            pair("ring.3", "Ring-Vierlingsturbolaser III", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.94f, 0.50f, 20, 175, 42, TargetType.CAPITAL, barrels = 4, representsEach = 6, weightEach = 12, rangePct = 118),
            pair("ring.4", "Ring-Vierlingsturbolaser IV", WeaponType.TURBOLASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.STARBOARD, 0.90f, 0.69f, 45, 215, 44, TargetType.CAPITAL, barrels = 4, representsEach = 6, weightEach = 12, rangePct = 118),
            pair("assault.fwd", "Angriffslaser Bugklauen", WeaponType.HEAVY_LASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.FORE, 0.64f, 0.14f, -50, 110, 12, TargetType.MIXED, barrels = 2, representsEach = 130, weightEach = 10),
            pair("assault.aft", "Angriffslaser Heckring", WeaponType.HEAVY_LASER, HardpointCategory.MEDIUM_TURBOLASER,
                MountPosition.AFT, 0.78f, 0.84f, 55, 235, 12, TargetType.MIXED, barrels = 2, representsEach = 130, weightEach = 10),
            pair("pd.core", "Punktverteidigung Kernkugel", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.DORSAL, 0.57f, 0.49f, -5, 175, 8, TargetType.FIGHTER, barrels = 2, representsEach = 46),
            pair("pd.stern", "Punktverteidigung Heckbrücke", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE,
                MountPosition.AFT, 0.58f, 0.86f, 75, 255, 8, TargetType.FIGHTER, barrels = 2, representsEach = 47),
        ),
    ).associateBy { it.classId }

    val crafts: Map<EntityId, WarshipProfile> = listOf(
        craft(
            "v-19", "Torrent", CombatRole.INTERCEPTOR, 60, 0.9f,
            hp("laser", "Laserkanonen", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.FORE, 0.50f, 0.35f, -45, 45, 9, TargetType.MIXED, barrels = 2, represents = 2, weight = 70),
            hp("missile", "Raketenwerfer", WeaponType.MISSILE, HardpointCategory.TORPEDO, MountPosition.VENTRAL, 0.50f, 0.45f, -35, 35, 60, TargetType.MIXED, barrels = 1, represents = 2, weight = 30, rangePct = 80, ammo = 12),
        ),
        craft(
            "v-wing", "Alpha-3", CombatRole.INTERCEPTOR, 72, 0.85f,
            hp("laser", "Zwillingslaser", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.FORE, 0.50f, 0.35f, -55, 55, 9, TargetType.MIXED, barrels = 4, represents = 2, weight = 100),
        ),
        craft(
            "arc-170", "Standardausführung", CombatRole.STRIKE, 50, 1.335f,
            hp("laser", "Mittlere Laserkanonen", WeaponType.FIGHTER_LASER, HardpointCategory.MEDIUM_TURBOLASER, MountPosition.FORE, 0.50f, 0.46f, -40, 40, 11, TargetType.MIXED, barrels = 2, represents = 2, weight = 40, rangePct = 115),
            hp("tail", "Hecklaser", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.AFT, 0.50f, 0.72f, 120, 240, 11, TargetType.FIGHTER, barrels = 2, represents = 2, weight = 14),
            hp("torpedo", "Protonentorpedos", WeaponType.TORPEDO, HardpointCategory.TORPEDO, MountPosition.VENTRAL, 0.50f, 0.48f, -25, 25, 90, TargetType.CAPITAL, barrels = 2, represents = 1, weight = 60, rangePct = 45, ammo = 36),
        ),
        craft(
            "laat-i", "Kanonenboot", CombatRole.TRANSPORT, 34, 1.1f,
            hp("laser", "Laserabwehr", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.DORSAL, 0.50f, 0.50f, -180, 180, 12, TargetType.MIXED, barrels = 2, represents = 3, weight = 100, rangePct = 80),
        ),
        craft(
            "laat-c", "Trägerausführung", CombatRole.TRANSPORT, 30, 1.1f,
            hp("laser", "Laserabwehr", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.DORSAL, 0.50f, 0.50f, -180, 180, 14, TargetType.MIXED, barrels = 2, represents = 2, weight = 100, rangePct = 70),
        ),
        craft(
            "vulture", "Droidenjäger", CombatRole.INTERCEPTOR, 66, 0.85f,
            hp("laser", "Zwillingsblaster", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.FORE, 0.50f, 0.35f, -45, 45, 9, TargetType.MIXED, barrels = 4, represents = 2, weight = 80, rangePct = 90),
            hp("torpedo", "Energietorpedos", WeaponType.MISSILE, HardpointCategory.TORPEDO, MountPosition.VENTRAL, 0.50f, 0.45f, -30, 30, 70, TargetType.MIXED, barrels = 1, represents = 2, weight = 20, rangePct = 60, ammo = 18),
        ),
        craft(
            "hyena", "Droidenbomber", CombatRole.BOMBER, 46, 0.9f,
            hp("laser", "Leichte Laser", WeaponType.FIGHTER_LASER, HardpointCategory.POINT_DEFENSE, MountPosition.FORE, 0.50f, 0.35f, -40, 40, 12, TargetType.MIXED, barrels = 2, represents = 2, weight = 15),
            hp("torpedo", "Protonentorpedos", WeaponType.TORPEDO, HardpointCategory.TORPEDO, MountPosition.VENTRAL, 0.50f, 0.48f, -25, 25, 80, TargetType.CAPITAL, barrels = 2, represents = 1, weight = 60, rangePct = 45, ammo = 72),
            hp("missile", "Erschütterungsraketen", WeaponType.MISSILE, HardpointCategory.TORPEDO, MountPosition.VENTRAL, 0.50f, 0.52f, -30, 30, 90, TargetType.MIXED, barrels = 1, represents = 1, weight = 25, rangePct = 70, ammo = 36),
        ),
    ).associateBy { it.classId }

    fun of(classId: EntityId): WarshipProfile = ships[classId] ?: crafts[classId] ?: ships.getValue(EntityId("hull.arquitens"))
}
