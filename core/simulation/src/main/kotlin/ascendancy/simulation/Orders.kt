package ascendancy.simulation

import ascendancy.model.*
import java.util.PriorityQueue

enum class Rejection {
    INVALID, AUTHORITY, IN_TRANSIT, NO_ROUTE, ALREADY_THERE, INSUFFICIENT_RESOURCES, YARD_OCCUPIED,
    POSITION_OCCUPIED, INCOMPATIBLE_POST, MEMBERSHIP_REQUIRED, QUALIFICATIONS, APPLICATION_REQUIRED,
    COOLDOWN, NOT_PRESENT, RELATIONSHIP_REQUIRED, ALREADY_EXISTS,
    IN_BATTLE, SYSTEM_DAMAGED, CREW_SHORTAGE, HANGAR_FULL, ERA_LOCKED,
    TRANSPORT_REQUIRED, ORBIT_CONTESTED, QUEUE_FULL, FACILITY_OCCUPIED,
    MANDATE_LIMIT, COMMITTED, NOT_ADULT, SUPPORT_ONLY, CAPTIVE, GARRISON, DEPENDENT,
}

data class FlightPlan(val legs: List<EntityId>, val hours: Int, val fuel: Long)
data class BuildPlan(val cost: Resources, val hours: Int, val queued: Boolean = false)

sealed interface Quote<out T> {
    data class Available<T>(val value: T) : Quote<T>
    data class Blocked(val reason: Rejection) : Quote<Nothing>
}

sealed interface Order {
    val id: EntityId
    val actor: EntityId

    data class Move(
        override val id: EntityId,
        override val actor: EntityId,
        val fleet: EntityId,
        val destination: EntityId,
        val ship: EntityId? = null,
        val expectedPlan: FlightPlan? = null,
    ) : Order

    data class Commission(
        override val id: EntityId,
        override val actor: EntityId,
        val shipyard: EntityId,
        val hull: EntityId,
    ) : Order

    data class CancelBuild(
        override val id: EntityId,
        override val actor: EntityId,
        val orderId: EntityId,
    ) : Order

    data class PrioritizeBuild(
        override val id: EntityId,
        override val actor: EntityId,
        val orderId: EntityId,
        val priority: Int,
    ) : Order

    /** Changes the campaign to the build-up rules, see [BuildupRules]. */
    data class AdoptBuildup(override val id: EntityId, override val actor: EntityId) : Order

    /** Switches the automatic supply of a fleet. */
    data class SetSupply(override val id: EntityId, override val actor: EntityId, val fleet: EntityId, val automatic: Boolean) : Order

    data class ReplenishCrew(
        override val id: EntityId,
        override val actor: EntityId,
        val ship: EntityId,
    ) : Order
}

sealed interface OrderResult {
    data class Applied(val world: WorldState) : OrderResult
    data class Refused(val reason: Rejection) : OrderResult
    data object AlreadyApplied : OrderResult
}

