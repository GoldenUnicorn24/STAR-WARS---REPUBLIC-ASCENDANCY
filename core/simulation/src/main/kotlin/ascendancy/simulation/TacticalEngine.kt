package ascendancy.simulation

import ascendancy.model.*

/** Low-frequency transactions of an actively led battle. Movement and fire run through [TacticalEngine]. */
sealed interface TacticalOrder : Order {
    data class Begin(override val id: EntityId, override val actor: EntityId, val battleId: EntityId) : TacticalOrder

    /** Writes the finished session into the campaign exactly once and then moves campaign time on. */
    data class Conclude(override val id: EntityId, override val actor: EntityId, val battleId: EntityId) : TacticalOrder
}

data class TacticalCommand(
    val actor: EntityId, val units: Set<EntityId>, val kind: TacticalOrderKind,
    val x: Int = 0, val y: Int = 0, val target: EntityId? = null,
)

object TacticalEngine {
    private const val SQUADRON_HULL = 30

    private fun side(world: WorldState, battle: SpaceBattle, actor: EntityId): Boolean? {
        fun commands(fleets: Set<EntityId>) = fleets.any { id ->
            world.fleetsById[id]?.let { world.canCommand(actor, it) && !world.shipsByFleet[id].isNullOrEmpty() } == true
        }
        return when {
            commands(battle.attackerFleetIds) -> true
            commands(battle.defenderFleetIds) -> false
            else -> null
        }
    }

    /** Why [actor] cannot lead this battle in person. Null means they can. */
    fun obstacle(world: WorldState, actor: EntityId, battle: SpaceBattle): Rejection? {
        if (side(world, battle, actor) == null) return Rejection.AUTHORITY
        val person = world.peopleById[actor] ?: return Rejection.INVALID
        val present = person.aboard?.let { it in battle.attackerFleetIds || it in battle.defenderFleetIds } == true ||
            person.locationId == battle.systemId && !world.travelling(actor)
        return if (present) null else Rejection.NOT_PRESENT
    }

    internal fun begin(world: WorldState, battle: SpaceBattle, actor: EntityId): TacticalSession {
        val playerAttacks = checkNotNull(side(world, battle, actor))
        val units = buildList {
            for ((attacker, fleetIds) in listOf(true to battle.attackerFleetIds, false to battle.defenderFleetIds)) {
                val ships = world.ships.filter { it.fleetId in fleetIds }.sortedWith(compareByDescending<Ship> { it.profile.strength }.thenBy { it.id.value })
                ships.forEachIndexed { index, ship ->
                    val fleet = world.fleet(ship.fleetId)
                    val commanded = attacker == playerAttacks && world.canCommand(actor, fleet)
                    val lead = maxOf(CombatEngine.commandBonus(world, fleet), if (commanded) CombatEngine.leadership(world.peopleById.getValue(actor)) else 0)
                    val tactics = TacticalCatalog.ship(ship.hullId)
                    val profile = ship.profile
                    val crew = (100 * ship.systems.crew / profile.crew.coerceAtLeast(1)).coerceIn(25, 100)
                    val hullMax = 400 + profile.strength * 22
                    val shieldsMax = profile.shields * 12
                    val row = (index + 1) / 2 * if (index % 2 == 0) 1 else -1
                    val x = if (attacker) 2_200 - (index / 5) * 900 else 13_800 + (index / 5) * 900
                    val y = (TacticalSession.HEIGHT / 2 + (row % 5) * 1_450).coerceIn(700, TacticalSession.HEIGHT - 700)
                    add(TacticalUnit(
                        ship.id, fleet.id, ship.hullId, ship.name, attacker, commanded, x = x, y = y,
                        hull = (hullMax * ship.condition / 100).coerceAtLeast(1), hullMax = hullMax,
                        shields = shieldsMax * ship.systems.shields / 100, shieldsMax = shieldsMax,
                        damage = (profile.strength * ship.systems.weapons * crew / 20_000 * lead / 100).coerceAtLeast(2),
                        range = tactics.range, speed = (tactics.speed * ship.systems.engines.coerceAtLeast(30) / 100).coerceAtLeast(3),
                        reload = tactics.reload, canJump = ship.canJump, headingX = if (attacker) 1 else -1,
                    ))
                    if (ship.canOperateHangar) world.squadronsOn(ship.id).filter { it.strength > 0 && it.spec.troopCapacity == 0 }
                        .forEachIndexed { wing, group ->
                            add(TacticalUnit(
                                group.id, fleet.id, group.craftId, group.name, attacker, commanded, carrierId = ship.id,
                                x = x + if (attacker) 500 else -500, y = (y + 380 * (wing + 1)).coerceAtMost(TacticalSession.HEIGHT - 200),
                                hull = group.strength * SQUADRON_HULL, hullMax = group.maxStrength * SQUADRON_HULL,
                                shields = 0, shieldsMax = 0, damage = (group.spec.attack * group.readiness / 300).coerceAtLeast(1),
                                range = TacticalCatalog.squadron.range, speed = TacticalCatalog.squadron.speed,
                                reload = TacticalCatalog.squadron.reload, canJump = true, headingX = if (attacker) 1 else -1,
                            ))
                        }
                }
            }
        }
        return TacticalSession(battle.id, battle.systemId, playerAttacks,
            world.seed xor battle.id.value.hashCode().toLong() xor battle.startHour, units = units,
            log = listOf("Feindkontakt über ${world.system(battle.systemId).name}"))
    }

