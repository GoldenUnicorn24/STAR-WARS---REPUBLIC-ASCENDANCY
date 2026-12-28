package ascendancy.simulation

import ascendancy.model.*
import kotlin.math.abs

/** Whole degrees and integer results only, so every device gets the same battle. */
internal object Trig {
    const val ONE = 1_024
    private val sine = IntArray(360) { StrictMath.round(StrictMath.sin(StrictMath.toRadians(it.toDouble())) * ONE).toInt() }
    fun sin(degrees: Int) = sine[Math.floorMod(degrees, 360)]
    fun cos(degrees: Int) = sine[Math.floorMod(degrees + 90, 360)]
    fun bearing(dx: Int, dy: Int) = StrictMath.round(StrictMath.toDegrees(StrictMath.atan2(dy.toDouble(), dx.toDouble()))).toInt()
    fun distance(dx: Int, dy: Int) = StrictMath.sqrt((dx.toLong() * dx + dy.toLong() * dy).toDouble()).toInt()
}

/**
 * Rules of 0.3.5. One step is: decide and move, keep clear of each other, launch fighters, shoot down torpedoes, fire batteries, book
 * the salvos that arrive, remove what is lost. Working copies live only inside [run]. Session in, session out, nothing in between escapes,
 * so ten steps at once and ten single steps are the same battle.
 */
internal class BatteryEngine private constructor(private val session: TacticalSession) {
    private class Gun(val hardpoint: Hardpoint, var cooldown: Int, var ammo: Int, var out: Boolean, var target: EntityId?)

    private class Craft(val unit: TacticalUnit, val index: Int) {
        val profile = WeaponCatalog.of(unit.classId)
        val guns = unit.weapons.mapNotNull { state -> profile.byId[state.id]?.let { Gun(it, state.cooldown, state.ammo, state.out, state.target) } }
        val salt = unit.id.value.hashCode()
        val squadron = unit.squadron
        val ward = unit.ward
        var x = unit.x; var y = unit.y; var heading = unit.heading
        /** Where everybody else sees it during this step. Nobody gains from moving first. */
        var px = x; var py = y
        var hull = unit.hull; var shields = unit.shields
        var order = unit.order; var goalX = unit.goalX; var goalY = unit.goalY; var target = unit.target
        var stance = unit.stance; val aim = unit.aim
        var escaped = unit.escaped; var docked = unit.docked; var jump = unit.jump
        var ion = unit.ion; var disrupted = unit.disrupted; var weaponLoss = unit.weaponLoss; var engineLoss = unit.engineLoss
        var shieldHit = 0; var moved = false
        var shieldLoss = unit.shieldLoss; var hangarLoss = unit.hangarLoss; var sensorLoss = unit.sensorLoss
        var energy = unit.energy; var seen = unit.seen; var struck = unit.struck
        val hangarDown get() = hangarLoss >= TacticalUnit.OUT
        val view get() = unit.sight * (100 - sensorLoss * 60 / 100) / 100
        var fuel = unit.fuel; var service = unit.service; var resume = unit.resume; var sorties = unit.sorties
        var magazine = unit.magazine; var berths = unit.berths; var home = unit.carrierId
        /** Sent out again by the player although it had already broken off. */
        val forced get() = unit.sorties > 0 && unit.commanded && unit.order != TacticalOrderKind.RECALL && sorties > 1 && service == 0 && resume == null
        val active get() = hull > 0 && !escaped
        /** Can be seen and hit. */
        val present get() = active && !docked
        val degrees get() = Math.floorMod((heading + 5) / 10, 360)
        val hullPct get() = (100L * hull / unit.hullMax.coerceAtLeast(1)).toInt()
        val health get() = hull + shields
        val length get() = profile.length
        val width get() = profile.width

        fun store(): TacticalUnit = unit.copy(
            x = x, y = y, heading = heading, headingX = Trig.cos(degrees) * 100 / Trig.ONE, headingY = Trig.sin(degrees) * 100 / Trig.ONE,
            hull = hull, shields = shields, order = order, goalX = goalX, goalY = goalY, target = target, stance = stance, escaped = escaped, docked = docked,
            fuel = fuel, service = service, resume = resume, sorties = sorties, magazine = magazine, berths = berths, carrierId = home,
            jump = jump, ion = ion, disrupted = disrupted, weaponLoss = weaponLoss, engineLoss = engineLoss,
            shieldLoss = shieldLoss, hangarLoss = hangarLoss, sensorLoss = sensorLoss, energy = energy, seen = seen, struck = struck,
            weapons = guns.map { BatteryState(it.hardpoint.id, it.cooldown, it.ammo, it.out, 0, it.target) },
        )
    }

    private val crafts = session.units.mapIndexed { index, unit -> Craft(unit, index) }
    private val byId = crafts.associateBy { it.unit.id }
    private val salvos = session.salvos.toMutableList()
    private val impacts = session.impacts.toMutableList()
    private val log = session.log.toMutableList()
    private val tallies = session.tallies.associateByTo(linkedMapOf()) { Triple(it.attacker, it.classId, it.type) }
    private var now = session.tick
    private var serial = session.serial
    private val width = session.width
    private val height = session.height

    private var held = session.held
    private val systems = session.rules >= TacticalSession.SYSTEMS
    private val marks = session.marks.toMutableList()
    private val curve = session.curve.toMutableList()
    private val full = if (!systems) emptyMap() else crafts.filter { it.unit.warship }.groupBy { it.unit.attacker }.mapValues { (_, all) -> all.sumOf { it.unit.hullMax.toLong() } to all.sumOf { it.unit.shieldsMax.toLong() } }

