package ascendancy.app.battle

import ascendancy.model.*
import kotlin.math.hypot

object UnitSize {
    /** Nose to stern in battlefield units. The rules use the same value, so muzzles and hulls fit together. */
    fun of(classId: EntityId) = WeaponCatalog.of(classId).length.toFloat()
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

/**
 * Fire of one mount as the simulation booked it. It starts at the muzzle the rules used and reaches its target in the very step in which
 * the damage is booked. [barrels] bolts fly side by side, [hits] of them strike, the others pass.
 */
class Flight(val salvo: Salvo, val attacker: Boolean, val fleetId: EntityId, val fromSquadron: Boolean) {
    /** Step in which close defense shot it down. */
    var cut: Float? = null
        internal set
    val barrels get() = salvo.bolts
    val hits get() = salvo.hits
    private val seed = salvo.id
    /** Side of a miss and of the slight curve of a torpedo. Fixed, so nothing jumps. */
    val side get() = if (seed % 2 == 0) 1 else -1

    fun progress(clock: Float): Float? {
        if (clock < salvo.launched || cut?.let { clock >= it } == true) return null
        val value = (clock - salvo.launched) / (salvo.arrival - salvo.launched)
        return value.takeIf { it <= if (hits == barrels) 1f else Bolt.MISS_END }
    }
}

enum class EffectKind(val ticks: Float) { SHIELD(6f), HULL(6f), EXPLOSION(26f), LOSS(7f), JUMP(7f), INTERCEPT(5f),
    /** The shield of a ship breaks down. */
    OVERLOAD(11f),
    /** Debris and smoke stay for a moment where a ship was. */
    BLAST(9f),
    /** A squadron comes home: its craft grow smaller and vanish in the hangar of their carrier. */
    DOCK(10f) }

/** Something to hear. The place decides about volume and side, see GameAudio. */
enum class CueKind { HEAVY, TURBOLASER, LASER, FIGHTER, ION, TORPEDO, SHIELD, HULL, OVERLOAD, EXPLOSION, JUMP, LAUNCH }
class Cue(val kind: CueKind, val x: Float, val y: Float, val weight: Float)

/** [fromX]/[fromY] is where the hit came from, so a shield lights up on the struck side. */
class Effect(val kind: EffectKind, val unitId: EntityId, val x: Float, val y: Float, val fromX: Float, val fromY: Float, val start: Float, val seed: Int,
    /** 1 for the heaviest guns, less for light ones. */
    val weight: Float = 1f) {
    fun age(clock: Float): Float? = ((clock - start) / kind.ticks).takeIf { it in 0f..1f }
}

/**
 * Turns the steps of a battle into something that can be drawn at any moment between them.
 *
 * The picture runs [delay] steps behind the simulation. Since 0.3.5 the simulation itself knows every salvo in flight, so the delay only
 * covers the interpolation between two steps. Battles begun before have hits without flight time and need [DELAY] steps to show the bolt.
 * Nothing here decides anything: no damage, no hit, no shot of its own.
 */
class BattleTimeline(first: TacticalSession) {
    private val history = ArrayDeque<TacticalSession>().apply { add(first) }
    private var seen = first.tick
    private var known = first.serial
    private val batteries = first.rules >= TacticalSession.BATTERIES
    val delay = if (batteries) 1.5f else DELAY
    var clock = first.tick.toFloat()
        private set
    val bolts = ArrayList<Bolt>()
    /** Salvos that were already flying when a save was opened belong to the picture as well. */
    val flights = ArrayList<Flight>().apply { first.salvos.forEach { flight(first, it)?.let(::add) } }
    private val pending = ArrayList<Impact>()
    val effects = ArrayList<Effect>()
    /** When a ship was lost, in steps. Its wreck drifts from then on. */
    val losses = HashMap<EntityId, Float>()
    /** Sounds that became due since the last look. Whoever plays them empties the list. Each event of the simulation sounds once. */
    val cues = ArrayList<Cue>()
    /** When a squadron last left its hangar. Its craft come out one after the other and then close up. */
    val launches = HashMap<EntityId, Float>()

    val latest get() = history.last()

    /** The last whole step the picture has reached. Health and lists use it, so they match what is visible. */
    val shown: TacticalSession get() = history.lastOrNull { it.tick <= clock } ?: history.first()

