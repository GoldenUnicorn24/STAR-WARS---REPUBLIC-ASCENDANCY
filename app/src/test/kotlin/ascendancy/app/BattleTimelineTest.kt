package ascendancy.app

import ascendancy.app.battle.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** The picture between two steps of the simulation: short moving bolts, no invented shots, one camera for drawing and touch. */
class BattleTimelineTest {
    private fun unit(id: String, kind: String, attacker: Boolean, x: Int, y: Int, hull: Int = 4_000, shields: Int = 800, carrier: String? = null) = TacticalUnit(
        EntityId(id), EntityId(if (attacker) "fleet.a" else "fleet.b"), EntityId(kind), id, attacker, attacker, carrier?.let(::EntityId), x, y, hull, hull, shields, shields,
        damage = 40, range = 3_300, speed = 16, reload = 12, canJump = true, headingX = if (attacker) 1 else -1)

    private fun session(vararg units: TacticalUnit, attacks: Boolean = true) = TacticalSession(EntityId("battle.t"), EntityId("system.umbara"), attacks, 77, units = units.toList())
    private fun duel() = session(unit("ship.a", "hull.venator", true, 5_000, 4_500), unit("ship.b", "hull.munificent", false, 8_000, 4_700),
        unit("squad.a", "craft.arc-170", true, 5_300, 4_900, 360, 0, "ship.a"))

    /** Plays the battle in frames of one sixtieth, the way the screen does. */
    private fun play(start: TacticalSession, ticks: Int, perStep: Int = 1, each: (BattleTimeline, TacticalSession) -> Unit = { _, _ -> }): BattleTimeline {
        val line = BattleTimeline(start)
        var state = start
        repeat(ticks / perStep) {
            state = TacticalEngine.advance(state, perStep)
            line.push(state)
            repeat(6) { line.advance(perStep / 6f); each(line, state) }
        }
        return line
    }

    @Test fun boltsAreShortLivedMoveAndArriveWithTheDamage() {
        val births = HashMap<Pair<Int, EntityId>, MutableList<Float>>()
        var distances = 0
        val fired = HashSet<Pair<Int, EntityId>>()
        play(duel(), 200) { line, state ->
            state.shots.forEach { fired += it.tick to it.from }
            line.bolts.forEach { bolt -> bolt.progress(line.clock)?.let { births.getOrPut(bolt.shot.tick to bolt.shot.from) { mutableListOf() } += it }
                assertEquals(bolt.shot.tick.toFloat(), bolt.arrival, 0f)
                assertTrue(bolt.arrival - bolt.launch <= BattleTimeline.DELAY)
                if (hypot(bolt.endX - bolt.startX, bolt.endY - bolt.startY) > 1_200) distances++ }
            assertTrue(line.clock <= state.tick)
        }
        assertTrue("${fired.size}", fired.size > 20)
        assertTrue("seen from afar", distances > 0)
        assertTrue("every drawn bolt is a real shot", fired.containsAll(births.keys))
        assertTrue("bolts are seen on their way", births.values.count { list -> list.distinct().size >= 5 && list.zipWithNext().all { (a, b) -> b >= a } } > births.size * 8 / 10)
    }

    @Test fun effectsMatchTheShotsAndNothingIsDrawnTwice() {
        val line = BattleTimeline(duel())
        var state = duel()
        val hits = HashSet<Pair<Int, EntityId>>()
        val drawn = HashMap<Triple<Int, EntityId, EffectKind>, Int>()
        val known = HashSet<Effect>()
        repeat(160) {
            state = TacticalEngine.advance(state, 1)
            state.shots.filter { it.tick == state.tick && it.hit }.forEach { hits += it.tick to it.to }
            line.push(state); line.push(state)
            line.advance(1f)
            line.effects.filter { known.add(it) && it.kind in setOf(EffectKind.SHIELD, EffectKind.HULL) }.forEach { drawn.merge(Triple(it.seed, it.unitId, it.kind), 1, Int::plus) }
        }
        // One effect per hit whose bolt has arrived. Several ships may strike the same target in one step.
        assertTrue(drawn.isNotEmpty())
        assertEquals(hits.filter { it.first <= state.tick - BattleTimeline.DELAY }.toSet(), drawn.keys.map { it.first to it.second }.toSet())
        assertTrue(drawn.keys.all { (tick, to, _) -> tick to to in hits })
        // Reopened from a save: old shots are history.
        val again = BattleTimeline(state)
        again.push(state)
        again.advance(10f)
        assertTrue(again.bolts.isEmpty() && again.effects.isEmpty())
    }

    @Test fun pauseStopsThePictureAndDoubleSpeedKeepsTheOutcome() {
        val line = play(duel(), 120)
        val before = line.clock to line.bolts.map { it.progress(line.clock) }
        line.push(line.latest)
        assertEquals(before, line.clock to line.bolts.map { it.progress(line.clock) })
        val single = play(duel(), 240).latest
        val double = play(duel(), 240, perStep = 2).latest
        assertEquals(single.units, double.units)
    }