    private fun mark(kind: MarkKind, craft: Craft, text: String) { if (systems && marks.size < TacticalSession.MARKS) marks += BattleMark(now, kind, craft.unit.id, text) }

    /** One line of the curve every five seconds. */
    private fun note() {
        fun side(attacker: Boolean) = crafts.filter { it.unit.attacker == attacker && it.active }
        fun hull(side: List<Craft>, max: Long) = if (max == 0L) 0 else (side.sumOf { if (it.unit.warship) it.hull.toLong() else 0L } * 100 / max).toInt()
        fun shield(side: List<Craft>, max: Long) = if (max == 0L) 0 else (side.sumOf { if (it.unit.warship) it.shields.toLong() else 0L } * 100 / max).toInt()
        fun wings(side: List<Craft>) = side.filter { it.squadron }.sumOf { TacticalEngine.crafts(it.unit.copy(hull = it.hull)) }
        val a = side(true); val d = side(false); val fa = full[true] ?: (0L to 0L); val fd = full[false] ?: (0L to 0L)
        curve += CurvePoint(now, hull(a, fa.first), hull(d, fd.first), shield(a, fa.second), shield(d, fd.second), wings(a), wings(d))
    }

    /** Who is known to whom. One ship or squadron that sees a target is enough for its whole side. */
    private fun look() {
        for (craft in crafts) { if (!craft.active || craft.unit.ward) { craft.seen = true; continue }
            val before = craft.seen
            craft.seen = !craft.docked && enemies(craft).any { it.view == 0 || distance(it, craft) <= it.view }
            if (!before && craft.seen && craft.unit.warship && craft.unit.attacker != session.playerAttacks && marks.none { it.kind == MarkKind.SEEN && it.unit == craft.unit.id }) { mark(MarkKind.SEEN, craft, "${craft.unit.name} aufgeklärt"); line("Kontakt erkannt: ${craft.unit.name}") } }
    }

    /** Shields come back when nobody has hit the ship for eight seconds. A broken generator fills them only in part. */
    private fun recharge(craft: Craft) {
        if (now % 10 != 0 || now - craft.struck < QUIET || craft.disrupted > 0 || craft.unit.shieldsMax == 0) return
        val limit = (craft.unit.shieldsMax.toLong() * (100 - craft.shieldLoss) / 100).toInt()
        if (craft.shields < limit) craft.shields = minOf(limit, craft.shields + (craft.unit.shieldsMax.toLong() * REGEN * craft.energy.regen * (100 - craft.shieldLoss) / 10_000_000).toInt().coerceAtLeast(1))
    }

    /** Officers share out the power as the situation asks for it. */
    private fun power(craft: Craft) { craft.energy = when {
        craft.order == TacticalOrderKind.RETREAT -> Energy.DRIVE
        craft.unit.shieldsMax > 0 && craft.shields * 100 / craft.unit.shieldsMax < 35 && craft.shieldLoss < 60 -> Energy.SHIELDS
        craft.target?.let(byId::get)?.let { it.present && distance(craft, it) <= craft.profile.mainRange } == true -> Energy.GUNS
        else -> Energy.BALANCED } }
    private val finished get() = now >= TacticalSession.MAX_TICKS || crafts.none { it.unit.attacker && it.active && it.unit.warship } ||
        crafts.none { !it.unit.attacker && it.active && it.unit.warship }

    private fun roll(a: Int, b: Int, c: Int): Int {
        var z = session.seed + a * -7046029254386353131L + b * 2685821657736338717L + c * -4417276706812531889L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return Math.floorMod(z xor (z ushr 31), 100L).toInt()
    }

    private fun distance(a: Craft, b: Craft) = Trig.distance(b.px - a.px, b.py - a.py)
    private fun automatic(craft: Craft) = !craft.unit.commanded || session.autopilot
    private fun enemies(craft: Craft) = if (craft.unit.attacker) defenders else attackers
    private fun friends(craft: Craft) = if (craft.unit.attacker) attackers else defenders
    private var attackers = emptyList<Craft>()
    private var defenders = emptyList<Craft>()
    private fun line(text: String) { log += text; if (log.size > 60) log.removeAt(0) }

    private fun tally(craft: Craft, type: WeaponType, change: (WeaponTally) -> WeaponTally) {
        val key = Triple(craft.unit.attacker, craft.unit.classId, type)
        tallies[key] = change(tallies[key] ?: WeaponTally(key.first, key.second, key.third))
    }

    private fun run(ticks: Int): TacticalSession {
        var left = ticks
        while (left-- > 0 && !finished) step()
        // The last point is the end itself, so that the curve and the report name the same figures.
        if (systems && finished) { curve.removeAll { it.tick == now }; note() }
        return session.copy(tick = now, units = crafts.map { it.store() }, salvos = if (finished) emptyList() else salvos.toList(),
            impacts = impacts.filter { now - it.tick < 8 }, log = log.takeLast(40), tallies = tallies.values.toList(), serial = serial, held = held, marks = marks.toList(), curve = curve.toList())
    }