    /** True while the picture still has something to catch up with. */
    val draining get() = clock < latest.tick || bolts.isNotEmpty() || flights.isNotEmpty() || effects.isNotEmpty()

    fun push(session: TacticalSession) {
        if (session.tick < latest.tick || session.battleId != latest.battleId) return
        if (session.tick == latest.tick) { history[history.lastIndex] = session; return }
        history.add(session)
        for (shot in session.shots) if (shot.tick > seen) launch(session, shot)
        if (batteries) {
            // A short flight can begin and end between two looks. Then only its impact tells about it.
            for (salvo in session.impacts.map { it.salvo } + session.salvos) if (salvo.id > known && flights.none { it.salvo.id == salvo.id }) flight(session, salvo)?.let {
                while (flights.size >= MAX_FLIGHTS) flights.removeAt(flights.indexOfFirst { f -> !f.salvo.type.antiShip }.coerceAtLeast(0))
                flights += it
            }
            known = maxOf(known, session.serial)
            // What is still flying when the battle ends does no harm any more. It fades out instead of keeping the result waiting.
            if (session.finished) flights.forEach { it.cut = minOf(it.cut ?: Float.MAX_VALUE, session.tick + TAIL / 2) }
            for (impact in session.impacts) if (impact.tick > seen) {
                pending += impact
                if (impact.kind == ImpactKind.INTERCEPTED) flights.find { it.salvo.id == impact.salvo.id }?.cut = impact.tick.toFloat()
            }
        }
        seen = session.tick
        while (history.size > 2 && history[1].tick < clock - delay - 2) history.removeFirst()
    }

    private fun flight(session: TacticalSession, salvo: Salvo): Flight? =
        session.unitsById[salvo.from]?.let { Flight(salvo, it.attacker, it.fleetId, it.squadron) }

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
        val goal = if (latest.finished) latest.tick.toFloat() + TAIL else latest.tick - delay
        val before = clock
        val next = (clock + ticks).coerceAtMost(goal)
        // After a long frame, or when officers finish the battle at once, the picture skips ahead.
        clock = maxOf(clock, next, latest.tick - delay * 2 - 1)
        if (clock == before) return
        for (bolt in bolts) if (bolt.shot.hit && bolt.arrival > before && bolt.arrival <= clock)
            add(Effect(if (bolt.shot.shield) EffectKind.SHIELD else EffectKind.HULL, bolt.shot.to, bolt.endX, bolt.endY, bolt.startX, bolt.startY, bolt.arrival, bolt.shot.tick))
        bolts.removeAll { it.progress(clock) == null && clock >= it.launch }
        for (flight in flights) if (flight.salvo.launched > before && flight.salvo.launched <= clock) cue(flight)
        flights.removeAll { clock >= it.salvo.launched && it.progress(clock) == null }
        val due = pending.iterator()
        while (due.hasNext()) {
            val impact = due.next()
            if (impact.tick > clock) continue
            due.remove()
            val salvo = impact.salvo
            val target = pose(salvo.to, impact.tick.toFloat()) ?: continue
            val weight = weight(salvo.type)
            when (impact.kind) {
                ImpactKind.SHIELD, ImpactKind.HULL -> {
                    cue(if (impact.kind == ImpactKind.SHIELD) CueKind.SHIELD else CueKind.HULL, target.first, target.second, weight)
                    add(Effect(if (impact.kind == ImpactKind.SHIELD) EffectKind.SHIELD else EffectKind.HULL, salvo.to,
                    target.first, target.second, salvo.x.toFloat(), salvo.y.toFloat(), impact.tick.toFloat(), salvo.id, weight))
                }
                ImpactKind.INTERCEPTED -> {
                    val part = (impact.tick - salvo.launched).toFloat() / (salvo.arrival - salvo.launched).coerceAtLeast(1)
                    val x = salvo.x + (target.first - salvo.x) * part
                    val y = salvo.y + (target.second - salvo.y) * part
                    val gun = impact.by?.let { pose(it, impact.tick.toFloat()) } ?: target
                    cue(CueKind.LASER, gun.first, gun.second, 0.5f)
                    add(Effect(EffectKind.INTERCEPT, salvo.to, x, y, gun.first, gun.second, impact.tick.toFloat(), salvo.id, weight))
                }
                ImpactKind.MISS, ImpactKind.LOST -> Unit
            }
        }
        for (index in 1 until history.size) {
            val step = history[index]
            if (step.tick <= before || step.tick > clock) continue
            for (unit in step.units) {
                val old = history[index - 1].unitsById[unit.id] ?: continue
                if (old.docked && !unit.docked) { cue(CueKind.LAUNCH, unit.x.toFloat(), unit.y.toFloat(), 0.5f); launches[unit.id] = step.tick.toFloat() }
                if (!old.docked && unit.docked && unit.active) (unit.carrierId?.let { step.unitsById[it] } ?: unit).let { home ->
                    add(Effect(EffectKind.DOCK, unit.id, home.x.toFloat(), home.y.toFloat(), old.x.toFloat(), old.y.toFloat(), step.tick.toFloat(), unit.id.value.hashCode(), 0.4f)) }
                if (!unit.squadron && unit.active && old.shields > 0 && unit.shields == 0 && unit.shieldsMax > 0) {
                    cue(CueKind.OVERLOAD, unit.x.toFloat(), unit.y.toFloat(), 1f)
                    add(Effect(EffectKind.OVERLOAD, unit.id, unit.x.toFloat(), unit.y.toFloat(), unit.x.toFloat(), unit.y.toFloat(), step.tick.toFloat(), unit.id.value.hashCode()))
                }
                if (!old.active || unit.active) continue
                if (unit.destroyed && !unit.squadron) losses[unit.id] = step.tick.toFloat()
                cue(if (unit.escaped) CueKind.JUMP else CueKind.EXPLOSION, unit.x.toFloat(), unit.y.toFloat(), if (unit.squadron) 0.35f else 1f)
                val kind = if (unit.escaped) EffectKind.JUMP else if (unit.squadron) EffectKind.LOSS else EffectKind.EXPLOSION
                add(Effect(kind, unit.id, unit.x.toFloat(), unit.y.toFloat(), unit.x - unit.headingX.toFloat(), unit.y - unit.headingY.toFloat(), step.tick.toFloat(), unit.id.value.hashCode()))
            }
        }
        effects.removeAll { it.age(clock) == null }
    }

