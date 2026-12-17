package ascendancy.app.battle

import ascendancy.model.*
import ascendancy.simulation.GroundBattle

/**
 * The only translation between the ground map and the screen. The attackers land at the lower edge of the map. Whoever defends sees the
 * map turned by 180 degrees, so the own side always stands at the bottom and the thumb never covers the enemy.
 */
data class GroundCamera(
    val width: Float, val height: Float, val top: Float, val bottom: Float,
    val flip: Boolean, val scale: Float, val centerX: Float, val centerY: Float,
) {
    private val sign get() = if (flip) -1f else 1f
    private val middleX get() = width / 2
    private val middleY get() = top + (height - top - bottom) / 2

    fun screenX(x: Float) = middleX + (x - centerX) * scale * sign
    fun screenY(y: Float) = middleY + (y - centerY) * scale * sign
    fun world(screenX: Float, screenY: Float) = (screenX - middleX) / scale * sign + centerX to (screenY - middleY) / scale * sign + centerY

    /** Degrees clockwise on screen for a heading of the map. */
    fun heading(degrees: Float) = if (flip) degrees + 180f else degrees

    fun dragged(dx: Float, dy: Float) = copy(centerX = (centerX - dx / scale * sign).coerceIn(0f, WIDTH), centerY = (centerY - dy / scale * sign).coerceIn(0f, HEIGHT))

    /** Whatever lies under the fingers stays there. */
    fun zoomed(factor: Float, atX: Float, atY: Float, smallest: Float, largest: Float): GroundCamera {
        val (x, y) = world(atX, atY)
        val next = copy(scale = (scale * factor).coerceIn(smallest, largest))
        val (nx, ny) = next.world(atX, atY)
        return next.copy(centerX = centerX + x - nx, centerY = centerY + y - ny)
    }

    companion object {
        const val WIDTH = GroundSession.WIDTH * GroundSession.FIELD.toFloat()
        const val HEIGHT = GroundSession.HEIGHT * GroundSession.FIELD.toFloat()

        fun fit(width: Float, height: Float, top: Float, bottom: Float, flip: Boolean) = GroundCamera(width, height, top, bottom, flip,
            minOf(width.coerceAtLeast(1f) / WIDTH, (height - top - bottom).coerceAtLeast(1f) / HEIGHT), WIDTH / 2, HEIGHT / 2)
    }
}

/** One squad as it is drawn: its place between two steps, its condition from the last whole one. */
class GroundPose(val squad: GroundSquad, val x: Float, val y: Float, val heading: Float, val walking: Boolean)

/** A place that keeps the trace of the fighting for the rest of the battle. */
class Scar(val x: Float, val y: Float, val tick: Float, val wreck: Boolean, val size: Float)

/** Turns the steps of a ground battle into something that can be drawn at any moment between them. It decides nothing. */
class GroundTimeline(first: GroundSession) {
    private val history = ArrayDeque<GroundSession>().apply { add(first) }
    private var known = first.serial
    private var seen = first.tick
    var clock = first.tick.toFloat()
        private set
    val shots = ArrayList<GroundShot>().apply { addAll(first.shots) }
    val hits = ArrayList<GroundHit>()
    val scars = ArrayList<Scar>()
    val cues = ArrayList<Cue>()
    private val unheard = ArrayList<GroundShot>()

    val latest get() = history.last()
    val shown: GroundSession get() = history.lastOrNull { it.tick <= clock } ?: history.first()
    val draining get() = clock < latest.tick || hits.any { clock - it.tick < HIT_TICKS }

    fun push(session: GroundSession) {
        if (session.tick < latest.tick || session.operationId != latest.operationId) return
        if (session.tick == latest.tick) { history[history.lastIndex] = session; return }
        val before = latest
        history.add(session)
        for (shot in session.shots) if (shot.id >= known) { while (shots.size >= MAX_SHOTS) shots.removeAt(0); shots += shot; unheard += shot }
        known = maxOf(known, session.serial)
        for (hit in session.hits) if (hit.tick > seen && (hit.unit == null || session.squadsById[hit.unit]?.let { GroundBattle.seen(session, it) } != false)) hits += hit
        for (squad in session.squads) if (squad.destroyed && before.squadsById[squad.id]?.destroyed == false && (GroundBattle.seen(before, squad) || GroundBattle.seen(session, squad))) {
            val vehicle = SquadCatalog.of(squad.type).vehicle
            scar(Scar(squad.x.toFloat(), squad.y.toFloat(), session.tick.toFloat(), vehicle, if (vehicle) 90f else 45f))
            cues += Cue(if (vehicle) CueKind.EXPLOSION else CueKind.HULL, squad.x.toFloat(), squad.y.toFloat(), if (vehicle) 1f else 0.6f)
        }
        seen = session.tick
        while (history.size > 2 && history[1].tick < clock - DELAY - 2) history.removeFirst()
    }

    private fun scar(scar: Scar) { if (scars.size >= MAX_SCARS) scars.removeAt(scars.indexOfFirst { !it.wreck }.coerceAtLeast(0)); scars += scar }

    fun advance(ticks: Float) {
        val goal = if (latest.finished) latest.tick + HIT_TICKS else latest.tick.toFloat()
        val behind = latest.tick - clock
        val last = clock
        // Never ahead of the rules, and never so far behind that the picture shows an old battle.
        clock = minOf(goal, clock + ticks * if (behind > 6f) 2f else 1f)
        if (behind > 40f) clock = latest.tick - DELAY
        unheard.removeAll { shot -> (shot.launched <= clock).also { if (it) cues += Cue(if (shot.heavy) CueKind.TURBOLASER else CueKind.LASER, shot.x.toFloat(), shot.y.toFloat(), if (shot.heavy) 1f else 0.5f) } }
        shots.removeAll { it.arrival < clock }
        hits.removeAll { hit ->
            if (clock >= hit.tick && last < hit.tick) {
                if (hit.heavy) { scar(Scar(hit.x.toFloat(), hit.y.toFloat(), hit.tick.toFloat(), false, 55f)); cues += Cue(CueKind.HULL, hit.x.toFloat(), hit.y.toFloat(), 0.8f) }
                else if (hit.kind == GroundHitKind.SHIELD) cues += Cue(CueKind.SHIELD, hit.x.toFloat(), hit.y.toFloat(), 0.5f)
            }
            clock - hit.tick > HIT_TICKS
        }
    }

    /** Everything the player's side may see, between the two steps around the clock. */
    fun poses(): List<GroundPose> {
        val after = history.firstOrNull { it.tick > clock } ?: latest
        val before = history.lastOrNull { it.tick <= clock } ?: history.first()
        val part = if (after.tick == before.tick) 0f else ((clock - before.tick) / (after.tick - before.tick)).coerceIn(0f, 1f)
        return before.squads.mapNotNull { a ->
            if (!a.active || !GroundBattle.seen(before, a)) return@mapNotNull null
            val b = after.squadsById[a.id]?.takeIf { it.active || it.destroyed } ?: a
            val turn = ((b.heading - a.heading + 540) % 360) - 180
            GroundPose(a, a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part, a.heading + turn * part, b.x != a.x || b.y != a.y)
        }
    }

    companion object {
        const val DELAY = 1.5f
        const val HIT_TICKS = 11f
        const val MAX_SHOTS = 160
        const val MAX_SCARS = 48
    }
}