    private fun step() {
        now++
        settle()
        attackers = crafts.filter { it.unit.attacker && it.present }
        defenders = crafts.filter { !it.unit.attacker && it.present }
        if (systems) { if (now % 5 == 1) look(); if (now % 50 == 1) note() }
        val attackerHealth = attackers.sumOf { if (it.squadron || it.ward) 0L else it.health.toLong() }
        val defenderHealth = defenders.sumOf { if (it.squadron || it.ward) 0L else it.health.toLong() }
        if (session.task?.kind == BattleTaskKind.HOLD && !held && now >= session.task!!.ticks && crafts.any { it.unit.attacker == session.playerAttacks && it.present && it.unit.warship }) {
            held = true; line("Das Depot ist geräumt. Der Rückzug ist frei") }
        for (craft in crafts) {
            if (!craft.active) continue
            if (craft.disrupted > 0) craft.disrupted--
            craft.ion = (craft.ion - craft.unit.hullMax / 4_000 - 1).coerceAtLeast(0)
            if (craft.ward) haul(craft) else if (craft.squadron) fly(craft) else {
                if (automatic(craft)) command(craft, if (craft.unit.attacker) attackerHealth * 100 / defenderHealth.coerceAtLeast(1) else defenderHealth * 100 / attackerHealth.coerceAtLeast(1))
                if (systems) { if (automatic(craft) && Math.floorMod(now + craft.salt, 20) == 0) power(craft); recharge(craft) }
                steer(craft)
            }
        }
        separate()
        settle()
        attackers = attackers.filter { it.present }
        defenders = defenders.filter { it.present }
        for (craft in crafts) if (craft.present) craft.guns.forEach { if (!it.out && it.hardpoint.isDefensive) intercept(craft, it) }
        for (craft in crafts) if (craft.present) for (gun in craft.guns) fire(craft, gun)
        arrive()
    }

    private fun settle() = crafts.forEach { it.px = it.x; it.py = it.y }

    // ------------------------------------------------------------------ course

    private fun command(craft: Craft, ratio: Long) {
        if (craft.order == TacticalOrderKind.RETREAT) return
        val limit = if (craft.stance == Stance.DEFENSIVE) 38 else 22
        if (craft.unit.canJump && craft.engineLoss < 70 && (craft.hullPct < limit && ratio < 130 || ratio < 28)) {
            craft.order = TacticalOrderKind.RETREAT
            mark(MarkKind.RETREAT, craft, "${craft.unit.name} setzt sich ab")
            line("${craft.unit.name} setzt sich ab")
        } else craft.order = TacticalOrderKind.FREE
    }

    /** Freighters keep their course to the jump point, whatever happens around them. */
    private fun haul(craft: Craft) {
        val dx = craft.goalX - craft.x; val dy = craft.goalY - craft.y
        if (Trig.distance(dx, dy) <= craft.unit.speed * 6) { craft.escaped = true; line("${craft.unit.name} ist gesprungen"); return }
        advance(craft, Trig.bearing(dx, dy), 100)
        craft.y = craft.y.coerceIn(craft.length / 2, height - craft.length / 2)
    }

    /** Distance, hull and kind of the target in one number. Lower is better. */
    private fun worth(craft: Craft, other: Craft): Int = distance(craft, other) + craft.health.coerceAtMost(1) * other.hullPct * 14 +
        if (other.squadron) 9_000 else if (other.ward) -1_400 else if (craft.profile.role == CombatRole.ESCORT && other.length > 1_000) 900 else 0

    private fun pick(craft: Craft): Craft? {
        val held = craft.target?.let(byId::get)?.takeIf { it.present && it.unit.attacker != craft.unit.attacker }
        if (held != null && Math.floorMod(now + craft.salt, 40) != 0) return held
        return enemies(craft).filter { !it.squadron }.minWithOrNull(compareBy<Craft> { worth(craft, it) - if (it === held) 800 else 0 }.thenBy { it.index })
            ?: enemies(craft).minWithOrNull(compareBy<Craft> { distance(craft, it) }.thenBy { it.index })
    }

    private fun steer(craft: Craft) {
        val margin = craft.length / 2
        when (craft.order) {
            TacticalOrderKind.RETREAT -> {
                advance(craft, if (craft.unit.attacker) 180 else 0, 100)
                if (craft.disrupted == 0) craft.jump++
                if (craft.jump >= TacticalSession.JUMP_TICKS || craft.x <= 0 || craft.x >= width) {
                    craft.escaped = true
                    line("${craft.unit.name} verlässt das Gefecht")
                    // Fighters cannot stay behind without a hangar. They jump with their ship.
                    crafts.filter { it.squadron && it.active && it.unit.carrierId == craft.unit.id }.forEach { it.escaped = true }
                }
                return
            }
            TacticalOrderKind.MOVE -> {
                val dx = craft.goalX - craft.x
                val dy = craft.goalY - craft.y
                if (Trig.distance(dx, dy) <= craft.unit.speed * 3) craft.order = TacticalOrderKind.IDLE else advance(craft, Trig.bearing(dx, dy), 100)
            }
            TacticalOrderKind.ATTACK -> {
                val target = craft.target?.let(byId::get)?.takeIf { it.present }
                if (target == null) { craft.order = if (automatic(craft)) TacticalOrderKind.FREE else TacticalOrderKind.IDLE; craft.target = null } else engage(craft, target)
            }
            TacticalOrderKind.FREE -> {
                val target = pick(craft)
                craft.target = target?.unit?.id
                if (target != null) engage(craft, target)
            }
            else -> {
                // Standing still the ship turns so that its guns bear.
                val target = craft.target?.let(byId::get)?.takeIf { it.present } ?: enemies(craft).filter { !it.squadron }.minWithOrNull(compareBy<Craft> { distance(craft, it) }.thenBy { it.index })
                if (target != null && distance(craft, target) < craft.profile.mainRange * 12 / 10) present(craft, target, 0)
            }
        }
        craft.x = craft.x.coerceIn(margin, width - margin)
        craft.y = craft.y.coerceIn(margin, height - margin)
    }

