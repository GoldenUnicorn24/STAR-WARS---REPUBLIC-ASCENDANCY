package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

internal fun formatThreeFixture() = requireNotNull(SaveCodecTest::class.java.getResourceAsStream("/legacy/v022-active.json")).use { it.readBytes() }

class NavalTest {
    private val start = OpeningScenario.create(CommanderDraft("Ari Sol", EntityId("system.kuat"), 34, ""))
    private val actor = start.playerId
    private val fleet = start.fleets.first().id
    private val yard = start.shipyards.first().id
    private val ship = start.ships.first()
    private val anaxes = EntityId("system.anaxes")
    private val zero = Resources(0, 0, 0)

    private fun reload(world: WorldState): WorldState {
        val read = SaveCodec.decode(SaveCodec.encode(world))
        assertEquals(world, read.world)
        assertFalse(read.needsBackup)
        return read.world
    }

    private fun apply(world: WorldState, order: Order): WorldState {
        val changed = reload((Simulation.dispatch(world, order) as OrderResult.Applied).world)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(changed, order))
        assertTrue(changed.account.balance.covers(zero))
        return changed
    }

    @Test
    fun actualPremiumThreeKeepsPortraitFlightAndPaidOrder() {
        val read = SaveCodec.decode(formatThreeFixture())
        assertEquals(3, read.sourceVersion)
        assertTrue(read.needsBackup)
        val world = reload(read.world)
        assertNotNull(world.portrait)
        assertEquals(10, world.hulls.size)
        assertEquals(3, world.ships.size)
        assertEquals(Resources(10800, 195, 168), world.account.balance)
        assertEquals(20L, world.fleet(fleet).voyage?.arrivalHour)
        assertEquals(Resources(3200, 65, 0), world.orders.single().paid)
        val done = reload(Simulation.advance(world, 28).world)
        assertEquals(anaxes, done.fleet(fleet).systemId)
        assertEquals(4, done.ships.size)
        assertEquals(4, Simulation.advance(done, 100, false).world.ships.size)
    }

    @Test
    fun rightsYardsAndCreativeClasses() {
        val corellia = start.yardsById.getValue(EntityId("facility.corellia-yard"))
        val creative = start.copy(rules = RuleProfile(mode = GameMode.CREATIVE))
        for (hull in start.hulls) {
            val command = Order.Commission(EntityId("cmd.new"), actor, yard, hull.id)
            val access = NavalCatalog.permitted(start, start.shipyards.first(), hull)
            assertEquals(hull.id.value in setOf("hull.acclamator", "hull.consular", "hull.venator", "hull.arquitens", "hull.pelta"), access)
            if (!access) assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(start, command))
            assertTrue(NavalCatalog.permitted(creative, corellia, hull))
            val rich = creative.copy(rules = creative.rules.copy(unlimitedResources = true))
            val paid = apply(rich, command)
            val done = reload(Simulation.advance(Simulation.advance(paid, 100, false).world, 100, false).world)
            // The independent commands build with their own money at the same time.
            val repShipsStart = start.ships.filter { start.attended(start.fleet(it.fleetId)) }
            val repShipsDone = done.ships.filter { done.attended(done.fleet(it.fleetId)) }
            assertEquals(hull.id, repShipsDone.last().hullId)
            assertEquals(repShipsStart.size + 1, repShipsDone.size)
        }
        assertTrue(NavalCatalog.permitted(start, corellia, start.hull(EntityId("hull.cr90"))))
    }

    @Test
    fun splitRenameTransferMergeAndRefusals() {
        val split = Reform(EntityId("cmd.split"), actor, fleet, ReformKind.SPLIT, setOf(ship.id), name = "Aurora")
        assertEquals(Rejection.AUTHORITY, NavalRules.check(start, split.copy(actor = EntityId("person.vey"))))
        val separated = apply(start, split)
        val target = separated.fleets.last().id
        val renamed = apply(separated, Reform(EntityId("cmd.rename"), actor, target, ReformKind.RENAME, name = "Nova"))
        val transfer = Reform(EntityId("cmd.transfer"), actor, target, ReformKind.TRANSFER, setOf(ship.id), fleet)
        assertEquals(Rejection.INVALID, NavalRules.check(renamed, transfer.copy(target = target)))
        val flying = apply(renamed, Order.Move(EntityId("cmd.fly"), actor, target, anaxes))
        assertEquals(Rejection.IN_TRANSIT, NavalRules.check(flying, transfer))
        assertEquals(Rejection.NOT_PRESENT, NavalRules.check(Simulation.advance(flying, 20).world, transfer))
        val empty = apply(renamed, transfer)
        assertTrue(Rules.flight(empty, actor, target, anaxes) is Quote.Blocked)
        val merged = apply(empty, Reform(EntityId("cmd.merge"), actor, target, ReformKind.MERGE, target = fleet))
        assertEquals(start.ships, merged.ships)
        assertEquals(start.fleets, merged.fleets)
        assertEquals(start.account, merged.account)
        assertFalse(merged.dispatches.any { it.subjectId == target })
    }

    @Test
    fun wearShortageRepairAndPause() {
        val worn = ship.copy(systems = ship.systems.copy(supply = 0, fuel = 30), wear = 60)
        // With automatic supply the base would fill the ship by itself.
        val world = apply(start.copy(ships = listOf(worn) + start.ships.drop(1)), Order.SetSupply(EntityId("cmd.manual"), actor, fleet, false))
        val flight = Rules.flight(world, actor, fleet, anaxes, ship.id) as Quote.Available
        assertTrue(flight.value.fuel > 4)
        val service = Maintain(EntityId("cmd.repair"), actor, ship.id, yard)
        val poor = world.copy(account = world.account.copy(balance = zero))
        assertEquals(OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES), Simulation.dispatch(poor, service))
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(world, service.copy(actor = EntityId("person.vey"))))
        val paid = apply(world, service)
        assertEquals(start.account.balance - ship.repairCost, paid.account.balance)
        assertEquals(paid, Simulation.advance(paid, 0).world)
        assertTrue(Rules.flight(paid, actor, fleet, anaxes) is Quote.Blocked)
        assertEquals(OrderResult.Refused(Rejection.YARD_OCCUPIED), Simulation.dispatch(paid, service.copy(id = EntityId("cmd.repair-dup"))))
        assertEquals(Rejection.YARD_OCCUPIED, NavalRules.check(paid, Reform(EntityId("cmd.test"), actor, fleet, ReformKind.SPLIT, setOf(ship.id), name = "Test")))
        val done = reload(Simulation.advance(paid, 100, false).world)
        assertEquals(0, done.ships.first().damage)
        assertEquals(0, done.ships.first().systems.supply)
        assertEquals(1, done.ledger.count { it.reason == LedgerReason.REPAIR })
        assertEquals(1, done.dispatches.count { it.detail?.contains("Reparatur abgeschlossen") == true })
        val supplied = apply(done, Maintain(EntityId("cmd.stock"), actor, ship.id))
        assertEquals(100, supplied.ships.first().readiness)
        assertEquals(done.account.balance.fuel - 170, supplied.account.balance.fuel)
        assertThrows(IllegalArgumentException::class.java) {
            SaveCodec.validate(world.copy(ships = listOf(ship.copy(systems = ship.systems.copy(supply = -1))) + world.ships.drop(1)))
        }
    }
}
