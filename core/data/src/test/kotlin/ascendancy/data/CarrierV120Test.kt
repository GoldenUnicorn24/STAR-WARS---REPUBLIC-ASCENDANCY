package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** What a carrier is good for: alone in the line, and as part of a mixed fleet. Twelve seeds, the same money, the same opponents, the same distance, both sides led by their officers. */
class CarrierV120Test {
    private val seeds = (1L..12L).map { it * 15_485_863L }
    private fun p(k: String) = NavalCatalog.profiles.getValue(EntityId("hull.$k"))
    private fun price(k: String) = p(k).hull.cost.let { it.credits + it.alloy * 20 }
    private fun craft(c: String) = SquadronCatalog.specs.getValue(EntityId("craft.$c")).cost.let { it.credits + it.alloy * 20 }
    private fun rep(k: String) = p(k).allegiance == Allegiance.REPUBLIC
    /** As many squadrons as the hangar has room for: two fighters, one bomber, and again. Bombers take two places. */
    private fun full(k: String): List<String> { val out = mutableListOf<String>(); var room = p(k).hangar; var i = 0
        while (room > 0) { val c = if (rep(k)) (if (i % 3 == 2) "arc-170" else "v-19") else if (i % 3 == 2) "hyena" else "vulture"; val need = SquadronCatalog.specs.getValue(EntityId("craft.$c")).hangarSlots; if (need > room) { if (i % 3 == 2) { i++; continue }; break }; out += c; room -= need; i++ }; return out }
    private fun cost(s: Skirmish.Side) = s.hulls.sumOf(::price) + s.crafts.sumOf(::craft)

    private class Out(val wins: Int, val own: Int, val foe: Int, val share: Int, val sorties: Double, val craftLost: Int, val first: Int)
    private fun fight(side: Skirmish.Side, foe: Skirmish.Side, lead: (WorldState, TacticalSession) -> TacticalSession = { _, s -> TacticalEngine.delegate(s) }): Out {
        val runs = seeds.map { Skirmish.fight(side, foe, it, lead) }
        val share = runs.map { r -> val mine = r.end.tallies.filter { it.attacker }; val all = mine.sumOf { (it.hullDamage + it.shieldDamage).toLong() }.coerceAtLeast(1); (mine.filter { it.classId.value.startsWith("craft.") }.sumOf { (it.hullDamage + it.shieldDamage).toLong() } * 100 / all).toInt() }.average().toInt()
        val wings = runs.flatMap { r -> r.end.units.filter { it.attacker && it.squadron } }
        return Out(runs.count { it.won }, runs.map { it.ownHull }.average().toInt(), runs.map { it.foeHull }.average().toInt(), share, if (wings.isEmpty()) 0.0 else wings.map { it.sorties }.average(),
            if (wings.isEmpty()) 0 else wings.map { 100 - 100 * it.hull / it.hullMax }.average().toInt(), runs.map { it.ticks }.average().toInt())
    }
    private fun show(title: String, side: Skirmish.Side, foe: Skirmish.Side, o: Out) = println("MESSWERT | TRÄGER | $title | ${side.hulls.groupingBy { it }.eachCount()} + ${side.crafts.size} Staffeln für ${cost(side)} gegen ${foe.hulls.groupingBy { it }.eachCount()} für ${cost(foe)} | Siege ${o.wins} von ${seeds.size} | Hülle ${o.own} zu ${o.foe} | Schaden durch Staffeln ${o.share} % | Starts je Staffel ${"%.1f".format(o.sorties)} | verlorene Maschinen ${o.craftLost} % | ${o.first} Schritte")

    private val droids = Skirmish.Side(listOf("munificent", "recusant", "recusant", "munificent", "munificent")); private val navy = Skirmish.Side(listOf("arquitens", "arquitens", "acclamator", "arquitens", "arquitens", "cr90"))

