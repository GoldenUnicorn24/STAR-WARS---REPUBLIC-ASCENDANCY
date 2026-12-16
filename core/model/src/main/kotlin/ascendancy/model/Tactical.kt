package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * State of one actively fought space battle. Positions and health are integers, so the same seed and the same
 * commands give the same battle on every device. Nothing here touches ships, accounts or time until the
 * result is committed once.
 */
@Serializable
enum class TacticalOrderKind { IDLE, MOVE, ATTACK, HOLD, RETREAT }

@Serializable
data class TacticalUnit(
    /** The ship's or squadron's own id. */
    val id: EntityId,
    val fleetId: EntityId,
    val classId: EntityId,
    val name: String,
    val attacker: Boolean,
    /** Commanded by the player, as opposed to allies outside the mandate and the enemy. */
    val commanded: Boolean,
    val carrierId: EntityId? = null,
    val x: Int,
    val y: Int,
    val hull: Int,
    val hullMax: Int,
    val shields: Int,
    val shieldsMax: Int,
    val damage: Int,
    val range: Int,
    val speed: Int,
    val reload: Int,
    val canJump: Boolean,
    val cooldown: Int = 0,
    val headingX: Int = 1,
    val headingY: Int = 0,
    val order: TacticalOrderKind = TacticalOrderKind.IDLE,
    val goalX: Int = x,
    val goalY: Int = y,
    val target: EntityId? = null,
    val escaped: Boolean = false,
) {
    val squadron get() = carrierId != null
    val destroyed get() = hull <= 0
    val active get() = !destroyed && !escaped
    val hullPct get() = 100 * hull / hullMax.coerceAtLeast(1)
    val shieldPct get() = if (shieldsMax == 0) 0 else 100 * shields / shieldsMax
}

@Serializable
data class Shot(val tick: Int, val from: EntityId, val to: EntityId, val hit: Boolean, val shield: Boolean)

@Serializable
data class TacticalSession(
    val battleId: EntityId,
    val systemId: EntityId,
    val playerAttacks: Boolean,
    val seed: Long,
    val tick: Int = 0,
    val units: List<TacticalUnit>,
    /** Only the last moments, for drawing. */
    val shots: List<Shot> = emptyList(),
    val log: List<String> = emptyList(),
    val commands: Int = 0,
    val autopilot: Boolean = false,
) {
    val unitsById by lazy { units.associateBy { it.id } }
    val finished get() = tick >= MAX_TICKS || units.none { it.attacker && it.active && !it.squadron } ||
        units.none { !it.attacker && it.active && !it.squadron }

    companion object {
        const val WIDTH = 16_000
        const val HEIGHT = 9_000
        /** One second on screen at normal speed. */
        const val TICKS_PER_SECOND = 10
        /** Documented conversion: 300 ticks, half a minute at normal speed, are one hour of campaign time. */
        const val TICKS_PER_HOUR = 300
        const val MAX_TICKS = 6_000
    }
}

/** Balance values per class, in battlefield units. */
data class TacticalProfile(val speed: Int, val range: Int, val reload: Int)

object TacticalCatalog {
    private val ships = mapOf(
        "venator" to TacticalProfile(14, 3_300, 16), "arquitens" to TacticalProfile(24, 2_700, 9),
        "pelta" to TacticalProfile(20, 2_100, 13), "acclamator" to TacticalProfile(15, 2_800, 15),
        "consular" to TacticalProfile(30, 1_800, 12), "cr90" to TacticalProfile(32, 2_000, 8),
        "providence" to TacticalProfile(13, 3_500, 16), "munificent" to TacticalProfile(17, 3_100, 13),
        "recusant" to TacticalProfile(19, 2_900, 11), "lucrehulk" to TacticalProfile(8, 3_000, 18),
    )
    fun ship(hull: EntityId) = ships[hull.value.removePrefix("hull.")] ?: TacticalProfile(18, 2_500, 12)
    val squadron = TacticalProfile(62, 700, 5)
}
