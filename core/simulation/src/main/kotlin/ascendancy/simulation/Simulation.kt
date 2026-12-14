package ascendancy.simulation

import ascendancy.model.*

data class AdvanceResult(val world: WorldState, val crisis: Boolean)

object Simulation {
    val dailyAllocation = Resources(360, 12, 8)

    fun dispatch(world: WorldState, order: Order): OrderResult {
        if (!order.id.value.matches(COMMAND_ID) || order.actor !in world.peopleById) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        val automated = order.id.value.startsWith("cmd.ai-")
        if (automated && (order !is SocietyOrder || order.actor == world.playerId ||
                order.id != WorldScheduler.commandId(world.hour / GalacticCalendar.DAY, order.actor))) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        if (order.id in world.acceptedCommands || order.id in world.dailyNpcCommands) return OrderResult.AlreadyApplied
        if (order is SocietyOrder) {
            val result = SocietyChange(world, order).apply()
            if (result !is OrderResult.Applied) return result
            return OrderResult.Applied(if (automated) {
                result.world.copy(dailyNpcCommands = world.dailyNpcCommands + order.id)
            } else {
                result.world.copy(acceptedCommands = world.acceptedCommands + order.id)
            })
        }
        val change = Change(world)
        when (order) {
            is Reform -> {
                NavalRules.check(world, order)?.let { return OrderResult.Refused(it) }
                change.reform(order)
            }
            is Maintain -> when (val quote = NavalRules.service(world, order)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.maintain(order, quote.value)
            }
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
            is SocietyOrder -> error("Society orders are handled before fleet orders")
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
        val end = Math.addExact(world.hour, hours.toLong())
        while (change.world.hour < end) {
            if (change.step(end) && pauseAtCrisis) return AdvanceResult(change.world, crisis = true)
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
            val participants = world.shipsByFleet[subject].orEmpty().map { it.id }.toSet()
            val report = Dispatch(id("dispatch"), world.hour, kind, subject, system, detail, cause, participants)
            val history = world.dispatches + report
            if (history.size > 768 && kind == DispatchKind.COMMERCE) {
                val removed = history.filter { it.kind == DispatchKind.COMMERCE }.take(128).map { it.id }.toSet()
                world = world.copy(
                    dispatches = history.filterNot { it.id in removed },
                    archivedCommerceReports = world.archivedCommerceReports + removed.size,
                )
            } else world = world.copy(dispatches = history)
        }

        private fun book(delta: Resources, reason: LedgerReason, source: EntityId? = null) {
            val entry = LedgerEntry(id("ledger"), world.account.id, world.hour, delta, reason, source)
            val ledger = world.ledger + entry
            val archiveCount = if (ledger.size > 1024) 128 else 0
            val archived = ledger.take(archiveCount).fold(world.archivedLedger) { total, old -> total + old.change }
            world = world.copy(
                account = world.account.copy(balance = world.account.balance + delta),
                ledger = ledger.drop(archiveCount),
                archivedLedger = archived,
            )
        }

        private fun report(subject: EntityId, fleet: Fleet, cause: EntityId, actor: EntityId, text: String) {
            post(DispatchKind.NAVAL, subject, fleet.systemId, text, cause)
            world = world.recordEvent(EventKind.READINESS, cause, "Flottendienst", text,
                setOf(actor), setOfNotNull(fleet.organizationId), fleet.systemId)
        }

        fun reform(order: Reform) {
            val source = world.fleet(order.source)
            val destination = when (order.kind) {
                ReformKind.CREATE, ReformKind.SPLIT -> source.copy(
                    id = id("fleet"), name = order.name.trim(), tier = FormationTier.FLOTILLA,
                ).also { world = world.copy(fleets = world.fleets + it) }
                ReformKind.RENAME -> source.copy(name = order.name.trim()).also { renamed ->
                    world = world.copy(fleets = world.fleets.map { if (it == source) renamed else it })
                }
                ReformKind.TRANSFER, ReformKind.MERGE -> world.fleet(requireNotNull(order.target))
            }
            if (order.kind == ReformKind.MERGE) {
                world = world.copy(fleets = world.fleets - source, dispatches = world.dispatches.map {
                    if (it.subjectId == source.id) it.copy(subjectId = destination.id, detail = it.detail ?: source.name) else it
                })
            }
            world = world.copy(ships = world.ships.map {
                if (it.id in order.ships) it.copy(fleetId = destination.id) else it
            })
            val text = "${order.kind.label} · ${source.name} → ${destination.name} · ${order.ships.size} Schiffe"
            report(destination.id, destination, order.id, order.actor, text)
            for (ship in world.ships.filter { it.id in order.ships }) {
                post(DispatchKind.NAVAL, ship.id, destination.systemId, "${ship.name} · $text", order.id)
            }
        }

        fun maintain(order: Maintain, plan: BuildPlan) {
            val ship = world.ships.single { it.id == order.ship }
            val action = if (order.yard == null) {
                world = world.copy(ships = world.ships.map {
                    if (it == ship) it.copy(systems = it.systems.copy(supply = 100)) else it
                })
                LedgerReason.RESUPPLY
            } else {
                val job = BuildOrder(id("order"), order.yard, ship.hullId, plan.cost, world.hour, world.hour + plan.hours, ship.id)
                world = world.copy(orders = world.orders + job)
                LedgerReason.REPAIR
            }
            book(Resources(0, 0, 0) - plan.cost, action, order.id)
            val text = if (order.yard == null) "Vorräte ergänzt" else "Reparatur beauftragt"
            report(ship.id, world.fleet(ship.fleetId), order.id, order.actor, "${ship.name} · $text")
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
            world = world.copy(ships = world.ships.map {
                if (it.fleetId == moving.id) it.departing(plan.legs.size - 1) else it
            })
            book(Resources(0, 0, -plan.fuel), LedgerReason.DEPARTURE, order.id)
            post(DispatchKind.DEPARTURE, moving.id, plan.legs.last(), cause = order.id)
            world = world.recordEvent(
                EventKind.FLEET_MOVEMENT, order.id, "Flugbefehl", "${moving.name} verlässt ${world.system(fleet.systemId).name}",
                setOf(order.actor), setOfNotNull(fleet.organizationId), plan.legs.last(),
            )
        }

        fun enqueue(order: Order.Commission, plan: BuildPlan) {
            val job = BuildOrder(id("order"), order.shipyard, order.hull, plan.cost, world.hour, world.hour + plan.hours)
            world = world.copy(orders = world.orders + job)
            book(Resources(0, 0, 0) - plan.cost, LedgerReason.COMMISSION, order.id)
            val yard = world.yardsById.getValue(order.shipyard)
            post(DispatchKind.ORDER, order.hull, yard.systemId, world.hull(order.hull).name, order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, yard.name, "Bauauftrag: ${world.hull(order.hull).name}",
                setOf(order.actor), setOfNotNull(yard.organizationId), yard.systemId,
            )
        }

        fun step(end: Long): Boolean {
            val nextDay = (world.hour / GalacticCalendar.DAY + 1) * GalacticCalendar.DAY
            var next = minOf(end, nextDay)
            if (world.corridor.status == CorridorStatus.WATCH) next = minOf(next, world.corridor.disruptionHour)
            world.fleets.forEach { fleet -> fleet.voyage?.let { next = minOf(next, it.arrivalHour) } }
            world.orders.forEach { next = minOf(next, it.readyHour) }
            world.appointments.forEach { it.endsHour?.let { hour -> next = minOf(next, hour) } }
            world.delegations.forEach { next = minOf(next, it.endsHour) }
            world.contracts.forEach { next = minOf(next, it.endsHour) }
            for (person in world.people) {
                val born = person.birthHour ?: continue
                if (!person.important) continue
                val elapsed = world.hour - born
                val birthday = world.hour + GalacticCalendar.YEAR - Math.floorMod(elapsed, GalacticCalendar.YEAR)
                next = minOf(next, birthday)
            }
            val previousHour = world.hour
            world = world.copy(hour = next)
            val hour = world.hour
            if (hour % 24 == 0L) book(dailyAllocation, LedgerReason.DAILY_ALLOCATION)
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
                    val commanders = world.shipsByFleet[fleet.id].orEmpty().mapNotNull { it.commanderId }.toSet()
                    // A captain's station follows the commanded ship after arrival.
                    world = world.copy(people = world.people.map {
                        if (it.id in commanders) it.copy(locationId = destination) else it
                    })
                    world = world.recordEvent(
                        EventKind.FLEET_MOVEMENT, voyage.id, "Ankunft", "${fleet.name} erreicht ${world.system(destination).name}",
                        commanders, setOfNotNull(fleet.organizationId), destination,
                    )
                }
            }
            for (order in world.orders) {
                if (order.readyHour <= hour) finish(order)
            }
            secureCorridor()
            if (hour % 168 == 0L) publishTrade()
            world = WorldScheduler.expire(world)
            world = WorldScheduler.birthdays(world, previousHour)
            if (hour % GalacticCalendar.DAY == 0L) {
                world = WorldScheduler.day(world.copy(dailyNpcCommands = emptySet()))
            }
            return crisis && world.corridor.status == CorridorStatus.DISRUPTED
        }