    private fun engage(craft: Craft, target: Craft) {
        val range = craft.profile.mainRange
        val stance = if (craft.stance == Stance.BALANCED && craft.order == TacticalOrderKind.FREE && craft.profile.role == CombatRole.ESCORT &&
            enemies(craft).any { it.squadron }) Stance.ESCORT else craft.stance
        if (stance == Stance.ESCORT && craft.order != TacticalOrderKind.ATTACK) {
            val ward = friends(craft).filter { !it.squadron && it !== craft && it.length > craft.length }.maxWithOrNull(compareBy<Craft> { it.length }.thenBy { -it.index })
            if (ward != null) {
                val to = Trig.bearing(target.px - ward.px, target.py - ward.py)
                // Several escorts spread out in front of the ship they cover.
                val place = to + (friends(craft).filter { !it.squadron && it.length <= craft.length }.indexOf(craft) * 38 % 115) - 38
                val gx = ward.px + Trig.cos(place) * 1_700 / Trig.ONE
                val gy = ward.py + Trig.sin(place) * 1_700 / Trig.ONE
                if (Trig.distance(gx - craft.x, gy - craft.y) > 350) return advance(craft, Trig.bearing(gx - craft.x, gy - craft.y), 100)
                return present(craft, target, 0)
            }
        }
        val keep = range * craft.profile.keep / 100 * when (stance) {
            Stance.AGGRESSIVE -> 50
            Stance.DEFENSIVE -> 115
            Stance.DISTANCE -> 120
            else -> 100
        } / 100
        val gap = distance(craft, target)
        val wanted = keep.coerceAtMost(range * 95 / 100)
        when {
            gap > wanted -> advance(craft, Trig.bearing(target.px - craft.x, target.py - craft.y), 100)
            stance == Stance.DISTANCE && gap < wanted * 93 / 100 -> advance(craft, Trig.bearing(craft.x - target.px, craft.y - target.py), 100)
            else -> present(craft, target, 22)
        }
    }

    /** Turns the side with the most guns towards the target, over the shorter way, and drifts on slowly. */
    private fun present(craft: Craft, target: Craft, thrust: Int) {
        val to = Trig.bearing(target.px - craft.x, target.py - craft.y)
        val best = craft.profile.bestBearing
        val a = to - best
        val b = to + best
        advance(craft, if (abs(Hardpoint.angle(a - craft.degrees)) <= abs(Hardpoint.angle(b - craft.degrees))) a else b, thrust)
    }

    /** Turns within the limits of the class, then moves along the bow. Nothing slides sideways. */
    private fun advance(craft: Craft, course: Int, thrust: Int) {
        val delta = Math.floorMod(course * 10 - craft.heading + 1_800, 3_600) - 1_800
        val turn = if (craft.disrupted > 0) craft.unit.turn / 2 else craft.unit.turn
        craft.heading = Math.floorMod(craft.heading + delta.coerceIn(-turn, turn), 3_600)
        if (thrust == 0) return
        val swing = if (craft.squadron) 100 else when (abs(delta)) { in 0..250 -> 100; in 251..700 -> 70; else -> 40 }
        var speed = craft.unit.speed * thrust * swing / 10_000 * (100 - craft.engineLoss) / 100
        if (systems && !craft.squadron) speed = speed * craft.energy.speed / 100
        if (craft.disrupted > 0) speed /= 2
        speed = speed.coerceAtLeast(1)
        // Rounded over ten steps, or slow ships would stand still at flat angles.
        val phase = Math.floorMod(now, 10)
        fun part(value: Int): Int { val total = speed * value * 10 / Trig.ONE; return Math.floorDiv(total * (phase + 1), 10) - Math.floorDiv(total * phase, 10) }
        craft.x += part(Trig.cos(craft.degrees))
        craft.y += part(Trig.sin(craft.degrees))
        craft.moved = true
    }

    private val hangars = session.rules >= TacticalSession.HANGARS

    /** Looks for another deck when the own carrier is gone. */
    private fun rehome(craft: Craft) {
        val slots = SquadronCatalog.specs.getValue(craft.unit.classId).hangarSlots
        val next = friends(craft).filter { !it.squadron && it.active && it.berths >= slots }.minWithOrNull(compareBy<Craft> { distance(craft, it) }.thenBy { it.index }) ?: return
        next.berths -= slots
        craft.home = next.unit.id
        line("${craft.unit.name} wechselt zu ${next.unit.name}")
    }

