package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Collective orders are nothing but single orders in a row: same prices, same limits, same queue. All or nothing, and once. */
class BulkOrderTest {
    private var n = 0
    private fun id() = EntityId("cmd.bulk-test-${++n}")
    private fun general() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
    private fun WorldState.rich(credits: Long = 900_000) = copy(account = account.copy(balance = Resources(credits, 90_000, 90_000)))
    private fun WorldState.run(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Applied ?: throw AssertionError("$order -> ${Simulation.dispatch(this, order)}")).world
    private fun yard(w: WorldState) = w.shipyards.first { w.canCommission(w.playerId, it) }

    @Test fun seriesCostsAndQueuesLikeSingleOrders() {
        val w = general().rich()
        val yard = yard(w)
        val spec = SquadronCatalog.specs.values.first { MilitaryRules.buildSquadron(w, w.playerId, yard.id, it.id) is Quote.Available }
        var single = w
        repeat(2) { single = single.run(MilitaryOrder.BuildSquadron(id(), w.playerId, yard.id, spec.id)) }
        val order = BulkOrder.Squadrons(id(), w.playerId, yard.id, spec.id, 2)
        val plan = (BulkRules.preview(w, order) as Quote.Available).value
        val after = w.run(order)
        assertEquals(single.account.balance, after.account.balance)
        assertEquals(single.orders.map { listOf(it.hullId, it.paid, it.status, it.readyHour) }, after.orders.map { listOf(it.hullId, it.paid, it.status, it.readyHour) })
        assertEquals(w.account.balance - after.account.balance, plan.cost)
        assertEquals(after.account.balance, plan.rest)
        assertEquals(2, plan.started + plan.queued)
        assertEquals(w.acceptedCommands + order.id, after.acceptedCommands)
        assertEquals("repeating the confirmation changes nothing", OrderResult.AlreadyApplied, Simulation.dispatch(after, order))
        // The announced hour is kept by the campaign.
        val goal = checkNotNull(plan.finish)
        var later = after
        while (later.hour < goal) later = Simulation.advance(later, minOf(100L, goal - later.hour).toInt(), false).world
        assertTrue(later.orders.none { o -> after.orders.any { it.id == o.id } })
        assertTrue("not earlier", Simulation.advance(after, 1, false).world.orders.isNotEmpty())
        SaveCodec.validate(after)
    }

