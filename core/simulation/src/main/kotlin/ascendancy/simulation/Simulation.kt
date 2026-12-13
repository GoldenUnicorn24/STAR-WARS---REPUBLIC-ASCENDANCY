package ascendancy.simulation

import ascendancy.model.*

data class AdvanceResult(val world: WorldState, val crisis: Boolean)

object Simulation {
    fun dispatch(world: WorldState, order: Order): OrderResult {
        if (!order.id.value.matches(COMMAND_ID)) return OrderResult.Refused(Rejection.INVALID)
        if (order.id in world.acceptedCommands) return OrderResult.AlreadyApplied
        val change = Change(world)
        when (order) {
            is Order.Move -> when (val quote = Rules.flight(
                world, order.actor, order.fleet, order.destination, order.ship,
            )) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> {
                    if (order.expectedPlan != null && order.expectedPlan != quote.value) {
                        return OrderResult.Refused(Rejection.INVALID)
                    }
                    change.depart(order, quote.value)
                }
            }
            is Order.Commission -> when (val quote = Rules.commission(world, order.actor, order.shipyard, order.hull)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.enqueue(order, quote.value)
            }
        }
        return OrderResult.Applied(change.world.copy(acceptedCommands = world.acceptedCommands + order.id))
    }

    fun advance(world: WorldState, hours: Int, pauseAtCrisis: Boolean = true): AdvanceResult {
        require(hours in 0..100)
        val change = Change(world)
        repeat(hours) {
            if (change.tick() && pauseAtCrisis) return AdvanceResult(change.world, crisis = true)
        }
        return AdvanceResult(change.world, crisis = false)
    }

    private val COMMAND_ID = Regex("cmd\\.[a-zA-Z0-9-]{1,64}")

    private class Change(initial: WorldState) {
        var world = initial
            private set

        private fun id(kind: String): EntityId {
            val sequence = world.nextId
            world = world.copy(nextId = sequence + 1)
            return EntityId("$kind.run.$sequence")
        }

        private fun post(kind: DispatchKind, subject: EntityId, system: EntityId? = null, detail: String? = null, cause: EntityId? = null) {
            val report = Dispatch(id("dispatch"), world.hour, kind, subject, system, detail, cause)
            world = world.copy(dispatches = world.dispatches + report)
        }

        private fun book(delta: Resources, reason: LedgerReason, source: EntityId? = null) {
            val entry = LedgerEntry(id("ledger"), world.account.id, world.hour, delta, reason, source)
            world = world.copy(
                account = world.account.copy(balance = world.account.balance + delta),
                ledger = world.ledger + entry,
            )
        }

        fun depart(order: Order.Move, plan: FlightPlan) {
            val fleet = world.fleet(order.fleet)
            val split = order.ship?.let { selected ->
                world.ships.find { it.id == selected }?.takeIf {
                    world.ships.count { ship -> ship.fleetId == fleet.id } > 1
                }
            }
            val voyage = Voyage(id("voyage"), plan.legs, world.hour, world.hour + plan.hours)
            val moving = if (split == null) {
                fleet.copy(voyage = voyage)
            } else {
                fleet.copy(id = id("fleet"), name = "Detachement ${split.name}", voyage = voyage)
            }
            world = if (split == null) {
                world.copy(fleets = world.fleets.map { if (it.id == moving.id) moving else it })
            } else {
                world.copy(
                    fleets = world.fleets + moving,
                    ships = world.ships.map { if (it.id == split.id) it.copy(fleetId = moving.id) else it },
                )
            }
            book(Resources(0, 0, -plan.fuel), LedgerReason.DEPARTURE, order.id)
            post(DispatchKind.DEPARTURE, moving.id, plan.legs.last(), cause = order.id)
        }

        fun enqueue(order: Order.Commission, plan: BuildPlan) {
            val job = BuildOrder(id("order"), order.shipyard, order.hull, plan.cost, world.hour, world.hour + plan.hours)
            world = world.copy(orders = world.orders + job)
            book(Resources(0, 0, 0) - plan.cost, LedgerReason.COMMISSION, order.id)
            post(DispatchKind.ORDER, order.hull, detail = world.hull(order.hull).name, cause = order.id)
        }

        fun tick(): Boolean {
            world = world.copy(hour = world.hour + 1)
            val hour = world.hour
            if (hour % 24 == 0L) book(Resources(360, 12, 8), LedgerReason.DAILY_ALLOCATION)
            val crisis = world.corridor.status == CorridorStatus.WATCH && hour >= world.corridor.disruptionHour
            if (crisis) disrupt()
            for (fleet in world.fleets) {
                val voyage = fleet.voyage ?: continue
                if (voyage.arrivalHour <= hour) {
                    val destination = voyage.legs.last()
                    world = world.copy(fleets = world.fleets.map {
                        if (it.id == fleet.id) it.copy(systemId = destination, voyage = null) else it
                    })
                    post(DispatchKind.ARRIVAL, fleet.id, destination, cause = voyage.id)
                }
            }
            for (order in world.orders) {
                if (order.readyHour <= hour) finish(order)
            }
            secureCorridor()
            if (hour % 168 == 0L) publishTrade()
            return crisis && world.corridor.status == CorridorStatus.DISRUPTED
        }

        private fun disrupt() {
            val operation = world.corridor
            world = world.copy(corridor = operation.copy(status = CorridorStatus.DISRUPTED))
            val cost = Resources(0, 0, -minOf(20L, world.account.balance.fuel))
            book(cost, LedgerReason.DISRUPTION, operation.id)
            post(DispatchKind.DISRUPTION, operation.id, operation.systemId, (-cost.fuel).toString(), operation.id)
        }

        private fun secureCorridor() {
            val operation = world.corridor
            if (operation.status != CorridorStatus.DISRUPTED) return
            val escort = world.fleets.firstOrNull {
                it.factionId == world.account.factionId && it.systemId == operation.systemId && it.voyage == null
            } ?: return
            world = world.copy(corridor = operation.copy(status = CorridorStatus.SECURED))
            book(Resources(900, 0, 24), LedgerReason.RELIEF, operation.id)
            post(DispatchKind.RELIEF, escort.id, operation.systemId, cause = operation.id)
        }

        private fun finish(order: BuildOrder) {
            val yard = world.shipyards.first { it.id == order.shipyardId }
            val hull = world.hull(order.hullId)
            val fleet = world.fleets.firstOrNull {
                it.factionId == yard.factionId && it.systemId == yard.systemId && it.voyage == null
            } ?: Fleet(id("fleet"), "Werftreserve Kuat", yard.factionId, yard.systemId).also {
                world = world.copy(fleets = world.fleets + it)
            }
            val serial = world.nextId
            val ship = Ship(id("ship"), "RS ${hull.name} $serial", hull.id, fleet.id, null, 100, world.hour)
            world = world.copy(ships = world.ships + ship, orders = world.orders - order)
            post(DispatchKind.COMMISSIONED, ship.id, yard.systemId, cause = order.id)
        }

        private fun publishTrade() {
            val week = world.hour / 168
            val offset = Math.floorMod(world.seed xor (week * -7046029254386353131L), world.systems.size.toLong())
            val system = world.systems[offset.toInt()]
            val amount = 120L + offset * 15L
            book(Resources(amount, 0, 0), LedgerReason.DAILY_ALLOCATION, system.id)
            post(DispatchKind.COMMERCE, system.id, system.id, amount.toString())
        }
    }
}
