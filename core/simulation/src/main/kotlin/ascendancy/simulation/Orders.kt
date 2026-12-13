package ascendancy.simulation

import ascendancy.model.*

enum class Rejection {
    INVALID, AUTHORITY, IN_TRANSIT, NO_ROUTE, ALREADY_THERE, INSUFFICIENT_RESOURCES, YARD_OCCUPIED,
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
        val fleet = world.fleets.find { it.id == fleetId } ?: return Quote.Blocked(Rejection.INVALID)
        val ships = world.ships.filter { it.fleetId == fleetId }
        if (ships.isEmpty() || (shipId != null && ships.none { it.id == shipId })) {
            return Quote.Blocked(Rejection.INVALID)
        }
        if (fleet.factionId != world.account.factionId ||
            !world.hasPermission(actor, fleet.factionId, Permission.ISSUE_FLIGHT_ORDERS)
        ) return Quote.Blocked(Rejection.AUTHORITY)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (fleet.systemId == destination) return Quote.Blocked(Rejection.ALREADY_THERE)
        val path = shortestPath(world, fleet.systemId, destination) ?: return Quote.Blocked(Rejection.NO_ROUTE)
        val fuel = (if (shipId == null) ships.size else 1) * (path.legs.size - 1) * 4L
        if (world.account.balance.fuel < fuel) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(FlightPlan(path.legs, path.hours, fuel))
    }

    private data class Path(val legs: List<EntityId>, val hours: Int)

    private fun shortestPath(world: WorldState, origin: EntityId, destination: EntityId): Path? {
        val hostile = world.factions.filter { it.allegiance == Allegiance.SEPARATIST }.map { it.id }.toSet()
        val open = world.systems.filterNot { it.controllerId in hostile }.map { it.id }.toSet()
        if (destination !in open) return null
        val paths = mutableMapOf(origin to Path(listOf(origin), 0))
        val remaining = (open + origin).toMutableSet()
        while (remaining.isNotEmpty()) {
            val current = remaining.mapNotNull { id -> paths[id] }.minWithOrNull(
                compareBy<Path> { it.hours }.thenBy { it.legs.last().value },
            ) ?: return null
            val last = current.legs.last()
            if (last == destination) return current
            remaining.remove(last)
            for (route in world.routes) {
                val neighbor = when (last) {
                    route.from -> route.to
                    route.to -> route.from
                    else -> continue
                }
                if (neighbor !in remaining) continue
                val hours = current.hours + route.hours
                if (hours < (paths[neighbor]?.hours ?: Int.MAX_VALUE)) {
                    paths[neighbor] = Path(current.legs + neighbor, hours)
                }
            }
        }
        return null
    }

    fun commission(world: WorldState, actor: EntityId, yardId: EntityId, hullId: EntityId): Quote<BuildPlan> {
        val yard = world.shipyards.find { it.id == yardId } ?: return Quote.Blocked(Rejection.INVALID)
        val hull = world.hulls.find { it.id == hullId } ?: return Quote.Blocked(Rejection.INVALID)
        if (yard.factionId != world.account.factionId ||
            !world.hasPermission(actor, yard.factionId, Permission.COMMISSION_SHIP) ||
            world.system(yard.systemId).controllerId != yard.factionId ||
            world.people.none { it.id == yard.supervisorId && it.factionId == yard.factionId }
        ) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.orders.any { it.shipyardId == yardId }) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (!world.account.balance.covers(hull.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(BuildPlan(hull.cost, hull.buildHours))
    }
}