    /** Checks the mandate again for every single unit, then changes only the session. */
    fun command(world: WorldState, session: TacticalSession, order: TacticalCommand): Quote<TacticalSession> {
        if (session.finished || order.units.isEmpty()) return Quote.Blocked(Rejection.INVALID)
        for (id in order.units) {
            val unit = session.unitsById[id] ?: return Quote.Blocked(Rejection.INVALID)
            val fleet = world.fleetsById[unit.fleetId]
            if (unit.attacker != session.playerAttacks || fleet == null || !world.canCommand(order.actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
            if (!unit.active) return Quote.Blocked(Rejection.INVALID)
            if (order.kind == TacticalOrderKind.RETREAT && !unit.canJump) return Quote.Blocked(Rejection.SYSTEM_DAMAGED)
        }
        if (order.kind == TacticalOrderKind.ATTACK) {
            val target = order.target?.let { session.unitsById[it] }
            if (target == null || !target.active || target.attacker == session.playerAttacks) return Quote.Blocked(Rejection.INVALID)
        }
        val goalX = order.x.coerceIn(200, TacticalSession.WIDTH - 200)
        val goalY = order.y.coerceIn(200, TacticalSession.HEIGHT - 200)
        // In the order they already have, so their courses do not cross.
        val rank = session.units.filter { it.id in order.units }.sortedWith(compareBy<TacticalUnit> { it.y }.thenBy { it.id.value }).map { it.id }
        return Quote.Available(session.copy(commands = session.commands + 1, autopilot = false, units = session.units.map { unit ->
            if (unit.id !in order.units) unit else {
                // A group keeps some room between its ships instead of stacking on one point.
                val offset = (rank.indexOf(unit.id) * 2 - rank.lastIndex) * 350
                unit.copy(order = order.kind, target = order.target.takeIf { order.kind == TacticalOrderKind.ATTACK },
                    goalX = goalX, goalY = (goalY + offset).coerceIn(200, TacticalSession.HEIGHT - 200))
            }
        }))
    }

    /** Hands the rest of the battle to the officers on the bridge. Same session, same rules. */
    fun delegate(session: TacticalSession) = session.copy(autopilot = true)

    fun advance(session: TacticalSession, ticks: Int): TacticalSession {
        var state = session
        repeat(ticks) { if (state.finished) return state; state = tick(state) }
        return state
    }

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

    private fun tick(session: TacticalSession): TacticalSession {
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

    fun hours(session: TacticalSession) =
        ((session.tick + TacticalSession.TICKS_PER_HOUR - 1) / TacticalSession.TICKS_PER_HOUR).coerceAtLeast(1)

    internal fun conclude(world: WorldState, session: TacticalSession, nextId: (String) -> EntityId): Pair<WorldState, BattleReport> {
        val battle = world.battles.single { it.id == session.battleId }
        val units = session.unitsById
        val destroyed = world.ships.filter { units[it.id]?.destroyed == true }
        val destroyedIds = destroyed.map { it.id }.toSet()
        val damaged = mutableListOf<String>()
        val ships = world.ships.mapNotNull { ship ->
            val unit = units[ship.id] ?: return@mapNotNull ship
            if (unit.destroyed) return@mapNotNull null
            // Rounding never repairs a ship: the new value is bounded by the one it entered the battle with.
            val condition = unit.hullPct.coerceIn(1, ship.condition.coerceAtLeast(1))
            val loss = ship.condition - condition
            if (loss >= 6) damaged += ship.name
            val system = ship.systems
            fun worn(value: Int, share: Int, floor: Int) = (value - loss / share).coerceAtLeast(minOf(value, floor))
            ship.copy(condition = condition, systems = system.copy(
                shields = minOf(system.shields, unit.shieldPct), weapons = worn(system.weapons, 2, 10), engines = worn(system.engines, 3, 10),
                hyperdrive = worn(system.hyperdrive, 4, 15), sensors = worn(system.sensors, 3, 15),
                hangar = system.hangar?.let { worn(it, 3, 10) },
                crew = (system.crew - (ship.profile.crew * loss / 260).coerceAtMost(system.crew / 3)).coerceAtLeast(1),
                supply = (system.supply - 4 * hours(session)).coerceAtLeast(0),
            ))
        }
        var squadronLosses = 0
        val squadrons = world.squadrons.mapNotNull { group ->
            val unit = units[group.id]
            // Without their carrier the crews are lost as well. This is the rule of the strategic battle.
            val strength = if (group.carrierShipId in destroyedIds) 0 else unit?.let { ((it.hull + SQUADRON_HULL - 1) / SQUADRON_HULL).coerceAtMost(group.strength) } ?: group.strength
            squadronLosses += group.strength - strength
            when {
                group.carrierShipId in destroyedIds -> null
                unit == null -> group
                else -> group.copy(strength = strength, readiness = (group.readiness - 8).coerceAtLeast(minOf(group.readiness, 30)),
                    experience = (group.experience + 6).coerceAtMost(100))
            }
        }
        fun remaining(attacker: Boolean) = session.units.filter { it.attacker == attacker && !it.squadron && it.active }
        val attackers = remaining(true)
        val defenders = remaining(false)
        val victor = when {
            attackers.isNotEmpty() && defenders.isEmpty() -> battle.attackerFactionId
            defenders.isNotEmpty() && attackers.isEmpty() -> battle.defenderFactionId
            else -> null
        }
        val leaving = (if (attackers.isEmpty()) battle.attackerFleetIds else emptySet()) +
            if (defenders.isEmpty()) battle.defenderFleetIds else emptySet()
        fun survivors(attacker: Boolean) = session.units.count { it.attacker == attacker && !it.squadron && !it.destroyed }
        val escaped = session.units.filter { it.escaped && !it.squadron }.map { it.name }
        val rounds = battle.roundLog + session.log + buildList {
            if (escaped.isNotEmpty()) add("Abgesetzt: ${escaped.joinToString()}")
            add("Persönlich geführt · ${session.tick / TacticalSession.TICKS_PER_SECOND} s Gefecht · ${hours(session)} h Einsatzzeit · ${session.commands} Befehle")
        }
        return CombatEngine.settle(world.copy(ships = ships, squadrons = squadrons, tactical = null,
            groundFormations = CombatEngine.stranded(world, ships, battle.attackerFleetIds + battle.defenderFleetIds)), battle, victor, leaving,
            survivors(true), survivors(false), destroyed.map { it.name }, damaged, squadronLosses, rounds, nextId)
            .let { (state, report) ->
                val led = report.copy(led = true, durationHours = hours(session))
                state.copy(battleReports = state.battleReports.map { if (it.id == led.id) led else it }) to led
            }
    }
}
