package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

/** The map and the balance of the ground battle, looked at from inside the rules. */
class GroundRulesTest {
    private val exp = EntityId("gar.expedition-1")
    private val umbara = EntityId("system.umbara")

    /** A running landing with any forces on both sides, also ones that no single fleet could carry. */
    private fun ready(units: Map<String, Int>, enemy: Map<String, Int>): WorldState {
        val w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        fun map(m: Map<String, Int>) = m.mapKeys { EntityId("unit.${it.key}") }
        val fleet = w.formationsById.getValue(exp).let { f -> w.fleets.first { it.factionId == f.factionId && w.fleetTroopCapacity(it.id) > 0 } }
        val garrison = w.groundFormations.first { it.systemId == umbara && it.factionId.value == "faction.cis" }.id
        val gone = w.fleets.filter { it.systemId == umbara && it.factionId.value == "faction.cis" }.map { it.id }.toSet()
        val op = GroundOperation(EntityId("ground-op.run.${w.nextId}"), umbara, 0, 6, GroundOpPhase.LANDING, EntityId("faction.republic"), EntityId("faction.cis"), setOf(exp), setOf(garrison),
            initialAttackerElements = units.values.sum(), initialDefenderElements = enemy.values.sum(), goal = GroundGoal.SEIZE, rules = GroundOperation.MAP)
        return w.copy(nextId = w.nextId + 1, ships = w.ships.filterNot { it.fleetId in gone }, fleets = w.fleets.map { if (it.id == fleet.id) it.copy(systemId = umbara, voyage = null) else it }, groundOperations = listOf(op),
            groundFormations = w.groundFormations.map { when (it.id) { exp -> it.copy(units = map(units), embarkedFleetId = fleet.id, systemId = umbara); garrison -> it.copy(units = map(enemy)); else -> it } })
    }

    @Test fun mapsOfAllKindsAreConnectedAndDiffer() {
        val seen = mutableSetOf<String>()
        for (biome in Biome.entries) for (goal in GroundGoal.entries) for (seed in 1L..25L) {
            val plan = GroundMaps.create(biome, goal, seed)
            assertEquals(GroundSession.WIDTH * GroundSession.HEIGHT, plan.tiles.length)
            assertEquals(plan.tiles, GroundMaps.create(biome, goal, seed).tiles)
            seen += plan.tiles
            for (p in plan.points) for (vehicle in listOf(false, true)) {
                val field = GroundField.flow(plan.tiles, p.y / 100 * GroundSession.WIDTH + p.x / 100, vehicle)
                for ((x, y) in listOf(GroundBattle.LANDING, GroundBattle.CAMP)) assertTrue("$biome $goal $seed ${p.name} $vehicle", field[y / 100 * GroundSession.WIDTH + x / 100] < 1 shl 28)
            }
        }
        assertTrue("${seen.size}", seen.size >= Biome.entries.size * (GroundGoal.entries.size - 1) * 25 * 95 / 100)
        val share = Biome.entries.associateWith { b -> (1L..20L).sumOf { s -> GroundMaps.create(b, GroundGoal.SEIZE, s).tiles.count { it == 'w' } } }
        assertTrue(share.toString(), share.getValue(Biome.FOREST) > 20 * share.getValue(Biome.URBAN).coerceAtLeast(1))
    }

    private fun fight(mine: Map<String, Int>, theirs: Map<String, Int>, goal: GroundGoal, seeds: LongRange = 1L..24L): Map<GroundGrade, Int> {
        val results = mutableMapOf<GroundGrade, Int>(); var ticks = 0; val start = System.nanoTime()
        val base = ready(mine, theirs)
        for (seed in seeds) {
            val s = GroundBattle.resolve(GroundBattle.begin(base.copy(seed = seed), base.groundOperations.single().copy(goal = goal), null))
            results.merge(checkNotNull(s.outcome).grade, 1, Int::plus); ticks += s.tick
        }
        val n = seeds.count()
        println("MESSWERT | BODEN ${goal.name} $mine gegen $theirs | $results | ${ticks / n / 10} s | ${(System.nanoTime() - start) / 1_000_000 / n} ms je Gefecht")
        return results
    }

    @Test fun troopsDecideAndEvenForcesStayOpen() {
        val strong = mapOf("clone-p1" to 9, "at-te" to 2, "arc-trooper" to 1); val weak = mapOf("clone-p1" to 4)
        for (goal in GroundGoal.entries) {
            assertTrue((fight(strong, mapOf("b1" to 5, "b2" to 1), goal)[GroundGrade.FAILED] ?: 0) <= 2)
            assertTrue((fight(weak, mapOf("b1" to 6, "b2" to 3, "aat" to 1), goal)[GroundGrade.FAILED] ?: 0) >= 22)
        }
        val even = fight(mapOf("b1" to 8), mapOf("b1" to 10), GroundGoal.SEIZE)
        assertTrue("$even", (even[GroundGrade.SUCCESS] ?: 0) in 4..20)
        // Weapons against armor are worth something: rifles alone do not stop two tanks.
        assertTrue((fight(mapOf("clone-p1" to 5), mapOf("b1" to 3, "aat" to 2), GroundGoal.SEIZE)[GroundGrade.SUCCESS] ?: 0) <= 6)
        assertTrue((fight(mapOf("clone-p1" to 5, "at-te" to 2), mapOf("b1" to 3, "aat" to 2), GroundGoal.SEIZE)[GroundGrade.SUCCESS] ?: 0) >= 16)
    }
}
