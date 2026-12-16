package ascendancy.simulation

import ascendancy.model.*

/**
 * The rules of 0.3.4, unchanged. A battle that was running during the update is fought to its end with them,
 * so no shield, no damage and no ammunition is made up for it.
 */
internal object LegacyTactics {
    private fun roll(seed: Long, tick: Int, id: EntityId): Int {
        var z = seed + tick * -7046029254386353131L + id.value.hashCode() * 2685821657736338717L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return Math.floorMod(z xor (z ushr 31), 100L).toInt()
    }

    private fun distance(a: TacticalUnit, b: TacticalUnit) = distance(b.x - a.x, b.y - a.y)
    private fun distance(dx: Int, dy: Int) = kotlin.math.sqrt((dx.toLong() * dx + dy.toLong() * dy).toDouble()).toInt()

    private fun TacticalUnit.toward(x: Int, y: Int): TacticalUnit {
        val dx = x - this.x
        val dy = y - this.y
        val length = distance(dx, dy)
        if (length == 0) return this
        val step = minOf(speed, length)
        return copy(x = this.x + (dx.toLong() * step / length).toInt(), y = this.y + (dy.toLong() * step / length).toInt(),
            headingX = dx * 100 / length, headingY = dy * 100 / length)
    }

    fun tick(session: TacticalSession): TacticalSession {
        val now = session.tick + 1
        val alive = session.units.filter { it.active }
        val strength = alive.filter { !it.squadron }.groupBy { it.attacker }.mapValues { (_, list) -> list.sumOf { (it.hull + it.shields).toLong() } }
        val log = session.log.toMutableList()

        val moved = session.units.map { unit ->
            if (!unit.active) return@map unit
            val automatic = !unit.commanded || session.autopilot
            var own = unit
            if (automatic) {
                val ratio = (strength[unit.attacker] ?: 0) * 100 / (strength[!unit.attacker] ?: 1).coerceAtLeast(1)
                val flee = !unit.squadron && unit.canJump && (unit.hullPct < 22 && ratio < 130 || ratio < 28)
                if (flee && unit.order != TacticalOrderKind.RETREAT) {
                    own = unit.copy(order = TacticalOrderKind.RETREAT)
                    log += "${unit.name} setzt sich ab"
                }
            }
            val enemies = alive.filter { it.attacker != unit.attacker }
            val chosen = own.target?.let { id -> enemies.find { it.id == id } }
            val nearest = enemies.minWithOrNull(compareBy<TacticalUnit> {
                // Escorts look for the closest threat. Capital ships leave fighters to the squadrons while a hull is in reach.
                distance(unit, it) + if (it.squadron && !unit.squadron) 2_500 else 0
            }.thenBy { it.id.value })
            when {
                own.order == TacticalOrderKind.RETREAT -> {
                    val edge = if (own.attacker) -400 else TacticalSession.WIDTH + 400
                    val next = own.toward(edge, own.y)
                    if (next.x <= 0 || next.x >= TacticalSession.WIDTH) {
                        log += "${own.name} verlässt das Gefecht"
                        next.copy(escaped = true)
                    } else next
                }
                own.squadron && own.order != TacticalOrderKind.ATTACK && own.order != TacticalOrderKind.MOVE -> {
                    val carrier = alive.find { it.id == own.carrierId }
                    val leash = if (automatic) 6_000 else 3_200
                    val prey = nearest?.takeIf { carrier == null || distance(carrier, it) < leash }
                    if (prey != null) own.copy(target = prey.id).let { if (distance(it, prey) > it.range * 6 / 10) it.toward(prey.x, prey.y) else it }
                    else if (carrier != null) own.copy(target = null).let { if (distance(it, carrier) > 520) it.toward(carrier.x, carrier.y) else it }
                    else own
                }
                own.order == TacticalOrderKind.MOVE -> {
                    val next = own.toward(own.goalX, own.goalY)
                    if (distance(next.goalX - next.x, next.goalY - next.y) <= next.speed) next.copy(order = TacticalOrderKind.IDLE) else next
                }
                own.order == TacticalOrderKind.ATTACK && chosen == null -> own.copy(order = TacticalOrderKind.IDLE, target = null)
                own.order == TacticalOrderKind.ATTACK && chosen != null ->
                    if (distance(own, chosen) > own.range * 8 / 10) own.toward(chosen.x, chosen.y) else own
                automatic && nearest != null -> own.copy(target = nearest.id).let {
                    if (distance(it, nearest) > it.range * 75 / 100) it.toward(nearest.x, nearest.y) else it
                }
                else -> own
            }
        }.toMutableList()

        // Ships keep clear of each other. Squadrons may pass.
        for (i in moved.indices) {
            val a = moved[i]
            if (!a.active || a.squadron) continue
            for (j in i + 1 until moved.size) {
                val b = moved[j]
                if (!b.active || b.squadron || kotlin.math.abs(a.x - b.x) > 520 || kotlin.math.abs(a.y - b.y) > 420) continue
                val push = if (b.y >= moved[i].y) 12 else -12
                moved[j] = b.copy(y = (b.y + push).coerceIn(150, TacticalSession.HEIGHT - 150))
            }
        }

        // Everyone fires at the state before this salvo, so the order of the list gives no one the first shot.
        val targets = moved.associateBy { it.id }
        val incoming = linkedMapOf<EntityId, Int>()
        val shots = mutableListOf<Shot>()
        for (i in moved.indices) {
            val unit = moved[i]
            if (!unit.active) continue
            if (unit.cooldown > 0) { moved[i] = unit.copy(cooldown = unit.cooldown - 1); continue }
            fun valid(candidate: TacticalUnit?) = candidate != null && candidate.active && candidate.attacker != unit.attacker && distance(unit, candidate) <= unit.range
            val aim = targets[unit.target].takeIf(::valid) ?: moved.filter(::valid)
                .minWithOrNull(compareBy<TacticalUnit> { if (it.squadron && !unit.squadron) 1 else 0 }.thenBy { distance(unit, it) }.thenBy { it.id.value }) ?: continue
            val reach = distance(unit, aim) * 100 / unit.range.coerceAtLeast(1)
            val chance = when {
                aim.squadron && !unit.squadron -> 24
                aim.squadron -> 46
                else -> 88 - reach / 4
            }
            val hit = roll(session.seed, now, unit.id) < chance
            if (hit) incoming[aim.id] = (incoming[aim.id] ?: 0) + unit.damage
            shots += Shot(now, unit.id, aim.id, hit, aim.shields > 0)
            moved[i] = unit.copy(cooldown = unit.reload)
        }
        val struck = moved.map { unit ->
            val damage = incoming[unit.id] ?: return@map unit
            val absorbed = minOf(unit.shields, damage)
            val hull = (unit.hull - (damage - absorbed)).coerceAtLeast(0)
            if (unit.shields > 0 && unit.shields == absorbed && !unit.squadron) log += "Schilde von ${unit.name} ausgefallen"
            if (hull == 0) log += if (unit.squadron) "${unit.name} aufgerieben" else "${unit.name} zerstört"
            unit.copy(shields = unit.shields - absorbed, hull = hull)
        }
        return session.copy(tick = now, units = struck, log = log.takeLast(40), shots = (session.shots + shots).filter { now - it.tick < 6 }.takeLast(80))
    }
}