    private fun cue(flight: Flight) = cue(when (flight.salvo.type) {
        WeaponType.HEAVY_TURBOLASER -> CueKind.HEAVY
        WeaponType.TURBOLASER, WeaponType.LIGHT_TURBOLASER -> CueKind.TURBOLASER
        WeaponType.HEAVY_ION, WeaponType.ION -> CueKind.ION
        WeaponType.TORPEDO, WeaponType.MISSILE -> CueKind.TORPEDO
        WeaponType.HEAVY_LASER, WeaponType.POINT_DEFENSE -> CueKind.LASER
        WeaponType.FIGHTER_LASER -> CueKind.FIGHTER
    }, flight.salvo.x.toFloat(), flight.salvo.y.toFloat(), weight(flight.salvo.type))

    private fun cue(kind: CueKind, x: Float, y: Float, weight: Float) { if (cues.size < MAX_CUES) cues += Cue(kind, x, y, weight) }

    /** Weak hits give way first. An explosion is never dropped for a laser. */
    private fun add(effect: Effect) {
        while (effects.size >= MAX_EFFECTS) effects.removeAt(effects.indexOfFirst { it.weight < 0.5f }.coerceAtLeast(0))
        effects += effect
    }

    /** Where the target of a salvo is right now. A lost ship keeps the place where it was last seen. */
    fun place(id: EntityId): Pair<Float, Float>? = pose(id, clock)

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
        return state.units.filter { !it.docked }.map { unit ->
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
        const val TAIL = 28f
        const val MAX_CUES = 48
        const val BOLT_SPEED = 780f
        const val MAX_BOLTS = 140
        const val MAX_EFFECTS = 90
        const val MAX_FLIGHTS = 260

        fun weight(type: WeaponType) = when (type) {
            WeaponType.HEAVY_TURBOLASER, WeaponType.HEAVY_ION, WeaponType.TORPEDO -> 1f
            WeaponType.TURBOLASER, WeaponType.MISSILE -> 0.75f
            WeaponType.LIGHT_TURBOLASER -> 0.55f
            else -> 0.35f
        }

        fun caliber(unit: TacticalUnit) = when {
            unit.squadron -> Caliber.LIGHT
            UnitSize.of(unit.classId) >= 1_000f -> Caliber.HEAVY
            else -> Caliber.MEDIUM
        }
    }
}
