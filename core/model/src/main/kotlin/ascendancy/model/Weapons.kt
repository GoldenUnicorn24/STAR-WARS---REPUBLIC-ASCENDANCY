package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * The one source for everything that fires: ship file, class comparison and battle read the same batteries.
 * Counts of real weapons come from the sources in docs/V0.3.5_WEAPON_CATALOG.md. Range, reload and damage are
 * game values in battlefield units and ticks (ten ticks are one second), not canon.
 */
@Serializable
enum class WeaponType(
    val label: String, val short: String,
    /** Base reach in battlefield units. */
    val range: Int,
    /** Flight per tick. Decides how long a shot is on its way. */
    val velocity: Int,
    /** Chance in percent at point blank against a capital ship and against a squadron. Zero means it is never aimed there. */
    val versusShip: Int, val versusCraft: Int,
    /** Effect in percent on shields and on the hull. */
    val shield: Int, val hull: Int,
) {
    HEAVY_TURBOLASER("Schwerer Turbolaser", "Schwer", 8_500, 300, 74, 3, 100, 100),
    TURBOLASER("Mittlerer Turbolaser", "Mittel", 6_200, 340, 78, 8, 100, 100),
    LIGHT_TURBOLASER("Leichter Turbolaser", "Leicht", 4_000, 380, 82, 20, 100, 100),
    HEAVY_ION("Schwere Ionenkanone", "Ionen", 7_500, 260, 72, 0, 230, 15),
    ION("Leichte Ionenkanone", "Ionen", 2_200, 420, 70, 46, 200, 25),
    HEAVY_LASER("Schwerer Laser", "Laser", 2_900, 440, 84, 34, 90, 100),
    POINT_DEFENSE("Punktverteidigung", "Nahabwehr", 1_800, 520, 80, 52, 50, 60),
    TORPEDO("Protonentorpedo", "Torpedo", 5_500, 115, 88, 0, 55, 170),
    MISSILE("Erschütterungsrakete", "Rakete", 3_000, 170, 78, 50, 70, 130),
    FIGHTER_LASER("Jägerlaser", "Laser", 1_200, 420, 88, 46, 70, 80);

    val guided get() = this == TORPEDO || this == MISSILE
    val ion get() = this == HEAVY_ION || this == ION
    val antiShip get() = this != POINT_DEFENSE && this != ION
}

/** A gun position on the picture seen from above: [along] from stern (-100) to bow (100), [across] from port (-100) to starboard (100). */
data class Mount(val along: Int, val across: Int)

/**
 * Several real weapons that fire together. [represents] is the number of real weapons or mounts in the source, not a simulated count.
 * [arc] is the middle of the fire sector against the bow in degrees, positive to starboard, [width] its whole opening.
 */
data class Battery(
    val id: String, val name: String, val type: WeaponType, val represents: Int, val mounts: List<Mount>,
    /** Bolts of one mount per shot. */
    val barrels: Int,
    val arc: Int, val width: Int, val reload: Int,
    /** Share of the firepower of the class. The damage follows from it and from the strength of the class. */
    val weight: Int,
    val rangePct: Int = 100,
    /** Rounds for the whole battery at full supply. Zero means energy weapon. */
    val ammo: Int = 0,
    /** Damage of one bolt before shields, at full strength. */
    val damage: Int = 0,
) {
    val range get() = type.range * rangePct / 100
    val bolts get() = mounts.size * barrels
    /** Bolts per ten seconds of sustained fire. */
    fun rate() = bolts * 100 / (reload + STAGGER * (mounts.size - 1)).coerceAtLeast(1)
    fun bears(relative: Int) = width >= 360 || kotlin.math.abs(angle(relative - arc)) * 2 <= width

    companion object {
        /** Ticks between two mounts of the same salvo. */
        const val STAGGER = 2
        /** Folded into -179..180. */
        fun angle(degrees: Int): Int = Math.floorMod(degrees + 179, 360) - 179
    }
}

@Serializable
enum class CombatRole(val label: String) {
    LINE("Linienschiff"), CARRIER("Träger"), ESCORT("Geleitschutz"), SUPPORT("Unterstützung"),
    INTERCEPTOR("Abfangjäger"), BOMBER("Bomber"), STRIKE("Jagdbomber"), TRANSPORT("Transporter"),
}

