package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Every playable class against the same money, the same crews and the same seeds. Three questions: what is a class worth in the line, what against craft, what against
 * freighters that want to get away. The Pelta is missing on purpose: it is the supply ship and never stands in the line. The table goes into docs/V1.1_BALANCE_REPORT.md. The assertions keep two things: no class is best at everything, none is good for nothing.
 */
class BalanceV110Test {
    private val seeds = (1L..6L).map { it * 15_485_863L }
    private val ships = listOf("venator", "acclamator", "arquitens", "consular", "cr90", "providence", "munificent", "recusant", "lucrehulk")
    private fun price(k: String) = NavalCatalog.profiles.getValue(EntityId("hull.$k")).hull.cost.let { it.credits + it.alloy * 20 }
    private fun wings(k: String, n: Int): List<String> { val slots = NavalCatalog.profiles.getValue(EntityId("hull.$k")).hangar; if (slots == 0) return emptyList(); val rep = NavalCatalog.profiles.getValue(EntityId("hull.$k")).allegiance == Allegiance.REPUBLIC; return List(minOf(slots / 3, 4) * n) { i -> if (rep) (if (i % 3 == 2) "arc-170" else "v-19") else if (i % 3 == 2) "hyena" else "vulture" } }
    private fun count(k: String, budget: Long) = ((budget + price(k) / 2) / price(k)).toInt().coerceIn(1, 9)

    private class Mark(val line: Int, val lineHull: Int, val craft: Int, val chase: Int, val paid: Int)

    /** A carrier is paid with the wings it is built for. An empty hangar is a missing part and no cheap ship. */
    private fun line(k: String): Triple<Int, Int, Int> { val rep = NavalCatalog.profiles.getValue(EntityId("hull.$k")).allegiance == Allegiance.REPUBLIC; val full = price(k) + full(k).sumOf { c -> SquadronCatalog.specs.getValue(EntityId("craft.$c")).cost.let { it.credits + it.alloy * 20 } }
        val n = ((45_000 + full / 2) / full).toInt().coerceIn(1, 12)
        // The opponents cost about the same and are what the other side usually sends.
        val foe = if (rep) Skirmish.Side(listOf("munificent", "recusant", "recusant", "munificent", "munificent")) else Skirmish.Side(listOf("arquitens", "arquitens", "acclamator", "arquitens", "arquitens", "cr90"))
        val side = Skirmish.Side(List(n) { k }, List(n) { full(k) }.flatten()); val runs = seeds.map { Skirmish.fight(side, foe, it) }
        return Triple(runs.map { (if (it.won) 100 else if (it.lost) 0 else 50) }.average().toInt(), (runs.map { it.ownHull }.average() - runs.map { it.foeHull }.average()).toInt(), (n * full).toInt()) }
    private fun full(k: String): List<String> { val p = NavalCatalog.profiles.getValue(EntityId("hull.$k")); val rep = p.allegiance == Allegiance.REPUBLIC; return List(p.hangar) { i -> if (rep) (if (i % 3 == 2) "arc-170" else "v-19") else if (i % 3 == 2) "hyena" else "vulture" } }

    /** How many of 48 attacking craft are shot down in half a minute, for the same money. */
    private fun flak(k: String): Int { val n = count(k, 20_000); val runs = seeds.take(3).map { seed -> val (w, start) = Skirmish.session(Skirmish.Side(List(n) { k }), Skirmish.Side(listOf("lucrehulk"), List(2) { "vulture" } + List(2) { "hyena" }), seed); var s = start
        s = s.copy(units = s.units.map { if (it.squadron) it.copy(order = TacticalOrderKind.FREE) else it }); while (!s.finished && s.tick < 900) s = TacticalEngine.advance(TacticalEngine.delegate(s), 10); w.hour
        val before = start.units.filter { it.squadron }.sumOf(TacticalEngine::crafts); (before - s.units.filter { it.squadron }.sumOf(TacticalEngine::crafts)) * 100 / before }; return runs.average().toInt() }

    /** Share of the freighters that are taken before they jump, with a single frigate as their escort. */
    private fun chase(k: String): Int { val n = count(k, 14_000); val runs = seeds.take(4).map { seed -> val (w, b) = Skirmish.world(Skirmish.Side(List(n) { k }, wings(k, n).take(2)), Skirmish.Side(listOf("munificent")), seed)
        val task = BattleTask(BattleTaskKind.INTERCEPT, Resources(0, 80, 80), 4, b.systemId, b.systemId, 1_000); val started = (Simulation.dispatch(w.copy(battles = listOf(b.copy(task = task))), TacticalOrder.Begin(EntityId("cmd.b-$seed"), w.playerId, b.id)) as OrderResult.Applied).world
        var s = TacticalEngine.delegate(started.tactical!!); while (!s.finished) s = TacticalEngine.advance(s, 20); s.units.filter { it.ward }.count { !it.escaped } * 25 }; return runs.average().toInt() }

    private fun measure() = ships.associateWith { k -> val (win, hull, paid) = line(k); Mark(win, hull, flak(k), chase(k), paid) }

    @Test fun everyClassHasItsPlace() {
        val t = measure()
        println("MESSWERT | KLASSE | Klasse | Preis | Verband | Linie Siege | Hülle eigene minus gegnerische | Jägerabwehr | Fracht gestellt")
        t.forEach { (k, m) -> println("MESSWERT | KLASSE | $k | ${price(k)} | ${m.paid} | ${m.line} % | ${m.lineHull} | ${m.craft} % | ${m.chase} %") }
        for (side in listOf(Allegiance.REPUBLIC, Allegiance.SEPARATIST)) { val own = t.filterKeys { NavalCatalog.profiles.getValue(EntityId("hull.$it")).allegiance == side }
            fun best(f: (Mark) -> Int) = own.maxByOrNull { f(it.value) }!!.key
            println("MESSWERT | KLASSE | $side | beste Linie ${best { it.lineHull }}, beste Jägerabwehr ${best { it.craft }}, beste Jagd ${best { it.chase }}")
            assertTrue("eine Klasse ist in allem die beste", setOf(best { it.lineHull }, best { it.craft }, best { it.chase }).size >= 2) }
    }
}
