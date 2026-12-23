package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

class SimulationTest {
    private val start = OpeningScenario.create(CommanderDraft("Ada Sol", EntityId("system.coruscant"), 34, "sie/ihr"))
    private val fleet = EntityId("fleet.first")
    private val yard = EntityId("facility.kuat")
    private val cruiser = EntityId("hull.arquitens")
    private val vulpter = EntityId("system.vulpter")
    private val anaxes = EntityId("system.anaxes")

    @Test
    fun shipyardDebitsOnceAndAddsShipOnlyAtCompletion() {
        val order = Order.Commission(EntityId("cmd.001"), start.playerId, yard, cruiser)
        val paid = apply(start, order)
        // 14.000 less the price of an Arquitens, which costs 5.600 and 105 since the balance of 1.1.0.
        assertEquals(Resources(8_400, 155, 180), paid.account.balance)
        assertEquals(48, paid.orders.single().readyHour)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(paid, order))
        assertEquals(1, paid.ledger.size)
        val before = Simulation.advance(paid, 47, pauseAtCrisis = false).world
        assertEquals(start.ships.size, before.ships.size)
        val after = Simulation.advance(before, 1, pauseAtCrisis = false).world
        assertEquals(start.ships.size + 1, after.ships.size)
        assertTrue(after.orders.isEmpty())
        val ship = after.ships.last()
        assertEquals(cruiser, ship.hullId)
        assertEquals(fleet, ship.fleetId)
        assertEquals(DispatchKind.COMMISSIONED, after.dispatches.last().kind)
        assertEquals(9_120, after.account.balance.credits)
    }

    @Test
    fun rejectedCommandsKeepResourcesAndAssignments() {
        val venator = Order.Commission(EntityId("cmd.expensive"), start.playerId, yard, EntityId("hull.venator"))
        assertEquals(OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES), Simulation.dispatch(start, venator))
        val npc = Order.Commission(EntityId("cmd.npc"), EntityId("person.vey"), yard, cruiser)
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(start, npc))
        val flight = Order.Move(EntityId("cmd.npc-flight"), EntityId("person.vey"), fleet, anaxes)
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(start, flight))
        assertEquals(Resources(14_000, 260, 180), start.account.balance)
        assertTrue(start.orders.isEmpty())
        assertNull(start.fleet(fleet).voyage)
    }

    @Test
    fun shipyardRespectsMultiSlotAndRejectsWhenQueueIsFull() {
        val rich = start.copy(account = start.account.copy(balance = Resources(100_000, 2_000, 500)))
        val kuatYard = rich.yardsById.getValue(yard)
        var current = rich
        repeat(kuatYard.maxQueue) { idx ->
            current = apply(current, Order.Commission(EntityId("cmd.slot-$idx"), rich.playerId, yard, cruiser))
        }
        assertEquals(kuatYard.slots, current.activeOrdersAt(yard).size)
        assertEquals(kuatYard.maxQueue - kuatYard.slots, current.queuedOrdersAt(yard).size)
        val overflow = Order.Commission(EntityId("cmd.overflow"), current.playerId, yard, cruiser)
        assertEquals(OrderResult.Refused(Rejection.YARD_OCCUPIED), Simulation.dispatch(current, overflow))
        assertEquals(kuatYard.maxQueue, current.orders.size)
    }

    @Test
    fun fleetTravelsForExactHoursAndOnlyStopsAtDestination() {
        val command = Order.Move(EntityId("cmd.voyage"), start.playerId, fleet, vulpter)
        val departed = apply(start, command)
        assertEquals(168, departed.account.balance.fuel)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(departed, command))
        assertEquals(28L, departed.fleet(fleet).voyage?.arrivalHour)
        val inTransit = Simulation.advance(departed, 27).world
        assertEquals(EntityId("system.kuat"), inTransit.fleet(fleet).systemId)
        assertNotNull(inTransit.fleet(fleet).voyage)
        assertEquals(
            OrderResult.Refused(Rejection.IN_TRANSIT),
            Simulation.dispatch(inTransit, command.copy(id = EntityId("cmd.midflight"), destination = anaxes)),
        )
        val arrived = Simulation.advance(inTransit, 1).world
        assertEquals(vulpter, arrived.fleet(fleet).systemId)
        assertNull(arrived.fleet(fleet).voyage)
        assertEquals(DispatchKind.ARRIVAL, arrived.dispatches.last().kind)
    }

    @Test
    fun shipDetachesWithoutDuplicationAndUsesItsOwnFuel() {
        val ship = start.shipsByFleet.getValue(fleet).last()
        val departure = apply(start, Order.Move(EntityId("cmd.split"), start.playerId, fleet, anaxes, ship.id))
        assertEquals(176, departure.account.balance.fuel)
        assertEquals(start.ships.map { it.id }, departure.ships.map { it.id })
        assertEquals(2, departure.ships.count { it.fleetId == fleet })
        val detached = departure.fleets.single { it.id !in start.fleetsById }
        assertEquals(detached.id, departure.ships.single { it.id == ship.id }.fleetId)
        val arrived = Simulation.advance(departure, 20).world
        assertEquals(anaxes, arrived.fleet(detached.id).systemId)
        assertEquals(EntityId("system.kuat"), arrived.fleet(fleet).systemId)
    }

    @Test
    fun blockedDestinationAndStaleQuoteCannotChargeResources() {
        val denied = Order.Move(EntityId("cmd.blocked"), start.playerId, fleet, EntityId("system.geonosis"))
        assertEquals(OrderResult.Refused(Rejection.NO_ROUTE), Simulation.dispatch(start, denied))
        val old = denied.copy(destination = vulpter, expectedPlan = FlightPlan(listOf(vulpter), 28, 12))
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(start, old))
        assertEquals(180, start.account.balance.fuel)
    }

    @Test
    fun crisisPausesAtTheTriggerAndAnEscortRestoresSupply() {
        val crisis = Simulation.advance(start, 100)
        assertTrue(crisis.crisis)
        assertEquals(start.corridor.disruptionHour, crisis.world.hour)
        assertEquals(176, crisis.world.account.balance.fuel)
        assertEquals(DispatchKind.DISRUPTION, crisis.world.dispatches.last().kind)
        val departed = apply(crisis.world, Order.Move(EntityId("cmd.relief"), start.playerId, fleet, vulpter))
        val secured = Simulation.advance(departed, 28).world
        assertEquals(CorridorStatus.SECURED, secured.corridor.status)
        assertEquals(DispatchKind.RELIEF, secured.dispatches.last().kind)
        assertEquals(Resources(900, 0, 24), secured.ledger.last().change)
    }

    @Test
    fun orderCompletesInNewReserveWhenNoFleetIsAtKuat() {
        val ordered = apply(start, Order.Commission(EntityId("cmd.yard"), start.playerId, yard, cruiser))
        val left = apply(ordered, Order.Move(EntityId("cmd.out"), start.playerId, fleet, anaxes))
        val done = Simulation.advance(left, 48, pauseAtCrisis = false).world
        val reserve = done.fleets.single { it.id !in start.fleetsById }
        assertEquals(EntityId("system.kuat"), reserve.systemId)
        assertEquals(reserve.id, done.ships.last().fleetId)
        assertEquals(3, done.ships.count { it.fleetId == fleet })
    }

    @Test
    fun pauseIsIdentityAndPartitioningTimeDoesNotChangeTheWorld() {
        assertSame(start, Simulation.advance(start, 0).world)
        val all = Simulation.advance(start, 100, pauseAtCrisis = false).world
        val sliced = (1..100).fold(start) { world, _ -> Simulation.advance(world, 1, pauseAtCrisis = false).world }
        assertEquals(all, sliced)
        assertTrue(all.account.balance.covers(Resources(0, 0, 0)))
    }

    @Test
    fun longSimulationsPreserveBalancesAndEntitiesAcrossSeeds() {
        for (seed in listOf(7L, OpeningScenario.SEED, -80L)) {
            var world = OpeningScenario.create(CommanderDraft("Ada Sol", start.player.origin, 34, ""), seed)
            // The enemy may attack the fleet in Kuat. What the base then delivers is the only thing that costs anything.
            // A patrol may also reopen the corridor at Vulpter, which pays once.
            var supplied = Resources(0, 0, 0)
            for (years in listOf(1, 5, 20)) {
                val limit = years * 365L * 24L
                while (world.hour < limit) {
                    val before = world.hour
                    world = Simulation.advance(world, minOf(100L, limit - world.hour).toInt(), false).world
                    supplied = world.ledger.filter { it.hour > before && it.reason in setOf(LedgerReason.RESUPPLY, LedgerReason.RELIEF) }.fold(supplied) { sum, it -> sum + it.change }
                }
                assertEquals(limit, world.hour)
                assertTrue("$supplied", supplied.alloy in -600..0 && supplied.fuel <= 24)
                assertEquals(260 + limit / 24 * 12 + supplied.alloy, world.account.balance.alloy)
                assertEquals(160 + limit / 24 * 8 + supplied.fuel, world.account.balance.fuel)
                assertEquals(world.account.balance, world.ledger.fold(start.account.balance + world.archivedLedger) { a, e -> a + e.change })
                assertTrue(world.ledger.size <= 1024)
                assertTrue(world.chronicle.recent.size <= 512)
                assertEquals(world.ledger.size, world.ledger.map { it.id }.toSet().size)
                assertEquals(world.dispatches.size, world.dispatches.map { it.id }.toSet().size)
                assertTrue(world.ships.all { it.fleetId in world.fleetsById })
                assertTrue(world.accounts.all { it.balance.covers(Resources(0, 0, 0)) })
            }
        }
    }

    @Test
    fun overflowingAllocationCannotProduceNegativeCredits() {
        val full = start.copy(account = start.account.copy(balance = Resources(Long.MAX_VALUE, 260, 180)))
        assertThrows(ArithmeticException::class.java) {
            Simulation.advance(full, 24, pauseAtCrisis = false)
        }
        assertEquals(0, full.hour)
        assertEquals(Long.MAX_VALUE, full.account.balance.credits)
        assertTrue(full.ledger.isEmpty())
    }

    private fun apply(world: WorldState, order: Order): WorldState =
        (Simulation.dispatch(world, order) as OrderResult.Applied).world
}
