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
            world.accountForFaction(fleet.factionId) == null || !world.canCommand(order.actor, fleet) -> Rejection.AUTHORITY
            world.inBattle(fleet) -> Rejection.IN_BATTLE
            fleet.voyage != null -> Rejection.IN_TRANSIT
            world.shipsByFleet[fleet.id].orEmpty().any(world::inRepair) -> Rejection.YARD_OCCUPIED
            else -> null
        }
        obstruction(source)?.let { return it }
        val assigned = world.shipsByFleet[source.id].orEmpty().map { it.id }.toSet()
        if (!assigned.containsAll(order.ships)) return Rejection.INVALID
        fun keepsTransportCapacity(remainingIds: Set<EntityId>): Boolean {
            val embarked = world.groundFormations.filter { it.embarkedFleetId == source.id }
            if (embarked.isEmpty()) return true
            val remainingShips = world.shipsByFleet[source.id].orEmpty().filter { it.id in remainingIds }
            val cap = remainingShips.sumOf { it.profile.cargo * 25 } +
                world.squadrons.filter { it.carrierShipId in remainingIds && it.strength > 0 }
                    .sumOf { (it.spec.troopCapacity * it.strength) / it.maxStrength.coerceAtLeast(1) }
            val heavy = remainingShips.any { it.hullId.value in setOf("hull.acclamator", "hull.lucrehulk") } ||
                world.squadrons.any { it.carrierShipId in remainingIds && it.strength > 0 && it.spec.heavyLift }
            return embarked.sumOf { it.transportWeight } <= cap && (!embarked.any { it.needsHeavyLift } || heavy)
        }
        when (order.kind) {
            ReformKind.CREATE, ReformKind.RENAME -> if (order.ships.isNotEmpty()) return Rejection.INVALID
            ReformKind.SPLIT -> {
                if (order.ships.isEmpty() || order.ships == assigned) return Rejection.INVALID
                if (!keepsTransportCapacity(assigned - order.ships)) return Rejection.TRANSPORT_REQUIRED
            }
            ReformKind.MERGE, ReformKind.TRANSFER -> {
                val target = world.fleetsById[order.target] ?: return Rejection.INVALID
                if (target == source) return Rejection.INVALID
                if (target.factionId != source.factionId) return Rejection.AUTHORITY
                obstruction(target)?.let { return it }
                if (target.systemId != source.systemId) return Rejection.NOT_PRESENT
                if (order.kind == ReformKind.MERGE && order.ships != assigned) return Rejection.INVALID
                if (order.kind == ReformKind.TRANSFER) {
                    if (order.ships.isEmpty()) return Rejection.INVALID
                    if (!keepsTransportCapacity(assigned - order.ships)) return Rejection.TRANSPORT_REQUIRED
                }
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
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(order.actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val plan = if (order.yard == null) {
            val missing = 100L - ship.systems.supply
            if (missing == 0L) return Quote.Blocked(Rejection.INVALID)
            val systemController = world.system(fleet.systemId).controllerId
            if (MilitaryRules.isHostileFaction(world, fleet.factionId, systemController)) {
                return Quote.Blocked(Rejection.ORBIT_CONTESTED)
            }
            val docked = world.shipyards.any {
                it.systemId == fleet.systemId && it.factionId == fleet.factionId &&
                    systemController == fleet.factionId
            }
            BuildPlan(Resources(if (docked) 0 else missing * 3, 0, missing), 0)
        } else {
            val yard = world.yardsById[order.yard] ?: return Quote.Blocked(Rejection.INVALID)
            if (yard.factionId != fleet.factionId || world.system(yard.systemId).controllerId != yard.factionId ||
                !world.canCommission(order.actor, yard)
            ) return Quote.Blocked(Rejection.AUTHORITY)
            if (yard.systemId != fleet.systemId) return Quote.Blocked(Rejection.NOT_PRESENT)
            val yardOrders = world.ordersListByYard[yard.id].orEmpty()
            if (yardOrders.size >= yard.maxQueue) return Quote.Blocked(Rejection.YARD_OCCUPIED)
            if (ship.damage == 0) return Quote.Blocked(Rejection.INVALID)
            val queued = yardOrders.count { it.status == OrderStatus.ACTIVE } >= yard.slots
            BuildPlan(ship.repairCost, ship.repairHours, queued)
        }
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        if (free) return Quote.Available(plan.copy(cost = Resources(0, 0, 0)))
        if (!account.balance.covers(plan.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(plan)
    }

    /** Paid crew replacement: 2 Cr/member at controlled friendly yard/base, 3 Cr/member in friendly/neutral field. Blocked in enemy systems. */
    fun crewQuote(world: WorldState, actor: EntityId, shipId: EntityId): Quote<Resources> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (ship.missingCrew <= 0) return Quote.Blocked(Rejection.INVALID)
        val systemController = world.system(fleet.systemId).controllerId
        if (MilitaryRules.isHostileFaction(world, fleet.factionId, systemController)) {
            return Quote.Blocked(Rejection.ORBIT_CONTESTED)
        }
        val atFriendlyBase = systemController == fleet.factionId &&
            (world.shipyards.any { it.systemId == fleet.systemId && it.factionId == fleet.factionId } ||
                world.facilities.any { it.systemId == fleet.systemId && it.kind in setOf(FacilityKind.BASE, FacilityKind.ACADEMY) })
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else ship.crewReplacementCost(atFriendlyBase)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(cost)
    }

    /**
     * Explicit, deterministic cancellation refund rule:
     * - QUEUED (not yet started): 100% refund of reserved resources.
     * - ACTIVE (in progress): 60% of the remaining unbuilt time fraction (exact integer division).
     */
    fun cancelRefund(world: WorldState, actor: EntityId, orderId: EntityId): Quote<Resources> {
        val order = world.orders.singleOrNull { it.id == orderId } ?: return Quote.Blocked(Rejection.INVALID)
        val yard = world.yardsById[order.shipyardId] ?: return Quote.Blocked(Rejection.INVALID)
        if (!world.canCommission(actor, yard) || world.system(yard.systemId).controllerId != yard.factionId) {
            return Quote.Blocked(Rejection.AUTHORITY)
        }
        return Quote.Available(refundAmount(order, world.hour))
    }

    fun refundAmount(order: BuildOrder, hour: Long): Resources {
        if (order.status == OrderStatus.QUEUED) return order.paid
        val total = order.totalHours.coerceAtLeast(1).toLong()
        val remaining = (order.readyHour - hour).coerceIn(0L, total)
        fun share(amount: Long) = (amount * remaining * 60L) / (total * 100L)
        return Resources(share(order.paid.credits), share(order.paid.alloy), share(order.paid.fuel))
    }

    fun trainingRefundAmount(order: TrainingOrder, hour: Long): Resources {
        if (order.status == OrderStatus.QUEUED) return order.paid
        val total = (order.readyHour - order.startHour).coerceAtLeast(1L)
        val remaining = (order.readyHour - hour).coerceIn(0L, total)
        fun share(amount: Long) = (amount * remaining * 60L) / (total * 100L)
        return Resources(share(order.paid.credits), share(order.paid.alloy), share(order.paid.fuel))
    }
}

internal fun Ship.departing(legs: Int): Ship {
    fun wear(value: Int) = (value - legs).coerceAtLeast(0)
    return copy(condition = wear(condition), systems = systems.copy(
        engines = wear(systems.engines), hyperdrive = wear(systems.hyperdrive),
        supply = (systems.supply - legs * profile.supplyPerLeg).coerceAtLeast(0),
    ))
}
