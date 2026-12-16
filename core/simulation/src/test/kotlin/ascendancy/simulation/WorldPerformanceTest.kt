package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import java.lang.management.ManagementFactory

class WorldPerformanceTest {
    @Test
    fun largerWorldKeepsDailyBudgetAndFinishesYear() {
        val base = OpeningScenario.create(CommanderDraft("QA", EntityId("system.kuat"), 34, ""))
        val source = base.system(EntityId("system.kuat"))
        val added = List(529) {
            source.copy(id = EntityId("system.qa-$it"), name = "Testsystem $it", economy = null,
                mapX = (it * 127) % 1001, mapY = (it * 223) % 1001)
        }
        val lanes = (listOf(source) + added).zipWithNext().mapIndexed { index, (from, to) ->
            Route(EntityId("route.qa-$index"), from.id, to.id, 12 + index % 20)
        }
        val original = base.people.first { !it.important }
        val people = List(864) {
            original.copy(id = EntityId("person.qa-$it"), name = "Testpersonal $it", accountId = null)
        }
        val large = base.copy(
            systems = base.systems + added, routes = base.routes + lanes, people = base.people + people,
            account = base.account.copy(balance = base.account.balance.copy(fuel = 15_000)),
        )
        val route = Rules.flight(large, large.playerId, EntityId("fleet.first"), added.last().id)
        assertTrue(route is Quote.Available)
        assertEquals(530, (route as Quote.Available).value.legs.size)

        val runtime = Runtime.getRuntime()
        val cpu = ManagementFactory.getThreadMXBean()
        val wallStart = System.nanoTime()
        val cpuStart = cpu.currentThreadCpuTime
        val samples = mutableListOf<Long>()
        var maxObservedHeap = 0L
        var world = large
        repeat(365) {
            val start = System.nanoTime()
            world = Simulation.advance(world, 24, false).world
            samples += System.nanoTime() - start
            maxObservedHeap = maxOf(maxObservedHeap, runtime.totalMemory() - runtime.freeMemory())
            assertTrue(world.dailyNpcCommands.size <= 8)
        }
        val elapsed = System.nanoTime() - wallStart
        val cpuNanos = cpu.currentThreadCpuTime - cpuStart
        val sorted = samples.sorted()
        println("WORLD_PROFILE systems=${world.systems.size} people=${world.people.size} days=365 " +
            "wall_ms=${elapsed / 1_000_000} cpu_ms=${cpuNanos / 1_000_000} " +
            "p50_tick_us=${sorted[182] / 1_000} p95_tick_us=${sorted[346] / 1_000} " +
            "max_observed_heap_mib=${maxObservedHeap / (1024 * 1024)}")
        assertEquals(GalacticCalendar.YEAR, world.hour)
        val playerFaction = large.player.factionId
        assertEquals(
            large.ships.filter { large.fleet(it.fleetId).factionId == playerFaction }.map { it.copy(systems = it.systems.copy(shields = 100)) },
            world.ships.filter { world.fleet(it.fleetId).factionId == playerFaction },
        )
        assertTrue(world.ships.all { it.fleetId in world.fleetsById })
        assertEquals(large.people.map { it.id }, world.people.map { it.id })
        assertTrue(world.chronicle.recent.size <= 512)
        assertTrue(world.account.balance.covers(Resources(0, 0, 0)))
        assertTrue(world.accounts.all { it.balance.covers(Resources(0, 0, 0)) })
    }
}