        private fun disrupt() {
            val operation = world.corridor
            world = world.copy(corridor = operation.copy(status = CorridorStatus.DISRUPTED))
            val cost = Resources(0, 0, -minOf(20L, world.account.balance.fuel))
            book(cost, LedgerReason.DISRUPTION, operation.id)
            post(DispatchKind.DISRUPTION, operation.id, operation.systemId, (-cost.fuel).toString(), operation.id)
            world = world.recordEvent(
                EventKind.CRISIS, operation.id, "Störsignale", "Der Vulpter-Korridor ist unterbrochen", systemId = operation.systemId,
            )
        }

        private fun secureCorridor() {
            val operation = world.corridor
            if (operation.status != CorridorStatus.DISRUPTED) return
            val escort = world.fleets.firstOrNull {
                it.factionId == world.account.factionId && it.systemId == operation.systemId &&
                    it.voyage == null && world.shipsByFleet[it.id].orEmpty().isNotEmpty()
            } ?: return
            world = world.copy(corridor = operation.copy(status = CorridorStatus.SECURED))
            book(Resources(900, 0, 24), LedgerReason.RELIEF, operation.id)
            post(DispatchKind.RELIEF, escort.id, operation.systemId, cause = operation.id)
            world = world.recordEvent(
                EventKind.CRISIS, operation.id, "Geleitschutz", "${escort.name} sichert den Vulpter-Korridor",
                organizations = setOfNotNull(escort.organizationId), systemId = operation.systemId,
            )
        }

