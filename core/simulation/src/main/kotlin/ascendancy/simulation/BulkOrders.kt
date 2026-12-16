package ascendancy.simulation

import ascendancy.model.*

enum class Care(val label: String) { REPAIR("Reparieren"), SUPPLY("Versorgen"), CREW("Besatzung ergänzen") }

/**
 * Several orders of one kind with one confirmation. Every part is checked by the rule of the single order, on the state the parts before it left.
 * Either all parts are carried out or none, and the same order never counts twice.
 */
sealed interface BulkOrder : Order {
    data class Maintenance(override val id: EntityId, override val actor: EntityId, val ships: Set<EntityId>, val care: Care) : BulkOrder
    data class Refit(override val id: EntityId, override val actor: EntityId, val formations: Set<EntityId>) : BulkOrder
    data class Ships(override val id: EntityId, override val actor: EntityId, val yard: EntityId, val hull: EntityId, val count: Int) : BulkOrder
    data class Squadrons(override val id: EntityId, override val actor: EntityId, val yard: EntityId, val craft: EntityId, val count: Int) : BulkOrder
    data class Troops(override val id: EntityId, override val actor: EntityId, val facility: EntityId, val unit: EntityId, val formation: EntityId, val count: Int) : BulkOrder
}

/** What one confirmation would do. [finish] is the hour at which the last part is done, if nothing else is put in front of it. */
data class BulkPlan(val parts: Int, val cost: Resources, val rest: Resources, val started: Int, val queued: Int, val firstReady: Long?, val finish: Long?)

object BulkRules {
    const val MOST = 12

    fun parts(world: WorldState, order: BulkOrder): List<Order>? {
        fun id(index: Int) = EntityId("${order.id.value.take(62)}-$index")
        return when (order) {
            is BulkOrder.Maintenance -> order.ships.sortedBy { it.value }.mapIndexed { i, id ->
                val ship = world.ships.find { it.id == id } ?: return null
                when (order.care) {
                    Care.CREW -> Order.ReplenishCrew(id(i), order.actor, id)
                    Care.SUPPLY -> Maintain(id(i), order.actor, id)
                    Care.REPAIR -> {
                        val fleet = world.fleet(ship.fleetId)
                        val yard = world.shipyards.firstOrNull { it.systemId == fleet.systemId && it.factionId == fleet.factionId } ?: return null
                        Maintain(id(i), order.actor, id, yard.id)
                    }
                }
            }
            is BulkOrder.Refit -> order.formations.sortedBy { it.value }.mapIndexed { i, unit -> MilitaryOrder.RefitFormation(id(i), order.actor, unit) }
            is BulkOrder.Ships -> List(order.count) { Order.Commission(id(it), order.actor, order.yard, order.hull) }
            is BulkOrder.Squadrons -> List(order.count) { MilitaryOrder.BuildSquadron(id(it), order.actor, order.yard, order.craft) }
            is BulkOrder.Troops -> List(order.count) { MilitaryOrder.TrainGroundUnit(id(it), order.actor, order.facility, order.unit, order.formation) }
        }
    }

    private fun size(order: BulkOrder) = when (order) {
        is BulkOrder.Maintenance -> order.ships.size
        is BulkOrder.Refit -> order.formations.size
        is BulkOrder.Ships -> order.count
        is BulkOrder.Squadrons -> order.count
        is BulkOrder.Troops -> order.count
    }

    /** A mandate limits one decision. Twenty small orders in one confirmation are still one decision. */
    private fun overLimit(world: WorldState, order: BulkOrder, cost: Resources): Boolean {
        val limit = when (order) {
            is BulkOrder.Maintenance, is BulkOrder.Refit -> return false
            is BulkOrder.Ships -> world.yardsById[order.yard]?.let { world.orderLimit(order.actor, Permission.COMMISSION_SHIP, it.organizationId, it.id) }
            is BulkOrder.Squadrons -> world.yardsById[order.yard]?.let { world.orderLimit(order.actor, Permission.COMMISSION_SHIP, it.organizationId, it.id) }
            is BulkOrder.Troops -> world.facilitiesById[order.facility]?.let { world.orderLimit(order.actor, Permission.TRAIN_TROOPS, it.organizationId, it.id) }
        }
        return limit != null && cost.credits > limit
    }

    private fun balance(world: WorldState, order: BulkOrder): Resources = when (order) {
        is BulkOrder.Maintenance -> order.ships.firstOrNull()?.let { id -> world.ships.find { it.id == id } }?.let { world.accountForFaction(world.fleet(it.fleetId).factionId) }
        is BulkOrder.Refit -> order.formations.firstOrNull()?.let { id -> world.formationsById[id] }?.let { world.accountForFaction(it.factionId) }
        is BulkOrder.Ships -> world.yardsById[order.yard]?.let { world.accountForFaction(it.factionId) }
        is BulkOrder.Squadrons -> world.yardsById[order.yard]?.let { world.accountForFaction(it.factionId) }
        is BulkOrder.Troops -> world.facilitiesById[order.facility]?.let { f -> world.formationsById[order.formation]?.let { world.accountForFaction(it.factionId) } }
    }?.balance ?: Resources(0, 0, 0)

