package ascendancy.simulation

import ascendancy.model.*

enum class ReformKind(val label: String) {
    CREATE("Gründen"), TRANSFER("Transfer"), SPLIT("Teilen"), MERGE("Fusion"), RENAME("Umbenennen"),
}

data class Reform(
    override val id: EntityId, override val actor: EntityId, val source: EntityId,
    val kind: ReformKind, val ships: Set<EntityId> = emptySet(), val target: EntityId? = null,
    val name: String = "",
) : Order

data class Maintain(
    override val id: EntityId, override val actor: EntityId, val ship: EntityId,
    val yard: EntityId? = null,
) : Order

object NavalRules {
    fun check(world: WorldState, order: Reform): Rejection? {
        val source = world.fleetsById[order.source] ?: return Rejection.INVALID
        fun obstruction(fleet: Fleet): Rejection? = when {
            fleet.factionId != world.account.factionId || !world.canCommand(order.actor, fleet) -> Rejection.AUTHORITY
            fleet.voyage != null -> Rejection.IN_TRANSIT
            world.shipsByFleet[fleet.id].orEmpty().any(world::inRepair) -> Rejection.YARD_OCCUPIED
            else -> null
        }
        obstruction(source)?.let { return it }
        val assigned = world.shipsByFleet[source.id].orEmpty().map { it.id }.toSet()
        if (!assigned.containsAll(order.ships)) return Rejection.INVALID
        when (order.kind) {
            ReformKind.CREATE, ReformKind.RENAME -> if (order.ships.isNotEmpty()) return Rejection.INVALID
            ReformKind.SPLIT -> if (order.ships.isEmpty() || order.ships == assigned) return Rejection.INVALID
            ReformKind.MERGE, ReformKind.TRANSFER -> {
                val target = world.fleetsById[order.target] ?: return Rejection.INVALID
                if (target == source) return Rejection.INVALID
                obstruction(target)?.let { return it }
                if (target.systemId != source.systemId) return Rejection.NOT_PRESENT
                if (order.kind == ReformKind.MERGE && order.ships != assigned) return Rejection.INVALID
                if (order.kind == ReformKind.TRANSFER && order.ships.isEmpty()) return Rejection.INVALID
                return null
            }
        }
        val name = order.name.trim()
        if (order.target != null || name.length !in 2..40 || name.any(Char::isISOControl)) return Rejection.INVALID
        if (world.fleets.any { it.name.equals(name, true) }) return Rejection.ALREADY_EXISTS
        return null
    }

    fun service(world: WorldState, order: Maintain): Quote<BuildPlan> {
        val ship = world.ships.singleOrNull { it.id == order.ship } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        if (!world.canCommand(order.actor, fleet) || fleet.factionId != world.account.factionId)
            return Quote.Blocked(Rejection.AUTHORITY)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val plan = if (order.yard == null) {
            val missing = 100L - ship.systems.supply
            if (missing == 0L) return Quote.Blocked(Rejection.INVALID)
            val docked = world.shipyards.any { it.systemId == fleet.systemId && it.factionId == fleet.factionId &&
                world.system(it.systemId).controllerId == fleet.factionId }
            BuildPlan(Resources(if (docked) 0 else missing * 3, 0, missing), 0)
        } else {
            val yard = world.yardsById[order.yard] ?: return Quote.Blocked(Rejection.INVALID)
            if (yard.factionId != fleet.factionId || world.system(yard.systemId).controllerId != yard.factionId ||
                !world.canCommission(order.actor, yard)) return Quote.Blocked(Rejection.AUTHORITY)
            if (yard.systemId != fleet.systemId) return Quote.Blocked(Rejection.NOT_PRESENT)
            if (yard.id in world.ordersByYard) return Quote.Blocked(Rejection.YARD_OCCUPIED)
            if (ship.damage == 0) return Quote.Blocked(Rejection.INVALID)
            BuildPlan(ship.repairCost, ship.repairHours)
        }
        if (world.rules.unlimitedResources) return Quote.Available(plan.copy(cost = Resources(0, 0, 0)))
        if (!world.account.balance.covers(plan.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(plan)
    }
}

internal fun Ship.departing(legs: Int): Ship {
    fun wear(value: Int) = (value - legs).coerceAtLeast(0)
    return copy(condition = wear(condition), systems = systems.copy(
        engines = wear(systems.engines), hyperdrive = wear(systems.hyperdrive),
        supply = (systems.supply - legs * profile.supplyPerLeg).coerceAtLeast(0),
    ))
}