    /** Fuel, torpedoes, deck crew. Returns true while the squadron is busy with it. */
    private fun operate(craft: Craft, carrier: Craft?): Boolean {
        if (craft.docked) {
            if (craft.service == 0) return false
            // A deck without power and lifts prepares nothing.
            if (carrier?.hangarDown == true) return true
            craft.service--
            if (craft.service > 0) return true
            craft.fuel = craft.unit.fuelMax
            val load = craft.hull * 100L / craft.unit.hullMax.coerceAtLeast(1)
            if (craft.guns.any { it.hardpoint.ammo > 0 && it.ammo < it.hardpoint.ammo * load / 100 } && carrier != null && carrier.magazine > 0) {
                carrier.magazine--
                craft.guns.forEach { if (it.hardpoint.ammo > 0) it.ammo = maxOf(it.ammo, (it.hardpoint.ammo * load / 100).toInt()) }
            }
            line("${craft.unit.name} versorgt und startklar")
            // A squadron that lost most of its craft stays aboard until somebody sends it out again.
            if (craft.hullPct >= SPENT) craft.resume?.let { craft.order = it }
            craft.resume = null
            return false
        }
        if (craft.fuel > 0) craft.fuel--
        if (carrier == null) {
            // Nobody left to land on: the tanks decide.
            if (craft.fuel == 0) { line("${craft.unit.name} ohne Treibstoff aufgegeben"); craft.hull = 0; return true }
            return false
        }
        if (craft.order == TacticalOrderKind.RECALL) return false
        val bomber = craft.profile.role == CombatRole.BOMBER || craft.profile.role == CombatRole.STRIKE
        val empty = bomber && carrier.magazine > 0 && craft.guns.any { it.hardpoint.weaponType == WeaponType.TORPEDO } &&
            craft.guns.none { it.hardpoint.weaponType == WeaponType.TORPEDO && it.ammo >= it.hardpoint.barrels } && craft.order != TacticalOrderKind.ESCORT && craft.order != TacticalOrderKind.INTERCEPT
        // Enough for the way home, plus a reserve.
        val way = distance(craft, carrier) / craft.unit.speed.coerceAtLeast(1) * 13 / 10 + 60
        val broken = craft.hullPct < SPENT && craft.sorties > 0 && craft.unit.hull >= craft.hull && !craft.forced
        if (craft.fuel <= way || empty || broken) {
            craft.resume = if (craft.order == TacticalOrderKind.IDLE || craft.order == TacticalOrderKind.HOLD || craft.order == TacticalOrderKind.MOVE) TacticalOrderKind.FREE else craft.order
            craft.order = TacticalOrderKind.RECALL
            line("${craft.unit.name} kehrt zurück: ${if (broken) "schwere Verluste" else if (empty) "Torpedos verschossen" else "Treibstoff niedrig"}")
        }
        return false
    }

    private fun fly(craft: Craft) {
        if (hangars && !craft.docked && craft.home?.let(byId::get)?.active != true) rehome(craft)
        val carrier = craft.home?.let(byId::get)?.takeIf { it.active }
        if (hangars && operate(craft, carrier)) { if (carrier != null && craft.docked) { craft.x = carrier.x; craft.y = carrier.y; craft.heading = carrier.heading }; return }
        if (craft.docked) {
            if (carrier == null) return
            craft.x = carrier.x; craft.y = carrier.y; craft.heading = carrier.heading
            if (carrier.hangarDown) return
            val near = enemies(craft).any { distance(carrier, it) < SCRAMBLE }
            if (craft.order == TacticalOrderKind.FREE || craft.order == TacticalOrderKind.INTERCEPT || craft.order == TacticalOrderKind.ESCORT || craft.order != TacticalOrderKind.RECALL && near) {
                // One group after the other leaves the hangar.
                if (Math.floorMod(now + craft.index * 7, 14) == 0) {
                    craft.docked = false
                    craft.sorties++
                    if (craft.order == TacticalOrderKind.IDLE) craft.order = TacticalOrderKind.FREE
                    if (craft.sorties == 1) mark(MarkKind.LAUNCH, craft, "${craft.unit.name} gestartet")
                    line("${craft.unit.name} gestartet")
                }
            }
            return
        }
        if (craft.order == TacticalOrderKind.RECALL || carrier?.order == TacticalOrderKind.RETREAT) {
            if (carrier == null) { craft.order = TacticalOrderKind.FREE; craft.resume = null; return }
            if (distance(craft, carrier) < 420) {
                craft.docked = true; craft.order = TacticalOrderKind.RECALL; line("${craft.unit.name} an Bord")
                if (hangars) craft.service = DECK + craft.unit.hullMax / craft.hull.coerceAtLeast(1) * 10
            }
            else advance(craft, Trig.bearing(carrier.px - craft.x, carrier.py - craft.y), 100)
            return
        }
        if (craft.order == TacticalOrderKind.MOVE) {
            if (Trig.distance(craft.goalX - craft.x, craft.goalY - craft.y) < 300) craft.order = TacticalOrderKind.HOLD
            else return advance(craft, Trig.bearing(craft.goalX - craft.x, craft.goalY - craft.y), 100)
        }
        if (craft.order == TacticalOrderKind.ESCORT) {
            val ward = craft.target?.let(byId::get)?.takeIf { it.active }
            if (ward == null) { craft.order = TacticalOrderKind.FREE; craft.target = null } else {
                val threat = enemies(craft).filter { it.squadron && distance(ward, it) < COVER }.minWithOrNull(compareBy<Craft> { distance(craft, it) }.thenBy { it.index })
                if (threat != null) { run(craft, threat); return }
                // A loose circle around the ward. Beside a docked squadron it waits above the carrier.
                val turn = now * 2 + Math.floorMod(craft.salt, 360)
                val gx = ward.px + Trig.cos(turn) * (ward.length / 2 + 450) / Trig.ONE; val gy = ward.py + Trig.sin(turn) * (ward.length / 2 + 450) / Trig.ONE
                return advance(craft, Trig.bearing(gx - craft.x, gy - craft.y), if (Trig.distance(gx - craft.x, gy - craft.y) > 600) 100 else 70)
            }
        }
        val ordered = if (craft.order == TacticalOrderKind.ATTACK) craft.target?.let(byId::get)?.takeIf { it.present } else null
        if (craft.order == TacticalOrderKind.ATTACK && ordered == null) craft.order = TacticalOrderKind.FREE
        val held = craft.target?.let(byId::get)?.takeIf { it.present && it.unit.attacker != craft.unit.attacker && Math.floorMod(now + craft.salt, 30) != 0 }
        val prey = ordered ?: held ?: prey(craft, carrier)
        if (ordered == null) craft.target = prey?.unit?.id
        if (prey == null) {
            val home = carrier ?: return
            return advance(craft, Trig.bearing(home.px - craft.x, home.py - craft.y) + if (distance(craft, home) < 900) 80 else 0, 70)
        }
        run(craft, prey)
    }