/**
 * [speed] in units per tick, [turn] in tenths of a degree per tick, [keep] is the distance the bridge prefers,
 * in percent of the reach of its main guns.
 */
data class WarshipProfile(
    val classId: EntityId, val variant: String, val role: CombatRole, val speed: Int, val turn: Int, val keep: Int, val batteries: List<Battery>,
) {
    val byId = batteries.associateBy { it.id }
    /** Nose to stern in battlefield units. Larger than the distances would allow, but in the order of real size. */
    val length = lengths[classId.value.removePrefix("hull.")] ?: 300
    /** Reach of the heaviest guns against ships. */
    val mainRange = batteries.filter { it.type.antiShip && !it.type.guided }.maxOfOrNull { it.range } ?: batteries.maxOfOrNull { it.range } ?: 0
    val closeRange = batteries.filter { it.type == WeaponType.POINT_DEFENSE || it.type == WeaponType.ION }.maxOfOrNull { it.range } ?: 0
    /** Angle to the bow at which most firepower bears. Broadside ships turn their flank to the enemy. */
    // Ten degrees to either side must still do, or a ship would hold course on the very edge of its sector.
    val bestBearing: Int = (0..90 step 10).maxByOrNull { (output(it) * 2 + minOf(output(it - 10), output(it + 10)) * 3) * 20 - it } ?: 0

    /** Nominal damage per ten seconds against ships on that bearing, every shot a hit. */
    fun output(bearing: Int) = batteries.filter { it.type.antiShip && it.bears(bearing) }.sumOf { it.damage * it.rate() }

    private companion object {
        val lengths = mapOf("lucrehulk" to 1_550, "venator" to 1_400, "providence" to 1_400, "recusant" to 1_300, "munificent" to 1_150,
            "acclamator" to 1_100, "arquitens" to 800, "pelta" to 740, "cr90" to 620, "consular" to 600)
    }
}

object WeaponCatalog {
    /** Damage per ten seconds and point of class strength, for the best bearing. Keeps battle and staff resolution on one scale. */
    const val OUTPUT = 46

    private fun battery(
        id: String, name: String, type: WeaponType, represents: Int, barrels: Int, arc: Int, width: Int, reload: Int, weight: Int,
        mounts: List<Mount>, rangePct: Int = 100, ammo: Int = 0,
    ) = Battery(id, name, type, represents, mounts, barrels, arc, width, reload, weight, rangePct, ammo)

    /** The same battery on both sides. [across] is mirrored. */
    private fun sides(
        id: String, name: String, type: WeaponType, represents: Int, barrels: Int, arc: Int, width: Int, reload: Int, weight: Int,
        mounts: List<Mount>, rangePct: Int = 100, ammo: Int = 0,
    ) = listOf(
        battery("$id.port", "$name Backbord", type, represents / 2, barrels, -arc, width, reload, weight, mounts.map { Mount(it.along, -it.across) }, rangePct, ammo / 2),
        battery("$id.starboard", "$name Steuerbord", type, represents - represents / 2, barrels, arc, width, reload, weight, mounts, rangePct, ammo - ammo / 2),
    )

    private fun ship(key: String, variant: String, role: CombatRole, speed: Int, turn: Int, keep: Int, vararg groups: List<Battery>): WarshipProfile {
        val id = EntityId("hull.$key")
        val strength = NavalCatalog.profiles.getValue(id).strength
        return scaled(WarshipProfile(id, variant, role, speed, turn, keep, groups.toList().flatten()), strength * OUTPUT)
    }

    private fun craft(key: String, variant: String, role: CombatRole, speed: Int, vararg batteries: Battery): WarshipProfile {
        val id = EntityId("craft.$key")
        return scaled(WarshipProfile(id, variant, role, speed, 120, 60, batteries.toList()), SquadronCatalog.specs.getValue(id).attack * 24)
    }

