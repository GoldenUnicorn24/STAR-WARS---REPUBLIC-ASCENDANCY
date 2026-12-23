package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Supply, wear, damage files and hangars. Acceptance A, B and C of 0.3.6. */
class LogisticsTest {
    private val first = EntityId("fleet.first")
    private val kuat = EntityId("system.kuat")
    private val yard = EntityId("facility.kuat")
    private var n = 0
    private fun id() = EntityId("cmd.log-${++n}")

    private fun start() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander().let { it.copy(rules = it.rules.funded(Funding.BUILDUP)) }).also(SaveCodec::validate)
    private fun WorldState.run(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Applied ?: throw AssertionError("$order -> ${Simulation.dispatch(this, order)}")).world.also(SaveCodec::validate)
    private fun WorldState.refused(order: Order) = (Simulation.dispatch(this, order) as OrderResult.Refused).reason
    private fun WorldState.on(hours: Int): WorldState { var w = this; repeat(hours / 12) { w = Simulation.advance(w, 12, false).world }; SaveCodec.validate(w); return w }
    private fun WorldState.arrive(fleet: EntityId = first): WorldState { var w = this; while (w.fleet(fleet).voyage != null) w = w.on(12); return w }
    /** A peaceful world: nobody attacks, so every change comes from the rules of supply. */
    private fun peace(w: WorldState) = w.copy(ships = w.ships.filter { w.fleet(it.fleetId).factionId != EntityId("faction.cis") }, squadrons = w.squadrons.filter { it.factionId != EntityId("faction.cis") },
        people = w.people.map { it.copy(aboard = it.aboard?.takeIf { f -> w.fleet(f).factionId.value != "faction.cis" }) })

    private fun force(venators: Int, escorts: Int, peltas: Int): WorldState {
        val base = peace(start())
        fun ships(hull: String, count: Int) = List(count) { i -> Ship(EntityId("ship.test-$hull-$i"), "RS ${hull.replaceFirstChar(Char::uppercase)} $i", EntityId("hull.$hull"), first, null, 100, 0,
            stores = Logistics.CAPACITY.takeIf { hull == "pelta" }) }
        val mine = ships("venator", venators) + ships("arquitens", escorts) + ships("pelta", peltas)
        return base.copy(ships = base.ships.filter { it.fleetId != first } + mine, squadrons = base.squadrons.filter { s -> s.carrierShipId == null || base.ships.none { it.id == s.carrierShipId && it.fleetId == first } }).also(SaveCodec::validate)
    }

    @Test fun ordinaryJumpsCostFuelAndMaintenanceButNeverTheHull() {
        var w = peace(start())
        val before = w.shipsByFleet.getValue(first).associate { it.id to listOf(it.condition, it.systems.engines, it.systems.hyperdrive, it.systems.weapons) }
        var legs = 0
        for (goal in listOf("system.corellia", "system.coruscant", "system.kamino", "system.kuat", "system.anaxes", "system.kuat")) {
            val order = Order.Move(id(), w.playerId, first, EntityId(goal))
            val plan = (Rules.flight(w, w.playerId, first, EntityId(goal)) as Quote.Available).value
            legs += plan.legs.size - 1
            w = w.run(order)
            assertTrue("fuel was burned", w.shipsByFleet.getValue(first).all { it.systems.fuel < 100 })
            w = w.arrive()
            for (ship in w.shipsByFleet.getValue(first)) assertEquals("${ship.name} after $goal", before.getValue(ship.id), listOf(ship.condition, ship.systems.engines, ship.systems.hyperdrive, ship.systems.weapons))
        }
        assertTrue("$legs jumps", legs >= 12)
        assertTrue(w.shipsByFleet.getValue(first).all { it.systems.shields == 100 })
        // Nothing new stands in the files, because nothing happened.
        assertTrue(w.shipsByFleet.getValue(first).all { ship -> ship.history.all { it.cause == DamageCause.INITIAL } })
        assertTrue("the base worked off the maintenance", w.on(96).shipsByFleet.getValue(first).all { it.wear == 0 })
    }

    @Test fun theSupplyShipsCarryALongVoyageAndRunDry() {
        // Far from any base: a neutral orbit.
        val neutral = EntityId("system.vulpter")
        fun days(w: WorldState, limit: Int): Int { var s = w; var d = 0; while (d < limit && s.shipsByFleet.getValue(first).all { minOf(it.systems.supply, it.systems.ammo) >= 60 }) { s = s.on(24); d++ }; return d }
        fun station(w: WorldState) = w.copy(fleets = w.fleets.map { if (it.id == first) it.copy(systemId = neutral) else it }, people = w.people.map { if (it.aboard == first) it.copy(locationId = neutral) else it },
            squadrons = w.squadrons.map { s -> if (s.carrierShipId != null && w.ships.any { it.id == s.carrierShipId && it.fleetId == first }) s.copy(systemId = neutral) else s })
        val none = days(station(force(3, 4, 0)), 120)
        val one = days(station(force(3, 4, 1)), 120)
        val two = days(station(force(3, 4, 2)), 120)
        val large = days(station(force(10, 8, 1)), 120)
        println("MESSWERT | NACHSCHUB | 3 Venator 4 Arquitens | ohne Pelta $none Tage, eine $one, zwei $two | 10 Venator 8 Arquitens mit einer $large")
        assertTrue(none in 15..25 && one > none + 12 && two > one + 12 && large < one)
        val state = LogisticsDesk.state(station(force(3, 4, 1)), station(force(3, 4, 1)).fleet(first))
        assertEquals(SupplySource.TENDER, state.source)
        assertTrue(state.adequate && state.days!! in 40..80 && state.next?.travel != null)
        assertFalse(LogisticsDesk.state(station(force(20, 10, 1)), station(force(20, 10, 1)).fleet(first)).adequate)
    }

    @Test fun nothingIsHandedOutThatWasNotThereAndABaseIsPaid() {
        var w = force(2, 2, 1)
        w = w.copy(fleets = w.fleets.map { if (it.id == first) it.copy(systemId = EntityId("system.vulpter")) else it }, people = w.people.map { if (it.aboard == first) it.copy(locationId = EntityId("system.vulpter")) else it })
        w = w.copy(ships = w.ships.map { if (it.fleetId == first) it.copy(systems = it.systems.copy(ammo = 20, supply = 30, fuel = 40)) else it })
        fun units(x: WorldState) = x.shipsByFleet.getValue(first).sumOf { s -> s.weight * (s.systems.ammo + s.systems.supply + s.systems.fuel) + s.hold.total }
        fun goods(x: WorldState) = x.shipsByFleet.getValue(first).sumOf { it.weight * Logistics.DAILY }
        val balance = w.account.balance
        for (day in 1..20) {
            val next = w.on(24)
            assertTrue("day $day: ${units(w)} -> ${units(next)}", units(next) <= units(w) - 0 && units(next) >= units(w) - goods(w) - 8 * w.shipsByFleet.getValue(first).size * 3)
            assertTrue(next.shipsByFleet.getValue(first).single { it.tender }.hold.valid)
            w = next
        }
        assertTrue(w.ledger.none { it.reason == LedgerReason.RESUPPLY })
        // Home at Kuat the same fleet is filled, and the account pays for what was missing.
        val home = w.copy(fleets = w.fleets.map { if (it.id == first) it.copy(systemId = kuat) else it }, people = w.people.map { if (it.aboard == first) it.copy(locationId = kuat) else it })
        val missing = home.shipsByFleet.getValue(first).fold(Stores()) { sum, s -> sum + Stores((100 - s.systems.ammo) * s.weight, 0, (100 - s.systems.supply) * s.weight) + (if (s.tender) Logistics.CAPACITY - s.hold else Stores()) }
        val full = home.on(24)
        assertTrue(full.shipsByFleet.getValue(first).all { it.systems.run { minOf(ammo, fuel, supply) } == 100 })
        assertEquals(Logistics.CAPACITY, full.shipsByFleet.getValue(first).single { it.tender }.hold)
        val paid = full.ledger.last { it.reason == LedgerReason.RESUPPLY }.change
        assertTrue("$paid for $missing", -paid.credits in Logistics.price(missing).credits..Logistics.price(missing).credits + 400)
        assertTrue(balance.credits < w.account.balance.credits)
        // Without money nothing is delivered, and nothing goes below zero.
        val poor = home.copy(account = home.account.copy(balance = Resources(0, 0, 0)), rules = home.rules.funded(Funding.STANDARD))
        val after = Simulation.advance(poor, 24 - (poor.hour % 24).toInt(), false).world
        assertTrue(after.account.balance.credits >= 0 && after.shipsByFleet.getValue(first).any { it.systems.ammo < 100 })
    }

    @Test fun supplyCanBePausedAndAFleetOfSupplyShipsIsNoWarFleet() {
        var w = force(0, 0, 2)
        assertEquals(Rejection.SUPPORT_ONLY, w.refused(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.ATTACK, EntityId("system.umbara"))))
        assertEquals(Rejection.SUPPORT_ONLY, w.refused(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.PATROL, kuat)))
        assertEquals(1, CombatEngine.fleetPower(w, setOf(first)))
        w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.TRANSPORT, EntityId("system.corellia")))
        val paused = force(1, 0, 1).run(Order.SetSupply(id(), w.playerId, first, false))
        val hungry = paused.copy(ships = paused.ships.map { if (it.fleetId == first) it.copy(systems = it.systems.copy(ammo = 50)) else it }).on(48)
        assertTrue(hungry.shipsByFleet.getValue(first).all { it.systems.ammo == 50 } && hungry.fleet(first).supply!!.source == SupplySource.PAUSED)
        val citizen = OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol").commander())
        assertEquals(Rejection.AUTHORITY, citizen.refused(Order.SetSupply(id(), citizen.playerId, first, false)))
    }

    @Test fun supplyShipsWithoutEscortRunFromWarships() {
        val umbara = EntityId("system.umbara")
        val base = start()
        val lone = base.copy(fleets = base.fleets.map { if (it.id == first) it.copy(systemId = umbara) else it }, people = base.people.map { if (it.aboard == first) it.copy(locationId = umbara) else it },
            squadrons = base.squadrons.filter { it.carrierShipId == null }, ships = base.ships.filter { it.fleetId != first || it.tender })
        val after = Simulation.advance(lone, 1, false).world
        SaveCodec.validate(after)
        assertTrue("no battle against transports", after.battles.isEmpty() && after.battleReports.isEmpty())
        val rest = after.tenders(first)
        assertTrue(rest.isEmpty() || after.fleet(first).systemId != umbara)
        assertTrue(after.dispatches.any { it.kind == DispatchKind.NAVAL && "ohne Geleit" in it.detail.orEmpty() })
    }

    @Test fun everyLossOfAStaffBattleIsInTheFiles() {
        var w = start().let { it.copy(circle = CircleMode.NONE) }
        w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, first, MissionKind.ATTACK, EntityId("system.umbara")))
        while (w.contacts().isEmpty()) w = Simulation.advance(w, 12, true).world
        val before = w.ships.associateBy { it.id }
        val tender = w.tenders(first).single()
        val battle = w.contacts().single().id
        assertTrue(w.contacts().single().roster.none { it.classId == Logistics.TENDER })
        while (w.battleReports.none { it.battleId == battle }) w = Simulation.advance(w, 4, false).world
        SaveCodec.validate(w)
        val report = w.battleReports.single { it.battleId == battle }
        assertEquals(report.attackerShipsBefore, report.staff.count { it.attacker && it.carrier == null })
        for (record in report.staff.filter { it.carrier == null }) {
            val old = before.getValue(record.id); val now = w.ships.find { it.id == record.id }
            assertEquals(old.condition, record.before); assertEquals(now?.condition ?: 0, record.after)
            if (now == null) continue
            val entry = now.history.last { it.sourceId == battle }
            assertEquals(old.condition - now.condition, entry.loss[ShipPart.HULL] ?: 0)
            assertEquals(old.systems.weapons - now.systems.weapons, entry.loss[ShipPart.WEAPONS] ?: 0)
            assertTrue(entry.cause == DamageCause.BATTLE && entry.systemId == report.systemId && now.systems.ammo < 100)
        }
        // The victorious fleet's supply ship saw nothing of it.
        if (report.victorFactionId == w.player.factionId) assertEquals(tender.condition, w.tenders(first).single().condition)
    }

    @Test fun squadronsAreServicedAndLossesNeedRealCraft() {
        val base = peace(start())
        val group = base.fleetSquadrons(first).first { it.spec.duty == SquadronRole.SUPERIORITY }
        val idle = base.fleetSquadrons(first).first { it.id != group.id }
        var w = base.copy(squadrons = base.squadrons.map { if (it.id == group.id) it.copy(strength = 5, damaged = 3, pilots = 8, fuel = 20, ammo = 10, readiness = 40, lost = 4) else it })
        SaveCodec.validate(w)
        val day = w.on(24).squadronsById.getValue(group.id)
        assertTrue(day.fuel == 100 && day.ammo == 100 && day.damaged < 3 && day.readiness > 40 && day.pilots > 8)
        w = w.on(24 * 6)
        val ready = w.squadronsById.getValue(group.id)
        assertEquals("repaired, but the destroyed craft do not come back by themselves", listOf(8, 0, 4, 12, 100), ready.run { listOf(strength, damaged, missing, pilots, readiness) })
        assertEquals("an idle squadron stays as it was", idle.copy(readiness = 100), w.squadronsById.getValue(idle.id))
        // Replacements are built, paid and taken out of the depot once.
        val cost = (MilitaryRules.replenishSquadron(w, w.playerId, group.id) as Quote.Available).value
        assertEquals(MilitaryRules.spareCost(group.spec, 4), cost.cost)
        val balance = w.account.balance
        w = w.run(MilitaryOrder.ReplenishSquadron(id(), w.playerId, group.id))
        assertEquals(balance - cost.cost, w.account.balance)
        assertEquals(Rejection.COMMITTED, w.refused(MilitaryOrder.ReplenishSquadron(id(), w.playerId, group.id)))
        assertEquals(8, w.squadronsById.getValue(group.id).strength)
        w = w.on(24 * 4)
        assertEquals(12, w.squadronsById.getValue(group.id).strength)
        assertTrue("${w.yardsById.getValue(yard).spares} ${w.orders}", w.yardsById.getValue(yard).spares.isEmpty() && w.ordersListByYard[yard].orEmpty().none { it.squadronClassId != null })
    }

    @Test fun onlyTheSquadronsThatFlewCarryTheBattle() {
        val (w, session) = Skirmish.session(Skirmish.Side(listOf("venator", "venator"), listOf("v-19", "arc-170", "v-19", "v-wing")), Skirmish.Side(listOf("munificent", "recusant", "lucrehulk"), listOf("vulture", "hyena", "vulture")), 2)
        // Seed 5 stood here until 1.2.0. Since squadrons are worth their price that battle ends before a tank is empty; with seed 2 four of six still go back and start again.
        assertEquals(TacticalSession.HANGARS, session.rules)
        val kept = session.units.first { it.commanded && it.squadron }.id
        var s = (TacticalEngine.command(w, session, TacticalCommand(w.playerId, setOf(kept), TacticalOrderKind.RECALL)) as Quote.Available).value
        var relaunched = false
        val landed = mutableSetOf<EntityId>()
        while (!s.finished && s.tick < 5_900) {
            s = TacticalEngine.advance(s, 10)
            s.units.filter { it.squadron }.forEach { u ->
                if (u.docked && u.sorties > 0 && u.service > 0) landed += u.id
                if (u.sorties > 1) relaunched = true
                assertTrue(u.fuel in 0..u.fuelMax)
            }
        }
        while (!s.finished) s = TacticalEngine.advance(s, 100)
        assertTrue("squadrons returned for fuel or torpedoes and started again", landed.isNotEmpty() && relaunched)
        assertEquals(0, s.unitsById.getValue(kept).sorties)
        val after = w.copy(tactical = s).run(TacticalOrder.Conclude(id(), w.playerId, s.battleId))
        after.squadronsById[kept]?.let { assertEquals(w.squadronsById.getValue(kept).copy(systemId = it.systemId), it) }
        for (group in after.squadrons) {
            val old = w.squadronsById[group.id] ?: continue
            assertTrue(group.strength + group.damaged + (group.lost - old.lost) == old.strength + old.damaged)
            assertTrue("pilots are picked up, never invented", group.pilots <= old.pilots && old.pilots - group.pilots <= group.lost - old.lost)
        }
        assertTrue(s.log.isNotEmpty() && after.battleReports.single().record!!.units.any { it.sorties > 0 })
    }

    @Test fun squadronsTakeOrdersToInterceptAndToEscort() {
        val (w, session) = Skirmish.session(Skirmish.Side(listOf("venator"), listOf("v-19", "arc-170")), Skirmish.Side(listOf("munificent", "lucrehulk"), listOf("hyena", "vulture")), 9)
        val (guard, ward) = session.units.filter { it.commanded && it.squadron }.let { it[0].id to it[1].id }
        val ship = session.units.first { it.commanded && !it.squadron }.id
        val enemy = session.units.first { !it.attacker && !it.squadron }.id
        fun order(kind: TacticalOrderKind, unit: EntityId, target: EntityId? = null) = TacticalEngine.command(w, session, TacticalCommand(w.playerId, setOf(unit), kind, target = target))
        assertTrue(order(TacticalOrderKind.INTERCEPT, ship) is Quote.Blocked && order(TacticalOrderKind.ESCORT, guard, enemy) is Quote.Blocked && order(TacticalOrderKind.ESCORT, guard, guard) is Quote.Blocked)
        var s = (order(TacticalOrderKind.ESCORT, guard, ward) as Quote.Available).value
        s = (TacticalEngine.command(w, s, TacticalCommand(w.playerId, setOf(ward), TacticalOrderKind.FREE)) as Quote.Available).value
        var near = 0; var out = 0
        while (!s.finished && s.tick < 900) {
            s = TacticalEngine.advance(s, 10)
            val a = s.unitsById.getValue(guard); val b = s.unitsById.getValue(ward)
            if (!a.docked && !b.docked && a.active && b.active) { out++; if (StrictMath.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()) < 4_000) near++ }
        }
        assertTrue("$near of $out", out > 20 && near * 10 >= out * 7)
        var hunt = (order(TacticalOrderKind.INTERCEPT, guard) as Quote.Available).value
        while (!hunt.finished && hunt.tick < 900) {
            hunt = TacticalEngine.advance(hunt, 10)
            hunt.unitsById.getValue(guard).target?.let { assertTrue(hunt.unitsById.getValue(it).squadron) }
        }
    }
}
