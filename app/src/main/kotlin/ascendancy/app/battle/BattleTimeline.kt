package ascendancy.app.battle

import ascendancy.model.*
import kotlin.math.hypot

object UnitSize {
    /** Nose to stern in battlefield units. Larger than the distances would allow, but in order of real size. */
    private val lengths = mapOf(
        "lucrehulk" to 1_550f, "venator" to 1_400f, "providence" to 1_400f, "recusant" to 1_300f, "acclamator" to 1_100f,
        "munificent" to 1_150f, "arquitens" to 800f, "pelta" to 740f, "cr90" to 620f, "consular" to 600f,
    )

    fun of(classId: EntityId) = lengths[classId.value.removePrefix("hull.")] ?: 300f
}

/** One unit as it is drawn: interpolated place, and the health of the last whole step. */
class UnitPose(val unit: TacticalUnit, val x: Float, val y: Float, val headingX: Float, val headingY: Float, val speed: Float)

enum class Caliber { HEAVY, MEDIUM, LIGHT }

/**
 * A bolt of one shot the simulation fired. Start and end are fixed when it is created, so it never follows a ship.
 * It leaves the muzzle at [launch] and reaches the target exactly at [arrival], the step in which the damage is booked.
 */
class Bolt(
    val shot: Shot, val caliber: Caliber, val attacker: Boolean, val fleetId: EntityId,
    val startX: Float, val startY: Float, val endX: Float, val endY: Float,
    val launch: Float, val arrival: Float,
) {
    /** 0 at the muzzle, 1 at the target. A miss flies on past it. Null when there is nothing to draw. */
    fun progress(clock: Float): Float? {
        if (clock < launch) return null
        val value = (clock - launch) / (arrival - launch)
        return value.takeIf { it <= if (shot.hit) 1f else MISS_END }
    }
    fun x(progress: Float) = startX + (endX - startX) * progress
    fun y(progress: Float) = startY + (endY - startY) * progress

    companion object { const val MISS_END = 1.6f }
}

enum class EffectKind(val ticks: Float) { SHIELD(4f), HULL(5f), EXPLOSION(18f), LOSS(6f), JUMP(7f) }

/** [fromX]/[fromY] is where the hit came from, so a shield lights up on the struck side. */
class Effect(val kind: EffectKind, val unitId: EntityId, val x: Float, val y: Float, val fromX: Float, val fromY: Float, val start: Float, val seed: Int) {
    fun age(clock: Float): Float? = ((clock - start) / kind.ticks).takeIf { it in 0f..1f }
}

/**
 * Turns the steps of a battle into something that can be drawn at any moment between them.
 *
 * The picture runs [DELAY] steps behind the simulation. That is how a bolt can be on its way and still hit at the
 * step in which the shield or hull actually changes. Nothing here decides anything: no damage, no hit, no shot of its own.
 */
class BattleTimeline(first: TacticalSession) {
    private val history = ArrayDeque<TacticalSession>().apply { add(first) }
    private var seen = first.tick
    var clock = first.tick.toFloat()
        private set
    val bolts = ArrayList<Bolt>()
    val effects = ArrayList<Effect>()

    val latest get() = history.last()

    /** The last whole step the picture has reached. Health and lists use it, so they match what is visible. */
    val shown: TacticalSession get() = history.lastOrNull { it.tick <= clock } ?: history.first()

    /** True while the picture still has something to catch up with. */
    val draining get() = clock < latest.tick || bolts.isNotEmpty() || effects.isNotEmpty()

    fun push(session: TacticalSession) {
        if (session.tick < latest.tick || session.battleId != latest.battleId) return
        if (session.tick == latest.tick) { history[history.lastIndex] = session; return }
        history.add(session)
        for (shot in session.shots) if (shot.tick > seen) launch(session, shot)
        seen = session.tick
        while (history.size > 2 && history[1].tick < clock - DELAY - 2) history.removeFirst()
    }