    /** Turns weights into damage per bolt, so that the best bearing delivers exactly the output of the class. */
    private fun scaled(raw: WarshipProfile, output: Int): WarshipProfile {
        // Lasers only reach a ship that comes very close. They count for a third, or a class built around them would be too weak at a distance.
        fun weightAt(bearing: Int) = raw.batteries.filter { it.type.antiShip && it.bears(bearing) }.sumOf { if (it.type == WeaponType.HEAVY_LASER) it.weight / 3 else it.weight }
        val hold = (0..90 step 10).maxByOrNull { (weightAt(it) * 2 + minOf(weightAt(it - 10), weightAt(it + 10)) * 3) * 20 - it } ?: 0
        val best = weightAt(hold).coerceAtLeast(1)
        return raw.copy(batteries = raw.batteries.map { battery ->
            // Close defense is measured by the number of guns, not by the strength against ships. More guns help with falling returns.
            if (!battery.type.antiShip) battery.copy(damage = (StrictMath.sqrt(battery.represents.toDouble()) * 9 * 60 / battery.type.hull).toInt().coerceAtLeast(1))
            else battery.copy(damage = StrictMath.round(output.toDouble() * battery.weight / best / battery.rate().coerceAtLeast(1)).toInt().coerceAtLeast(1))
        })
    }

    private fun row(count: Int, from: Int, to: Int, across: Int) =
        List(count) { Mount(if (count == 1) (from + to) / 2 else from + (to - from) * it / (count - 1), across) }

    private fun defense(count: Int, weight: Int, along: Int = 60, across: Int = 45) = listOf(
        battery("pd.bow", "Nahabwehr Bug", WeaponType.POINT_DEFENSE, count / 4, 2, 0, 200, 9, weight, listOf(Mount(along, -across / 2), Mount(along, across / 2))),
        battery("pd.port", "Nahabwehr Backbord", WeaponType.POINT_DEFENSE, count / 4, 2, -90, 200, 9, weight, listOf(Mount(along / 3, -across), Mount(-along / 2, -across))),
        battery("pd.starboard", "Nahabwehr Steuerbord", WeaponType.POINT_DEFENSE, count / 4, 2, 90, 200, 9, weight, listOf(Mount(along / 3, across), Mount(-along / 2, across))),
        battery("pd.stern", "Nahabwehr Heck", WeaponType.POINT_DEFENSE, count - 3 * (count / 4), 2, 180, 200, 9, weight, listOf(Mount(-along, -across / 2), Mount(-along, across / 2))),
    )

