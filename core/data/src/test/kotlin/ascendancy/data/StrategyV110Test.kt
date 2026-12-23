package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** What the sides want follows from their situation, and what the store shows follows from the bookings. */
class StrategyV110Test {
    private fun start() = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
    private val cis = EntityId("faction.cis"); private val republic = EntityId("faction.republic")
    private fun WorldState.stock(faction: EntityId, v: Long) = copy(systems = systems.map { if (it.controllerId == faction && it.economy != null) it.copy(economy = it.economy!!.copy(stock = it.economy!!.stock.copy(alloy = v, fuel = v), shortage = v < 40, infrastructure = 80)) else it })

    @Test fun theAimChangesWithTheSituationAndTheOfficersFollowIt() {
        val full = start().stock(cis, 300).stock(republic, 300); val a = Strategy.of(full, cis); val hungry = full.stock(cis, 10); val b = Strategy.of(hungry, cis)
        println("ZIEL | ${a.aim.label}: ${a.facts} | ${b.aim.label}: ${b.facts}"); assertEquals(Strategy.Aim.SUPPLY, b.aim); assertNotEquals(a.aim, b.aim); assertTrue(b.facts.any { "knappen Lagern" in it }); assertTrue(a.aim.drive > b.aim.drive)
        val lost = full.copy(systems = full.systems.map { s -> if (s.controllerId == cis && s.ownerId == cis && s.id == full.systems.filter { it.controllerId == cis && it.ownerId == cis }.minBy { it.id.value }.id) s.copy(controllerId = republic) else s })
        assertEquals(Strategy.Aim.RECOVER, Strategy.of(lost, cis).aim)
        val neutral = full.factions.first { it.allegiance == Allegiance.NEUTRAL }.id; assertEquals(Strategy.Aim.TRADE, Strategy.of(full, neutral).aim)
        val near = full.systems.first { it.controllerId == neutral }; val edge = full.routesBySystem.getValue(near.id).first().let { if (it.from == near.id) it.to else it.from }
        val tense = full.copy(blockades = full.blockades + (edge to full.hour))
        assertEquals(Strategy.Aim.CAUTION, Strategy.of(tense, neutral).aim)
        // The same talks, another answer: who wants to trade listens, who wants to stay out does not.
        fun trade(w: WorldState): Int { val c = CouncilDesk.convene(w).let { it.copy(council = it.council.copy(seat = CouncilSeat.MEMBER, influence = 40, passed = 3)) }; val (x, y) = CouncilDesk.pairs(c, TreatyKind.TRADE, neutral).first()
            return CouncilDesk.prospects(c, CouncilDesk.offer(c, TreatyKind.TRADE, neutral, x.id, y.id, 60, 0, EntityId("treaty.test"))!!).score }
        assertTrue(trade(full) > trade(tense))
    }

    @Test fun aYearOfWarChangesWhatTheSidesWantAndTheMapSaysWhy() {
        val aims = mutableSetOf<Strategy.Aim>(); var changes = 0; var w = start()
        repeat(26) { w = Simulation.advance(w, 96, false).world; w = Simulation.advance(w, 72, false).world; aims += Strategy.of(w, cis).aim; aims += Strategy.of(w, republic).aim
            val list = Strategy.changes(w); changes += list.size; list.forEach { assertTrue(it.text.isNotBlank() && it.because.isNotBlank()); assertTrue(w.hour - it.hour <= 14 * 24) } }
        println("ZIEL | halbes Jahr | $aims | $changes Veränderungen"); assertTrue("$aims", aims.size >= 3); assertTrue("$changes", changes >= 20); SaveCodec.validate(w)
    }

    @Test fun theStoreShowsWhatTheBookingsSay() {
        var w = start(); val yard = w.shipyards.first { w.canCommission(w.playerId, it) }; val hull = w.hulls.first { NavalCatalog.permitted(w, yard, it) && w.account.balance.covers(it.cost) }
        w = (Simulation.dispatch(w, Order.Commission(EntityId("cmd.stock"), w.playerId, yard.id, hull.id)) as OrderResult.Applied).world; w = Simulation.advance(w, 8).world
        val look = Stockroom.of(w); println("LAGER | $look"); assertEquals(w.account.balance.credits, look.lines[0].have); assertTrue(look.jobs.any { it.title == hull.name }); assertTrue(look.used in 1..look.slots)
        val paid = w.ledger.filter { it.accountId == w.account.id && it.hour >= (w.hour - 7 * 24).coerceAtLeast(0) && it.reason == LedgerReason.COMMISSION }; assertTrue("ein einzelner Kauf ist kein täglicher Verbrauch", paid.isNotEmpty() && look.lines[0].daily > -hull.cost.credits / 3)
        val dry = w.copy(accounts = w.accounts.map { if (it.id == w.account.id) it.copy(balance = it.balance.copy(fuel = 1)) else it }); val line = Stockroom.of(dry).lines[2]; if (line.daily < 0) assertTrue(Stockroom.of(dry).warning!!.startsWith("Treibstoff"))
    }
}
