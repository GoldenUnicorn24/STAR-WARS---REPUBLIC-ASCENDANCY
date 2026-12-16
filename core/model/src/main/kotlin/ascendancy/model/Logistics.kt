package ascendancy.model

import kotlinx.serialization.Serializable

/** Goods of a supply ship. One unit is one percent of a ship's own stock, multiplied with the size of that ship ([ClassProfile.supplyPerLeg]). */
@Serializable
data class Stores(val munition: Int = 0, val fuel: Int = 0, val provisions: Int = 0) {
    val total get() = munition + fuel + provisions
    val valid get() = munition >= 0 && fuel >= 0 && provisions >= 0
    operator fun plus(other: Stores) = Stores(munition + other.munition, fuel + other.fuel, provisions + other.provisions)
    operator fun minus(other: Stores) = Stores(munition - other.munition, fuel - other.fuel, provisions - other.provisions)
    operator fun times(factor: Int) = Stores(munition * factor, fuel * factor, provisions * factor)
    fun within(limit: Stores) = munition <= limit.munition && fuel <= limit.fuel && provisions <= limit.provisions
    /** Share of [limit] in percent, the scarcest good counts. */
    fun percentOf(limit: Stores) = if (limit.total == 0) 0 else minOf(munition * 100 / limit.munition.coerceAtLeast(1), fuel * 100 / limit.fuel.coerceAtLeast(1), provisions * 100 / limit.provisions.coerceAtLeast(1))
}

@Serializable
enum class ShipPart(val label: String) {
    HULL("Hülle"), SHIELDS("Schilde"), WEAPONS("Waffen"), ENGINES("Antrieb"), HYPERDRIVE("Hyperantrieb"), SENSORS("Sensoren"), HANGAR("Hangar"),
}

@Serializable
enum class DamageCause(val label: String) {
    BATTLE("Raumgefecht"), PURSUIT("Verfolgung"), ACCIDENT("Unfall"),
    /** State in which the file of the ship begins. Nobody wrote down where older damage came from. */
    INITIAL("Zustand bei Aktenbeginn"),
    REPAIRED("Instand gesetzt"),
}

/** One line in the file of a ship: when, why and what. [loss] holds points of the system's state, for a repair the points that were restored. */
@Serializable
data class DamageEntry(
    val hour: Long, val cause: DamageCause, val note: String, val loss: Map<ShipPart, Int> = emptyMap(),
    val systemId: EntityId? = null, val sourceId: EntityId? = null,
)

/** What the last daily distribution did for a fleet. */
@Serializable
data class SupplyNote(
    val hour: Long, val source: SupplySource, val delivered: Stores = Stores(), val cost: Resources = Resources(0, 0, 0),
    /** Units that were wanted and not there. */
    val missing: Int = 0, val serviced: Int = 0, val repaired: Int = 0,
)

@Serializable
enum class SupplySource(val label: String) { BASE("Werft oder Basis"), TENDER("Versorgungsschiff"), LOCAL("Planetare Lieferung"), NONE("Eigene Vorräte"), PAUSED("Ausgesetzt") }

/** Rules of fleet supply. All numbers are game balance, see docs/V0.3.6_LOGISTICS.md. */
object Logistics {
    /** In this game the Pelta is a supply ship and nothing else. A deliberate rule of the game, not a statement about the source material. */
    val TENDER = EntityId("hull.pelta")
    val CAPACITY = Stores(munition = 1_200, fuel = 3_000, provisions = 2_400)
    val EMPTY = Stores()
    /** Units one supply ship can hand over in a day. */
    const val THROUGHPUT = 1_400
    /** Percent of its provisions a ship uses per day away from a base. */
    const val DAILY = 2
    /** Wear points one supply ship can work off per day, and what a point costs in provisions. */
    const val CARE = 12
    const val CARE_COST = 5
    const val HISTORY = 16
    /** A supply ship covers a fleet well if its provisions last this long. */
    const val COMFORT_DAYS = 10

    /** Price of munition and provisions. Fuel is paid when it is burned, at departure, and never twice. */
    fun price(goods: Stores) = Resources(goods.provisions + goods.munition * 2L, (goods.munition + 19L) / 20L, 0)