    val ships: Map<EntityId, WarshipProfile> = listOf(
        ship("venator", "Sternenzerstörer der Klonkriege", CombatRole.CARRIER, 14, 9, 72,
            sides("heavy", "DBY-827-Zwillingstürme", WeaponType.HEAVY_TURBOLASER, 8, 2, 62, 170, 34, 40, row(4, 14, -22, 18)),
            sides("medium", "Zwillingsturbolaser", WeaponType.TURBOLASER, 2, 2, 45, 130, 26, 7, listOf(Mount(44, 30))),
            listOf(battery("torpedo", "Schwere Torpedorohre", WeaponType.TORPEDO, 4, 1, 0, 70, 90, 12,
                listOf(Mount(58, -20), Mount(58, 20), Mount(50, -26), Mount(50, 26)), ammo = 64)),
            defense(52, 5)),
        ship("acclamator", "Acclamator I", CombatRole.SUPPORT, 15, 11, 70,
            sides("turbolaser", "Vierlingsturbolaser", WeaponType.TURBOLASER, 12, 4, 65, 170, 34, 42, row(3, 40, -30, 34)),
            listOf(battery("torpedo", "Torpedorohre", WeaponType.TORPEDO, 4, 1, 0, 80, 80, 14, listOf(Mount(70, -12), Mount(70, 12)), ammo = 48)),
            defense(24, 4)),
        ship("arquitens", "Leichter Kreuzer der Republik", CombatRole.ESCORT, 24, 24, 70,
            sides("turbolaser", "Zwillingsturbolaser", WeaponType.LIGHT_TURBOLASER, 4, 2, 60, 190, 20, 42, row(2, 10, -30, 60), rangePct = 120),
            sides("quad", "Vierlingslaser", WeaponType.HEAVY_LASER, 4, 4, 30, 260, 12, 10, listOf(Mount(40, 30))),
            defense(8, 5)),
        ship("pelta", "Kampfausführung der Fregatte", CombatRole.SUPPORT, 20, 18, 80,
            sides("turbolaser", "Leichte Zwillingsturbolaser", WeaponType.LIGHT_TURBOLASER, 2, 2, 40, 220, 22, 50, listOf(Mount(30, 14))),
            defense(12, 6)),
        ship("consular", "Umrüstung Charger c70", CombatRole.ESCORT, 30, 34, 70,
            listOf(battery("bow", "Zwillingsturbolaser Bug", WeaponType.LIGHT_TURBOLASER, 3, 2, 0, 250, 16, 60, listOf(Mount(50, 0), Mount(10, -18), Mount(10, 18))),
                battery("stern", "Zwillingsturbolaser Heck", WeaponType.LIGHT_TURBOLASER, 2, 2, 180, 250, 16, 40, listOf(Mount(-20, -18), Mount(-20, 18))),
                battery("pd.top", "Laserturm", WeaponType.POINT_DEFENSE, 2, 2, 0, 360, 7, 26, listOf(Mount(62, 0))))),
        ship("cr90", "Standardausführung", CombatRole.ESCORT, 32, 36, 70,
            listOf(battery("dual", "H9-Zwillingsturbolaser", WeaponType.LIGHT_TURBOLASER, 2, 2, 0, 300, 15, 60, listOf(Mount(34, 0), Mount(-6, 0))),
                battery("single.port", "Einzelturbolaser Backbord", WeaponType.LIGHT_TURBOLASER, 2, 1, -90, 220, 13, 20, listOf(Mount(12, -22), Mount(-18, -22)), 90),
                battery("single.starboard", "Einzelturbolaser Steuerbord", WeaponType.LIGHT_TURBOLASER, 2, 1, 90, 220, 13, 20, listOf(Mount(12, 22), Mount(-18, 22)), 90),
                battery("pd.top", "Laserabwehr", WeaponType.POINT_DEFENSE, 2, 2, 0, 360, 7, 14, listOf(Mount(50, 0))))),
        ship("providence", "Dreadnought", CombatRole.CARRIER, 13, 8, 74,
            sides("heavy", "Schwere Vierlingsturbolaser", WeaponType.HEAVY_TURBOLASER, 14, 4, 85, 178, 44, 48, row(4, 48, -40, 34), rangePct = 98),
            listOf(battery("ion", "Schwere Ionenkanonen", WeaponType.HEAVY_ION, 2, 1, 0, 60, 60, 12, listOf(Mount(82, -10), Mount(82, 10)))),
            sides("laser", "Schwere Zwillingslaser", WeaponType.HEAVY_LASER, 34, 2, 80, 190, 14, 12, row(2, 30, -30, 24)),
            sides("torpedo", "Torpedowerfer", WeaponType.TORPEDO, 102, 1, 75, 130, 95, 14, row(3, 20, -20, 30), ammo = 90),
            sides("ion.pd", "Ionen-Nahabwehr", WeaponType.ION, 12, 2, 90, 220, 10, 10, listOf(Mount(0, 34)))),
        ship("munificent", "Fregatte des Bankenclans", CombatRole.LINE, 17, 13, 82,
            listOf(battery("prow", "Schwere Bugturbolaser", WeaponType.HEAVY_TURBOLASER, 2, 1, 0, 44, 44, 46, listOf(Mount(78, -16), Mount(78, 16)), 108),
                battery("ion", "Schwere Ionenkanonen", WeaponType.HEAVY_ION, 2, 1, 0, 50, 54, 18, listOf(Mount(70, -24), Mount(70, 24)), 105)),
            sides("twin", "Leichte Zwillingsturbolaser", WeaponType.LIGHT_TURBOLASER, 26, 2, 60, 180, 24, 18, row(2, 30, -30, 36)),
            defense(38, 4)),
        ship("recusant", "Leichter Zerstörer der Handelsgilde", CombatRole.LINE, 19, 13, 78,
            listOf(battery("prow", "Schwere Bugkanone", WeaponType.HEAVY_TURBOLASER, 1, 2, 0, 36, 46, 34, listOf(Mount(88, 0)), 106)),
            sides("heavy", "Schwere Turbolaser", WeaponType.HEAVY_TURBOLASER, 10, 1, 55, 170, 34, 24, row(3, 40, -30, 30), rangePct = 90),
            listOf(battery("medium", "Turbolaser", WeaponType.TURBOLASER, 5, 1, 0, 220, 24, 14, listOf(Mount(20, 0), Mount(-10, 0)))),
            sides("laser", "Zwillingslaser", WeaponType.HEAVY_LASER, 42, 2, 90, 200, 14, 8, row(2, 30, -40, 24)),
            defense(60, 4, 50, 30)),
        ship("lucrehulk", "Umbau der Klonkriege", CombatRole.CARRIER, 8, 5, 76,
            sides("turbolaser", "Vierlingsturbolaser", WeaponType.TURBOLASER, 48, 4, 90, 176, 40, 44, row(4, 60, -60, 70), rangePct = 118),
            sides("laser", "Angriffslaser", WeaponType.HEAVY_LASER, 520, 2, 80, 200, 12, 16, row(3, 50, -50, 80)),
            defense(185, 8, 80, 80)),
    ).associateBy { it.classId }