    internal fun apply(world: WorldState, order: BulkOrder): OrderResult {
        if (size(order) !in 1..if (order is BulkOrder.Maintenance || order is BulkOrder.Refit) 100 else MOST) return OrderResult.Refused(Rejection.INVALID)
        val parts = parts(world, order) ?: return OrderResult.Refused(Rejection.INVALID)
        var state = world
        for (part in parts) state = when (val result = Simulation.dispatch(state, part)) {
            is OrderResult.Applied -> result.world
            is OrderResult.Refused -> return result
            OrderResult.AlreadyApplied -> return OrderResult.Refused(Rejection.INVALID)
        }
        if (overLimit(world, order, balance(world, order) - balance(state, order))) return OrderResult.Refused(Rejection.MANDATE_LIMIT)
        return OrderResult.Applied(state.copy(acceptedCommands = world.acceptedCommands + order.id))
    }

    /** Runs the same rules on a copy. Nothing in the campaign changes. */
    fun preview(world: WorldState, order: BulkOrder): Quote<BulkPlan> = when (val result = Simulation.dispatch(world, order)) {
        is OrderResult.Refused -> Quote.Blocked(result.reason)
        OrderResult.AlreadyApplied -> Quote.Blocked(Rejection.INVALID)
        is OrderResult.Applied -> {
            val after = result.world
            val old = world.orders.map { it.id }.toSet() + world.trainingOrders.map { it.id }
            val builds = after.orders.filter { it.id !in old }
            val trainings = after.trainingOrders.filter { it.id !in old }
            val ready = builds.groupBy { it.shipyardId }.flatMap { (yard, list) ->
                schedule(world.hour, after.yardsById.getValue(yard).slots, after.orders.filter { it.shipyardId == yard }.map { Job(it.id, it.status == OrderStatus.ACTIVE, it.readyHour, it.totalHours, it.priority) }).filterKeys { id -> list.any { it.id == id } }.values
            } + trainings.groupBy { it.facilityId }.flatMap { (site, list) ->
                schedule(world.hour, after.facilitiesById.getValue(site).slots, after.trainingOrders.filter { it.facilityId == site }.map { Job(it.id, it.status == OrderStatus.ACTIVE, it.readyHour, (it.readyHour - it.startHour).toInt(), 0) }).filterKeys { id -> list.any { it.id == id } }.values
            }
            Quote.Available(BulkPlan(size(order), balance(world, order) - balance(after, order), balance(after, order),
                builds.count { it.status == OrderStatus.ACTIVE } + trainings.count { it.status == OrderStatus.ACTIVE },
                builds.count { it.status == OrderStatus.QUEUED } + trainings.count { it.status == OrderStatus.QUEUED }, ready.minOrNull(), ready.maxOrNull()))
        }
    }

    private class Job(val id: EntityId, val active: Boolean, val ready: Long, val hours: Int, val priority: Int)

    /** When each job is done if the queue is worked off in its present order. */
    private fun schedule(now: Long, slots: Int, jobs: List<Job>): Map<EntityId, Long> {
        val done = LinkedHashMap<EntityId, Long>()
        val busy = jobs.filter { it.active }.map { done[it.id] = it.ready; it.ready }.toMutableList()
        for (job in jobs.filter { !it.active }.sortedByDescending { it.priority }) {
            val start = if (busy.size < slots) now else busy.min().also { busy.remove(it) }
            val end = maxOf(start, now) + job.hours
            done[job.id] = end
            busy += end
        }
        return done
    }

    /**
     * The ships out of [wanted] that one order can really serve, the worst first. A yard has a limited queue and the account a limit,
     * so six damaged ships must not block each other. The others are named and can follow later.
     */
    fun fitting(world: WorldState, wanted: Collection<Ship>, care: Care): List<Ship> {
        fun order(ships: List<Ship>) = BulkOrder.Maintenance(EntityId("cmd.preview"), world.playerId, ships.map { it.id }.toSet(), care)
        if (wanted.isEmpty() || preview(world, order(wanted.toList())) is Quote.Available) return wanted.toList()
        val chosen = mutableListOf<Ship>()
        for (ship in wanted.sortedWith(compareByDescending<Ship> { when (care) { Care.REPAIR -> it.damage; Care.SUPPLY -> 100 - it.systems.supply; Care.CREW -> it.missingCrew } }.thenBy { it.id.value }))
            if (preview(world, order(chosen + ship)) is Quote.Available) chosen += ship
        return chosen
    }

    /** How many more of the same kind would go through right now, at most [MOST]. */
    fun most(world: WorldState, order: (Int) -> BulkOrder): Int = (1..MOST).takeWhile { preview(world, order(it)) is Quote.Available }.size
}