    private fun launch(session: TacticalSession, shot: Shot) {
        val from = session.unitsById[shot.from] ?: return
        val to = session.unitsById[shot.to] ?: return
        val flight = (hypot((to.x - from.x).toFloat(), (to.y - from.y).toFloat()) / BOLT_SPEED).coerceIn(1.2f, DELAY - 1f)
        val launch = shot.tick - flight
        val muzzle = pose(from.id, launch) ?: return
        val target = pose(to.id, shot.tick.toFloat()) ?: return
        val dx = target.first - muzzle.first
        val dy = target.second - muzzle.second
        val length = hypot(dx, dy).coerceAtLeast(1f)
        val side = if ((shot.tick + shot.from.value.hashCode()) % 2 == 0) 1 else -1
        // Guns sit along the hull, not in its center. Purely where the bolt is drawn from.
        val reach = UnitSize.of(from.classId) * (if (from.squadron) 0.4f else 0.3f)
        val offset = if (from.squadron) 0f else UnitSize.of(from.classId) * 0.14f * side
        val aside = if (shot.hit) 0f else (UnitSize.of(to.classId) * 0.55f + 260f) * side
        while (bolts.size >= MAX_BOLTS) bolts.removeAt(0)
        bolts += Bolt(shot, caliber(from), from.attacker, from.fleetId,
            muzzle.first + dx / length * reach - dy / length * offset, muzzle.second + dy / length * reach + dx / length * offset,
            target.first - dy / length * aside, target.second + dx / length * aside, launch, shot.tick.toFloat())
    }

    /** Moves the picture on by [ticks] of battle time. It never passes the simulation. */
    fun advance(ticks: Float) {
        val goal = if (latest.finished) latest.tick.toFloat() + TAIL else latest.tick - DELAY
        val before = clock
        val next = (clock + ticks).coerceAtMost(goal)
        // After a long frame, or when officers finish the battle at once, the picture skips ahead.
        clock = maxOf(clock, next, latest.tick - DELAY * 2)
        if (clock == before) return
        for (bolt in bolts) if (bolt.shot.hit && bolt.arrival > before && bolt.arrival <= clock)
            add(Effect(if (bolt.shot.shield) EffectKind.SHIELD else EffectKind.HULL, bolt.shot.to, bolt.endX, bolt.endY, bolt.startX, bolt.startY, bolt.arrival, bolt.shot.tick))
        bolts.removeAll { it.progress(clock) == null && clock >= it.launch }
        for (index in 1 until history.size) {
            val step = history[index]
            if (step.tick <= before || step.tick > clock) continue
            for (unit in step.units) {
                val old = history[index - 1].unitsById[unit.id] ?: continue
                if (!old.active || unit.active) continue
                val kind = if (unit.escaped) EffectKind.JUMP else if (unit.squadron) EffectKind.LOSS else EffectKind.EXPLOSION
                add(Effect(kind, unit.id, unit.x.toFloat(), unit.y.toFloat(), unit.x - unit.headingX.toFloat(), unit.y - unit.headingY.toFloat(), step.tick.toFloat(), unit.id.value.hashCode()))
            }
        }
        effects.removeAll { it.age(clock) == null }
    }

    private fun add(effect: Effect) { while (effects.size >= MAX_EFFECTS) effects.removeAt(0); effects += effect }

    private fun around(time: Float): Triple<TacticalSession, TacticalSession, Float> {
        val after = history.firstOrNull { it.tick >= time } ?: history.last()
        val before = history.lastOrNull { it.tick <= time } ?: history.first()
        val span = after.tick - before.tick
        return Triple(before, after, if (span <= 0) 0f else (time - before.tick) / span)
    }

    private fun pose(id: EntityId, time: Float): Pair<Float, Float>? {
        val (before, after, part) = around(time)
        val b = after.unitsById[id] ?: return null
        val a = before.unitsById[id] ?: b
        return a.x + (b.x - a.x) * part to a.y + (b.y - a.y) * part
    }

    fun poses(): List<UnitPose> {
        val (before, after, part) = around(clock)
        val state = shown
        return state.units.map { unit ->
            val a = before.unitsById[unit.id] ?: unit
            val b = after.unitsById[unit.id] ?: unit
            val span = (after.tick - before.tick).coerceAtLeast(1)
            var hx = a.headingX + (b.headingX - a.headingX) * part
            var hy = a.headingY + (b.headingY - a.headingY) * part
            if (hypot(hx, hy) < 0.01f) { hx = b.headingX.toFloat(); hy = b.headingY.toFloat() }
            UnitPose(unit, a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part, hx, hy, hypot((b.x - a.x).toFloat(), (b.y - a.y).toFloat()) / span)
        }
    }

    companion object {
        /** Steps between simulation and picture, half a second at normal speed. */
        const val DELAY = 5f
        const val TAIL = 20f
        const val BOLT_SPEED = 780f
        const val MAX_BOLTS = 140
        const val MAX_EFFECTS = 90

        fun caliber(unit: TacticalUnit) = when {
            unit.squadron -> Caliber.LIGHT
            UnitSize.of(unit.classId) >= 1_000f -> Caliber.HEAVY
            else -> Caliber.MEDIUM
        }
    }
}