    val crafts: Map<EntityId, WarshipProfile> = listOf(
        craft("v-19", "Torrent", CombatRole.INTERCEPTOR, 60,
            battery("laser", "Laserkanonen", WeaponType.FIGHTER_LASER, 2, 2, 0, 90, 9, 70, listOf(Mount(20, 0))),
            battery("missile", "Raketenwerfer", WeaponType.MISSILE, 2, 1, 0, 70, 60, 30, listOf(Mount(10, 0)), 80, ammo = 12)),
        craft("v-wing", "Alpha-3", CombatRole.INTERCEPTOR, 72,
            battery("laser", "Zwillingslaser", WeaponType.FIGHTER_LASER, 2, 4, 0, 110, 9, 100, listOf(Mount(20, 0)))),
        craft("arc-170", "Standardausführung", CombatRole.STRIKE, 50,
            battery("laser", "Mittlere Laserkanonen", WeaponType.FIGHTER_LASER, 2, 2, 0, 80, 11, 40, listOf(Mount(30, 0)), 115),
            battery("tail", "Hecklaser", WeaponType.FIGHTER_LASER, 2, 2, 180, 120, 11, 14, listOf(Mount(-40, 0))),
            battery("torpedo", "Protonentorpedos", WeaponType.TORPEDO, 1, 2, 0, 50, 90, 60, listOf(Mount(10, 0)), 45, ammo = 36)),
        craft("laat-i", "Kanonenboot", CombatRole.TRANSPORT, 34,
            battery("laser", "Laserabwehr", WeaponType.FIGHTER_LASER, 3, 2, 0, 360, 12, 100, listOf(Mount(0, 0)), 80)),
        craft("laat-c", "Trägerausführung", CombatRole.TRANSPORT, 30,
            battery("laser", "Laserabwehr", WeaponType.FIGHTER_LASER, 2, 2, 0, 360, 14, 100, listOf(Mount(0, 0)), 70)),
        craft("vulture", "Droidenjäger", CombatRole.INTERCEPTOR, 66,
            battery("laser", "Zwillingsblaster", WeaponType.FIGHTER_LASER, 2, 4, 0, 90, 9, 80, listOf(Mount(20, 0)), 90),
            battery("torpedo", "Energietorpedos", WeaponType.MISSILE, 2, 1, 0, 60, 70, 20, listOf(Mount(10, 0)), 60, ammo = 18)),
        craft("hyena", "Droidenbomber", CombatRole.BOMBER, 46,
            battery("laser", "Leichte Laser", WeaponType.FIGHTER_LASER, 2, 2, 0, 80, 12, 15, listOf(Mount(20, 0))),
            battery("torpedo", "Protonentorpedos", WeaponType.TORPEDO, 1, 2, 0, 50, 80, 60, listOf(Mount(10, 0)), 45, ammo = 72),
            battery("missile", "Erschütterungsraketen", WeaponType.MISSILE, 1, 1, 0, 60, 90, 25, listOf(Mount(0, 0)), 70, ammo = 36)),
    ).associateBy { it.classId }

    fun of(classId: EntityId): WarshipProfile = ships[classId] ?: crafts[classId] ?: ships.getValue(EntityId("hull.arquitens"))
}