    /** Attack run: straight in, through, and around again. */
    private fun run(craft: Craft, prey: Craft) {
        val gap = distance(craft, prey)
        if (gap > prey.length / 2 + 160) advance(craft, Trig.bearing(prey.px - craft.x, prey.py - craft.y), 100) else advance(craft, craft.degrees, 100)
        craft.x = craft.x.coerceIn(0, width); craft.y = craft.y.coerceIn(0, height)
    }

    private fun prey(craft: Craft, carrier: Craft?): Craft? {
        val heavy = craft.profile.role == CombatRole.BOMBER || craft.profile.role == CombatRole.STRIKE && craft.guns.any { it.hardpoint.weaponType == WeaponType.TORPEDO && it.ammo > 0 }
        val home = carrier ?: craft
        val hunt = craft.order == TacticalOrderKind.INTERCEPT
        val wards = if (hangars && !heavy) friends(craft).filter { it.squadron && it.profile.role == CombatRole.BOMBER } else emptyList()
        return enemies(craft).filter { (craft.order == TacticalOrderKind.FREE || hunt) && carrier != null || distance(home, it) < LEASH }.filter { !hunt || it.squadron }.minWithOrNull(compareBy<Craft> { other ->
            // Fighters keep attackers off their own bombers first.
            (if (other.squadron && wards.any { distance(it, other) < COVER }) -2_500 else 0) + distance(craft, other) + when {
                heavy -> if (other.squadron) 8_000 else other.hullPct * 10
                // Interceptors take bombers first, then other fighters, and ships only when nothing flies any more.
                other.squadron -> if (other.profile.role == CombatRole.BOMBER || other.profile.role == CombatRole.STRIKE) -1_500 else 0
                else -> 7_000
            }
        }.thenBy { it.index })
    }

    /** Ships push each other apart along the line between them. Squadrons may pass. */
    private fun separate() {
        val ships = crafts.filter { it.present && !it.squadron }
        for (i in ships.indices) for (j in i + 1 until ships.size) {
            val a = ships[i]
            val b = ships[j]
            val room = (a.length + b.length) * 45 / 100
            val dx = b.x - a.x
            val dy = b.y - a.y
            if (abs(dx) >= room || abs(dy) >= room) continue
            val gap = Trig.distance(dx, dy)
            if (gap >= room) continue
            val push = ((room - gap) / 12).coerceIn(2, 16)
            val ux = if (gap == 0) 0 else dx * push / gap
            val uy = if (gap == 0) push else dy * push / gap
            a.x = (a.x - ux).coerceIn(1, width - 1); a.y = (a.y - uy).coerceIn(100, height - 100)
            b.x = (b.x + ux).coerceIn(1, width - 1); b.y = (b.y + uy).coerceIn(100, height - 100)
        }
    }

    // ------------------------------------------------------------------ guns

    private fun bears(craft: Craft, gun: Gun, other: Craft): Boolean {
        val dx = other.x - craft.x
        val dy = other.y - craft.y
        val range = gun.hardpoint.range
        if (abs(dx) > range || abs(dy) > range || Trig.distance(dx, dy) > range) return false
        return gun.hardpoint.bears(Trig.bearing(dx, dy) - craft.degrees)
    }

    private fun allowed(gun: Gun, other: Craft): Boolean {
        val hp = gun.hardpoint
        val type = hp.weaponType
        return when (hp.targetTypes) {
            TargetType.CAPITAL -> !other.squadron && type.versusShip > 0
            TargetType.FIGHTER -> other.squadron && type.versusCraft > 0
            TargetType.MIXED -> if (other.squadron) type.versusCraft >= 8 else type.versusShip > 0
        }
    }

    private fun choose(craft: Craft, gun: Gun): Craft? {
        val hp = gun.hardpoint
        val type = hp.weaponType
        val defensive = hp.isDefensive
        val main = craft.target?.let(byId::get)
        fun valid(other: Craft) = other.present && other.seen && allowed(gun, other) && bears(craft, gun, other)
        // Torpedoes are fired deliberately when shields are weakened, on an explicit ATTACK order, or by strike/bomber craft.
        fun spend(other: Craft) = type != WeaponType.TORPEDO || craft.squadron || other.shields * 10 < other.unit.shieldsMax * 6 || craft.order == TacticalOrderKind.ATTACK && other === main
        if (main != null && main.unit.attacker != craft.unit.attacker && (!defensive || main.squadron) && valid(main) && spend(main)) return main
        var best: Craft? = null
        var value = Int.MAX_VALUE
        for (other in enemies(craft)) {
            if (!valid(other) || !spend(other)) continue
            val rating = distance(craft, other) + when {
                defensive -> if (other.squadron && (other.profile.role == CombatRole.BOMBER || other.profile.role == CombatRole.STRIKE)) -900 else if (other.squadron) 0 else 6_000
                other.squadron -> 5_000
                hp.category == HardpointCategory.HEAVY_TURBOLASER || type == WeaponType.HEAVY_ION -> -other.length * 2
                else -> 0
            }
            if (rating < value) { value = rating; best = other }
        }
        return best
    }

