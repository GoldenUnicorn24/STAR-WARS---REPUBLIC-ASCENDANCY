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
    private fun full(k: String) = List(p(k).hangar) { i -> if (rep(k)) (if (i % 3 == 2) "arc-170" else "v-19") else if (i % 3 == 2) "hyena" else "vulture" }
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

    @Test fun whatTheyDoToday() {
        for ((name, lead) in listOf<Pair<String, (WorldState, TacticalSession) -> TacticalSession>>("wie bisher" to { _, s -> TacticalEngine.delegate(s) },
            "Staffeln sofort" to { _, s -> TacticalEngine.delegate(s).let { d -> d.copy(units = d.units.map { if (it.squadron && it.attacker) it.copy(order = TacticalOrderKind.FREE) else it }) } },
            "Abstand" to { _, s -> TacticalEngine.delegate(s).let { d -> d.copy(units = d.units.map { if (!it.squadron && it.attacker && WeaponCatalog.of(it.classId).role == CombatRole.CARRIER) it.copy(stance = Stance.DISTANCE) else it }) } },
            "beides" to { _, s -> TacticalEngine.delegate(s).let { d -> d.copy(units = d.units.map { if (it.squadron && it.attacker) it.copy(order = TacticalOrderKind.FREE) else if (it.attacker && WeaponCatalog.of(it.classId).role == CombatRole.CARRIER) it.copy(stance = Stance.DISTANCE) else it }) } })) {
            for (side in listOf(Skirmish.Side(List(2) { "venator" }, List(2) { full("venator") }.flatten()), Skirmish.Side(listOf("venator", "arquitens", "arquitens", "arquitens"), full("venator")))) show("$name", side, droids, fight(side, droids, lead))
            for (side in listOf(Skirmish.Side(List(1) { "lucrehulk" }, full("lucrehulk")), Skirmish.Side(listOf("providence", "munificent", "munificent", "munificent"), full("providence")))) show("$name", side, navy, fight(side, navy, lead))
        }
        val line = Skirmish.Side(List(6) { "arquitens" }); show("Vergleich ohne Träger", line, droids, fight(line, droids)); val bank = Skirmish.Side(List(6) { "munificent" }); show("Vergleich ohne Träger", bank, navy, fight(bank, navy))
    }
}
