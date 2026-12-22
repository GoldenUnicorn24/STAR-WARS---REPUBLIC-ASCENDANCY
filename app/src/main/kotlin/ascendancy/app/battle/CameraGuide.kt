package ascendancy.app.battle

import kotlin.math.abs
import kotlin.math.exp

/** Where a view looks and how close, without the size of the screen. */
data class Sight(val scale: Float, val x: Float, val y: Float)

/**
 * The view that follows a battle by itself. It chooses a new place at most every [REST] seconds and only when the old one no longer serves,
 * and then glides there. It reads the battle and never writes to it, so no hit and no place can depend on it.
 */
class CameraGuide {
    private var goal: Sight? = null
    private var rested = REST

    fun clear() { goal = null; rested = REST }

    /** [wanted] is the view that would fit best right now, [out] whether something that matters has left the picture. */
    fun step(now: Sight, wanted: Sight, out: Boolean, seconds: Float): Sight {
        rested += seconds
        val old = goal
        val closer = wanted.scale / (old ?: now).scale
        if (old == null || rested >= REST && (out || closer > 1.35f || closer < 0.8f)) { goal = wanted; rested = 0f }
        val to = goal ?: wanted; val part = 1f - exp(-seconds * PACE)
        if (abs(to.scale / now.scale - 1f) < 0.002f && abs(to.x - now.x) * now.scale < 0.5f && abs(to.y - now.y) * now.scale < 0.5f) return now
        return Sight(now.scale + (to.scale - now.scale) * part, now.x + (to.x - now.x) * part, now.y + (to.y - now.y) * part)
    }

    companion object { const val REST = 2.5f; const val PACE = 1.8f }
}