    fun squadronMunition(spec: SquadronSpec) = 60 * spec.hangarSlots
    fun squadronFuel(spec: SquadronSpec) = 40 * spec.hangarSlots
}

val Ship.tender get() = hullId == Logistics.TENDER
/** Takes a place in the line of battle. Supply ships stay behind it. */
val Ship.combatant get() = !tender
val Ship.hold: Stores get() = stores ?: if (tender) Logistics.CAPACITY else Logistics.EMPTY
/** The scarcest of provisions, munition and fuel on board, in percent. */
val Ship.stock get() = with(systems) { minOf(supply, ammo, fuel) }
val Ship.weight get() = profile.supplyPerLeg

fun WorldState.warships(fleetId: EntityId): List<Ship> = shipsByFleet[fleetId].orEmpty().filter { it.combatant }
fun WorldState.tenders(fleetId: EntityId): List<Ship> = shipsByFleet[fleetId].orEmpty().filter { it.tender }

fun Ship.part(part: ShipPart): Int = when (part) {
    ShipPart.HULL -> condition; ShipPart.SHIELDS -> systems.shields; ShipPart.WEAPONS -> systems.weapons; ShipPart.ENGINES -> systems.engines
    ShipPart.HYPERDRIVE -> systems.hyperdrive; ShipPart.SENSORS -> systems.sensors; ShipPart.HANGAR -> systems.hangar ?: 100
}

/** Writes what changed against [before] into the file. Several hits of the same event become one line. */
fun Ship.logged(before: Ship, hour: Long, cause: DamageCause, note: String, system: EntityId?, source: EntityId?): Ship {
    val sign = if (cause == DamageCause.REPAIRED) -1 else 1
    val change = ShipPart.entries.associateWith { (before.part(it) - part(it)) * sign }.filterValues { it > 0 }
    if (change.isEmpty()) return this
    val last = history.lastOrNull()
    val entry = if (last != null && source != null && last.sourceId == source && last.cause == cause)
        last.copy(hour = hour, note = note, loss = (last.loss.keys + change.keys).associateWith { (last.loss[it] ?: 0) + (change[it] ?: 0) })
    else DamageEntry(hour, cause, note, change, system, source)
    val old = if (last != null && entry.sourceId == last.sourceId && entry.cause == last.cause && source != null) history.dropLast(1) else history
    return copy(history = (old + entry).takeLast(Logistics.HISTORY))
}

object LogisticsSetup {
    /** Opens the files of ships that have none and gives supply ships their own store. Nothing is repaired and nothing is added to an account. */
    fun open(world: WorldState, note: String): WorldState = world.copy(ships = world.ships.map { ship ->
        val filed = if (ship.history.isNotEmpty() || ship.damage == 0) ship else ship.copy(history = listOf(DamageEntry(world.hour, DamageCause.INITIAL, note,
            ShipPart.entries.associateWith { 100 - ship.part(it) }.filterValues { it > 0 }, world.fleet(ship.fleetId).systemId)))
        if (filed.tender && filed.stores == null) filed.copy(stores = Logistics.CAPACITY.let { Stores(it.munition * ship.systems.supply / 100, it.fuel * ship.systems.supply / 100, it.provisions * ship.systems.supply / 100) }) else filed
    })

    /** Format 11 had one number for everything on board. Munition and fuel begin with that number. */
    fun migrate(world: WorldState): WorldState {
        val stocked = world.copy(ships = world.ships.map { it.copy(systems = it.systems.copy(ammo = it.systems.supply, fuel = it.systems.supply)) })
        val rear = if (world.tactical != null) stocked else stocked.copy(battles = stocked.battles.map { battle ->
            fun tenders(fleets: Set<EntityId>) = fleets.sumOf { stocked.tenders(it).size }
            battle.copy(initialAttackerShips = (battle.initialAttackerShips - tenders(battle.attackerFleetIds)).coerceAtLeast(0),
                initialDefenderShips = (battle.initialDefenderShips - tenders(battle.defenderFleetIds)).coerceAtLeast(0))
        })
        return open(rear, "Ältere Schäden ohne Aufzeichnung")
    }
}
