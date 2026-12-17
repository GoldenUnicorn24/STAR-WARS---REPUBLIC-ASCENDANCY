package ascendancy.app.battle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Takes light out of a battle that the phone cannot draw smoothly. It only ever lowers the level, one step at a time and for this
 * battle alone. The chosen setting stays, the rules and the pace of the battle are not touched.
 */
class QualityGuard {
    var steps by mutableIntStateOf(0); private set
    private var frames = 0
    private var slow = 0
    private var calm = 0L

    /** One frame took [nanos]. Returns true when the level has just been lowered. */
    fun frame(nanos: Long, possible: Int): Boolean {
        // A long break is the app coming back or a picture being loaded, no slow drawing.
        if (nanos > BREAK) return false
        // After a step the new level gets time to show what it brings.
        if (calm > 0) { calm -= nanos; return false }
        frames++
        if (nanos > SLOW) slow++
        if (frames < WINDOW) return false
        val lower = slow * 100 >= frames * SHARE && steps < possible
        frames = 0; slow = 0
        if (!lower) return false
        steps++; calm = REST
        return true
    }

    fun level(chosen: BattleQuality) = BattleQuality.entries[(chosen.ordinal - steps).coerceAtLeast(0)]

    private companion object {
        const val WINDOW = 90
        /** Below thirty pictures a second. */
        const val SLOW = 34_000_000L
        const val BREAK = 250_000_000L
        const val SHARE = 35
        const val REST = 2_000_000_000L
    }
}