    @Test fun endingShowsTheLossAndThenComesToRest() {
        val weak = session(unit("ship.a", "hull.venator", true, 5_000, 4_500), unit("ship.b", "hull.munificent", false, 7_000, 4_500, hull = 200, shields = 10).copy(canJump = false))
        val line = BattleTimeline(weak)
        var state = weak
        while (!state.finished) { state = TacticalEngine.advance(state, 1); line.push(state); line.advance(1f) }
        assertTrue("the last bolt is still on its way", !line.shown.finished && line.draining)
        val seen = HashSet<EffectKind>()
        repeat(60) { line.advance(1f); line.effects.forEach { seen += it.kind } }
        assertTrue(EffectKind.EXPLOSION in seen)
        assertFalse(line.draining)
        assertTrue(line.shown.finished)
        // Officers finish a battle in one step: the picture must not take minutes to follow.
        val jump = BattleTimeline(duel())
        jump.push(TacticalEngine.advance(duel(), TacticalSession.MAX_TICKS))
        var steps = 0
        do { jump.advance(1f); steps++ } while (jump.draining)
        assertTrue("$steps", steps < 60)
    }

    @Test fun fiftyUnitsStayInsideTheBudget() {
        val many = (0 until 25).flatMap { i -> listOf(unit("ship.a$i", "hull.venator", true, 5_000 + i % 5 * 300, 700 + i * 310, shields = 9_000), unit("ship.b$i", "hull.recusant", false, 8_000 - i % 5 * 300, 700 + i * 310, shields = 9_000)) }
        var most = 0
        val line = play(session(*many.toTypedArray()), 150) { l, _ -> most = maxOf(most, l.bolts.size); assertTrue(l.bolts.size <= BattleTimeline.MAX_BOLTS && l.effects.size <= BattleTimeline.MAX_EFFECTS) }
        assertTrue("$most", most > 10)
        assertEquals(50, line.poses().size)
    }

    private fun camera(width: Float, height: Float, attacks: Boolean) = BattleCamera.fit(width, height, 80f, 160f, attacks, listOf(2_200f to 3_000f, 13_800f to 6_000f), 1_500f, 1f)

    @Test fun uprightViewShowsBothSidesAndTouchInvertsDrawing() {
        for ((w, h) in listOf(1080f to 2340f, 720f to 1600f, 1080f to 1920f, 2340f to 1080f)) for (attacks in listOf(true, false)) {
            val c = camera(w, h, attacks)
            for (x in listOf(2_200f, 8_000f, 13_800f)) for (y in listOf(3_000f, 6_000f)) {
                val sx = c.screenX(x, y); val sy = c.screenY(x, y)
                assertTrue("$w $h $sx $sy", sx in 0f..w && sy in 80f..h - 160f)
                val (bx, by) = c.world(sx, sy)
                assertEquals(x, bx, 1f); assertEquals(y, by, 1f)
            }
            val own = if (attacks) 2_200f else 13_800f
            val foe = 16_000f - own
            if (c.upright) {
                assertTrue("player below", c.screenY(own, 4_500f) > c.screenY(foe, 4_500f))
                assertTrue("uses the height", abs(c.screenY(own, 4_500f) - c.screenY(foe, 4_500f)) > (h - 240f) * 0.45f)
            } else assertTrue(c.screenX(own, 4_500f) < c.screenX(foe, 4_500f))
            // Same distance in the rules is the same distance on screen, in every direction.
            assertEquals(hypot(c.screenX(5_000f, 4_000f) - c.screenX(4_000f, 4_000f), c.screenY(5_000f, 4_000f) - c.screenY(4_000f, 4_000f)),
                hypot(c.screenX(4_000f, 5_000f) - c.screenX(4_000f, 4_000f), c.screenY(4_000f, 5_000f) - c.screenY(4_000f, 4_000f)), 0.01f)
        }
    }

    @Test fun noseFollowsTheHeading() {
        for (attacks in listOf(true, false)) for ((w, h) in listOf(1000f to 2000f, 2000f to 1000f)) {
            val c = camera(w, h, attacks)
            for ((hx, hy) in listOf(1f to 0f, 0f to 1f, -1f to 0f, 0f to -1f, 0.7f to -0.7f)) {
                val angle = Math.toRadians(c.rotation(hx, hy) - 90.0)
                val dx = c.screenX(8_000f + hx * 100, 4_500f + hy * 100) - c.screenX(8_000f, 4_500f)
                val dy = c.screenY(8_000f + hx * 100, 4_500f + hy * 100) - c.screenY(8_000f, 4_500f)
                val length = hypot(dx, dy)
                assertEquals(dx / length, kotlin.math.cos(angle).toFloat(), 0.01f)
                assertEquals(dy / length, kotlin.math.sin(angle).toFloat(), 0.01f)
            }
        }
        assertEquals(0f, camera(1000f, 2000f, true).rotation(1f, 0f), 0.01f)
    }

    @Test fun zoomAndDragKeepThePointUnderTheFinger() {
        val c = camera(1080f, 2340f, true)
        val (x, y) = c.world(300f, 900f)
        val near = c.zoomed(2.5f, 300f, 900f, c.scale, c.scale * 9)
        assertEquals(300f, near.screenX(x, y), 0.5f); assertEquals(900f, near.screenY(x, y), 0.5f)
        val moved = near.dragged(40f, -25f, 16_000, 9_000)
        assertEquals(340f, moved.screenX(x, y), 0.5f); assertEquals(875f, moved.screenY(x, y), 0.5f)
    }
}
