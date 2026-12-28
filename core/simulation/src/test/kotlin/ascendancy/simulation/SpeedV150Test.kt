package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long a day of the galaxy takes. Uses nothing that 1.3.1 does not have, so the same file measures both versions. No limit in here is a promise for a phone. */
class SpeedV150Test {
    private fun start(path: LifePath, seed: Long) = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(Funding.BUILDUP)).commander(), seed))
    private fun days(start: WorldState, count: Int, into: MutableList<Long>? = null): WorldState { var w = start; repeat(count) { val t = System.nanoTime(); val goal = w.hour + 24; while (w.hour < goal) w = Simulation.advance(w, (goal - w.hour).toInt(), false).world; into?.add(System.nanoTime() - t) }; return w }

    @Test fun aDayOfTheGalaxy() {
        days(start(LifePath.CITIZEN, 1), 60) // warm-up
        for ((path, seed) in listOf(LifePath.COMMANDER to OpeningScenario.SEED, LifePath.JEDI_GENERAL to 4_711L, LifePath.CITIZEN to 90_210L)) {
            val all = mutableListOf<Long>(); val runs = 5
            repeat(runs) { days(start(path, seed), 90, all) }
            val s = all.sorted()
            println("MESSWERT | WELTTAG | $path | $runs × 90 Tage | Median ${s[s.size / 2] / 1000} µs | p95 ${s[s.size * 95 / 100] / 1000} µs | längster ${s.last() / 1000} µs | 90 Tage ${all.sum() / runs / 1_000_000} ms")
        }
    }

    @Test fun aYear() {
        val into = mutableListOf<Long>(); val w = days(start(LifePath.COMMANDER, 7), 365, into)
        val late = into.takeLast(30).sorted()
        println("MESSWERT | WELTJAHR | COMMANDER | 365 Tage ${into.sum() / 1_000_000} ms | letzter Monat Median ${late[15] / 1000} µs je Tag | Schiffe ${w.ships.size}")
        assertTrue(w.hour == 365 * 24L)
    }
    @Test fun whatAPageAsks() {
        val w = days(start(LifePath.COMMANDER, 7), 90); val fresh = List(60) { w.copy(nextId = w.nextId + it) }
        val t = fresh.map { x -> val a = System.nanoTime(); PlayerJourney.of(x); System.nanoTime() - a }.sorted()
        println("MESSWERT | ZENTRALE | nächste Handlung berechnen | Median ${t[30] / 1000} µs | p95 ${t[57] / 1000} µs")
    }
}
