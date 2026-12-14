package ascendancy.simulation

import ascendancy.model.*
import java.util.PriorityQueue

enum class Rejection {
    INVALID, AUTHORITY, IN_TRANSIT, NO_ROUTE, ALREADY_THERE, INSUFFICIENT_RESOURCES, YARD_OCCUPIED,
    POSITION_OCCUPIED, INCOMPATIBLE_POST, MEMBERSHIP_REQUIRED, QUALIFICATIONS, APPLICATION_REQUIRED,
    COOLDOWN, NOT_PRESENT, RELATIONSHIP_REQUIRED, ALREADY_EXISTS,
}

data class FlightPlan(val legs: List<EntityId>, val hours: Int, val fuel: Long)
data class BuildPlan(val cost: Resources, val hours: Int)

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
    ): Quote<FlightPlan> {
        val fleet = world.fleetsById[fleetId] ?: return Quote.Blocked(Rejection.INVALID)
        val ships = world.shipsByFleet[fleetId].orEmpty()
        if (ships.isEmpty() || (shipId != null && ships.none { it.id == shipId })) {
            return Quote.Blocked(Rejection.INVALID)
        }
        if (fleet.factionId != world.account.factionId ||
            !world.canCommand(actor, fleet)
        ) return Quote.Blocked(Rejection.AUTHORITY)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (fleet.systemId == destination) return Quote.Blocked(Rejection.ALREADY_THERE)
        val path = shortestPath(world, fleet.systemId, destination) ?: return Quote.Blocked(Rejection.NO_ROUTE)
        val moving = ships.filter { shipId == null || it.id == shipId }
        if (moving.any(world::inRepair)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val legs = path.legs.size - 1
        val fuel = moving.sumOf { it.fuelPerLeg * legs + 2L * (legs - it.rangeInLegs).coerceAtLeast(0) }
        if (!world.rules.unlimitedResources && world.account.balance.fuel < fuel) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(FlightPlan(path.legs, path.hours, if (world.rules.unlimitedResources) 0 else fuel))
    }

    private data class Path(val legs: List<EntityId>, val hours: Int)

    private fun shortestPath(world: WorldState, origin: EntityId, destination: EntityId): Path? {
        val hostile = world.factions.filter { it.allegiance == Allegiance.SEPARATIST }.map { it.id }.toSet()
        val open = world.systems.filterNot { it.controllerId in hostile }.map { it.id }.toSet()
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
                val hours = current.hours.toLong() + route.hours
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
        if (!NavalCatalog.permitted(world, yard, hull) || yard.factionId != world.account.factionId ||
            !world.canCommission(actor, yard) ||
            world.system(yard.systemId).controllerId != yard.factionId ||
            world.people.none { it.id == yard.supervisorId && it.factionId == yard.factionId }
        ) return Quote.Blocked(Rejection.AUTHORITY)
        if (yardId in world.ordersByYard) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (!world.rules.unlimitedResources && !world.account.balance.covers(hull.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(BuildPlan(if (world.rules.unlimitedResources) Resources(0, 0, 0) else hull.cost, hull.buildHours))
    }
}
