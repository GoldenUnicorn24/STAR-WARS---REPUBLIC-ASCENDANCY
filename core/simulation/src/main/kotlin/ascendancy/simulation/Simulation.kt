package ascendancy.simulation

import ascendancy.model.*
import ascendancy.simulation.recordEvent as chronicled

data class AdvanceResult(val world: WorldState, val crisis: Boolean)

/** The player's service account is the only one with a full ledger. Old entries are folded into one sum. */
internal fun WorldState.booked(delta: Resources, reason: LedgerReason, source: EntityId?): WorldState {
    val entries = ledger + LedgerEntry(EntityId("ledger.run.$nextId"), account.id, hour, delta, reason, source)
    val archive = if (entries.size > 1024) 128 else 0
    return copy(nextId = nextId + 1, account = account.copy(balance = account.balance + delta), ledger = entries.drop(archive),
        archivedLedger = entries.take(archive).fold(archivedLedger) { total, old -> total + old.change })
}

/**
 * A repair ends when the ship is no longer at its yard: driven out with its fleet, or lost. What has not been worked off is paid back, and the
 * next order takes the place. Until 0.8.0 such an order stayed behind and the campaign could not be saved any more.
 */
internal fun WorldState.withoutStrandedRepairs(): WorldState {
    val gone = orders.filter { o -> o.repairOf != null && ships.firstOrNull { it.id == o.repairOf }.let { ship -> ship == null || fleet(ship.fleetId).let { it.voyage != null || it.systemId != yardsById[o.shipyardId]?.systemId } } }
    if (gone.isEmpty()) return this
    var w = copy(orders = orders - gone.toSet())
    for (order in gone) {
        val amount = NavalRules.refundAmount(order, hour); val side = yardsById[order.shipyardId]?.factionId
        val command = w.commands.firstOrNull { it.accountId == order.accountId }?.accountId
        w = when {
            command != null -> w.copy(accounts = w.accounts.map { if (it.id == command) it.copy(balance = it.balance + amount) else it })
            side == w.account.factionId -> w.booked(amount, LedgerReason.REFUND, order.id)
            else -> w.accountForFaction(side ?: continue)?.let { target -> w.copy(accounts = w.accounts.map { if (it.id == target.id) it.copy(balance = it.balance + amount) else it }) } ?: w
        }
        val yard = w.yardsById[order.shipyardId] ?: continue
        val next = w.queuedOrdersAt(yard.id).take((yard.slots - w.activeOrdersAt(yard.id).size).coerceAtLeast(0)).map { it.id }.toSet()
        if (next.isNotEmpty()) w = w.copy(orders = w.orders.map { if (it.id in next) it.copy(status = OrderStatus.ACTIVE, startHour = w.hour, readyHour = w.hour + it.totalHours) else it })
    }
    return w
}

/** An older campaign may change to the build-up rules once, openly and with an entry in the ledger. */
object BuildupRules {
    /** The difference between the two starting grants, so nobody is better off than with a new campaign. */
    fun transfer(world: WorldState) = world.playerFaction.allegiance.let { Finance.start(Funding.BUILDUP, it) - Finance.start(Funding.STANDARD, it) }

    fun check(world: WorldState, actor: EntityId): Rejection? = when {
        actor != world.playerId || world.responsibilities(actor).none { it.military } -> Rejection.AUTHORITY
        world.rules.funding == Funding.BUILDUP || Finance.BUILDUP_GRANT in world.grants -> Rejection.ALREADY_EXISTS
        world.rules.unlimitedResources -> Rejection.INVALID
        else -> null
    }
}

object Simulation {
    fun dispatch(world: WorldState, order: Order): OrderResult = when (val result = execute(world, order)) {
        is OrderResult.Applied -> FirstSteps.observe(GuideDesk.observe(Archive.anchor(result.world))).let { if (it === result.world) result else OrderResult.Applied(it) }
        else -> result
    }

