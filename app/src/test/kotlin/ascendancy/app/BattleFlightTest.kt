package ascendancy.app

import ascendancy.app.battle.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

/** Battles with batteries: the picture shows the salvos of the simulation, from the guns that fired them, and nothing else. */
internal object TestFleet {
    fun ship(kind: String, attacker: Boolean, x: Int, y: Int, heading: Int = if (attacker) 0 else 1_800, hull: Int = 18_000, shields: Int = 8_000, carrier: String? = null, id: String = "$kind-$attacker-$x-$y"): TacticalUnit {
        val classId = EntityId(if (carrier == null) "hull.$kind" else "craft.$kind")
        val profile = WeaponCatalog.of(classId)
        return TacticalUnit(EntityId(id), EntityId(if (attacker) "fleet.first" else "fleet.cis-umbara"), classId, kind, attacker, attacker, carrier?.let(::EntityId), x, y, hull, hull,
            if (carrier == null) shields else 0, if (carrier == null) shields else 0, 0, profile.mainRange, profile.speed, 0, true, heading = heading, turn = profile.turn,
            headingX = if (attacker) 100 else -100, weapons = profile.hardpoints.map { BatteryState(it.id, ammo = it.ammo) }, ammoAtStart = profile.hardpoints.sumOf { it.ammo })
    }

    fun session(vararg units: TacticalUnit, seed: Long = 77) = TacticalEngine.delegate(TacticalSession(EntityId("battle.t"), EntityId("system.umbara"), true, seed, units = units.toList(), rules = TacticalSession.BATTERIES))
}

class BattleFlightTest {
    private fun duel() = TestFleet.session(TestFleet.ship("venator", true, 4_000, 4_500, id = "a"), TestFleet.ship("munificent", false, 10_500, 4_700, id = "b"),
        TestFleet.ship("arc-170", true, 5_000, 5_500, hull = 1_200, carrier = "a", id = "wing"))

    @Test fun everyBoltIsARealSalvoFromItsOwnGun() {
        var state = duel()
        val line = BattleTimeline(state)
        val real = HashMap<Int, Salvo>()
        val seen = HashMap<Int, MutableList<Float>>()
        val muzzles = HashSet<Pair<String, Pair<Int, Int>>>()
        var most = 0
        repeat(700) {
            state = TacticalEngine.advance(state, 1)
            (state.salvos + state.impacts.map { it.salvo }).forEach { real[it.id] = it }
            line.push(state); line.push(state)
            repeat(6) {
                line.advance(1 / 6f)
                assertTrue(line.clock <= state.tick)
                for (flight in line.flights) {
                    val part = flight.progress(line.clock) ?: continue
                    assertEquals(real.getValue(flight.salvo.id), flight.salvo)
                    seen.getOrPut(flight.salvo.id) { mutableListOf() } += part
                }
                most = maxOf(most, line.flights.size)
            }
            assertEquals("no salvo twice", line.flights.size, line.flights.map { it.salvo.id }.distinct().size)
        }
        for (salvo in real.values) {
            val from = state.unitsById.getValue(salvo.from)
            if (!from.squadron) muzzles += salvo.battery to (salvo.x to salvo.y)
        }
        assertTrue("${seen.size} of ${real.size}", seen.size >= real.size * 95 / 100 - 12)
        assertTrue("bolts move forward", seen.values.all { it.zipWithNext().all { (a, b) -> b >= a } })
        assertTrue("several batteries fire side by side", muzzles.map { it.first }.distinct().size >= 6 && most >= 6)
    }

    @Test fun hitsShowWhenTheDamageIsBooked() {
        var state = duel()
        val line = BattleTimeline(state)
        val booked = HashMap<Int, ImpactKind>()
        val drawn = HashMap<Int, EffectKind>()
        repeat(500) {
            state = TacticalEngine.advance(state, 1)
            state.impacts.filter { it.tick == state.tick }.forEach { booked[it.salvo.id] = it.kind }
            line.push(state)
            line.advance(1f)
            line.effects.filter { it.kind in setOf(EffectKind.SHIELD, EffectKind.HULL, EffectKind.INTERCEPT) }.forEach { effect ->
                drawn[effect.seed] = effect.kind
                assertTrue(effect.start <= line.clock)
            }
        }
        assertTrue(drawn.size > 40)
        for ((id, kind) in drawn) assertEquals("$id", kind.name, booked.getValue(id).let { if (it == ImpactKind.INTERCEPTED) "INTERCEPT" else it.name })
        assertTrue("a miss makes no mark", booked.filterValues { it == ImpactKind.MISS || it == ImpactKind.LOST }.keys.none { it in drawn })
    }

