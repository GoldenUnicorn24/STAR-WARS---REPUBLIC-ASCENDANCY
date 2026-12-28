package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * State of one ground battle on the tactical map. Positions, strength and time are integers, so the same seed and the same commands give
 * the same battle on every device. Like a space battle it touches nothing in the campaign until the result is committed once.
 *
 * All values are balance values of this game and no measurements of anything.
 */
@Serializable
enum class Biome(val label: String) { URBAN("Siedlung"), PLAINS("Ebene"), FOREST("Wald"), INDUSTRY("Industriegebiet") }

/** [foot] and [wheels] are percent of the normal time for one field, 0 is closed. [cover] is the share of fire that does no harm. */
enum class Terrain(val code: Char, val label: String, val foot: Int, val wheels: Int, val cover: Int, val opaque: Boolean = false) {
    OPEN('.', "Offenes Gelände", 100, 100, 0),
    ROAD('-', "Straße", 85, 75, 0),
    ROUGH('~', "Geröll", 130, 160, 20),
    WOOD('w', "Wald", 135, 230, 35, true),
    RUIN('r', "Deckung", 125, 0, 50),
    BLOCK('#', "Gebäude oder Fels", 0, 0, 0, true),
    WATER('o', "Wasser", 0, 0, 0);

    companion object {
        // Read for every field on every line of sight, so it is a plain table.
        private val byCode = arrayOfNulls<Terrain>(128).also { table -> entries.forEach { table[it.code.code] = it } }
        fun of(code: Char): Terrain = checkNotNull(byCode[code.code])
    }
}

/** What the attackers have come for. The defenders always want to prevent it. */
@Serializable
enum class GroundGoal(val label: String, val brief: String) {
    SEIZE("Stellungen einnehmen", "Zwei von drei Stellungen 30 Sekunden lang halten."),
    LIBERATE("Befreiung", "Zwei von drei Stellungen 30 Sekunden lang halten. Die Welt gehört bereits zu deiner Seite."),
    RESCUE("Gefangene befreien", "Das Lager erreichen, die Gefangenen übernehmen und einen Trupp zurück zur Landezone bringen. Die Welt wird nicht besetzt."),
    SUPPORT("Relais ausschalten", "Das Relais 40 Sekunden lang halten. Das schwächt die Garnison für den nächsten Angriff."),
    EVACUATE("Ausbruch und Evakuierung", "Zur Abholzone durchbrechen. Je mehr Trupps ankommen, desto besser.");

    /** Success changes who controls the system. */
    val conquers get() = this == SEIZE || this == LIBERATE
}

@Serializable
enum class GroundPointKind { POSITION, CAMP, RELAY, ZONE }

@Serializable
data class GroundPoint(
    val name: String, val kind: GroundPointKind, val x: Int, val y: Int,
    /** 1000: held by the attackers, -1000: by the defenders. */
    val hold: Int = -1000,
    val contested: Boolean = false,
) {
    val attackers get() = hold >= 1000
    val defenders get() = hold <= -1000
}

@Serializable
enum class SquadOrder { IDLE, MOVE, ATTACK, HOLD, RETREAT }

enum class SquadFormation(val label: String) { LINE("Linie"), WEDGE("Keil"), COLUMN("Kolonne"), RALLY("Sammeln") }

enum class SquadClass(val label: String) { INFANTRY("Infanterie"), HEAVY("Schwere Infanterie"), RECON("Aufklärung"), SHIELDED("Schildtruppe"), VEHICLE("Fahrzeug") }

/** Tactical values per type. Ranges and sight are fields, times are tenths of a second. */
data class SquadProfile(
    val kind: SquadClass, val strength: Int, val shield: Int, val armor: Int, val speed: Int, val range: Int, val sight: Int,
    val damage: Int, val reload: Int, val piercing: Int, val rounds: Int, val heavy: Boolean = false,
) {
    val vehicle get() = kind == SquadClass.VEHICLE
}

object SquadCatalog {
    /** Strength and damage follow the strategic values of the same catalog, so both ways of fighting compare the same troops. */
    private fun profile(id: String, kind: SquadClass, speed: Int, range: Int, sight: Int, reload: Int, piercing: Int, armor: Int = 0, shield: Int = 0, rounds: Int = 130, heavy: Boolean = false): Pair<EntityId, SquadProfile> {
        val spec = GroundUnitCatalog.specs.getValue(EntityId("unit.$id"))
        return spec.id to SquadProfile(kind, 300 + spec.defense * 20 - shield, shield, armor, speed, range, sight, spec.attack * reload * 26 / 100, reload, piercing, rounds, heavy)
    }

    val profiles: Map<EntityId, SquadProfile> = mapOf(
        profile("clone-p1", SquadClass.INFANTRY, 6, 6, 8, 10, 30),
        profile("clone-p2", SquadClass.INFANTRY, 6, 6, 8, 10, 34),
        profile("arc-trooper", SquadClass.RECON, 8, 8, 11, 12, 70),
        profile("at-rt", SquadClass.RECON, 12, 6, 10, 9, 45, armor = 20),
        profile("at-te", SquadClass.VEHICLE, 4, 10, 8, 16, 130, armor = 65, rounds = 90, heavy = true),
        profile("b1", SquadClass.INFANTRY, 5, 6, 7, 10, 25),
        profile("b2", SquadClass.HEAVY, 4, 5, 7, 9, 50, armor = 15),
        profile("droideka", SquadClass.SHIELDED, 11, 6, 7, 7, 45, armor = 15, shield = 380),
        profile("aat", SquadClass.VEHICLE, 7, 9, 8, 15, 130, armor = 60, rounds = 90, heavy = true),
    )
    fun of(type: EntityId) = profiles.getValue(type)
}