    private fun chance(craft: Craft, gun: Gun, other: Craft): Int {
        val hp = gun.hardpoint
        val type = hp.weaponType
        val reach = distance(craft, other) * 100 / hp.range.coerceAtLeast(1)
        val base = if (other.squadron) type.versusCraft else type.versusShip
        // Heavy capital batteries struggle to track agile corvettes and frigates.
        val small = if (other.squadron || other.length >= 900) 0 else when (type) {
            WeaponType.HEAVY_TURBOLASER, WeaponType.HEAVY_ION -> if (other.length < 700) 30 else 18
            WeaponType.TURBOLASER, WeaponType.TORPEDO -> if (other.length < 700) 16 else 8
            else -> 0
        }
        return (base - (if (type.guided) 0 else reach * 26 / 100) - small - craft.sensorLoss / 8 - if (craft.disrupted > 0) 15 else 0).coerceIn(2, 95)
    }

    private fun fire(craft: Craft, gun: Gun) {
        if (gun.out) return
        if (gun.cooldown > 0) { if (craft.disrupted == 0 || now % 2 == 0) gun.cooldown--; return }
        val hp = gun.hardpoint
        if (hp.ammo > 0 && gun.ammo < hp.barrels) return
        val target = choose(craft, gun)
        if (target == null) { gun.target = null; return }
        // Exact muzzle coordinates derived from the hardpoint's (normalizedX, normalizedY) on the trimmed hull sprite.
        val along = ((0.5f - hp.normalizedY) * craft.length).toInt()
        val across = ((hp.normalizedX - 0.5f) * craft.width).toInt()
        val sin = Trig.sin(craft.degrees)
        val cos = Trig.cos(craft.degrees)
        val x = craft.x + (along * cos - across * sin) / Trig.ONE
        val y = craft.y + (along * sin + across * cos) / Trig.ONE
        val number = ++serial
        val chance = chance(craft, gun, target)
        val hits = (0 until hp.barrels).count { roll(number, craft.salt, it) < chance }
        val flight = (Trig.distance(target.x - x, target.y - y) / hp.weaponType.velocity).coerceAtLeast(1)
        val strength = if (craft.squadron) (craft.hull * 100L / craft.unit.hullMax).toInt().coerceAtLeast(8) else 100 - craft.weaponLoss / 2
        salvos += Salvo(number, hp.id, hp.weaponType, craft.unit.id, target.unit.id, now, now + flight, hp.barrels, hits,
            (hp.damage.toLong() * craft.unit.power * strength / 10_000).toInt().coerceAtLeast(1), x, y, craft.aim)
        if (hp.ammo > 0) gun.ammo -= hp.barrels
        tally(craft, hp.weaponType) { it.copy(bolts = it.bolts + hp.barrels, hits = it.hits + hits) }
        gun.target = target.unit.id
        gun.cooldown = if (systems && !craft.squadron) (hp.cooldown * craft.energy.reload / 100).coerceIn(1, hp.cooldown * 2) else hp.cooldown
    }

    /** Defensive point-defense and light ion hardpoints intercept incoming guided ordnance inside their firing sector. */
    private fun intercept(craft: Craft, gun: Gun) {
        if (gun.cooldown > 0) return
        val hp = gun.hardpoint
        val index = salvos.indexOfFirst { salvo ->
            if (!salvo.type.guided || salvo.arrival - now > 12 || salvo.arrival <= now) return@indexOfFirst false
            val goal = byId.getValue(salvo.to)
            goal.unit.attacker == craft.unit.attacker && goal.present && distance(craft, goal) < hp.range &&
                hp.bears(Trig.bearing(salvo.x - craft.x, salvo.y - craft.y) - craft.degrees)
        }
        if (index < 0) return
        val salvo = salvos[index]
        gun.cooldown = hp.cooldown
        tally(craft, hp.weaponType) { it.copy(bolts = it.bolts + hp.barrels) }
        if (roll(salvo.id, craft.salt, hp.id.hashCode()) < 34) {
            salvos.removeAt(index)
            impacts += Impact(now, salvo, ImpactKind.INTERCEPTED, craft.unit.id)
            tally(craft, hp.weaponType) { it.copy(hits = it.hits + 1, intercepted = it.intercepted + salvo.bolts) }
        }
    }

    // ------------------------------------------------------------------ hits

    private fun arrive() {
        val due = salvos.filter { it.arrival <= now }
        if (due.isNotEmpty()) {
            salvos.removeAll { it.arrival <= now }
            for (salvo in due) {
                val target = byId.getValue(salvo.to)
                if (!target.present) { impacts += Impact(now, salvo, ImpactKind.LOST); continue }
                if (salvo.hits == 0) { impacts += Impact(now, salvo, ImpactKind.MISS); continue }
                strike(salvo, byId.getValue(salvo.from), target)
            }
        }
        impacts.removeAll { now - it.tick >= 8 }
    }

