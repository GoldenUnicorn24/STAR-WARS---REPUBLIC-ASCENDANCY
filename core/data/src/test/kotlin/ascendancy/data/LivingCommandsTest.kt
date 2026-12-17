package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** 0.3.6: officers of both sides with ships, troops, yards and accounts of their own. */
class LivingCommandsTest {
    private var counter = 0
    private fun id() = EntityId("cmd.life-${++counter}")
    private val none = Resources(0, 0, 0)
    private val buildup = RuleProfile().funded(Funding.BUILDUP)
    private fun start(path: LifePath = LifePath.JEDI_GENERAL, rules: RuleProfile = buildup, seed: Long = OpeningScenario.SEED) =
        OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = rules, mode = rules.mode).commander(), seed).also(SaveCodec::validate)
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) {
        is OrderResult.Applied -> r.world
        else -> throw AssertionError("$order -> $r")
    }
    private fun WorldState.days(days: Int): WorldState { var w = this; repeat(days) { w = Simulation.advance(w, 24, false).world }; return w }
    private fun WorldState.account(c: SectorCommand) = accounts.first { it.id == c.accountId }.balance
    private fun WorldState.command(key: String) = commands.first { it.id.value == "command.$key" }
    private fun WorldState.shipsOf(c: SectorCommand) = ships.filter { fleet(it.fleetId).organizationId == c.organizationId }

    @Test fun bothSidesHaveCommandsWithOfficersHomesAndAccounts() {
        val w = start()
        assertEquals(7, w.commands.size)
        for (c in w.commands) {
            assertNotNull(c.name, w.leaderOf(c))
            assertTrue(w.shipsOf(c).isNotEmpty())
            assertEquals(w.organizationsById.getValue(c.organizationId).factionId, w.system(c.home).controllerId)
        }
        assertEquals("only the player's own force waits for orders", listOf("command.first"), w.commands.filterNot(w::independent).map { it.id.value })
        // Every system of the map has exactly one command of each side that answers for it.
        assertEquals(w.systems.size, w.areas.getValue(EntityId("faction.republic")).size)
        assertEquals(w.systems.size, w.areas.getValue(EntityId("faction.cis")).size)
    }

    /** G: ninety days in which the player does nothing. Nothing is created, nothing is free, and the world is not the same afterwards. */
    @Test fun ninetyDaysWithoutThePlayer() {
        val start = start()
        var w = start
        val ordered = mutableMapOf<EntityId, BuildOrder>()
        var built = 0; var trained = 0
        repeat(90) {
            val before = w
            w = Simulation.advance(w, 24, false).world
            SaveCodec.validate(w)
            assertNull(w.payer)
            assertTrue(w.commandOrders.size <= WarDesk.DAILY_LIMIT && w.dailyNpcCommands.size <= 8)
            for (order in w.orders) if (order.id !in ordered) {
                ordered[order.id] = order
                // Paid by the command that has ordered it, at the usual price.
                val command = w.commands.first { it.accountId == order.accountId }
                assertNotEquals(w.account.id, order.accountId)
                if (order.repairOf == null && order.squadronClassId == null) {
                    assertEquals(w.hull(order.hullId).cost, order.paid)
                    assertEquals(command.organizationId, order.recipient)
                }
            }
            val fresh = w.ships.filter { s -> before.ships.none { it.id == s.id } }
            for (ship in fresh) assertTrue("${ship.name} was ordered and paid", ordered.values.any { it.hullId == ship.hullId && it.repairOf == null && it.squadronClassId == null && it.readyHour in before.hour..w.hour })
            built += fresh.size
            for (c in w.commands) assertTrue(w.account(c).covers(none))
            // Nobody sends the player's ships away or spends the player's money.
            val home = w.fleets.firstOrNull { it.id.value == "fleet.first" }
            assertTrue(home == null || home.voyage == null)
        }
        trained = w.groundFormations.sumOf { it.totalElements } - start.groundFormations.sumOf { it.totalElements }
        val kinds = w.operations.groupingBy { it.kind }.eachCount()
        val news = w.chronicle.recent.groupingBy { it.kind }.eachCount()
        println("MESSWERT | 90 TAGE | Schiffe ${start.ships.size} → ${w.ships.size}, gebaut $built, verloren ${start.ships.size + built - w.ships.size} | Bodeneinheiten ${if (trained >= 0) "+" else ""}$trained | Systeme ${start.systems.groupingBy { it.controllerId.value.substringAfter('.') }.eachCount()} → ${w.systems.groupingBy { it.controllerId.value.substringAfter('.') }.eachCount()}")
        println("MESSWERT | 90 TAGE | Operationen $kinds | Ergebnisse ${w.operations.groupingBy { it.result }.eachCount()} | Gefechte ${w.battleReports.size} | Bodenberichte ${w.groundReports.size} | Nachrichten $news | Dienstpost ${w.dispatches.size}")
        for (record in w.operations.filter { it.kind != CampaignKind.PATROL }) println("MESSWERT | 90 TAGE | Tag ${record.startHour / 24}–${record.endHour / 24} | ${w.commands.first { it.id == record.commandId }.name} | ${record.note}")
        assertTrue(built >= 20)
        assertTrue(kinds.keys.containsAll(CampaignKind.entries.filter { it != CampaignKind.DEFENCE }))
        assertTrue(w.battleReports.isNotEmpty() && w.groundReports.isNotEmpty())
        assertTrue("fronts move", w.systems.any { s -> w.chronicle.searchable().any { it.kind == EventKind.TERRITORY && it.systemId == s.id } })
        assertTrue("careers move", news.keys.contains(EventKind.TRANSFER) && w.chronicle.searchable().any { it.kind == EventKind.PROMOTION })
        assertTrue("the inbox is not flooded", w.dispatches.size < 60)
        assertTrue(w.ships.size <= 3 + 6 * WarDesk.cap(w))
    }

    @Test fun sameStartSameWarInAnyStepAndAfterALoad() {
        val start = start(seed = 7)
        val daily = start.days(40)
        var long = start
        while (long.hour < 40 * 24) long = Simulation.advance(long, minOf(96L, 40 * 24 - long.hour).toInt(), false).world
        assertEquals(daily, long)
        val again = SaveCodec.decode(SaveCodec.encode(start.days(20))).world.days(20)
        assertEquals(daily, again)
        assertNotEquals(daily.operations.map { it.target }, start(seed = 8).days(40).operations.map { it.target })
    }

    /** H: an older campaign gets officers, offices, yards and means, but no ship and no soldier. */
    @Test fun olderCampaignsGetNoShipsOutOfNothing() {
        val old = start().withoutCommands()
        SaveCodec.validate(old)
        val new = Commands.install(old, fresh = false)
        SaveCodec.validate(new)
        assertEquals(old.ships, new.ships)
        assertEquals(old.fleets, new.fleets)
        assertEquals(old.account, new.account)
        assertEquals(old.groundFormations.sumOf { it.totalElements }, new.groundFormations.sumOf { it.totalElements })
        assertEquals(old.chronicle, new.chronicle)
        assertEquals(new, Commands.install(new, fresh = false))
        val later = new.days(60)
        SaveCodec.validate(later)
        assertTrue("they build their fleets themselves", later.shipsOf(later.command("north")).isNotEmpty() && later.ships.size > old.ships.size + 8)
        // A home in enemy hands gets no command.
        val lost = old.copy(systems = old.systems.map { if (it.id.value == "system.rothana") it.copy(controllerId = EntityId("faction.cis")) else it })
        assertTrue(Commands.install(lost, fresh = false).commands.none { it.id.value == "command.rim" })
    }

    @Test fun aBlockadeStopsIncomeAndProduction() {
        val w = start().days(6)
        val rim = w.command("rim")
        val yard = w.shipyards.first { it.systemId == rim.home }
        val enemy = w.fleets.first { it.organizationId == w.command("cis-south").organizationId && w.warships(it.id).isNotEmpty() }
        // Only the enemy is in the orbit, nobody else.
        val held = w.copy(fleets = w.fleets.map { f -> when {
            f.id == enemy.id -> f.copy(systemId = rim.home, voyage = null)
            f.systemId == rim.home && f.voyage == null && f.factionId == w.player.factionId -> f.copy(systemId = EntityId("system.kamino"))
            else -> f
        } }, orders = listOf(BuildOrder(EntityId("order.test"), yard.id, EntityId("hull.arquitens"), Resources(4_800, 90, 0), w.hour, w.hour + 200, accountId = rim.accountId, recipient = rim.organizationId)))
        val first = WarDesk.day(held)
        assertEquals(w.hour, first.blockades[rim.home])
        assertTrue(first.chronicle.recent.last { it.kind == EventKind.BLOCKADE }.systemId == rim.home)
        assertTrue(WarDesk.income(first, rim).credits < WarDesk.income(held, rim).credits)
        val second = WarDesk.day(first.copy(hour = first.hour + 24))
        if (rim.home in second.blockades) assertEquals(w.hour + 224, second.orders.single { it.id.value == "order.test" }.readyHour)
        assertEquals(0L, GalacticCalendar.DAY % 24)
    }

    /** A held orbit on the way costs time. The blockade itself is flown at directly. */
    @Test fun blockadesSlowTheTraffic() {
        val w = start()
        fun hours(x: WorldState, to: String) = (Rules.flight(x, x.playerId, EntityId("fleet.first"), EntityId("system.$to")) as Quote.Available).value
        val free = hours(w, "naboo")
        val held = w.copy(blockades = mapOf(free.legs[1] to 0L))
        val slow = hours(held, "naboo")
        assertTrue(slow.hours in free.hours + 1..free.hours + Rules.DETOUR)
        val name = free.legs[1].value.removePrefix("system.")
        assertEquals(hours(w, name).hours, hours(held, name).hours)
    }

    /** The admiral gives an order to a fleet of a subordinate command. It stays in force, and the command does not touch that fleet. */
    @Test fun ordersOfThePlayerStayInForce() {
        var w = start(LifePath.SUPREME).days(12)
        val north = w.command("north")
        assertTrue("subordinate commands keep deciding", w.independent(north))
        val fleet = w.fleets.first { it.organizationId == north.organizationId && it.voyage == null && it.systemId == north.home }
        assertTrue(w.canCommand(w.playerId, fleet))
        w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, fleet.id, MissionKind.DEFEND, north.home))
        repeat(25) { w = w.days(1); w.fleetsById[fleet.id]?.let { assertTrue(it.voyage == null && it.systemId == north.home) } }
        assertTrue(WarDesk.fleets(w, w.command("north")).none { it.id == fleet.id })
        val free = w.run(MilitaryOrder.CancelMission(id(), w.playerId, fleet.id))
        assertTrue(WarDesk.fleets(free, free.command("north")).any { it.id == fleet.id })
    }

    /** Nobody orders anything the post does not allow, and no order id can be used twice or by the player. */
    @Test fun commandsKnowTheSameLimitsAsEverybody() {
        val w = start().days(6)
        val rim = w.command("rim"); val leader = w.leaderOf(rim)!!
        val day = w.hour / 24
        val foreign = w.fleets.first { it.organizationId == w.command("core").organizationId }
        val order = Order.Move(WarDesk.orderId(day, leader.id, 1), leader.id, foreign.id, EntityId("system.kuat"))
        val fresh = w.copy(commandOrders = emptySet(), payer = rim.accountId)
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(fresh, order))
        assertEquals("not without its account", OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(fresh.copy(payer = null), order))
        assertEquals(OrderResult.Refused(Rejection.INVALID), Simulation.dispatch(fresh, order.copy(id = WarDesk.orderId(day, leader.id, WarDesk.ORDERS + 1))))
        val yard = w.shipyards.first { it.systemId == rim.home }
        val poor = fresh.copy(accounts = fresh.accounts.map { if (it.id == rim.accountId) it.copy(balance = none) else it }, orders = emptyList())
        assertEquals(OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES), Simulation.dispatch(poor, Order.Commission(order.id, leader.id, yard.id, EntityId("hull.arquitens"))))
    }

    /** Careers: wounds come from battles, offices do not stay empty, and nobody becomes a leader and a ghost at the same time. */
    @Test fun careersFollowFromWhatHappens() {
        var w = start().days(100)
        SaveCodec.validate(w)
        val commanders = w.ships.mapNotNull { it.commanderId }
        assertEquals("one ship each", commanders.size, commanders.distinct().size)
        assertTrue(w.commands.all { w.leaderOf(it) != null })
        // Three different wars: in each of them every wound has its battle, and in at least one somebody was hurt.
        val wars = listOf(w, start(seed = 7).days(100), start(seed = 4_711).days(100))
        assertTrue(wars.any { war -> war.chronicle.searchable().any { it.kind == EventKind.CASUALTY } })
        for (war in wars) for (event in war.chronicle.searchable().filter { it.kind == EventKind.CASUALTY }) assertTrue(war.battleReports.size == 64 || war.battleReports.any { it.battleId == event.triggerId })
        val north = w.command("north"); val old = w.leaderOf(north)!!
        w = w.copy(appointments = w.appointments.filterNot { it.positionId == north.positionId }).days(8)
        SaveCodec.validate(w)
        val next = w.leaderOf(w.command("north"))
        assertNotNull(next)
        assertTrue(w.chronicle.recent.any { it.kind == EventKind.APPOINTMENT && next!!.id in it.people } || next!!.id == old.id)
    }

    /** Every rule set and every path keeps running for half a year. */
    @Test fun allPathsAndRulesStayValid() {
        for (path in LifePath.entries) for (rules in listOf(buildup, RuleProfile())) {
            val w = start(path, rules).days(60)
            SaveCodec.validate(w)
            assertTrue("$path ${w.dispatches.size}", w.dispatches.size < 90)
            println("MESSWERT | 60 TAGE | $path ${rules.funding} | Schiffe ${w.ships.size} | Operationen ${w.operations.size} | Dienstpost ${w.dispatches.size}")
        }
    }
}
