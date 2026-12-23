package ascendancy.app.audio

import ascendancy.app.battle.Cue
import ascendancy.app.battle.CueKind

/** One sound of a battle as it goes to the speaker: file, level of both sides, speed and priority. */
data class Voiced(val file: String, val left: Float, val right: Float, val rate: Float, val priority: Int)

/**
 * Decides which events of a battle are heard and how loud. Pure and without a player, so the same decisions can be written down
 * in a test and rendered as a file: tools/audio/render_path.py works with exactly these values.
 */
class CueMix {
    private val last = LongArray(CueKind.entries.size) { Long.MIN_VALUE / 2 }

    /**
     * [side] runs from -1 at the left edge to 1 at the right, [near] from 0 far away to 1 in view, [gain] is the slider for effects.
     * The same kind sounds only so often, otherwise a fleet becomes one long noise.
     */
    fun of(cue: Cue, side: Float, near: Float, gain: Float, now: Long): Voiced? {
        if (gain <= 0f || near <= 0f) return null
        if (now - last[cue.kind.ordinal] < gap(cue.kind)) return null
        last[cue.kind.ordinal] = now
        val level = gain * near * (0.35f + 0.65f * cue.weight) * weight(cue.kind)
        val pan = side.coerceIn(-1f, 1f) * 0.6f
        // Never twice exactly the same shot.
        val rate = 0.92f + ((cue.x.toInt() * 31 + cue.y.toInt() * 17 + now.toInt()) and 15) / 100f
        return Voiced(file(cue.kind), (level * minOf(1f, 1f - pan)).coerceIn(0f, LOUDEST), (level * minOf(1f, 1f + pan)).coerceIn(0f, LOUDEST), rate,
            if (cue.kind == CueKind.EXPLOSION || cue.kind == CueKind.OVERLOAD) 4 else 2)
    }

    companion object {
        /**
         * How much of the range of the output the game uses. Until 1.0 this was 1 and the whole mix lay at about -40 dB: whoever turned the phone up to hear it
         * turned up the noise of the amplifier or of the headphones as well. Everything rises by the same factor, so sliders and balance mean what they meant.
         * With all sliders at 100 and dense fire the peak stays below 0.8 of the range, see tools/audio/analyze_audio.py.
         */
        const val PRESENCE = 1.8f
        /** No single short sound gets louder than this. */
        const val LOUDEST = 0.075f * PRESENCE
        /** How many short sounds the pool plays at once. */
        const val STREAMS = 5
        const val EFFECTS = 0.30f * PRESENCE

        fun file(kind: CueKind) = kind.name.lowercase(java.util.Locale.ROOT)
        fun gap(kind: CueKind) = when (kind) { CueKind.HEAVY -> 65; CueKind.TURBOLASER -> 55; CueKind.LASER, CueKind.SHIELD -> 95; CueKind.FIGHTER, CueKind.HULL -> 120; CueKind.EXPLOSION -> 60; else -> 160 }
        fun weight(kind: CueKind) = when (kind) { CueKind.SHIELD -> 0.5f; CueKind.LASER, CueKind.FIGHTER, CueKind.LAUNCH -> 0.45f; CueKind.HULL -> 0.7f; CueKind.EXPLOSION, CueKind.OVERLOAD -> 1f; else -> 0.75f }
    }
}