        private fun finish(order: BuildOrder) {
            val yard = world.yardsById.getValue(order.shipyardId)
            if (order.repairOf != null) {
                val ship = world.ships.single { it.id == order.repairOf }
                val systems = ShipSystems.initial(ship.hullId, 100).copy(crew = ship.systems.crew, supply = ship.systems.supply)
                world = world.copy(orders = world.orders - order, ships = world.ships.map {
                    if (it == ship) ship.copy(condition = 100, systems = systems) else it
                })
                report(ship.id, world.fleet(ship.fleetId), order.id, yard.supervisorId, "${ship.name} · Reparatur abgeschlossen")
                return
            }
            val hull = world.hull(order.hullId)
            val fleet = world.fleets.firstOrNull {
                it.organizationId == yard.organizationId && it.factionId == yard.factionId &&
                    it.systemId == yard.systemId && it.voyage == null
            } ?: Fleet(
                id("fleet"), "Werftreserve ${world.system(yard.systemId).name}", yard.factionId, yard.systemId,
                organizationId = yard.organizationId, tier = FormationTier.RESERVE,
            ).also {
                world = world.copy(fleets = world.fleets + it)
            }
            val serial = world.nextId
            val ship = Ship(id("ship"), "RS ${hull.name} $serial", hull.id, fleet.id, null, 100, world.hour)
            world = world.copy(ships = world.ships + ship, orders = world.orders - order)
            post(DispatchKind.COMMISSIONED, ship.id, yard.systemId, cause = order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, yard.name, "${ship.name} in Dienst gestellt",
                setOf(yard.supervisorId), setOfNotNull(yard.organizationId), yard.systemId,
            )
        }

        private fun publishTrade() {
            if (world.systems.isEmpty()) return
            val week = world.hour / 168
            val offset = Math.floorMod(world.seed xor (week * -7046029254386353131L), world.systems.size.toLong())
            val system = world.systems[offset.toInt()]
            val amount = 120L + offset * 15L
            book(Resources(amount, 0, 0), LedgerReason.DAILY_ALLOCATION, system.id)
            post(DispatchKind.COMMERCE, system.id, system.id, amount.toString())
        }
    }
}