    private fun execute(world: WorldState, order: Order): OrderResult {
        if (!order.id.value.matches(COMMAND_ID) || order.actor !in world.peopleById) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        val automated = order.id.value.startsWith("cmd.ai-")
        if (automated && (order.actor == world.playerId ||
                (if (world.payer == null) order.id != WorldScheduler.commandId(world.hour / GalacticCalendar.DAY, order.actor)
                    else (1..WarDesk.ORDERS).none { order.id == WarDesk.orderId(world.hour / GalacticCalendar.DAY, order.actor, it) }))
        ) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        if (order.id in world.acceptedCommands || order.id in world.dailyNpcCommands || order.id in world.commandOrders) return OrderResult.AlreadyApplied
        if (order is SocietyOrder) {
            val result = SocietyChange(world, order).apply()
            if (result !is OrderResult.Applied) return result
            return OrderResult.Applied(if (automated) {
                result.world.copy(dailyNpcCommands = world.dailyNpcCommands + order.id)
            } else {
                result.world.copy(acceptedCommands = world.acceptedCommands + order.id)
            })
        }
        // While a battle is led in person, it owns the clock and its ships. Only the battle itself goes on.
        if (world.ground != null && order !is GroundOrder) return OrderResult.Refused(Rejection.IN_BATTLE)
        if (world.tactical != null && order !is TacticalOrder) return OrderResult.Refused(Rejection.IN_BATTLE)
        if (order is BulkOrder) return BulkRules.apply(world, order)
        if (order is OperationOrder) return when (val result = OperationDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is MilitaryCommandOrder) return when (val result = MilitaryCommandDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is CompanionCommand) return when (val result = LivingCompanionsDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is ServiceOrder) return when (val result = ServiceDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is StaffOrder) return when (val result = StaffDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is AffairOrder) return when (val result = AffairDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is RouteOrder) return when (val result = RouteDesk.handle(world, order as RouteOrder.TurnBack)) {
            is OrderResult.Applied -> OrderResult.Applied(result.world.copy(acceptedCommands = world.acceptedCommands + order.id))
            else -> result
        }
        if (order is SuccessionOrder) return when (val result = SuccessionDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(result.world.copy(acceptedCommands = world.acceptedCommands + order.id))
            else -> result
        }
        if (order is TaleOrder) return when (val result = TaleDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is HomeOrder) return when (val result = HomeDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(result.world.copy(acceptedCommands = world.acceptedCommands + order.id))
            else -> result
        }
        if (order is LegacyOrder) return when (val result = LegacyDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        if (order is CouncilOrder) return when (val result = CouncilDesk.handle(world, order)) {
            is OrderResult.Applied -> OrderResult.Applied(DutyDesk.observe(result.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
            else -> result
        }
        val change = Change(world)
        when (order) {
            is BulkOrder, is OperationOrder, is MilitaryCommandOrder, is CompanionCommand, is ServiceOrder, is StaffOrder, is AffairOrder, is CouncilOrder, is TaleOrder, is SuccessionOrder, is RouteOrder, is HomeOrder, is LegacyOrder -> error("Handled before Change")
            is TacticalOrder.Begin -> change.beginBattle(order)?.let { return OrderResult.Refused(it) }
            is TacticalOrder.Resolve -> {
                change.beginBattle(TacticalOrder.Begin(order.id, order.actor, order.battleId), staff = true)?.let { return OrderResult.Refused(it) }
                val hours = change.leadByStaff(TacticalOrder.Conclude(order.id, order.actor, order.battleId)) ?: return OrderResult.Refused(Rejection.INVALID)
                val later = advance(change.world, hours, pauseAtCrisis = false).world
                return OrderResult.Applied(DutyDesk.observe(later.copy(acceptedCommands = world.acceptedCommands + order.id)))
            }
            is TacticalOrder.Conclude -> {
                val hours = change.concludeBattle(order) ?: return OrderResult.Refused(Rejection.INVALID)
                val later = advance(change.world, hours, pauseAtCrisis = false).world
                return OrderResult.Applied(later.copy(acceptedCommands = world.acceptedCommands + order.id))
            }
            is GroundOrder.Begin -> change.beginGround(order)?.let { return OrderResult.Refused(it) }
            is GroundOrder.Conclude -> {
                val hours = change.concludeGround(order) ?: return OrderResult.Refused(Rejection.INVALID)
                val later = advance(change.world, hours, pauseAtCrisis = false).world
                return OrderResult.Applied(DutyDesk.observe(later.copy(acceptedCommands = world.acceptedCommands + order.id)))
            }
            is Reform -> {
                NavalRules.check(world, order)?.let { return OrderResult.Refused(it) }
                change.reform(order)
            }
            is Maintain -> when (val quote = NavalRules.service(world, order)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.maintain(order, quote.value)
            }
            is EmergencyCommand.StartRepair -> when (val quote = EmergencyRepairDesk.quoteRepair(world, order.actor, order.shipId, order.kind, order.helperShipId)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.startEmergencyOrder(order.id, order.actor, order.shipId, quote.value)
            }
            is EmergencyCommand.StartTow -> when (val quote = EmergencyRepairDesk.quoteTowSalvage(world, order.actor, order.shipId, order.helperShipId, order.targetSystemId)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.startEmergencyOrder(order.id, order.actor, order.shipId, quote.value)
            }
            is EmergencyCommand.StartEvacuateAndScrap -> when (val quote = EmergencyRepairDesk.quoteEvacuateAndScrap(world, order.actor, order.shipId)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.startEmergencyOrder(order.id, order.actor, order.shipId, quote.value)
            }
            is EmergencyCommand.SplitBlocked -> when (val quote = EmergencyRepairDesk.quoteSplitBlocked(world, order.actor, order.fleetId, order.name)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.splitBlocked(order, quote.value)
            }
            is EmergencyCommand.ConfigureAutoRepair -> return EmergencyRepairDesk.configureAutoRepair(world, order)
            is EmergencyCommand.CancelOrder -> when (val quote = EmergencyRepairDesk.quoteCancel(world, order.actor, order.orderId)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.cancelEmergencyOrder(order, quote.value)
            }
            is Order.ReplenishCrew -> when (val quote = NavalRules.crewQuote(world, order.actor, order.ship)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.replenishCrew(order, quote.value)
            }
            is Order.CancelBuild -> when (val quote = NavalRules.cancelRefund(world, order.actor, order.orderId)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.cancelBuild(order, quote.value)
            }
            is Order.PrioritizeBuild -> {
                val existing = world.orders.singleOrNull { it.id == order.orderId }
                    ?: return OrderResult.Refused(Rejection.INVALID)
                val yard = world.yardsById[existing.shipyardId] ?: return OrderResult.Refused(Rejection.INVALID)
                if (!world.canCommission(order.actor, yard) || world.system(yard.systemId).controllerId != yard.factionId) {
                    return OrderResult.Refused(Rejection.AUTHORITY)
                }
                if (existing.status != OrderStatus.QUEUED) return OrderResult.Refused(Rejection.INVALID)
                change.prioritizeBuild(order, existing)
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
            is Order.SetSupply -> {
                val fleet = world.fleetsById[order.fleet] ?: return OrderResult.Refused(Rejection.INVALID)
                if (!world.canCommand(order.actor, fleet)) return OrderResult.Refused(Rejection.AUTHORITY)
                if (fleet.autoSupply == order.automatic) return OrderResult.Refused(Rejection.INVALID)
                change.setSupply(order)
            }
            is Order.Commission -> when (val quote = Rules.commission(world, order.actor, order.shipyard, order.hull)) {
                is Quote.Blocked -> return OrderResult.Refused(quote.reason)
                is Quote.Available -> change.enqueue(order, quote.value)
            }
            is MilitaryOrder -> {
                val rejection = change.applyMilitary(order)
                if (rejection != null) return OrderResult.Refused(rejection)
            }
            is Order.AdoptBuildup -> {
                BuildupRules.check(world, order.actor)?.let { return OrderResult.Refused(it) }
                change.adoptBuildup(order)
            }
            is SocietyOrder -> error("Society orders are handled before fleet orders")
        }
        // Someone else of the same faction must not quietly spend what the player was granted.
        if (automated && Finance.guarded(world) && !change.world.account.balance.covers(world.account.balance)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (automated && world.payer != null) return OrderResult.Applied(change.world.copy(commandOrders = world.commandOrders + order.id))
        if (automated) return OrderResult.Applied(change.world.copy(dailyNpcCommands = world.dailyNpcCommands + order.id))
        // A supply order or an embarkation can complete a stage of the running assignment at once.
        return OrderResult.Applied(DutyDesk.observe(change.world.copy(acceptedCommands = world.acceptedCommands + order.id)))
    }

    fun advance(world: WorldState, hours: Int, pauseAtCrisis: Boolean = true): AdvanceResult {
        require(hours in 0..100)
        if (world.tactical != null || world.ground != null) return AdvanceResult(world, crisis = false)
        val change = Change(world)
        val end = Math.addExact(world.hour, hours.toLong())
        while (change.world.hour < end) {
            if (change.step(end) && pauseAtCrisis) return AdvanceResult(FirstSteps.observe(GuideDesk.observe(Archive.anchor(change.world))), crisis = true)
        }
        return AdvanceResult(FirstSteps.observe(GuideDesk.observe(Archive.anchor(change.world))), crisis = false)
    }

    /** Runs to a fixed hour, see [TimeTargets]. Always stops where the player is needed, whatever the setting of the running clock says. */
    fun advanceTo(world: WorldState, hour: Long): AdvanceResult {
        var result = AdvanceResult(world, crisis = false)
        while (result.world.hour < hour && !result.crisis) {
            val next = advance(result.world, minOf(100, hour - result.world.hour).toInt(), pauseAtCrisis = true)
            if (next.world.hour == result.world.hour) return result
            result = next
        }
        return result
    }

    /** What every staff does every day. Only the player's own part of it is written down. */
    private val ROUTINE = setOf(EventKind.FLEET_MOVEMENT, EventKind.PRODUCTION, EventKind.READINESS, EventKind.SHORTAGE)
    private val COMMAND_ID = Regex("cmd\\.[a-zA-Z0-9-]{1,64}")

    private class Change(initial: WorldState) {
        var world = initial
            private set

        private fun id(kind: String): EntityId {
            val sequence = world.nextId
            world = world.copy(nextId = sequence + 1)
            return EntityId("$kind.run.$sequence")
        }

        /** Set while units of an independent command are handled. Their daily business fills neither the player's inbox nor the chronicle. */
        private var hushed = false
        private fun elsewhere(organization: EntityId?) = world.autonomous(organization) != null
        private inline fun quietly(quiet: Boolean, block: () -> Unit) { val before = hushed; hushed = before || quiet; try { block() } finally { hushed = before } }

        private fun WorldState.recordEvent(
            kind: EventKind, triggerId: EntityId?, cause: String, effect: String,
            people: Set<EntityId> = emptySet(), organizations: Set<EntityId> = emptySet(), systemId: EntityId? = null,
        ): WorldState = if ((hushed || payer != null) && kind in ROUTINE) this else chronicled(kind, triggerId, cause, effect, people, organizations, systemId)

        private fun post(kind: DispatchKind, subject: EntityId, system: EntityId? = null, detail: String? = null, cause: EntityId? = null) {
            if (hushed || world.payer != null) return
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

        /** Money goes back to the account that has paid. */
        private fun refund(order: BuildOrder, factionId: EntityId, amount: Resources, source: EntityId) {
            val account = world.commands.firstOrNull { it.accountId == order.accountId }?.accountId
            if (account == null) bookFor(factionId, amount, LedgerReason.REFUND, source)
            else world = world.copy(accounts = world.accounts.map { if (it.id == account) it.copy(balance = it.balance + amount) else it })
        }

        private fun refund(order: TrainingOrder, amount: Resources, source: EntityId) {
            val account = world.commands.firstOrNull { it.accountId == order.accountId }?.accountId
            if (account == null) bookFor(order.factionId, amount, LedgerReason.REFUND, source)
            else world = world.copy(accounts = world.accounts.map { if (it.id == account) it.copy(balance = it.balance + amount) else it })
        }

        private fun bookFor(factionId: EntityId, delta: Resources, reason: LedgerReason, source: EntityId? = null) {
            if (world.payer == null && factionId == world.account.factionId) {
                world = world.booked(delta, reason, source)
            } else {
                val target = world.accountForFaction(factionId) ?: return
                val updated = target.copy(balance = target.balance + delta)
                world = world.copy(accounts = world.accounts.map { if (it.id == target.id) updated else it })
            }
        }

        private fun book(delta: Resources, reason: LedgerReason, source: EntityId? = null) =
            bookFor(world.account.factionId, delta, reason, source)

        fun adoptBuildup(order: Order.AdoptBuildup) {
            world = world.copy(rules = world.rules.funded(Funding.BUILDUP), grants = world.grants + Finance.BUILDUP_GRANT)
            book(BuildupRules.transfer(world), LedgerReason.BUILDUP_GRANT, order.id)
            world = world.recordEvent(EventKind.PRODUCTION, order.id, "Dienstkonto", "Aufbau-Regelsatz übernommen, einmalige Zuweisung gebucht", setOf(order.actor))
        }

        fun setSupply(order: Order.SetSupply) {
            world = world.copy(fleets = world.fleets.map { if (it.id == order.fleet) it.copy(autoSupply = order.automatic) else it })
        }

        /** The daily distribution. One line per account and fleet, and a message only when a fleet begins to run short. */
        private fun supply() {
            val round = LogisticsDesk.day(world)
            world = round.world
            val own = round.charges.filter { it.first.id == world.account.id }
            if (own.isNotEmpty()) book(Resources(0, 0, 0) - own.fold(Resources(0, 0, 0)) { sum, it -> sum + it.second }, LedgerReason.RESUPPLY, own.maxBy { it.second.credits }.third)
            val others = round.charges.filter { it.first.id != world.account.id }.groupBy({ it.first.id }, { it.second })
            if (others.isNotEmpty()) world = world.copy(accounts = world.accounts.map { account -> others[account.id]?.let { list -> account.copy(balance = list.fold(account.balance) { left, cost -> left - cost }) } ?: account })
            for (id in round.shortages) {
                val fleet = world.fleet(id)
                if (elsewhere(fleet.organizationId)) continue
                report(id, fleet, EntityId("cause.supply"), world.playerId, "${fleet.name} meldet Versorgungsmangel", setOf())
            }
        }

        /** Supply ships without escort leave an orbit that enemy warships hold. */
        private fun evacuate() {
            for (fleet in world.fleets.filter { LogisticsDesk.exposed(world, it) }) {
                val source = id("pursuit")
                val (ships, lines) = LogisticsDesk.pursuit(world, setOf(fleet.id), source, fleet.systemId, 30)
                val from = world.system(fleet.systemId).name
                world = world.copy(ships = ships)
                val refuge = CombatEngine.refuge(world, fleet)
                if (refuge != null && world.ships.any { it.fleetId == fleet.id }) relocate(fleet, refuge)
                else world = world.copy(ships = world.ships.filterNot { it.fleetId == fleet.id }, people = world.people.map { if (it.aboard == fleet.id) it.copy(aboard = null) else it })
                val text = "${fleet.name} ohne Geleit aus dem Orbit von $from verdrängt" + lines.joinToString("", prefix = " · ").takeIf { lines.isNotEmpty() }.orEmpty()
                quietly(elsewhere(fleet.organizationId)) { report(fleet.id, world.fleet(fleet.id), source, world.playerId, text, setOf()) }
            }
        }

        private fun relocate(fleet: Fleet, system: EntityId) {
            val ships = world.shipsByFleet[fleet.id].orEmpty().map { it.id }.toSet()
            val commanders = world.shipsByFleet[fleet.id].orEmpty().mapNotNull { it.commanderId }.toSet()
            world = world.copy(
                fleets = world.fleets.map { if (it.id == fleet.id) it.copy(systemId = system, voyage = null) else it },
                squadrons = world.squadrons.map { if (it.carrierShipId in ships) it.copy(systemId = system) else it },
                groundFormations = world.groundFormations.map { if (it.embarkedFleetId == fleet.id) it.copy(systemId = system) else it },
                people = world.people.map { if (it.aboard == fleet.id || it.id in commanders) it.copy(locationId = system) else it })
        }

        private fun report(subject: EntityId, fleet: Fleet, cause: EntityId, actor: EntityId, text: String, people: Set<EntityId> = setOf(actor)) {
            post(DispatchKind.NAVAL, subject, fleet.systemId, text, cause)
            world = world.recordEvent(
                EventKind.READINESS, cause, "Flottendienst", text,
                people, setOfNotNull(fleet.organizationId), fleet.systemId,
            )
        }

        fun beginBattle(order: TacticalOrder.Begin, staff: Boolean = false): Rejection? {
            val battle = world.battles.singleOrNull { it.id == order.battleId } ?: return Rejection.INVALID
            if (world.tactical != null || order.actor != world.playerId) return Rejection.INVALID
            TacticalEngine.obstacle(world, order.actor, battle)?.let { if (!staff || it != Rejection.NOT_PRESENT) return it }
            world = world.copy(tactical = TacticalEngine.begin(world, battle, order.actor))
            return null
        }

        fun leadByStaff(order: TacticalOrder.Conclude): Int? {
            val session = world.tactical ?: return null
            world = world.copy(tactical = TacticalEngine.advance(TacticalEngine.delegate(session), TacticalSession.MAX_TICKS))
            return concludeBattle(order, staff = true)
        }

        /** Returns the campaign hours the battle took, or null if there is nothing to conclude. */
        fun concludeBattle(order: TacticalOrder.Conclude, staff: Boolean = false): Int? {
            val session = world.tactical?.takeIf { it.battleId == order.battleId && it.finished } ?: return null
            if (order.actor != world.playerId) return null
            val before = world
            val (state, report) = TacticalEngine.conclude(world, session, staff, ::id)
            val victory = report.victorFactionId == state.player.factionId
            world = if (staff) state else state.copy(people = state.people.map {
                if (it.id == state.playerId) it.copy(condition = it.condition.copy(
                    experience = (it.condition.experience + TacticalEngine.experience(victory)).coerceAtMost(10_000),
                    stress = (it.condition.stress + TacticalEngine.STRESS).coerceAtMost(100))) else it
            })
            publish(before, report)
            return TacticalEngine.hours(session)
        }

        fun beginGround(order: GroundOrder.Begin): Rejection? {
            val op = world.groundOperations.singleOrNull { it.id == order.operationId } ?: return Rejection.INVALID
            if (world.tactical != null || world.ground != null || order.actor != world.playerId) return Rejection.INVALID
            GroundBattle.obstacle(world, order.actor, op)?.let { return it }
            world = world.copy(ground = GroundBattle.begin(world, op, order.actor))
            return null
        }

        /** Returns the campaign hours the battle took, or null if there is nothing to conclude. */
        fun concludeGround(order: GroundOrder.Conclude): Int? {
            val session = world.ground?.takeIf { it.operationId == order.operationId && it.finished } ?: return null
            val op = world.groundOperations.singleOrNull { it.id == session.operationId } ?: return null
            if (order.actor != world.playerId) return null
            val before = world
            val (state, report) = GroundSettlement.settle(world, op, session, true, ::id)
            val victory = (report.grade == GroundGrade.SUCCESS) == session.playerAttacks
            world = state.copy(people = state.people.map {
                if (it.id == state.playerId) it.copy(condition = it.condition.copy(
                    experience = (it.condition.experience + TacticalEngine.experience(victory)).coerceAtMost(10_000),
                    stress = (it.condition.stress + TacticalEngine.STRESS).coerceAtMost(100))) else it
            })
            publish(before, report, op)
            return GroundBattle.hours(session)
        }

        private fun publish(before: WorldState, report: GroundReport, op: GroundOperation) {
            if (report.occupationChanged) cancelOrdersOnControlLoss(report.systemId, world.system(report.systemId).controllerId, op.id)
            if (GroundEngine.concerns(world, op)) post(DispatchKind.GROUND_OP, report.id, report.systemId, report.summary, op.id)
            world = world.recordEvent(
                if (report.occupationChanged && world.commands.isNotEmpty()) EventKind.TERRITORY else EventKind.CONFLICT, op.id, "Bodenoperation", report.summary,
                systemId = report.systemId,
            )
            world = Comrades.afterGround(before, CustodyDesk.afterGround(before, world, report), report)
        }

        private fun publish(before: WorldState, report: BattleReport) {
            if (WarDesk.concerns(before, report.attackerFleetIds + report.defenderFleetIds)) post(DispatchKind.BATTLE, report.id, report.systemId, report.summary, report.battleId)
            world = world.recordEvent(EventKind.CONFLICT, report.battleId, "Gefechtsbericht", report.summary, systemId = report.systemId)
            world = Comrades.afterBattle(before, EncounterDesk.afterBattle(before, CustodyDesk.afterBattle(before, CareerDesk.afterBattle(before, world, report), report), report), report)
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
                world = world.copy(
                    fleets = world.fleets - source,
                    people = world.people.map { if (it.aboard == source.id) it.copy(aboard = destination.id) else it },
                    missions = world.missions.map { if (it.fleetId == source.id) it.copy(fleetId = destination.id) else it },
                    groundFormations = world.groundFormations.map { if (it.embarkedFleetId == source.id) it.copy(embarkedFleetId = destination.id) else it },
                    dispatches = world.dispatches.map {
                        if (it.subjectId == source.id) it.copy(subjectId = destination.id, detail = it.detail ?: source.name) else it
                    },
                )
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
            val fleet = world.fleet(ship.fleetId)
            val action = if (order.yard == null) {
                world = world.copy(ships = world.ships.map {
                    if (it == ship) it.copy(systems = it.systems.copy(supply = 100, ammo = 100, fuel = 100)) else it
                })
                LedgerReason.RESUPPLY
            } else {
                val status = if (plan.queued) OrderStatus.QUEUED else OrderStatus.ACTIVE
                val job = BuildOrder(
                    id = id("order"),
                    shipyardId = order.yard,
                    hullId = ship.hullId,
                    paid = plan.cost,
                    startHour = world.hour,
                    readyHour = world.hour + plan.hours,
                    repairOf = ship.id,
                    status = status,
                    totalHours = plan.hours,
                    accountId = world.accountForFaction(fleet.factionId)?.id,
                )
                world = world.copy(orders = world.orders + job)
                LedgerReason.REPAIR
            }
            bookFor(fleet.factionId, Resources(0, 0, 0) - plan.cost, action, order.id)
            val text = if (order.yard == null) "Vorräte ergänzt" else if (plan.queued) "Reparatur eingereiht" else "Reparatur beauftragt"
            report(ship.id, fleet, order.id, order.actor, "${ship.name} · $text")
        }

        private fun trimEmergencyHistory(list: List<EmergencyOrder>): List<EmergencyOrder> {
            val active = list.filter { it.status == EmergencyOrderStatus.ACTIVE }
            val done = list.filter { it.status != EmergencyOrderStatus.ACTIVE }.takeLast(JumpThresholds.MAX_HISTORY_ORDERS)
            return done + active
        }

        fun startEmergencyOrder(commandId: EntityId, actor: EntityId, shipId: EntityId, plan: EmergencyPlan) {
            val ship = world.ships.single { it.id == shipId }
            val fleet = world.fleet(ship.fleetId)
            val helper = plan.helperShipId?.let { id -> world.ships.single { it.id == id } }
            val updatedShips = world.ships.map { current ->
                when (current.id) {
                    ship.id -> if (plan.onboardSupplyUsed > 0) {
                        current.copy(systems = current.systems.copy(supply = (current.systems.supply - plan.onboardSupplyUsed).coerceAtLeast(0)))
                    } else current
                    helper?.id -> if (plan.storesUsed.total > 0 && current.tender) {
                        current.copy(stores = current.hold - plan.storesUsed)
                    } else current
                    else -> current
                }
            }
            val job = EmergencyOrder(
                id = id("emerg"),
                kind = plan.kind,
                fleetId = fleet.id,
                shipId = ship.id,
                systemId = fleet.systemId,
                targetSystemId = plan.targetSystemId,
                helperShipId = plan.helperShipId,
                towFleetId = helper?.fleetId,
                paid = plan.cost,
                storesUsed = plan.storesUsed,
                startHour = world.hour,
                readyHour = world.hour + plan.hours,
                status = EmergencyOrderStatus.ACTIVE,
                targetHull = plan.targetHull,
                targetEngines = plan.targetEngines,
                targetHyperdrive = plan.targetHyperdrive,
                accountId = world.accountForFaction(fleet.factionId)?.id,
            )
            world = world.copy(ships = updatedShips, emergencyOrders = trimEmergencyHistory(world.emergencyOrders + job))
            if (plan.cost != Resources(0, 0, 0)) {
                bookFor(fleet.factionId, Resources(0, 0, 0) - plan.cost, LedgerReason.REPAIR, commandId)
            }
            report(ship.id, fleet, commandId, actor, "${ship.name} · ${plan.kind.label} beauftragt (${plan.hours} h)")
        }

        fun splitBlocked(order: EmergencyCommand.SplitBlocked, plan: SplitBlockedPlan) {
            val source = world.fleet(order.fleetId)
            val created = source.copy(
                id = id("fleet"),
                name = plan.suggestedName,
                tier = FormationTier.FLOTILLA,
            )
            world = world.copy(
                fleets = world.fleets + created,
                ships = world.ships.map { if (it.id in plan.blockedShipIds) it.copy(fleetId = created.id) else it },
            )
            report(created.id, source, order.id, order.actor, "${plan.blockedShipIds.size} beschädigte Schiffe in ${created.name} ausgegliedert")
        }

        fun cancelEmergencyOrder(order: EmergencyCommand.CancelOrder, refund: Resources) {
            val existing = world.emergencyOrders.single { it.id == order.orderId && it.status == EmergencyOrderStatus.ACTIVE }
            val fleet = world.fleet(existing.fleetId)
            world = world.copy(
                emergencyOrders = trimEmergencyHistory(world.emergencyOrders.map {
                    if (it.id == existing.id) it.copy(status = EmergencyOrderStatus.CANCELLED) else it
                }),
            )
            if (refund != Resources(0, 0, 0)) {
                val account = world.commands.firstOrNull { it.accountId == existing.accountId }?.accountId
                if (account == null) bookFor(fleet.factionId, refund, LedgerReason.REFUND, order.id)
                else world = world.copy(accounts = world.accounts.map { if (it.id == account) it.copy(balance = it.balance + refund) else it })
            }
            report(existing.shipId, fleet, order.id, order.actor, "${existing.kind.label} abgebrochen")
        }

        private fun finishEmergency(order: EmergencyOrder) {
            val ship = world.ships.singleOrNull { it.id == order.shipId }
            val fleet = ship?.let { world.fleetsById[it.fleetId] }
            if (ship == null || fleet == null) {
                world = world.copy(
                    emergencyOrders = trimEmergencyHistory(world.emergencyOrders.map {
                        if (it.id == order.id) it.copy(status = EmergencyOrderStatus.CANCELLED) else it
                    }),
                )
                return
            }
            val completed = world.emergencyOrders.map {
                if (it.id == order.id) it.copy(status = EmergencyOrderStatus.COMPLETED) else it
            }
            when (order.kind) {
                EmergencyOrderKind.ONBOARD_JURY_RIG,
                EmergencyOrderKind.PELTA_EMERGENCY,
                EmergencyOrderKind.FIELD_REPAIR -> {
                    val addedWear = if (order.kind == EmergencyOrderKind.ONBOARD_JURY_RIG) 8 else 0
                    val repairedSystems = ship.systems.copy(
                        engines = maxOf(ship.systems.engines, order.targetEngines),
                        hyperdrive = maxOf(ship.systems.hyperdrive, order.targetHyperdrive),
                    )
                    val helperName = order.helperShipId?.let { hid -> world.ships.singleOrNull { it.id == hid }?.name }
                    val note = if (helperName != null) "${order.kind.label} ($helperName)" else order.kind.label
                    val mended = ship.copy(
                        condition = maxOf(ship.condition, order.targetHull),
                        systems = repairedSystems,
                        wear = (ship.wear + addedWear).coerceAtMost(100),
                    ).logged(ship, world.hour, DamageCause.REPAIRED, note, fleet.systemId, order.id)
                    world = world.copy(
                        emergencyOrders = trimEmergencyHistory(completed),
                        ships = world.ships.map { if (it.id == ship.id) mended else it },
                    )
                    report(ship.id, fleet, order.id, world.playerId, "${ship.name} · ${order.kind.label} abgeschlossen")
                }
                EmergencyOrderKind.TOW_SALVAGE -> {
                    val targetSystemId = order.targetSystemId ?: fleet.systemId
                    val tug = order.helperShipId?.let { hid -> world.ships.singleOrNull { it.id == hid } }
                    if (order.helperShipId != null && (tug == null || world.inBattle(world.fleet(tug.fleetId)))) {
                        val refund = EmergencyRepairDesk.refundAmount(order, world.hour)
                        world = world.copy(emergencyOrders = trimEmergencyHistory(world.emergencyOrders.map {
                            if (it.id == order.id) it.copy(status = EmergencyOrderStatus.CANCELLED) else it
                        }))
                        if (refund != Resources(0, 0, 0)) bookFor(fleet.factionId, refund, LedgerReason.REFUND, order.id)
                        report(ship.id, fleet, order.id, world.playerId, "Schleppauftrag für ${ship.name} abgebrochen (Hilfsschiff ausgefallen)")
                        return
                    }
                    val movedIds = setOfNotNull(ship.id, tug?.id)
                    val targetFleet = world.fleets.firstOrNull {
                        it.factionId == fleet.factionId && it.systemId == targetSystemId &&
                            it.tier == FormationTier.RESERVE && it.voyage == null && !world.inBattle(it)
                    } ?: Fleet(
                        id = id("fleet"),
                        name = uniqueRecoveryFleetName(world.system(targetSystemId).name),
                        factionId = fleet.factionId,
                        systemId = targetSystemId,
                        organizationId = fleet.organizationId,
                        tier = FormationTier.RESERVE,
                    ).also { world = world.copy(fleets = world.fleets + it) }
                    world = world.copy(
                        emergencyOrders = trimEmergencyHistory(completed),
                        ships = world.ships.map { s -> if (s.id in movedIds) s.copy(fleetId = targetFleet.id) else s },
                        squadrons = world.squadrons.map { sq -> if (sq.carrierShipId in movedIds) sq.copy(systemId = targetSystemId) else sq },
                    )
                    report(ship.id, targetFleet, order.id, world.playerId, "${ship.name} nach ${world.system(targetSystemId).name} geschleppt")
                }
                EmergencyOrderKind.EVACUATE_AND_SCRAP -> {
                    val hasFacility = EmergencyRepairDesk.hasSalvageFacility(world, fleet.systemId, fleet.factionId)
                    val hull = world.hull(ship.hullId)
                    val factor = ship.condition.coerceAtLeast(10)
                    val salvage = if (hasFacility) Resources(
                        credits = (hull.cost.credits * factor) / 400L,
                        alloy = (hull.cost.alloy * factor) / 200L,
                        fuel = 0L,
                    ) else Resources(0L, 0L, 0L)
                    var rescuedCrew = ship.systems.crew
                    val remainingShips = world.ships.filterNot { it.id == ship.id }.map { other ->
                        if (rescuedCrew > 0 && other.fleetId == fleet.id && other.missingCrew > 0) {
                            val add = minOf(rescuedCrew, other.missingCrew)
                            rescuedCrew -= add
                            other.copy(systems = other.systems.copy(crew = other.systems.crew + add))
                        } else other
                    }
                    val carriers = remainingShips.filter {
                        val f = world.fleetsById[it.fleetId]
                        f != null && f.factionId == fleet.factionId && f.systemId == fleet.systemId && it.profile.hangar > 0
                    }
                    val usedByCarrier = carriers.associate { c -> c.id to world.usedHangarSlots(c.id) }.toMutableMap()
                    val updatedSquadrons = world.squadrons.mapNotNull { sq ->
                        if (sq.carrierShipId != ship.id) sq else {
                            val dest = carriers.firstOrNull { c -> (usedByCarrier[c.id] ?: 0) + sq.spec.hangarSlots <= c.profile.hangar }
                            if (dest != null) {
                                usedByCarrier[dest.id] = (usedByCarrier[dest.id] ?: 0) + sq.spec.hangarSlots
                                sq.copy(carrierShipId = dest.id)
                            } else null
                        }
                    }
                    val updatedFleets = world.fleets.map { f ->
                        if (f.id == fleet.id && f.flagshipId == ship.id) {
                            val replacement = remainingShips.filter { it.fleetId == f.id }.maxByOrNull { it.profile.strength }?.id
                            f.copy(flagshipId = replacement)
                        } else f
                    }
                    world = world.copy(
                        emergencyOrders = trimEmergencyHistory(completed),
                        fleets = updatedFleets,
                        ships = remainingShips,
                        squadrons = updatedSquadrons,
                    )
                    if (salvage != Resources(0, 0, 0)) {
                        bookFor(fleet.factionId, salvage, LedgerReason.REFUND, order.id)
                    }
                    val note = if (hasFacility) "${ship.name} in Werft evakuiert und abgewrackt (+${salvage.credits} Cr, +${salvage.alloy} Legierung)"
                    else "${ship.name} außerhalb einer Werft evakuiert und aufgegeben (kein Bergungswert)"
                    report(ship.id, fleet, order.id, world.playerId, note)
                }
            }
        }

        private fun uniqueRecoveryFleetName(systemName: String): String {
            val base = "Bergung $systemName".take(40)
            if (world.fleets.none { it.name.equals(base, true) }) return base
            for (i in 2..99) {
                val candidate = "Bergung $systemName $i".take(40)
                if (world.fleets.none { it.name.equals(candidate, true) }) return candidate
            }
            return "Bergung ${world.nextId}".take(40)
        }

        fun replenishCrew(order: Order.ReplenishCrew, cost: Resources) {
            val ship = world.ships.single { it.id == order.ship }
            val fleet = world.fleet(ship.fleetId)
            val replaced = ship.missingCrew
            world = world.copy(ships = world.ships.map {
                if (it.id == ship.id) it.copy(systems = it.systems.copy(crew = ship.profile.crew)) else it
            })
            bookFor(fleet.factionId, Resources(0, 0, 0) - cost, LedgerReason.CREW_REPLACEMENT, order.id)
            report(ship.id, fleet, order.id, order.actor, "${ship.name} · Besatzung ergänzt (+$replaced)")
        }

        fun cancelBuild(order: Order.CancelBuild, refund: Resources) {
            val existing = world.orders.single { it.id == order.orderId }
            val yard = world.yardsById.getValue(existing.shipyardId)
            world = world.copy(orders = world.orders - existing)
            refund(existing, yard.factionId, refund, order.id)
            promoteYardQueue(yard.id)
            val label = existing.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: world.hull(existing.hullId).name
            post(DispatchKind.ORDER, existing.hullId, yard.systemId, "Storniert: $label", order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, yard.name, "Auftrag storniert: $label",
                setOf(order.actor), setOfNotNull(yard.organizationId), yard.systemId,
            )
        }

        fun prioritizeBuild(order: Order.PrioritizeBuild, existing: BuildOrder) {
            val clamped = order.priority.coerceIn(0, 100)
            world = world.copy(orders = world.orders.map {
                if (it.id == existing.id) it.copy(priority = clamped) else it
            })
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
            val legs = plan.legs.size - 1
            // What the tanks cannot hold comes out of the supply ships that travel along.
            var beyond = world.ships.filter { it.fleetId == moving.id }.sumOf { (legs - it.rangeInLegs).coerceAtLeast(0) * it.weight * it.weight }
            world = world.copy(ships = world.ships.map {
                if (it.fleetId != moving.id) return@map it
                val given = if (it.tender) minOf(beyond, it.hold.fuel) else 0
                beyond -= given
                it.departing(legs).let { ship -> if (given == 0) ship else ship.copy(stores = ship.hold - Stores(fuel = given)) }
            })
            bookFor(fleet.factionId, Resources(0, 0, -plan.fuel), LedgerReason.DEPARTURE, order.id)
            post(DispatchKind.DEPARTURE, moving.id, plan.legs.last(), cause = order.id)
            world = world.recordEvent(
                EventKind.FLEET_MOVEMENT, order.id, "Flugbefehl", "${moving.name} verlässt ${world.system(fleet.systemId).name}",
                setOf(order.actor), setOfNotNull(fleet.organizationId), plan.legs.last(),
            )
        }

        fun enqueue(order: Order.Commission, plan: BuildPlan) {
            val yard = world.yardsById.getValue(order.shipyard)
            val status = if (plan.queued) OrderStatus.QUEUED else OrderStatus.ACTIVE
            val job = BuildOrder(
                id = id("order"),
                shipyardId = order.shipyard,
                hullId = order.hull,
                paid = plan.cost,
                startHour = world.hour,
                readyHour = world.hour + plan.hours,
                status = status,
                totalHours = plan.hours,
                accountId = world.accountForFaction(yard.factionId)?.id,
                recipient = world.payer?.let { payer -> world.commands.first { it.accountId == payer }.organizationId },
            )
            world = world.copy(orders = world.orders + job)
            bookFor(yard.factionId, Resources(0, 0, 0) - plan.cost, LedgerReason.COMMISSION, order.id)
            post(DispatchKind.ORDER, order.hull, yard.systemId, world.hull(order.hull).name, order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, yard.name,
                if (plan.queued) "Warteschlange: ${world.hull(order.hull).name}" else "Bauauftrag: ${world.hull(order.hull).name}",
                setOf(order.actor), setOfNotNull(yard.organizationId), yard.systemId,
            )
        }

        fun applyMilitary(order: MilitaryOrder): Rejection? {
            return when (order) {
            is MilitaryOrder.BuildSquadron -> {
                when (val quote = MilitaryRules.buildSquadron(world, order.actor, order.shipyardId, order.craftId)) {
                    is Quote.Blocked -> quote.reason
                    is Quote.Available -> {
                        val yard = world.yardsById.getValue(order.shipyardId)
                        val spec = SquadronCatalog.specs.getValue(order.craftId)
                        val plan = quote.value
                        val status = if (plan.queued) OrderStatus.QUEUED else OrderStatus.ACTIVE
                        val fallbackHull = world.hulls.first().id
                        val job = BuildOrder(
                            id = id("order"),
                            shipyardId = yard.id,
                            hullId = fallbackHull,
                            paid = plan.cost,
                            startHour = world.hour,
                            readyHour = world.hour + plan.hours,
                            status = status,
                            totalHours = plan.hours,
                            squadronClassId = spec.id,
                            accountId = world.accountForFaction(yard.factionId)?.id,
                            recipient = world.payer?.let { payer -> world.commands.first { it.accountId == payer }.organizationId },
                        )
                        world = world.copy(orders = world.orders + job)
                        bookFor(yard.factionId, Resources(0, 0, 0) - plan.cost, LedgerReason.SQUADRON, order.id)
                        post(DispatchKind.SQUADRON, yard.id, yard.systemId, "Staffelbau: ${spec.name}", order.id)
                        world = world.recordEvent(
                            EventKind.PRODUCTION, order.id, yard.name, "Staffel in Fertigung: ${spec.name}",
                            setOf(order.actor), setOfNotNull(yard.organizationId), yard.systemId,
                        )
                        null
                    }
                }
            }

            is MilitaryOrder.AssignSquadron -> {
                MilitaryRules.assignSquadron(world, order.actor, order.squadronId, order.carrierShipId)?.let { return it }
                val squadron = world.squadronsById.getValue(order.squadronId)
                val targetName = order.carrierShipId?.let { id -> world.ships.single { it.id == id }.name } ?: "Basisreserve"
                world = world.copy(squadrons = world.squadrons.map {
                    if (it.id == squadron.id) it.copy(carrierShipId = order.carrierShipId) else it
                })
                post(DispatchKind.SQUADRON, squadron.id, squadron.systemId, "${squadron.name} → $targetName", order.id)
                null
            }

            is MilitaryOrder.ReplenishSquadron -> {
                when (val quote = MilitaryRules.replenishSquadron(world, order.actor, order.squadronId)) {
                    is Quote.Blocked -> quote.reason
                    is Quote.Available -> {
                        val squadron = world.squadronsById.getValue(order.squadronId)
                        val yard = MilitaryRules.depot(world, squadron)!!
                        val missing = MilitaryRules.wanting(world, squadron, yard)
                        val plan = quote.value
                        val taken = squadron.missing - missing
                        if (taken > 0) world = world.copy(
                            shipyards = world.shipyards.map { if (it.id == yard.id) it.copy(spares = (it.spares + (squadron.craftId to (it.spares[squadron.craftId] ?: 0) - taken)).filterValues { n -> n > 0 }) else it },
                            squadrons = world.squadrons.map { if (it.id == squadron.id) it.copy(strength = it.strength + taken) else it })
                        if (missing > 0) {
                            val job = BuildOrder(id = id("order"), shipyardId = yard.id, hullId = world.hulls.first().id, paid = plan.cost, startHour = world.hour,
                                readyHour = world.hour + plan.hours, status = if (plan.queued) OrderStatus.QUEUED else OrderStatus.ACTIVE, totalHours = plan.hours, squadronClassId = squadron.craftId,
                                accountId = world.accountForFaction(yard.factionId)?.id, spares = missing)
                            world = world.copy(orders = world.orders + job)
                            bookFor(squadron.factionId, Resources(0, 0, 0) - plan.cost, LedgerReason.SQUADRON, order.id)
                        }
                        post(DispatchKind.SQUADRON, squadron.id, squadron.systemId, if (missing == 0) "${squadron.name}: $taken Maschinen aus der Reserve übernommen" else "${squadron.name}: $missing Ersatzmaschinen in Auftrag", order.id)
                        null
                    }
                }
            }

            is MilitaryOrder.IssueMission -> {
                when (val quote = MilitaryRules.issueMission(world, order.actor, order.fleetId, order.kind, order.targetSystemId)) {
                    is Quote.Blocked -> quote.reason
                    is Quote.Available -> {
                        val fleet = world.fleet(order.fleetId)
                        val mission = FleetMission(
                            id = id("mission"),
                            fleetId = fleet.id,
                            kind = order.kind,
                            targetSystemId = order.targetSystemId,
                            targetFleetId = order.targetFleetId,
                            issuedBy = order.actor,
                            startHour = world.hour,
                            status = MissionStatus.ACTIVE,
                            notes = "${order.kind.label} · ${world.system(order.targetSystemId).name}",
                        )
                        world = world.copy(
                            missions = world.missions.filterNot { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE } + mission,
                        )
                        val plan = quote.value
                        if (plan != null) {
                            depart(Order.Move(order.id, order.actor, fleet.id, order.targetSystemId), plan)
                        } else {
                            // Stationary mission (e.g. engage enemy already present, or patrol/defend)
                            post(DispatchKind.MISSION, fleet.id, fleet.systemId, mission.notes, order.id)
                            checkBattlesAt(fleet.systemId)
                        }
                        world = world.recordEvent(
                            EventKind.FLEET_MOVEMENT, order.id, "Einsatzbefehl", "${fleet.name}: ${mission.notes}",
                            setOf(order.actor), setOfNotNull(fleet.organizationId), order.targetSystemId,
                        )
                        null
                    }
                }
            }

            is MilitaryOrder.CancelMission -> {
                val fleet = world.fleetsById[order.fleetId] ?: return Rejection.INVALID
                if (!world.canCommand(order.actor, fleet)) return Rejection.AUTHORITY
                val active = world.missions.firstOrNull { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE }
                    ?: return Rejection.INVALID
                world = world.copy(missions = world.missions.map {
                    if (it.id == active.id) it.copy(status = MissionStatus.CANCELLED) else it
                })
                post(DispatchKind.MISSION, fleet.id, fleet.systemId, "Einsatzbefehl abgebrochen: ${active.kind.label}", order.id)
                null
            }

            is MilitaryOrder.BattleDirective -> {
                val battle = world.battles.singleOrNull { it.id == order.battleId } ?: return Rejection.INVALID
                val commandsAttacker = battle.attackerFleetIds.any { fid ->
                    world.fleetsById[fid]?.let { world.canCommand(order.actor, it) } == true
                }
                val commandsDefender = battle.defenderFleetIds.any { fid ->
                    world.fleetsById[fid]?.let { world.canCommand(order.actor, it) } == true
                }
                if (!commandsAttacker && !commandsDefender) return Rejection.AUTHORITY
                world = world.copy(battles = world.battles.map { b ->
                    if (b.id != battle.id) b else b.copy(
                        attackerDirective = if (commandsAttacker) order.directive else b.attackerDirective,
                        defenderDirective = if (commandsDefender) order.directive else b.defenderDirective,
                    )
                })
                post(DispatchKind.BATTLE, battle.id, battle.systemId, "Gefechtsbefehl: ${order.directive.label}", order.id)
                null
            }

            is MilitaryOrder.TrainGroundUnit -> {
                when (val quote = MilitaryRules.trainGroundUnit(world, order.actor, order.facilityId, order.unitTypeId, order.targetFormationId)) {
                    is Quote.Blocked -> quote.reason
                    is Quote.Available -> {
                        val facility = world.facilitiesById.getValue(order.facilityId)
                        val org = world.organizationsById.getValue(facility.organizationId)
                        val spec = GroundUnitCatalog.specs.getValue(order.unitTypeId)
                        val plan = quote.value
                        val status = if (plan.queued) OrderStatus.QUEUED else OrderStatus.ACTIVE
                        val job = TrainingOrder(
                            id = id("training"),
                            facilityId = facility.id,
                            unitTypeId = spec.id,
                            targetFormationId = order.targetFormationId,
                            factionId = org.factionId,
                            paid = plan.cost,
                            startHour = world.hour,
                            readyHour = world.hour + plan.hours,
                            status = status,
                            accountId = world.accountForFaction(org.factionId)?.id,
                            totalHours = plan.hours,
                        )
                        world = world.copy(trainingOrders = world.trainingOrders + job)
                        bookFor(org.factionId, Resources(0, 0, 0) - plan.cost, LedgerReason.GROUND_TRAINING, order.id)
                        post(DispatchKind.TRAINING, order.targetFormationId, facility.systemId, "Ausbildung: ${spec.name}", order.id)
                        world = world.recordEvent(
                            EventKind.PRODUCTION, order.id, facility.name, "Ausbildung gestartet: ${spec.name}",
                            setOf(order.actor), setOf(facility.organizationId), facility.systemId,
                        )
                        null
                    }
                }
            }

            is MilitaryOrder.RaiseGarrison -> {
                MilitaryRules.raiseGarrison(world, order.actor, order.systemId)?.let { return it }
                val shell = checkNotNull(Defence.shell(world, world.system(order.systemId), EntityId("garrison.run.${world.nextId}")))
                world = world.copy(nextId = world.nextId + 1, groundFormations = world.groundFormations + shell)
                    .recordEvent(EventKind.ORGANIZATION, shell.id, "Befehl", "Für ${world.system(order.systemId).name} wird eine ständige Garnison aufgestellt", setOf(order.actor), setOf(shell.organizationId), order.systemId)
                null
            }
            is MilitaryOrder.EmbarkFormation -> {
                MilitaryRules.embarkFormation(world, order.actor, order.formationId, order.fleetId)?.let { return it }
                val formation = world.formationsById.getValue(order.formationId)
                val fleet = world.fleet(order.fleetId)
                world = world.copy(groundFormations = world.groundFormations.map {
                    if (it.id == formation.id) it.copy(embarkedFleetId = fleet.id) else it
                })
                post(DispatchKind.GROUND_OP, formation.id, fleet.systemId, "${formation.name} auf ${fleet.name} eingeschifft", order.id)
                null
            }

            is MilitaryOrder.DisembarkFormation -> {
                MilitaryRules.disembarkFormation(world, order.actor, order.formationId)?.let { return it }
                val formation = world.formationsById.getValue(order.formationId)
                val fleet = world.fleet(checkNotNull(formation.embarkedFleetId))
                world = world.copy(groundFormations = world.groundFormations.map {
                    if (it.id == formation.id) it.copy(embarkedFleetId = null, systemId = fleet.systemId) else it
                })
                post(DispatchKind.GROUND_OP, formation.id, fleet.systemId, "${formation.name} auf ${world.system(fleet.systemId).name} ausgeschifft", order.id)
                null
            }

            is MilitaryOrder.StartGroundOp -> {
                val goal = if (order.goal == GroundGoal.SEIZE && world.systemsById[order.targetSystemId]?.ownerId == world.formationsById[order.formationId]?.factionId) GroundGoal.LIBERATE else order.goal
                MilitaryRules.startGroundOp(world, order.actor, order.formationId, order.targetSystemId, goal, order.others)?.let { return it }
                val formation = world.formationsById.getValue(order.formationId)
                val group = setOf(formation.id) + order.others
                val system = world.system(order.targetSystemId)
                val defenders = world.groundFormations.filter {
                    it.systemId == system.id && it.embarkedFleetId == null &&
                        it.factionId != formation.factionId && it.totalElements > 0
                }.map { it.id }.toSet()
                val op = GroundOperation(
                    id = id("ground-op"),
                    systemId = system.id,
                    startHour = world.hour,
                    nextPhaseHour = world.hour + GroundEngine.PHASE_HOURS,
                    phase = GroundOpPhase.LANDING,
                    attackerFactionId = formation.factionId,
                    defenderFactionId = system.controllerId,
                    attackerFormationIds = group,
                    defenderFormationIds = defenders,
                    initialAttackerElements = group.sumOf { world.formationsById.getValue(it).totalElements },
                    initialDefenderElements = defenders.sumOf { world.formationsById.getValue(it).totalElements },
                    roundLog = listOf(if (goal == GroundGoal.EVACUATE) "Ausbruch eingeleitet: ${formation.name} auf ${system.name}" else "Landung eingeleitet: ${formation.name} auf ${system.name}"),
                    goal = goal, rules = GroundOperation.MAP,
                )
                world = world.copy(groundOperations = world.groundOperations + op)
                post(DispatchKind.GROUND_OP, op.id, system.id, "Bodenoperation auf ${system.name} gestartet", order.id)
                world = world.recordEvent(
                    EventKind.CONFLICT, order.id, "Bodenoperation", "${formation.name} landet auf ${system.name}",
                    setOf(order.actor), setOf(formation.organizationId), system.id,
                )
                null
            }

            is MilitaryOrder.RefitFormation -> when (val quote = MilitaryRules.refitFormation(world, order.actor, order.formationId)) {
                is Quote.Blocked -> quote.reason
                is Quote.Available -> {
                    val formation = world.formationsById.getValue(order.formationId)
                    world = world.copy(groundFormations = world.groundFormations.map {
                        if (it.id == formation.id) it.copy(supply = 100, wounded = 0, damaged = emptyMap(), readiness = (it.readiness + 8).coerceAtMost(95)) else it
                    })
                    bookFor(formation.factionId, Resources(0, 0, 0) - quote.value, LedgerReason.RESUPPLY, order.id)
                    post(DispatchKind.GROUND_OP, formation.id, formation.systemId, "${formation.name} versorgt", order.id)
                    null
                }
            }

            is MilitaryOrder.GroundDirective -> {
                val op = world.groundOperations.singleOrNull { it.id == order.operationId } ?: return Rejection.INVALID
                val attacks = GroundBattle.side(world, op, order.actor) ?: return Rejection.AUTHORITY
                if (!attacks && op.rules < GroundOperation.MAP) return Rejection.AUTHORITY
                world = world.copy(groundOperations = world.groundOperations.map {
                    if (it.id != op.id) it else if (attacks) it.copy(attackerDirective = order.directive) else it.copy(defenderDirective = order.directive)
                })
                post(DispatchKind.GROUND_OP, op.id, op.systemId, "Bodenbefehl: ${order.directive.label}", order.id)
                null
            }
            }
        }

        private fun promoteYardQueue(yardId: EntityId) {
            val yard = world.yardsById[yardId] ?: return
            val active = world.activeOrdersAt(yardId).size
            if (active >= yard.slots) return
            val needed = yard.slots - active
            val toPromote = world.queuedOrdersAt(yardId).take(needed).map { it.id }.toSet()
            if (toPromote.isEmpty()) return
            world = world.copy(orders = world.orders.map { o ->
                if (o.id in toPromote) {
                    o.copy(status = OrderStatus.ACTIVE, startHour = world.hour, readyHour = world.hour + o.totalHours)
                } else o
            })
        }

        private fun promoteTrainingQueue(facilityId: EntityId) {
            val facility = world.facilitiesById[facilityId] ?: return
            val active = world.trainingOrders.count { it.facilityId == facilityId && it.status == OrderStatus.ACTIVE }
            if (active >= facility.slots) return
            val toPromote = world.trainingOrders
                .filter { it.facilityId == facilityId && it.status == OrderStatus.QUEUED }
                .sortedWith(compareBy<TrainingOrder> { it.startHour }.thenBy { it.id.value })
                .take(facility.slots - active)
                .map { it.id }
                .toSet()
            if (toPromote.isEmpty()) return
            world = world.copy(trainingOrders = world.trainingOrders.map { t ->
                if (t.id in toPromote) {
                    val dur = if (t.totalHours > 0) t.totalHours else GroundUnitCatalog.specs[t.unitTypeId]?.trainingHours ?: 24
                    t.copy(status = OrderStatus.ACTIVE, startHour = world.hour, readyHour = world.hour + dur)
                } else t
            })
        }

        private fun checkBattlesAt(systemId: EntityId): Boolean {
            if (world.battles.any { it.systemId == systemId }) return false
            val stationed = world.fleets.filter {
                it.systemId == systemId && it.voyage == null && world.warships(it.id).isNotEmpty()
            }
            val republicFleets = stationed.filter { world.factions.first { f -> f.id == it.factionId }.allegiance == Allegiance.REPUBLIC }
            val cisFleets = stationed.filter { world.factions.first { f -> f.id == it.factionId }.allegiance == Allegiance.SEPARATIST }
            if (republicFleets.isEmpty() || cisFleets.isEmpty()) return false

            val system = world.system(systemId)
            val atkIsRep = system.controllerId != republicFleets.first().factionId
            val attackers = if (atkIsRep) republicFleets else cisFleets
            val defenders = if (atkIsRep) cisFleets else republicFleets
            val atkShips = attackers.sumOf { world.warships(it.id).size }
            val defShips = defenders.sumOf { world.warships(it.id).size }
            val battle = SpaceBattle(
                id = id("battle"),
                systemId = systemId,
                startHour = world.hour,
                nextPhaseHour = world.hour + CombatEngine.PHASE_HOURS,
                phase = BattlePhase.CONTACT,
                attackerFactionId = attackers.first().factionId,
                defenderFactionId = defenders.first().factionId,
                attackerFleetIds = attackers.map { it.id }.toSet(),
                defenderFleetIds = defenders.map { it.id }.toSet(),
                initialAttackerShips = atkShips,
                initialDefenderShips = defShips,
                roundLog = listOf("Feindkontakt im Orbit von ${system.name} ($atkShips vs. $defShips Schiffe)"),
                roster = attackers.flatMap { CombatEngine.roster(world, it.id, true) } + defenders.flatMap { CombatEngine.roster(world, it.id, false) },
            )
            val (supplied, tasked) = BattleTasks.assign(world, battle)
            world = supplied.copy(battles = supplied.battles + tasked)
            if (WarDesk.concerns(world, battle.attackerFleetIds + battle.defenderFleetIds)) post(DispatchKind.BATTLE, battle.id, systemId, "Raumgefecht über ${system.name} eröffnet" + (tasked.task?.let { ". Auftrag: ${it.kind.label}" } ?: ""), battle.id)
            world = world.recordEvent(
                EventKind.CONFLICT, battle.id, "Feindkontakt", "Raumgefecht über ${system.name} begonnen",
                organizations = (attackers + defenders).mapNotNull { it.organizationId }.toSet(),
                systemId = systemId,
            )
            return true
        }

        fun step(end: Long): Boolean {
            val nextDay = (world.hour / GalacticCalendar.DAY + 1) * GalacticCalendar.DAY
            var next = minOf(end, nextDay)
            world.service.active?.takeUnless { it.phase.terminal }?.let { duty ->
                duty.ready?.takeIf { it > world.hour }?.let { next = minOf(next, it) }
                duty.deadline?.takeIf { it >= world.hour }?.let { next = minOf(next, it + 1) }
            }
            if (world.corridor.status == CorridorStatus.WATCH) next = minOf(next, world.corridor.disruptionHour)
            world.fleets.forEach { fleet -> fleet.voyage?.let { next = minOf(next, it.arrivalHour) } }
            world.orders.filter { it.status == OrderStatus.ACTIVE }.forEach { next = minOf(next, it.readyHour) }
            world.emergencyOrders.filter { it.status == EmergencyOrderStatus.ACTIVE }.forEach { next = minOf(next, it.readyHour) }
            world.trainingOrders.filter { it.status == OrderStatus.ACTIVE }.forEach { next = minOf(next, it.readyHour) }
            world.battles.forEach { next = minOf(next, it.nextPhaseHour) }
            world.groundOperations.forEach { next = minOf(next, it.nextPhaseHour) }
            if (world.jointOperations.any { it.open && it.campaignId == null }) next = minOf(next, (world.hour / OperationDesk.WATCH + 1) * OperationDesk.WATCH)
            world.journeys.forEach { next = minOf(next, it.arrivalHour) }
            world.appointments.forEach { it.endsHour?.let { hour -> next = minOf(next, hour) } }
            world.delegations.forEach { next = minOf(next, it.endsHour) }
            world.contracts.forEach { next = minOf(next, it.endsHour) }
            ChatDesk.next(world)?.let { next = minOf(next, it) }
            ServiceDesk.next(world)?.let { next = minOf(next, it) }
            StaffDesk.next(world)?.let { next = minOf(next, it) }
            AffairDesk.next(world)?.let { next = minOf(next, it) }
            CouncilDesk.next(world)?.let { next = minOf(next, it) }
            TaleDesk.next(world)?.let { next = minOf(next, it) }
            SuccessionDesk.next(world)?.let { next = minOf(next, it) }
            LegacyDesk.next(world)?.let { next = minOf(next, it) }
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
            if (hour % 24 == 0L) {
                book(Finance.daily(world), LedgerReason.DAILY_ALLOCATION)
                for (faction in world.factions) {
                    if (faction.id == world.account.factionId || faction.allegiance == Allegiance.NEUTRAL) continue
                    // Commands are paid by the worlds they hold, see WarDesk.income.
                    if (world.commands.any { world.organizationsById[it.organizationId]?.factionId == faction.id }) continue
                    if (world.accountForFaction(faction.id) != null) bookFor(faction.id, Finance.daily(world, faction), LedgerReason.DAILY_ALLOCATION)
                }
            }
            val crisis = world.corridor.status == CorridorStatus.WATCH && hour >= world.corridor.disruptionHour
            if (crisis) disrupt()
            var battleStarted = false
            for (fleet in world.fleets.toList()) {
                val voyage = fleet.voyage ?: continue
                if (voyage.arrivalHour <= hour) {
                    val destination = voyage.legs.last()
                    val shipIds = world.shipsByFleet[fleet.id].orEmpty().map { it.id }.toSet()
                    world = world.copy(
                        fleets = world.fleets.map {
                            if (it.id == fleet.id) it.copy(systemId = destination, voyage = null) else it
                        },
                        squadrons = world.squadrons.map {
                            if (it.carrierShipId in shipIds) it.copy(systemId = destination) else it
                        },
                        groundFormations = world.groundFormations.map {
                            if (it.embarkedFleetId == fleet.id) it.copy(systemId = destination) else it
                        },
                    )
                    val quiet = elsewhere(fleet.organizationId) && world.player.aboard != fleet.id
                    if (quiet) hushed = true
                    post(DispatchKind.ARRIVAL, fleet.id, destination, cause = voyage.id)
                    val commanders = world.shipsByFleet[fleet.id].orEmpty().mapNotNull { it.commanderId }.toSet()
                    world = world.copy(people = world.people.map {
                        if (it.id in commanders || it.aboard == fleet.id) it.copy(locationId = destination) else it
                    })
                    world = world.recordEvent(
                        EventKind.FLEET_MOVEMENT, voyage.id, "Ankunft", "${fleet.name} erreicht ${world.system(destination).name}",
                        commanders, setOfNotNull(fleet.organizationId), destination,
                    )
                    hushed = false
                    if (checkBattlesAt(destination)) battleStarted = true
                    // An attack on an orbit that has been given up is over on arrival. Duties and operations judge their own missions.
                    else world.missions.firstOrNull { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE && it.targetSystemId == destination && it.issuedBy == world.playerId && it.kind in setOf(MissionKind.ATTACK, MissionKind.INTERCEPT) && it.id != world.service.active?.mission &&
                        world.jointOperations.none { o -> o.open && fleet.id in o.fleets } && WarDesk.hostiles(world, fleet.factionId, destination).isEmpty() }?.let { m ->
                        world = world.copy(missions = world.missions.map { if (it.id == m.id) it.copy(status = MissionStatus.COMPLETED) else it })
                            .recordEvent(EventKind.READINESS, m.id, "Kein Gegner", "${fleet.name} findet über ${world.system(destination).name} keine feindlichen Schiffe mehr vor. Der Verband ist frei für neue Befehle.", setOf(world.playerId), setOfNotNull(fleet.organizationId), destination)
                    }
                }
            }
            for (order in world.orders.filter { it.status == OrderStatus.ACTIVE && it.readyHour <= hour }) {
                quietly(elsewhere(order.recipient ?: world.yardsById[order.shipyardId]?.organizationId)) { finish(order) }
            }
            for (training in world.trainingOrders.filter { it.status == OrderStatus.ACTIVE && it.readyHour <= hour }) {
                quietly(elsewhere(world.formationsById[training.targetFormationId]?.organizationId)) { finishTraining(training) }
            }
            for (emergency in world.emergencyOrders.filter { it.status == EmergencyOrderStatus.ACTIVE && it.readyHour <= hour }) {
                quietly(elsewhere(world.fleetsById[emergency.fleetId]?.organizationId)) { finishEmergency(emergency) }
            }
            for (battle in world.battles.filter { it.nextPhaseHour <= hour }) {
                val before = world
                val (updated, report, _) = CombatEngine.stepBattle(world, WarDesk.directive(world, battle), ::id)
                world = updated
                if (report != null) publish(before, report)
            }
            for (op in world.groundOperations.filter { it.nextPhaseHour <= hour }) {
                val before = world
                val (updated, report) = GroundEngine.stepOperation(world, op, ::id)
                world = updated
                if (report != null) publish(before, report, op)
            }
            evacuate()
            world = world.withoutStrandedRepairs()
            if (hour % GalacticCalendar.DAY == 0L) supply()
            secureCorridor()
            if (hour % 168 == 0L) publishTrade()
            world = WorldScheduler.expire(world)
            world = WorldScheduler.birthdays(world, previousHour)
            if (hour % GalacticCalendar.DAY == 0L) {
                world = HomeDesk.day(WorldScheduler.day(world.copy(dailyNpcCommands = emptySet())))
            }
            val planBefore = world.servicePlan
            val brought = AffairDesk.open(world) ?: TaleDesk.open(world); if (brought != null) world = brought
            world = PathDesk.tick(ServiceDesk.tick(ChatDesk.tick(EncounterDesk.tick(PostingDesk.tick(TravelRules.arrive(world))))))
            val beforeDuty = world.service.active
            val openBefore = EncounterDesk.open(world)
            world = DutyDesk.tick(world)
            world = MilitaryCommandDesk.tickStations(world, (hour - previousHour).coerceAtLeast(1L), previousHour)
            world = EmergencyRepairDesk.tickAutoRepair(world)
            val (followed, decision) = OperationDesk.tick(world)
            world = followed
            if (decision) return true
            val (staffed, report) = StaffDesk.tick(world)
            world = staffed
            // Read after the staff has reported, so that a matter and its task end in the same hour.
            val (settled, asked) = AffairDesk.tick(world)
            world = settled
            val (governed, called) = CouncilDesk.tick(world)
            world = governed
            val (told, turned) = TaleDesk.tick(world)
            world = told
            val (settledPost, decided) = SuccessionDesk.tick(world)
            world = settledPost
            val (carried, wanted) = LegacyDesk.tick(world)
            world = carried
            if (wanted || report || asked || called || turned || decided || brought != null) return true
            if (world.playerId in world.captivity && world.captivity.getValue(world.playerId).hour == world.hour) return true
            // Somebody lands where the player answers for the troops.
            if (world.groundOperations.any { it.startHour == world.hour && it.attackerFactionId != world.player.factionId && GroundEngine.concerns(world, it) }) return true
            // A finished stage or assignment needs the player. A changed timer does not.
            if (world.service.active?.done != beforeDuty?.done || world.service.active?.phase != beforeDuty?.phase) return true
            if (EncounterDesk.open(world) != openBefore) return true
            // A shared duty is over: its report comes before the next thing.
            if (world.servicePlan.open.size < planBefore.open.size) return true
            return (crisis && world.corridor.status == CorridorStatus.DISRUPTED) || battleStarted && world.battles.any { it.startHour == world.hour && WarDesk.concerns(world, it.attackerFleetIds + it.defenderFleetIds) }
        }

        private fun cancelOrdersOnControlLoss(systemId: EntityId, newControllerId: EntityId, causeId: EntityId) {
            val capturedYards = world.shipyards.filter { it.systemId == systemId && it.factionId != newControllerId }
            for (yard in capturedYards) {
                val halted = world.orders.filter { it.shipyardId == yard.id }
                for (order in halted) {
                    val refund = NavalRules.refundAmount(order, world.hour)
                    world = world.copy(orders = world.orders - order)
                    refund(order, yard.factionId, refund, causeId)
                    val label = order.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: world.hull(order.hullId).name
                    post(DispatchKind.ORDER, order.hullId, systemId, "Abgebrochen (Kontrollverlust): $label", causeId)
                    world = world.recordEvent(
                        EventKind.PRODUCTION, causeId, yard.name, "Auftrag wegen Kontrollverlust abgebrochen: $label",
                        organizations = setOfNotNull(yard.organizationId), systemId = systemId,
                    )
                }
            }
            val capturedFacilities = world.facilities.filter { facility ->
                facility.systemId == systemId &&
                    world.organizationsById[facility.organizationId]?.factionId != newControllerId
            }
            for (facility in capturedFacilities) {
                val halted = world.trainingOrders.filter { it.facilityId == facility.id }
                for (training in halted) {
                    val refund = NavalRules.trainingRefundAmount(training, world.hour)
                    world = world.copy(trainingOrders = world.trainingOrders - training)
                    refund(training, refund, causeId)
                    val label = GroundUnitCatalog.specs[training.unitTypeId]?.name ?: training.unitTypeId.value
                    post(DispatchKind.TRAINING, training.targetFormationId, systemId, "Ausbildung abgebrochen (Kontrollverlust): $label", causeId)
                    world = world.recordEvent(
                        EventKind.PRODUCTION, causeId, facility.name, "Ausbildung wegen Kontrollverlust abgebrochen: $label",
                        organizations = setOf(facility.organizationId), systemId = systemId,
                    )
                }
            }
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
            if (world.system(yard.systemId).controllerId != yard.factionId) {
                val refund = NavalRules.refundAmount(order, world.hour)
                world = world.copy(orders = world.orders - order)
                refund(order, yard.factionId, refund, order.id)
                val label = order.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: world.hull(order.hullId).name
                post(DispatchKind.ORDER, order.hullId, yard.systemId, "Abgebrochen (Kontrollverlust): $label", order.id)
                return
            }
            val sqClassId = order.squadronClassId
            if (sqClassId != null) {
                val spec = SquadronCatalog.specs.getValue(sqClassId)
                if (order.spares > 0) {
                    world = world.copy(orders = world.orders - order, shipyards = world.shipyards.map {
                        if (it.id == yard.id) it.copy(spares = it.spares + (spec.id to (it.spares[spec.id] ?: 0) + order.spares)) else it })
                    promoteYardQueue(yard.id)
                    post(DispatchKind.SQUADRON, yard.id, yard.systemId, "${order.spares} Ersatzmaschinen ${spec.name} im Depot", order.id)
                    return
                }
                // Auto-assign to first stationary friendly carrier at yard system with available hangar slots, else base reserve
                val carrier = world.fleets
                    .filter { it.factionId == yard.factionId && it.systemId == yard.systemId && it.voyage == null && !world.inBattle(it) }
                    .flatMap { world.shipsByFleet[it.id].orEmpty() }
                    .sortedBy { if (world.fleet(it.fleetId).organizationId == (order.recipient ?: yard.organizationId)) 0 else 1 }
                    .firstOrNull { ship ->
                        ship.profile.hangar > 0 && ship.canOperateHangar &&
                            world.usedHangarSlots(ship.id) + spec.hangarSlots <= ship.profile.hangar
                    }
                val serial = world.nextId
                val group = AirGroup(
                    id = id("squadron"),
                    name = "${spec.name} #$serial",
                    craftId = spec.id,
                    factionId = yard.factionId,
                    carrierShipId = carrier?.id,
                    systemId = yard.systemId,
                    strength = spec.maxStrength,
                    maxStrength = spec.maxStrength,
                    readiness = 100,
                    experience = 10,
                )
                world = world.copy(squadrons = world.squadrons + group, orders = world.orders - order)
                promoteYardQueue(yard.id)
                post(DispatchKind.SQUADRON, group.id, yard.systemId, "${group.name} einsatzbereit", order.id)
                world = world.recordEvent(
                    EventKind.PRODUCTION, order.id, yard.name, "${group.name} fertiggestellt",
                    setOf(yard.supervisorId), setOfNotNull(yard.organizationId), yard.systemId,
                )
                return
            }
            if (order.repairOf != null) {
                val ship = world.ships.singleOrNull { it.id == order.repairOf }
                if (ship == null) {
                    world = world.copy(orders = world.orders - order)
                    promoteYardQueue(yard.id)
                    return
                }
                val systems = ShipSystems.initial(ship.hullId, 100).copy(crew = ship.systems.crew, supply = ship.systems.supply, ammo = ship.systems.ammo, fuel = ship.systems.fuel)
                val mended = ship.copy(condition = 100, systems = systems, wear = 0)
                    .logged(ship, world.hour, DamageCause.REPAIRED, yard.name, yard.systemId, order.id)
                world = world.copy(orders = world.orders - order, ships = world.ships.map { if (it.id == ship.id) mended else it })
                promoteYardQueue(yard.id)
                report(ship.id, world.fleet(ship.fleetId), order.id, yard.supervisorId, "${ship.name} · Reparatur abgeschlossen")
                return
            }
            val hull = world.hull(order.hullId)
            val fleet = world.fleets.firstOrNull {
                it.organizationId == (order.recipient ?: yard.organizationId) && it.factionId == yard.factionId &&
                    it.systemId == yard.systemId && it.voyage == null && !world.inBattle(it)
            } ?: Fleet(
                id("fleet"), "Werftreserve ${world.system(yard.systemId).name}", yard.factionId, yard.systemId,
                organizationId = order.recipient ?: yard.organizationId, tier = FormationTier.RESERVE,
            ).also {
                world = world.copy(fleets = world.fleets + it)
            }
            val serial = world.nextId
            val prefix = if (world.factions.first { it.id == yard.factionId }.allegiance == Allegiance.SEPARATIST) "CS" else "RS"
            val ship = Ship(id("ship"), "$prefix ${hull.name} $serial", hull.id, fleet.id, null, 100, world.hour, stores = Logistics.EMPTY.takeIf { hull.id == Logistics.TENDER })
            world = world.copy(ships = world.ships + ship, orders = world.orders - order)
            promoteYardQueue(yard.id)
            post(DispatchKind.COMMISSIONED, ship.id, yard.systemId, cause = order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, yard.name, "${ship.name} in Dienst gestellt",
                setOf(yard.supervisorId), setOfNotNull(yard.organizationId), yard.systemId,
            )
        }

        private fun finishTraining(order: TrainingOrder) {
            val facility = world.facilitiesById.getValue(order.facilityId)
            if (world.system(facility.systemId).controllerId != order.factionId) {
                val refund = NavalRules.trainingRefundAmount(order, world.hour)
                world = world.copy(trainingOrders = world.trainingOrders - order)
                refund(order, refund, order.id)
                return
            }
            val spec = GroundUnitCatalog.specs.getValue(order.unitTypeId)
            val updatedFormations = world.groundFormations.map { f ->
                if (f.id == order.targetFormationId) {
                    val count = (f.units[spec.id] ?: 0) + 1
                    f.copy(units = f.units + (spec.id to count))
                } else f
            }
            world = world.copy(
                groundFormations = updatedFormations,
                trainingOrders = world.trainingOrders - order,
            )
            promoteTrainingQueue(facility.id)
            post(DispatchKind.TRAINING, order.targetFormationId, facility.systemId, "${spec.name} einsatzbereit", order.id)
            world = world.recordEvent(
                EventKind.PRODUCTION, order.id, facility.name, "${spec.name} ausgebildet",
                organizations = setOf(facility.organizationId), systemId = facility.systemId,
            )
        }

        private fun publishTrade() {
            if (world.systems.isEmpty()) return
            val week = world.hour / 168
            val offset = Math.floorMod(world.seed xor (week * -7046029254386353131L), world.systems.size.toLong())
            val system = world.systems[offset.toInt()]
            val amount = 120L + offset * 15L
            book(Resources(amount, 0, 0), LedgerReason.TRADE, system.id)
            post(DispatchKind.COMMERCE, system.id, system.id, amount.toString())
        }
    }
}
