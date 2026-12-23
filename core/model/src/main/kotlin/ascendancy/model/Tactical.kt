package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * State of one actively fought space battle. Positions and health are integers, so the same seed and the same
 * commands give the same battle on every device. Nothing here touches ships, accounts or time until the
 * result is committed once.
 */
@Serializable
enum class TacticalOrderKind {
    IDLE, MOVE, ATTACK, HOLD, RETREAT,
    /** The bridge chooses target and course itself. For a squadron: launch and hunt. */
    FREE,
    /** A squadron returns to its carrier and stays there. */
    RECALL,
    /** Squadrons only: hunt craft and leave ships alone. */
    INTERCEPT,
    /** Squadrons only: stay with a friendly unit, see [TacticalUnit.target], and cover it. */
    ESCORT,
}

/** How a ship keeps its distance when it follows a target or decides for itself. */
@Serializable
enum class Stance(val label: String, val note: String) {
    BALANCED("Ausgewogen", "Hält die Entfernung, auf der die Hauptbatterien gut treffen."),
    AGGRESSIVE("Aggressiv", "Geht nah heran. Mehr Treffer, auch beim Gegner."),
    DEFENSIVE("Defensiv", "Bleibt weiter zurück und setzt sich früher ab."),
    DISTANCE("Abstand halten", "Weicht vor dem Gegner zurück und nutzt die größere Reichweite."),
    ESCORT("Eskortieren", "Stellt sich zwischen das größte eigene Schiff und den Gegner."),
}

/** Part of the ship the gunners aim at. Less hull damage, but the system suffers and stays damaged after the battle. */
@Serializable
enum class AimPoint(val label: String) { HULL("Rumpf"), WEAPONS("Waffen"), ENGINES("Antrieb") }

enum class Formation(val label: String) { LINE("Linie"), WEDGE("Keil"), SCREEN("Trägerschutz") }

/** State of one battery. The fixed values are in [WeaponCatalog]. */
@Serializable
data class BatteryState(
    val id: String, val cooldown: Int = 0, val ammo: Int = 0, val out: Boolean = false,
    /** Next mount of a salvo that is still being fired, and its target. */
    val step: Int = 0, val target: EntityId? = null,
)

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
    // Everything below belongs to the rules of 0.3.5. A battle begun before keeps the defaults and never uses them.
    /** Tenths of a degree, clockwise from the direction in which the attackers advance. */
    val heading: Int = 0,
    val turn: Int = 0,
    val weapons: List<BatteryState> = emptyList(),
    /** Percent of nominal damage: weapon systems, crew and command when the battle began. */
    val power: Int = 100,
    val stance: Stance = Stance.BALANCED,
    val aim: AimPoint = AimPoint.HULL,
    val docked: Boolean = false,
    /** Ticks of the jump countdown that have passed. */
    val jump: Int = 0,
    val ion: Int = 0,
    /** Ticks for which ion fire still cripples drive and guns. */
    val disrupted: Int = 0,
    val weaponLoss: Int = 0,
    val engineLoss: Int = 0,
    val ammoAtStart: Int = 0,
    // Hangar operations, rules of 0.3.6.
    /** Ticks a squadron can still stay out. */
    val fuel: Int = 0,
    val fuelMax: Int = 0,
    /** Ticks until the deck crew has finished. */
    val service: Int = 0,
    /** What the squadron goes back to after it has returned on its own for fuel or torpedoes. */
    val resume: TacticalOrderKind? = null,
    val sorties: Int = 0,
    /** Ship: loads left to rearm squadrons. */
    val magazine: Int = 0,
    /** Ship: free hangar slots for squadrons that lost their carrier. */
    val berths: Int = 0,
    /** A freighter without guns, see [BattleTask]. It takes no orders and does not decide who holds the orbit. */
    val ward: Boolean = false,
) {
    /** A ship that can win or lose the battle. */
    val warship get() = !squadron && !ward
    val squadron get() = carrierId != null
    val destroyed get() = hull <= 0
    val active get() = !destroyed && !escaped
    val hullPct get() = 100 * hull / hullMax.coerceAtLeast(1)
    val shieldPct get() = if (shieldsMax == 0) 0 else 100 * shields / shieldsMax
}

@Serializable
data class Shot(val tick: Int, val from: EntityId, val to: EntityId, val hit: Boolean, val shield: Boolean)

/**
 * Fire of one mount on its way. Whether it hits is decided when it leaves the muzzle, the damage is booked once, at [arrival].
 * If the target is gone by then, nothing happens. A torpedo can be shot down before.
 */
@Serializable
data class Salvo(
    val id: Int, val battery: String, val type: WeaponType, val from: EntityId, val to: EntityId,
    val launched: Int, val arrival: Int, val bolts: Int, val hits: Int, val damage: Int, val x: Int, val y: Int, val aim: AimPoint = AimPoint.HULL,
)

@Serializable
enum class ImpactKind { SHIELD, HULL, MISS, INTERCEPTED, LOST }

@Serializable
data class Impact(val tick: Int, val salvo: Salvo, val kind: ImpactKind,
    /** The ship whose close defense shot the torpedo down. */
    val by: EntityId? = null)

/** What one kind of weapon of one class did for one side. Counted when it happens, so the report invents nothing. */
@Serializable
data class WeaponTally(
    val attacker: Boolean, val classId: EntityId, val type: WeaponType, val bolts: Int = 0, val hits: Int = 0,
    val shieldDamage: Long = 0, val hullDamage: Long = 0, val intercepted: Int = 0,
)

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
    /** 1: battles begun before 0.3.5, one gun per ship and damage at once. 2: batteries and projectiles. Never changes during a battle. */
    val rules: Int = 1,
    val width: Int = WIDTH,
    val height: Int = HEIGHT,
    val salvos: List<Salvo> = emptyList(),
    /** Only the last moments, for drawing. */
    val impacts: List<Impact> = emptyList(),
    val tallies: List<WeaponTally> = emptyList(),
    val serial: Int = 0,
    val task: BattleTask? = null,
    /** [BattleTaskKind.HOLD]: the evacuation was finished while own ships were still there. */
    val held: Boolean = false,
) {
    val unitsById by lazy { units.associateBy { it.id } }
    val finished get() = tick >= MAX_TICKS || units.none { it.attacker && it.active && it.warship } ||
        units.none { !it.attacker && it.active && it.warship }

    companion object {
        const val WIDTH = 16_000
        const val HEIGHT = 9_000
        /** One second on screen at normal speed. */
        const val TICKS_PER_SECOND = 10
        /** Documented conversion: 300 ticks, half a minute at normal speed, are one hour of campaign time. */
        const val TICKS_PER_HOUR = 300
        const val MAX_TICKS = 6_000
        const val BATTERIES = 2
        /** Batteries plus fuel, rearming and relaunch of squadrons. */
        const val HANGARS = 3
        /** Countdown to hyperspace. Fifteen seconds in which a retreating ship can still be hit. */
        const val JUMP_TICKS = 150
    }
}

/** Values of the rules before 0.3.5. Only battles that were already running still use them. */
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