    /** The same money for a line with a carrier and for one without, against the same opponent. A mixed line has to be a choice, and must not be the better one everywhere. */
    @Test fun theSameMoneyWithAndWithout() {
        fun line(k: String, money: Long) = Skirmish.Side(List((money / price(k)).toInt().coerceAtLeast(1)) { k })
        val mixed = mutableMapOf<String, Int>(); val plain = mutableMapOf<String, Int>()
        for ((k, escort, foes) in listOf(Triple("venator", "arquitens", droids), Triple("lucrehulk", "munificent", navy), Triple("providence", "munificent", navy))) {
            println("MESSWERT | TRÄGER | $k: Rumpf ${price(k)}, Hangar ${p(k).hangar}, ${full(k).size} Staffeln für ${full(k).sumOf(::craft)}; $escort ${price(escort)}")
            for (more in listOf(0, 2)) { val with = Skirmish.Side(List(1) { k } + List(more) { escort }, full(k)); val without = line(escort, cost(with)); val factor = cost(with) / cost(foes).toDouble(); val foe = Skirmish.Side(foes.hulls + List(((factor - 1) * foes.hulls.size).toInt().coerceAtLeast(0)) { foes.hulls.first() })
                val a = fight(with, foe); val b = fight(without, foe); show(if (more == 0) "allein" else "gemischt", with, foe, a); show("ohne Träger", without, foe, b); if (more > 0) { mixed[k] = a.wins; plain[k] = b.wins } }
        }
        assertTrue("$mixed", mixed.getValue("providence") >= 6 && mixed.getValue("lucrehulk") >= 6); for ((k, n) in mixed) assertTrue("$k $n against ${plain[k]}: no carrier is the answer to everything", n <= plain.getValue(k))
    }

    /** What the hull alone is worth, and what the hangar adds to it: the same ship with and without its squadrons, and escorts for the same money. */
    @Test fun whatTheHangarAdds() {
        for ((k, escort, foe) in listOf(Triple("venator", "arquitens", "munificent"), Triple("lucrehulk", "munificent", "arquitens"), Triple("providence", "munificent", "arquitens"))) for (n in listOf(3, 4, 5)) {
            val foes = Skirmish.Side(List(n) { foe }); val bare = Skirmish.Side(listOf(k)); val wings = Skirmish.Side(listOf(k), full(k)); val same = Skirmish.Side(List((cost(wings) / price(escort)).toInt()) { escort })
            val a = fight(bare, foes); val b = fight(wings, foes); show("$n $foe · nur Rumpf", bare, foes, a); show("$n $foe · mit Staffeln", wings, foes, b); show("$n $foe · Linie", same, foes, fight(same, foes))
            assertTrue("$k against $n $foe: ${a.wins} without and ${b.wins} with squadrons", b.wins >= a.wins && b.foe <= a.foe); if (n == 3) assertEquals("$k with a full hangar", 12, b.wins)
        }
    }

    @Test fun outputForTheMoney() { for ((id, x) in NavalCatalog.profiles) if (x.strength > 0) println("MESSWERT | TRÄGER | ${id.value} Stärke ${x.strength} · Wirkung je 1000 Credits ${x.strength * 46_000 / price(id.value.removePrefix("hull.")).coerceAtLeast(1)}"); for ((id, x) in SquadronCatalog.specs) println("MESSWERT | TRÄGER | ${id.value} Angriff ${x.attack}, Preis ${craft(id.value.removePrefix("craft."))} · Wirkung je 1000 Credits ${x.attack * 24_000 / craft(id.value.removePrefix("craft.")).coerceAtLeast(1)}") }

    /** How much of the time a squadron really fires. */
    @Test fun howOftenTheyShoot() {
        for ((k, foe, n) in listOf(Triple("venator", "munificent", 3), Triple("lucrehulk", "arquitens", 5))) { val r = Skirmish.fight(Skirmish.Side(listOf(k), full(k)), Skirmish.Side(List(n) { foe }), seeds.first()) { _, s -> TacticalEngine.delegate(s) }
            val groups = r.end.units.filter { it.attacker && it.squadron }.groupBy { it.classId }
            println("MESSWERT | TRÄGER | $k ${r.ticks} Schritte | " + r.end.tallies.filter { it.attacker }.joinToString(" | ") { x -> val gun = WeaponCatalog.of(x.classId).hardpoints.filter { it.weaponType == x.type }; val units = groups[x.classId]?.size ?: 1; val most = gun.sumOf { it.barrels * r.ticks / it.cooldown.coerceAtLeast(1) } * units
                "${x.classId.value} ${x.type}: ${x.bolts} von $most Schuss, ${x.hits} Treffer, Schilde ${x.shieldDamage}, Hülle ${x.hullDamage}, Schaden/Schuss ${gun.map { it.damage }}" }) }
    }
}