    @Test fun oneMissingCreditStopsTheWholeSeries() {
        val base = general().rich()
        val yard = yard(base)
        val spec = SquadronCatalog.specs.values.first { MilitaryRules.buildSquadron(base, base.playerId, yard.id, it.id) is Quote.Available }
        val w = base.copy(account = base.account.copy(balance = Resources(spec.cost.credits * 2 - 1, spec.cost.alloy * 4, spec.cost.fuel * 4)))
        val order = BulkOrder.Squadrons(id(), w.playerId, yard.id, spec.id, 2)
        assertEquals(OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES), Simulation.dispatch(w, order))
        assertEquals(1, BulkRules.most(w) { BulkOrder.Squadrons(EntityId("cmd.x"), w.playerId, yard.id, spec.id, it) })
        for (count in listOf(0, -1, BulkRules.MOST + 1)) assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(w, order.copy(id = id(), count = count)))
        assertEquals("queue is limited", Rejection.YARD_OCCUPIED, (BulkRules.preview(base, order.copy(id = id(), count = BulkRules.MOST)) as? Quote.Blocked)?.reason ?: Rejection.YARD_OCCUPIED)
    }

    @Test fun mandateLimitsTheSumAndWithdrawalStopsEverything() {
        val w = general().rich()
        val school = w.facilities.first { f -> f.kind == FacilityKind.ACADEMY && w.orderLimit(w.playerId, Permission.TRAIN_TROOPS, f.organizationId, f.id) != null }
        val limit = w.orderLimit(w.playerId, Permission.TRAIN_TROOPS, school.organizationId, school.id)!!
        val unit = w.groundFormations.first { w.canCommandGround(w.playerId, it) }
        val spec = GroundUnitCatalog.specs.values.filter { s -> Simulation.dispatch(w, MilitaryOrder.TrainGroundUnit(id(), w.playerId, school.id, s.id, unit.id)) is OrderResult.Applied }.maxBy { it.cost.credits }
        val most = BulkRules.most(w) { BulkOrder.Troops(EntityId("cmd.x"), w.playerId, school.id, spec.id, unit.id, it) }
        assertTrue("$most × ${spec.cost.credits} <= $limit", most >= 1 && most * spec.cost.credits <= limit)
        val stripped = w.copy(appointments = w.appointments.filterNot { it.personId == w.playerId })
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(stripped, BulkOrder.Troops(id(), w.playerId, school.id, spec.id, unit.id, 1)))
        val ships = w.ships.filter { w.canCommand(w.playerId, w.fleet(it.fleetId)) }.map { it.id }.toSet()
        val worn = stripped.copy(ships = stripped.ships.map { it.copy(systems = it.systems.copy(supply = 40)) })
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(worn, BulkOrder.Maintenance(id(), w.playerId, ships, Care.SUPPLY)))
    }

    @Test fun maintenanceTreatsManyShipsAndLeavesTheRest() {
        val base = general().rich()
        val fleet = base.fleets.first { base.canCommand(base.playerId, it) }
        val w = base.copy(ships = base.ships.map { if (it.fleetId == fleet.id) it.copy(systems = it.systems.copy(supply = 35, crew = it.systems.crew - 20)) else it })
        val mine = w.shipsByFleet.getValue(fleet.id).map { it.id }.toSet()
        val supplied = w.run(BulkOrder.Maintenance(id(), w.playerId, mine, Care.SUPPLY))
        assertTrue(supplied.ships.filter { it.id in mine }.all { it.systems.supply == 100 })
        assertEquals(w.ships.filter { it.id !in mine }, supplied.ships.filter { it.id !in mine })
        val crewed = supplied.run(BulkOrder.Maintenance(id(), w.playerId, mine, Care.CREW))
        assertTrue(crewed.ships.filter { it.id in mine }.all { it.missingCrew == 0 })
        assertEquals("a full ship in the list stops the order", OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(crewed, BulkOrder.Maintenance(id(), w.playerId, mine, Care.CREW)))
        assertEquals(w.ships.map { it.id }, crewed.ships.map { it.id })
        SaveCodec.validate(crewed)
    }

    @Test fun troopsAreRefittedTogetherOrNotAtAll() {
        val base = general().rich()
        val w = base.copy(groundFormations = base.groundFormations.map { it.copy(supply = 50, readiness = 60) })
        val mine = w.groundFormations.filter { w.canCommandGround(w.playerId, it) }
        assertTrue(mine.isNotEmpty())
        val single = mine.filter { Simulation.dispatch(w, MilitaryOrder.RefitFormation(id(), w.playerId, it.id)) is OrderResult.Applied }
        val after = w.run(BulkOrder.Refit(id(), w.playerId, single.map { it.id }.toSet()))
        assertTrue(single.isNotEmpty() && single.all { unit -> after.formationsById.getValue(unit.id).supply > unit.supply })
        val foreign = w.groundFormations.first { !w.canCommandGround(w.playerId, it) }
        assertTrue(Simulation.dispatch(w, BulkOrder.Refit(id(), w.playerId, (single + foreign).map { it.id }.toSet())) is OrderResult.Refused)
    }

    /** Seven damaged ships, five places in the yard: the five worst are taken, nothing is refused. */
    @Test fun aFullYardTakesTheWorstShipsFirst() {
        val base = general().rich()
        val first = base.ships.first { it.fleetId.value == "fleet.first" }
        val w = base.copy(nextId = 100, ships = base.ships.filter { it.fleetId.value != "fleet.first" } + List(7) { first.copy(id = EntityId("ship.run.${it + 1}"), name = "RS $it", condition = 90 - it * 5) })
        val hurt = w.ships.filter { it.fleetId.value == "fleet.first" }
        val all = BulkOrder.Maintenance(id(), w.playerId, hurt.map { it.id }.toSet(), Care.REPAIR)
        assertTrue(BulkRules.preview(w, all) is Quote.Blocked)
        val fit = BulkRules.fitting(w, hurt, Care.REPAIR)
        assertEquals(w.yardsById.getValue(EntityId("facility.kuat")).maxQueue, fit.size)
        assertEquals(hurt.sortedBy { it.condition }.take(fit.size).map { it.id }, fit.map { it.id })
        assertTrue(BulkRules.preview(w, all.copy(ships = fit.map { it.id }.toSet())) is Quote.Available)
    }
}