/** One element of a formation. Where it belongs never changes, so the result goes back to exactly the troops that fought. */
@Serializable
data class GroundSquad(
    val id: String, val formationId: EntityId, val type: EntityId, val attacker: Boolean, val commanded: Boolean,
    /** Hundredths of a field. */
    val x: Int, val y: Int,
    val strength: Int, val strengthMax: Int,
    val shield: Int = 0, val shieldMax: Int = 0,
    /** 0 to 1000. Below 250 a squad falls back on its own until it has recovered. */
    val morale: Int = 900,
    /** Morale with which it went into battle. Rest brings it back to this, not further. */
    val steady: Int = 900,
    val rounds: Int = 100, val roundsMax: Int = 100,
    val experience: Int = 10,
    /** Percent: leadership and readiness when the battle began. */
    val power: Int = 100,
    val heading: Int = 0,
    val order: SquadOrder = SquadOrder.IDLE,
    val goalX: Int = x, val goalY: Int = y, val target: String? = null,
    val cooldown: Int = 0, val suppressed: Int = 0, val calm: Int = 0,
    val shaken: Boolean = false,
    /** Still on board. Lands with a later wave. */
    val reserve: Boolean = false,
    /** Brought out of the battle in good order. */
    val gone: Boolean = false,
    /** Escorts the people who were held in the camp. */
    val escort: Boolean = false,
    val dealt: Int = 0,
    /** In motion during the last step. Whoever moves is seen earlier. */
    val moved: Boolean = false,
) {
    val destroyed get() = strength <= 0
    /** On the field and able to act. */
    val active get() = !destroyed && !gone && !reserve
    val percent get() = if (strength <= 0) 0 else (100 * strength / strengthMax.coerceAtLeast(1)).coerceAtLeast(1)
}

/** Fire on its way. The hit is decided at the muzzle, the damage is booked once, at [arrival]. */
@Serializable
data class GroundShot(
    val id: Int, val from: String, val to: String, val x: Int, val y: Int, val toX: Int, val toY: Int,
    val launched: Int, val arrival: Int, val damage: Int, val heavy: Boolean, val attacker: Boolean,
)

@Serializable
enum class GroundHitKind { HIT, SHIELD, MISS, LOST }

/** Only the last moments, for drawing. */
@Serializable
data class GroundHit(val tick: Int, val x: Int, val y: Int, val kind: GroundHitKind, val heavy: Boolean, val unit: String? = null)

@Serializable
enum class GroundGrade(val label: String) { SUCCESS("Ziel erreicht"), PARTIAL("Teilziel erreicht"), FAILED("Ziel verfehlt") }

/** How the battle ended, seen from the attackers. */
@Serializable
data class GroundOutcome(val grade: GroundGrade, val cause: String,
    /** The other side still has the field when the battle ends. */
    val fieldToAttackers: Boolean)

@Serializable
data class GroundSession(
    val operationId: EntityId,
    val systemId: EntityId,
    val biome: Biome,
    val goal: GroundGoal,
    val playerAttacks: Boolean,
    val seed: Long,
    val tiles: String,
    val points: List<GroundPoint>,
    val squads: List<GroundSquad>,
    val tick: Int = 0,
    val shots: List<GroundShot> = emptyList(),
    val hits: List<GroundHit> = emptyList(),
    val log: List<String> = emptyList(),
    val commands: Int = 0,
    val autopilot: Boolean = false,
    /** Ticks the attackers have met the condition of the goal. */
    val held: Int = 0,
    /** Transport weight one wave can bring down, and the tick from which the next one is ready. No orbit, no wave. */
    val lift: Int = 0,
    val nextWave: Int = 0,
    /** Room left in the transports that are waiting at the pick-up zone. */
    val berths: Int = 0,
    val freed: Boolean = false,
    val posture: TacticalDirective = TacticalDirective.HOLD,
    val defence: TacticalDirective = TacticalDirective.HOLD,
    /** Enemies each side can see at the moment. */
    val seenByAttackers: Set<String> = emptySet(),
    val seenByDefenders: Set<String> = emptySet(),
    val serial: Int = 0,
    val outcome: GroundOutcome? = null,
) {
    val squadsById by lazy { squads.associateBy { it.id } }
    val finished get() = outcome != null
    fun terrain(x: Int, y: Int): Terrain = if (x !in 0 until WIDTH || y !in 0 until HEIGHT) Terrain.BLOCK else Terrain.of(tiles[y * WIDTH + x])
    /** What the player's side can see. */
    val visible get() = if (playerAttacks) seenByAttackers else seenByDefenders

    companion object {
        const val WIDTH = 20
        const val HEIGHT = 32
        const val FIELD = 100
        const val TICKS_PER_SECOND = 10
        /** Same conversion as in space: half a minute at normal speed is one hour of campaign time. */
        const val TICKS_PER_HOUR = 300
        const val MAX_TICKS = 4_800
        const val HOLD_SEIZE = 300
        const val HOLD_RELAY = 400
        /** Squads of one side on the field at the same time. The others wait on board. */
        const val WAVE = 12
        /** Radius in which a squad holds a position. */
        const val REACH = 190
        const val WAVE_TICKS = 450
    }
}

/** One element before and after, as percent of its strength. */
@Serializable
data class SquadRecord(val id: String, val formationId: EntityId, val type: EntityId, val attacker: Boolean, val before: Int, val after: Int, val dealt: Int, val gone: Boolean = false)

@Serializable
data class GroundRecord(
    val seconds: Int, val commands: Int, val playerAttacked: Boolean, val biome: Biome, val squads: List<SquadRecord>,
)

/** Troops that cannot fight again before they have been refitted. */
fun GroundFormation.battleReady(type: EntityId) = ((units[type] ?: 0) - (damaged[type] ?: 0)).coerceAtLeast(0)