object Rules {
    fun flight(
        world: WorldState,
        actor: EntityId,
        fleetId: EntityId,
        destination: EntityId,
        shipId: EntityId? = null,
        allowHostileDestination: Boolean = false,
    ): Quote<FlightPlan> {
        val fleet = world.fleetsById[fleetId] ?: return Quote.Blocked(Rejection.INVALID)
        val ships = world.shipsByFleet[fleetId].orEmpty()
        if (ships.isEmpty() || (shipId != null && ships.none { it.id == shipId })) {
            return Quote.Blocked(Rejection.INVALID)
        }
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (fleet.systemId == destination) return Quote.Blocked(Rejection.ALREADY_THERE)
        val moving = ships.filter { shipId == null || it.id == shipId }
        if (moving.any(world::inRepair)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (moving.any { !it.canJump }) return Quote.Blocked(Rejection.SYSTEM_DAMAGED)
        if (moving.any { it.systems.crew * 4 < it.profile.crew }) return Quote.Blocked(Rejection.CREW_SHORTAGE)
        if (shipId != null && ships.size > 1) {
            val remainingShips = ships.filterNot { it.id == shipId }
            val embarked = world.groundFormations.filter { it.embarkedFleetId == fleet.id }
            if (embarked.isNotEmpty()) {
                val remainingIds = remainingShips.map { s -> s.id }.toSet()
                val remainingCap = remainingShips.sumOf { it.profile.cargo * 25 } +
                    world.squadrons.filter { it.carrierShipId in remainingIds && it.strength > 0 }
                        .sumOf { (it.spec.troopCapacity * it.strength) / it.maxStrength.coerceAtLeast(1) }
                val remainingHeavy = remainingShips.any { it.hullId.value in setOf("hull.acclamator", "hull.lucrehulk") } ||
                    world.squadrons.any { it.carrierShipId in remainingIds && it.strength > 0 && it.spec.heavyLift }
                if (embarked.sumOf { it.transportWeight } > remainingCap || (embarked.any { it.needsHeavyLift } && !remainingHeavy)) {
                    return Quote.Blocked(Rejection.TRANSPORT_REQUIRED)
                }
            }
        }
        val path = shortestPath(world, fleet.factionId, fleet.systemId, destination, allowHostileDestination)
            ?: return Quote.Blocked(Rejection.NO_ROUTE)
        val legs = path.legs.size - 1
        // Beyond their own tanks ships live from the supply ships that travel with them. Emergency fuel costs extra.
        val beyond = moving.sumOf { (legs - it.rangeInLegs).coerceAtLeast(0) * it.weight * it.weight }
        val carried = moving.filter { it.tender }.sumOf { it.hold.fuel }
        val fuel = moving.sumOf { it.fuelPerLeg * legs } + if (beyond <= carried) 0 else moving.sumOf { 2L * (legs - it.rangeInLegs).coerceAtLeast(0) }
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        if (!free && account.balance.fuel < fuel) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(FlightPlan(path.legs, path.hours, if (free) 0 else fuel))
    }

    /** Hours lost at every orbit on the way that the enemy holds. */
    const val DETOUR = 12

    internal data class Path(val legs: List<EntityId>, val hours: Int)

    internal fun shortestPath(
        world: WorldState,
        factionId: EntityId,
        origin: EntityId,
        destination: EntityId,
        allowHostileDestination: Boolean = false,
    ): Path? {
        val allegiance = world.factions.firstOrNull { it.id == factionId }?.allegiance ?: Allegiance.REPUBLIC
        val hostile = world.factions.filter {
            when (allegiance) {
                Allegiance.REPUBLIC -> it.allegiance == Allegiance.SEPARATIST
                Allegiance.SEPARATIST -> it.allegiance == Allegiance.REPUBLIC
                Allegiance.NEUTRAL -> false
            }
        }.map { it.id }.toSet()
        val open = world.systems.filterNot { it.controllerId in hostile }.map { it.id }.toMutableSet()
        open += origin
        val held = world.blockades.keys.filter { id -> world.systemsById[id]?.controllerId == factionId }.toSet()
        if (allowHostileDestination) open += destination
        if (destination !in open) return null
        val comparator = compareBy<Path> { it.hours }.thenBy { it.legs.last().value }
        val pending = PriorityQueue(comparator)
        pending.add(Path(listOf(origin), 0))
        val distances = mutableMapOf(origin to 0)
        while (pending.isNotEmpty()) {
            val current = pending.remove()
            val last = current.legs.last()
            if (distances[last] != current.hours) continue
            if (last == destination) return current
            for (route in world.routesBySystem[last].orEmpty()) {
                val neighbor = if (last == route.from) route.to else route.from
                if (neighbor !in open) continue
                // Only enter a hostile destination as the final leg, not as transit through enemy space.
                if (allowHostileDestination && neighbor == destination && last in hostile && last != origin) continue
                // A held orbit on the way means waiting and a detour. Who wants to break the blockade flies straight at it.
                val detour = if (neighbor != destination && neighbor in held) DETOUR else 0
                val hours = current.hours.toLong() + route.hours + detour
                if (hours < (distances[neighbor] ?: Int.MAX_VALUE)) {
                    distances[neighbor] = hours.toInt()
                    pending.add(Path(current.legs + neighbor, hours.toInt()))
                }
            }
        }
        return null
    }

    fun commission(world: WorldState, actor: EntityId, yardId: EntityId, hullId: EntityId): Quote<BuildPlan> {
        val yard = world.yardsById[yardId] ?: return Quote.Blocked(Rejection.INVALID)
        val hull = world.hullsById[hullId] ?: return Quote.Blocked(Rejection.INVALID)
        val account = world.accountForFaction(yard.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!NavalCatalog.permitted(world, yard, hull) ||
            !world.canCommission(actor, yard) ||
            world.system(yard.systemId).controllerId != yard.factionId ||
            world.people.none { it.id == yard.supervisorId && it.factionId == yard.factionId }
        ) return Quote.Blocked(Rejection.AUTHORITY)
        val yardOrders = world.ordersListByYard[yardId].orEmpty()
        if (yardOrders.size >= yard.maxQueue) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val activeCount = yardOrders.count { it.status == OrderStatus.ACTIVE }
        val queued = activeCount >= yard.slots
        val free = world.rules.unlimitedResources && yard.factionId == world.account.factionId
        if (!free && !account.balance.covers(hull.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        if (!free && MilitaryRules.exceeds(world, actor, Permission.COMMISSION_SHIP, yard.organizationId, yard.id, hull.cost)) {
            return Quote.Blocked(Rejection.MANDATE_LIMIT)
        }
        return Quote.Available(BuildPlan(if (free) Resources(0, 0, 0) else hull.cost, hull.buildHours, queued))
    }
}