    @Test fun reopenedBattleShowsSalvosThatWereFlying() {
        var state = duel()
        while (state.salvos.size < 4) state = TacticalEngine.advance(state, 1)
        val line = BattleTimeline(state)
        assertEquals(state.salvos.map { it.id }, line.flights.map { it.salvo.id })
        val before = line.clock
        line.push(state)
        assertEquals("a pause is a pause", before, line.clock, 0f)
        assertTrue(line.flights.all { it.progress(line.clock)!! in 0f..1f })
    }

    @Test fun theEndDoesNotWaitForStrayTorpedoes() {
        for (seed in 1L..4L) {
            var state = TestFleet.session(TestFleet.ship("venator", true, 5_000, 4_500, id = "a"), TestFleet.ship("providence", false, 9_500, 4_700, hull = 6_000, shields = 0, id = "b"), seed = seed)
            val line = BattleTimeline(state)
            while (!state.finished) { state = TacticalEngine.advance(state, 1); line.push(state); line.advance(1f) }
            var steps = 0
            while (line.draining) { line.advance(1f); check(steps++ < 60) { "never comes to rest" } }
            assertTrue(line.flights.isEmpty() && line.shown.finished)
        }
    }

    @Test fun muzzlesTurnWithTheShip() {
        for (heading in listOf(0, 900, 1_800, 2_700)) {
            val dx = listOf(1, 0, -1, 0)[heading / 900]
            val dy = listOf(0, 1, 0, -1)[heading / 900]
            var s = TestFleet.session(TestFleet.ship("venator", true, 8_000, 4_500, heading, id = "a"), TestFleet.ship("recusant", false, 8_000 + dx * 3_800, 4_500 + dy * 3_800, (heading + 1_800) % 3_600, id = "b"))
            val shots = mutableListOf<Salvo>()
            repeat(12) { s = TacticalEngine.advance(s, 1); shots += s.salvos.filter { it.launched == s.tick && it.from.value == "a" } }
            val heavy = shots.filter { it.battery.startsWith("heavy") }
            assertTrue("$heading", heavy.size >= 4)
            for (shot in heavy) {
                val unit = s.unitsById.getValue(shot.from)
                // In the frame of the ship: port guns on the left, starboard guns on the right, however it is turned.
                val rx = shot.x - unit.x; val ry = shot.y - unit.y
                val across = -rx * dy + ry * dx
                assertTrue("$heading ${shot.battery} $across", if (shot.battery.endsWith("port")) across < 0 else across > 0)
                assertTrue(hypot(rx.toFloat(), ry.toFloat()) < 700f)
            }
            assertTrue(heavy.map { it.x to it.y }.distinct().size >= 4)
        }
    }

    @Test fun aHundredUnitsStayInsideTheBudget() {
        val units = (0 until 50).flatMap { i -> listOf(TestFleet.ship("venator", true, 3_000 + i % 5 * 900, 300 + i * 165, id = "a$i"), TestFleet.ship("recusant", false, 12_500 - i % 5 * 900, 300 + i * 165, id = "b$i")) }
        var state = TestFleet.session(*units.toTypedArray())
        val line = BattleTimeline(state)
        val times = LongArray(300)
        for (i in times.indices) {
            state = TacticalEngine.advance(state, 1)
            val t = System.nanoTime()
            line.push(state)
            repeat(6) { line.advance(1 / 6f); line.poses() }
            times[i] = (System.nanoTime() - t) / 6
            assertTrue(line.flights.size <= BattleTimeline.MAX_FLIGHTS && line.effects.size <= BattleTimeline.MAX_EFFECTS)
        }
        times.sort()
        println("BILDFOLGE | 100 Schiffe | Vorbereitung je Bild Median ${times[150] / 1_000} µs, p95 ${times[285] / 1_000} µs")
    }

    /** The meter of the player shows what the frames really took, the slow ones included. */
    /** Plates of a wreck lay in one line when the ship had a short name. */
    @Test fun wreckageSpreadsInBothDirections() {
        for (name in listOf("p", "x1", "ship.vigilance", "ship.run.1204.cmd")) {
            val places = (0 until 9).map { scatter(name.hashCode(), it) }
            assertTrue(name, places.all { it.x in -0.5f..0.5f && it.y in -0.5f..0.5f })
            assertTrue("$name $places", places.maxOf { it.x } - places.minOf { it.x } > 0.35f && places.maxOf { it.y } - places.minOf { it.y } > 0.35f)
        }
    }

    @Test fun meterCountsSlowFrames() {
        val meter = FrameMeter()
        repeat(29) { assertFalse(meter.add(8_300_000)) }
        repeat(211) { meter.add(if (it % 20 == 0) 33_000_000 else 8_300_000) }
        val text = meter.text(3, 4)
        assertTrue(text, "Median 8,3 ms" in text && "p99 33,0 ms" in text && "3 Einheiten" in text && "4 Salven" in text)
        assertFalse("a pause is not a frame", meter.add(5_000_000_000))
    }
}