    private fun strike(salvo: Salvo, source: Craft, target: Craft) {
        // Since squadrons fight in several sorties, a hit takes out craft, not half a squadron.
        val raw = if (hangars && target.squadron) (salvo.damage * salvo.hits * SQUADRON_HIT / 100).coerceAtLeast(1) else salvo.damage * salvo.hits
        target.struck = now
        val before = target.shields
        val onShield = (raw.toLong() * salvo.type.shield / 100).toInt()
        var rest = raw
        if (before > 0) {
            val absorbed = minOf(before, onShield)
            target.shields = before - absorbed
            rest = if (onShield <= before) 0 else (raw.toLong() * (onShield - before) / onShield).toInt()
            if (target.shields == 0 && !target.squadron) mark(MarkKind.SHIELDS_DOWN, target, "Schilde von ${target.unit.name} ausgefallen")
            if (target.shields == 0 && !target.squadron) line("Schilde von ${target.unit.name} ausgefallen")
            tally(source, salvo.type) { it.copy(shieldDamage = it.shieldDamage + absorbed) }
        }
        if (salvo.type.ion && !target.squadron) {
            target.ion += raw
            if (target.ion > target.unit.hullMax / 22 && target.disrupted == 0) {
                target.ion = 0
                target.disrupted = 60
                line("Ionentreffer legt Systeme von ${target.unit.name} lahm")
            }
        }
        impacts += Impact(now, salvo, if (rest == 0) ImpactKind.SHIELD else ImpactKind.HULL)
        if (rest == 0 || target.hull == 0) return
        val pctBefore = target.hullPct
        var damage = (rest.toLong() * salvo.type.hull / 100).toInt().coerceAtLeast(1)
        // A rare hit finds a magazine or a reactor feed.
        if (salvo.type.antiShip && !target.squadron && roll(salvo.id, target.salt, 4_099) < 3) {
            damage *= 3
            mark(MarkKind.HEAVY, target, "Schwerer Treffer auf ${target.unit.name}")
            line("Schwerer Treffer auf ${target.unit.name}")
            if (roll(salvo.id, target.salt, 8_209) < 25) silence(target)
        }
        if (salvo.aim != AimPoint.HULL && !target.squadron && !salvo.type.ion) {
            val loss = (damage * 75L / target.unit.hullMax.coerceAtLeast(1)).toInt() + if (roll(salvo.id, 77, 5) < (damage * 7_500L / target.unit.hullMax % 100).toInt()) 1 else 0
            if (salvo.aim == AimPoint.WEAPONS) {
                val old = target.weaponLoss
                target.weaponLoss = (old + loss).coerceAtMost(80)
                if (old / 20 != target.weaponLoss / 20) silence(target)
            } else if (salvo.aim == AimPoint.ENGINES && !systems) target.engineLoss = (target.engineLoss + loss).coerceAtMost(80)
            else wreck(target, salvo.aim, loss)
            damage = damage * 60 / 100
        }
        damage = damage.coerceAtMost(target.hull)
        target.hull -= damage
        tally(source, salvo.type) { it.copy(hullDamage = it.hullDamage + damage) }
        if (target.hull == 0) mark(if (target.squadron) MarkKind.WING_LOST else MarkKind.DESTROYED, target, if (target.squadron) "${target.unit.name} aufgerieben" else "${target.unit.name} zerstört")
        if (target.hull == 0) line(if (target.squadron) "${target.unit.name} aufgerieben" else "${target.unit.name} zerstört")
        else if (!target.squadron) for (mark in BREAKS) if (pctBefore >= mark && target.hullPct < mark) { silence(target)
            // Whatever breaks through the armour rarely stops at the guns.
            if (systems) wreck(target, PARTS[roll(salvo.id, target.salt, mark) * PARTS.size / 100], BREACH) }
    }

    private fun wreck(target: Craft, part: AimPoint, loss: Int) {
        if (loss <= 0 || part == AimPoint.HANGAR && (target.guns.isEmpty() || target.unit.berths == 0 && target.unit.magazine == 0 && crafts.none { it.home == target.unit.id })) return
        val old: Int; val new: Int
        when (part) {
            AimPoint.SHIELDS -> { old = target.shieldLoss; target.shieldLoss = (old + loss).coerceAtMost(100); new = target.shieldLoss }
            AimPoint.HANGAR -> { old = target.hangarLoss; target.hangarLoss = (old + loss).coerceAtMost(100); new = target.hangarLoss }
            AimPoint.SENSORS -> { old = target.sensorLoss; target.sensorLoss = (old + loss).coerceAtMost(100); new = target.sensorLoss }
            AimPoint.ENGINES -> { old = target.engineLoss; target.engineLoss = (old + loss).coerceAtMost(80); new = target.engineLoss }
            else -> return
        }
        if (old < TacticalUnit.OUT && new >= TacticalUnit.OUT) { mark(MarkKind.SYSTEM_OUT, target, "${target.unit.name}: ${part.label} ausgefallen"); line("${target.unit.name}: ${part.label} ausgefallen") }
        else if (old == 0 && new > 0) line("${target.unit.name}: ${part.label} beschädigt")
    }

    /** Heavy damage puts one hardpoint out of action for the rest of the battle. */
    private fun silence(target: Craft) {
        val working = target.guns.filter { !it.out }
        if (working.size < 2) return
        val gun = working[roll(serial, target.salt, target.hull) * working.size / 100]
        gun.out = true
        line("${target.unit.name}: ${gun.hardpoint.name} ausgefallen")
    }

    companion object {
        /** What one breach of the armour costs a system. Two on the same one put it out of action. */
        const val BREACH = 34
        /** Distance to the carrier at which fighters scramble on their own. */
        const val SCRAMBLE = 7_500
        const val LEASH = 5_500
        /** Radius around a ward in which an escort attacks. */
        const val COVER = 2_600
        /** Ticks on deck for fuel and torpedoes: twelve seconds. */
        const val DECK = 120
        /** Below this strength in percent a squadron breaks off. */
        const val SPENT = 40
        const val SQUADRON_HIT = 45
        private val BREAKS = listOf(75, 50, 25)
        private val PARTS = listOf(AimPoint.SHIELDS, AimPoint.SENSORS, AimPoint.HANGAR, AimPoint.ENGINES)
        /** Ticks without a hit after which shields begin to recover, and how much per second in tenths of a percent. */
        const val QUIET = 80
        const val REGEN = 9L

        fun run(session: TacticalSession, ticks: Int) = BatteryEngine(session).run(ticks)
    }
}
