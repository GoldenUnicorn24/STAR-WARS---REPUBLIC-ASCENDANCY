package ascendancy.app

import ascendancy.app.battle.CameraGuide
import ascendancy.app.battle.Sight
import org.junit.Assert.*
import org.junit.Test

/** The guided view rests between moves, glides instead of jumping, and leaves small changes alone. */
class CameraGuideTest {
    @Test fun itGlidesRestsAndIgnoresSmallChanges() {
        val guide = CameraGuide(); var now = Sight(1f, 0f, 0f); val far = Sight(1.5f, 1_000f, 400f); val steps = mutableListOf<Float>()
        repeat(240) { val next = guide.step(now, far, true, 1 / 60f); steps += next.x - now.x; now = next }
        assertTrue("kein Sprung: ${steps.max()}", steps.max() < 60f); assertTrue(now.x > 950f); assertEquals("am Ziel wird es ruhiger", true, steps.first() > steps.last())
        val still = guide.step(now, far.copy(x = 1_040f, scale = 1.55f), false, 1 / 60f); assertTrue("kleine Änderungen bewegen nichts nach", still.x <= 1_000.5f)
        // Two wishes within the rest time: the second waits.
        val quick = CameraGuide(); var v = quick.step(Sight(1f, 0f, 0f), Sight(1f, 500f, 0f), true, 0.016f); repeat(30) { v = quick.step(v, Sight(1f, -500f, 0f), true, 0.016f) }; assertTrue("${v.x}", v.x > 0f)
        repeat(300) { v = quick.step(v, Sight(1f, -500f, 0f), true, 0.016f) }; assertTrue("nach der Pause folgt sie: ${v.x}", v.x < -300f)
    }
}
