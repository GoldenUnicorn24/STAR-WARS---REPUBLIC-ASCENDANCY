package ascendancy.simulation

import ascendancy.model.*
import kotlin.math.abs

/** An order to squads on the map. Checked against the mandate for every single squad. */
data class GroundCommand(
    val actor: EntityId, val squads: Set<String>, val kind: SquadOrder,
    val x: Int = 0, val y: Int = 0, val target: String? = null, val formation: SquadFormation = SquadFormation.LINE,
)

/** Everything from the first step on the ground to the last shot. What it means for the campaign is decided in [GroundSettlement]. */
object GroundBattle {
    internal const val W = GroundSession.WIDTH
    internal const val H = GroundSession.HEIGHT
    internal const val F = GroundSession.FIELD
    internal val LANDING = (W / 2 * F + 50) to ((H - 3) * F + 50)
    internal val CAMP = (W / 2 * F + 50) to (2 * F + 50)

    /** True: attackers, false: defenders, null: no troops of this battle are under the command of [actor]. */
    fun side(world: WorldState, op: GroundOperation, actor: EntityId): Boolean? {
        fun commands(ids: Set<EntityId>) = ids.any { id -> world.formationsById[id]?.let { it.totalElements > 0 && world.canCommandGround(actor, it) } == true }
        return when { commands(op.attackerFormationIds) -> true; commands(op.defenderFormationIds) -> false; else -> null }
    }

    /** Why [actor] cannot lead this battle in person. Null means they can. */
    fun obstacle(world: WorldState, actor: EntityId, op: GroundOperation): Rejection? {
        if (op.rules < GroundOperation.MAP || op.defenderFormationIds.none { (world.formationsById[it]?.totalElements ?: 0) > 0 }) return Rejection.INVALID
        if (side(world, op, actor) == null) return Rejection.AUTHORITY
        val person = world.peopleById[actor] ?: return Rejection.INVALID
        val fleets = op.formations.mapNotNull { world.formationsById[it]?.embarkedFleetId }.toSet()
        val present = person.aboard?.let { it in fleets || world.fleetsById[it]?.let { f -> f.systemId == op.systemId && f.voyage == null } == true } == true ||
            person.locationId == op.systemId && !world.travelling(actor)
        return if (present) null else Rejection.NOT_PRESENT
    }

    /** Transport weight that can be moved between orbit and ground at once. Zero while the enemy holds the orbit or no fleet is there. */
    internal fun lift(world: WorldState, op: GroundOperation): Int {
        val side = op.attackerFactionId
        if (WarDesk.hostiles(world, side, op.systemId).isNotEmpty()) return 0
        val carriers = op.attackerFormationIds.mapNotNull { world.formationsById[it]?.embarkedFleetId }.toSet()
        val fleets = carriers.ifEmpty { world.fleets.filter { it.factionId == side && it.systemId == op.systemId && it.voyage == null }.map { it.id }.toSet() }
        return fleets.sumOf { world.fleetTroopCapacity(it) }
    }

    /** [actor] null: nobody leads in person, the officers of both sides decide. */
    internal fun begin(world: WorldState, op: GroundOperation, actor: EntityId?): GroundSession {
        val seed = world.seed xor op.id.value.hashCode().toLong() * 31 xor op.startHour
        val plan = GroundMaps.create(GroundMaps.biome(op.systemId), op.goal, seed)
        val attacks = actor?.let { side(world, op, it) } ?: true
        val lift = lift(world, op)
        fun squads(ids: Set<EntityId>, attacker: Boolean): List<GroundSquad> {
            val all = ids.sortedBy { it.value }.mapNotNull { world.formationsById[it] }.flatMap { f ->
                val leader = f.commanderId?.let { world.peopleById[it] }
                val own = actor != null && attacker == attacks && world.canCommandGround(actor, f)
                val lead = maxOf(leader?.let(CombatEngine::leadership) ?: 100, if (own) CombatEngine.leadership(world.peopleById.getValue(actor!!)) else 0)
                f.units.entries.sortedBy { it.key.value }.flatMap { (type, count) ->
                    val p = SquadCatalog.of(type)
                    (0 until count).map { n ->
                        val hurt = n < (f.damaged[type] ?: 0)
                        n to GroundSquad("${f.id.value}/${type.value}/$n", f.id, type, attacker, own, 0, 0,
                            strength = if (hurt) p.strength / 2 else p.strength, strengthMax = p.strength, shield = p.shield, shieldMax = p.shield,
                            morale = f.morale * 10, steady = f.morale * 10, rounds = (p.rounds * f.supply / 100).coerceAtLeast(p.rounds / 10), roundsMax = p.rounds, experience = f.experience,
                            // No two squads are alike on one day. Which ones do well is settled before the first shot.
                            power = lead * (60 + f.readiness * 2 / 5) / 100 * (84 + Math.floorMod("${f.id.value}/${type.value}/$n".hashCode() * 31L xor seed * 2_654_435_761L, 33L).toInt()) / 100, heading = if (attacker) 270 else 90)
                    }
                }
            }
            // Every kind of troops is represented in the first wave.
            return all.sortedWith(compareBy<Pair<Int, GroundSquad>> { it.first }.thenBy { SquadCatalog.of(it.second.type).kind }.thenBy { it.second.id }).map { it.second }
        }
        val attackers = squads(op.attackerFormationIds, true)
        val defenders = squads(op.defenderFormationIds, false)
        val aboard = op.attackerFormationIds.any { world.formationsById[it]?.embarkedFleetId != null }
        var weight = 0
        val session = GroundSession(op.id, op.systemId, GroundMaps.biome(op.systemId), op.goal, attacks, seed, plan.tiles, plan.points, emptyList(),
            lift = lift, berths = lift, nextWave = GroundSession.WAVE_TICKS, posture = op.attackerDirective, defence = op.defenderDirective)
        val taken = mutableSetOf<Int>()
        val placed = attackers.mapIndexed { i, squad ->
            weight += GroundUnitCatalog.specs.getValue(squad.type).transportWeight
            if (i >= GroundSession.WAVE || aboard && weight > lift.coerceAtLeast(600)) squad.copy(reserve = true, x = LANDING.first, y = LANDING.second, goalX = LANDING.first, goalY = LANDING.second)
            else spot(session, LANDING.first, LANDING.second, SquadCatalog.of(squad.type).vehicle, taken).let { (x, y) -> squad.copy(x = x, y = y, goalX = x, goalY = y) }
        } + defenders.mapIndexed { i, squad ->
            if (i >= GroundSession.WAVE) squad.copy(reserve = true, x = CAMP.first, y = CAMP.second, goalX = CAMP.first, goalY = CAMP.second) else {
                val posts = session.points.filter { it.kind != GroundPointKind.ZONE }
                val (px, py) = when {
                    op.goal == GroundGoal.EVACUATE -> (3 + i * 5 % 15) * F + 50 to (if (i % 2 == 0) 17 - i / 4 else 11 - i / 4) * F + 50
                    i % 4 == 3 || posts.isEmpty() -> W / 2 * F + 50 to 5 * F + 50
                    else -> posts[post(i, posts.size)].let { it.x to it.y }
                }
                spot(session, px, py, SquadCatalog.of(squad.type).vehicle, taken).let { (x, y) -> squad.copy(x = x, y = y, goalX = x, goalY = y) }
            }
        }
        return GroundField.look(session.copy(squads = placed, log = listOf(when {
            op.goal == GroundGoal.EVACUATE -> "Die Abholzone liegt hinter den feindlichen Linien"
            aboard -> "Erste Welle auf ${world.system(op.systemId).name} gelandet"
            else -> "Gefecht um ${world.system(op.systemId).name}"
        })))
    }

    /** Two positions out of three decide. The garrison keeps its weight at the two in the rear and only an outpost in front. */
    internal fun post(index: Int, posts: Int) = if (posts < 3) index % posts.coerceAtLeast(1) else intArrayOf(1, 2, 1, 2, 0)[index % 5]

    /** The nearest open field to a place that nobody else has been given yet. */
    internal fun spot(session: GroundSession, x: Int, y: Int, vehicle: Boolean, taken: MutableSet<Int>): Pair<Int, Int> {
        val cx = (x / F).coerceIn(0, W - 1); val cy = (y / F).coerceIn(0, H - 1)
        var best = cy * W + cx; var value = Int.MAX_VALUE
        for (j in 0 until H) for (i in 0 until W) {
            val t = session.terrain(i, j)
            if ((if (vehicle) t.wheels else t.foot) == 0 || j * W + i in taken) continue
            val d = (i - cx) * (i - cx) + (j - cy) * (j - cy)
            // Men look for cover when it is as near.
            val v = d * 10 - (if (vehicle) 0 else t.cover / 10)
            if (v < value) { value = v; best = j * W + i }
        }
        taken += best
        return best % W * F + 50 to best / W * F + 50
    }

    /** Checks the mandate again for every squad, then changes only the session. */
    fun command(world: WorldState, session: GroundSession, order: GroundCommand): Quote<GroundSession> {
        if (session.finished || order.squads.isEmpty()) return Quote.Blocked(Rejection.INVALID)
        for (id in order.squads) {
            val squad = session.squadsById[id] ?: return Quote.Blocked(Rejection.INVALID)
            val formation = world.formationsById[squad.formationId]
            if (squad.attacker != session.playerAttacks || formation == null || !world.canCommandGround(order.actor, formation)) return Quote.Blocked(Rejection.AUTHORITY)
            if (!squad.active) return Quote.Blocked(Rejection.INVALID)
        }
        if (order.kind == SquadOrder.ATTACK) {
            val target = order.target?.let { session.squadsById[it] }
            if (target == null || !target.active || target.attacker == session.playerAttacks || target.id !in session.visible) return Quote.Blocked(Rejection.INVALID)
        }
        val goals = if (order.kind == SquadOrder.MOVE) places(session, order) else emptyMap()
        return Quote.Available(session.copy(commands = session.commands + 1, autopilot = false, squads = session.squads.map { s ->
            if (s.id !in order.squads) s else s.copy(order = order.kind, target = order.target.takeIf { order.kind == SquadOrder.ATTACK },
                goalX = goals[s.id]?.first ?: s.x, goalY = goals[s.id]?.second ?: s.y)
        }))
    }

    private fun places(session: GroundSession, order: GroundCommand): Map<String, Pair<Int, Int>> {
        val group = session.squads.filter { it.id in order.squads }.sortedWith(compareBy<GroundSquad> { it.x }.thenBy { it.id })
        val ahead = if (session.playerAttacks) -1 else 1
        val taken = mutableSetOf<Int>()
        // The heavy ones lead a wedge and a column.
        val sorted = if (order.formation == SquadFormation.LINE || order.formation == SquadFormation.RALLY) group else group.sortedWith(compareByDescending<GroundSquad> { it.strengthMax }.thenBy { it.id })
        return sorted.mapIndexed { i, s ->
            val arm = (i + 1) / 2; val sign = if (i % 2 == 0) 1 else -1
            val (dx, dy) = when (order.formation) {
                SquadFormation.LINE -> (i * 2 - group.lastIndex) * 70 to 0
                SquadFormation.WEDGE -> sign * arm * 120 to -ahead * arm * 100
                SquadFormation.COLUMN -> 0 to -ahead * i * 120
                SquadFormation.RALLY -> 0 to 0
            }
            s.id to spot(session, (order.x + dx).coerceIn(0, W * F - 1), (order.y + dy).coerceIn(0, H * F - 1), SquadCatalog.of(s.type).vehicle, taken)
        }.toMap()
    }

    /** Hands the rest to the officers on the ground. Same session, same rules. */
    fun delegate(session: GroundSession) = session.copy(autopilot = true)

    /** Why the next wave cannot land now. Null means it can. */
    fun waveObstacle(session: GroundSession): String? = when {
        session.finished || session.squads.none { it.attacker && it.reserve } -> "Keine Truppen mehr an Bord."
        session.lift == 0 -> "Der Orbit ist gesperrt."
        session.tick < session.nextWave -> "Die Transporter sind noch unterwegs."
        session.squads.count { it.attacker && it.active } >= GroundSession.WAVE -> "Die Landezone ist voll."
        session.squads.any { !it.attacker && it.active && near(it, LANDING, 400) } -> "Gegner an der Landezone."
        else -> null
    }

    fun land(session: GroundSession): GroundSession = if (waveObstacle(session) != null) session else GroundField.land(session, true).copy(commands = session.commands + 1)

    internal fun near(s: GroundSquad, place: Pair<Int, Int>, reach: Int) = Trig.distance(place.first - s.x, place.second - s.y) <= reach

    fun advance(session: GroundSession, ticks: Int): GroundSession = if (session.finished || ticks <= 0) session else GroundField.run(session, ticks)

    /** Runs to the end without anybody in command. Used when nobody leads the battle in person. */
    internal fun resolve(session: GroundSession): GroundSession = advance(session.copy(autopilot = true), GroundSession.MAX_TICKS + 1)

    fun hours(session: GroundSession) = ((session.tick + GroundSession.TICKS_PER_HOUR - 1) / GroundSession.TICKS_PER_HOUR).coerceAtLeast(1)

    /** Places the enemy of the player's side has held without being seen are not shown. This is all the interface may know. */
    fun seen(session: GroundSession, squad: GroundSquad) = squad.attacker == session.playerAttacks || squad.id in session.visible
}

/** Working copies live only inside [run]: session in, session out. Ten steps at once and ten single steps are the same battle. */
internal class GroundField private constructor(private val session: GroundSession) {
    private class Squad(val origin: GroundSquad, val index: Int) {
        val profile = SquadCatalog.of(origin.type)
        val id get() = origin.id
        val attacker get() = origin.attacker
        val salt = origin.id.hashCode()
        val droid = GroundUnitCatalog.specs.getValue(origin.type).allegiance == Allegiance.SEPARATIST
        var x = origin.x; var y = origin.y; var strength = origin.strength; var shield = origin.shield; var morale = origin.morale
        var rounds = origin.rounds; var heading = origin.heading; var order = origin.order; var goalX = origin.goalX; var goalY = origin.goalY; var target = origin.target
        var cooldown = origin.cooldown; var suppressed = origin.suppressed; var calm = origin.calm; var shaken = origin.shaken
        var reserve = origin.reserve; var gone = origin.gone; var escort = origin.escort; var dealt = origin.dealt
        var moved = origin.moved
        val active get() = strength > 0 && !gone && !reserve
        val percent get() = 100 * strength / origin.strengthMax.coerceAtLeast(1)
        val cell get() = (y / F) * W + x / F
        fun store() = origin.copy(x = x, y = y, strength = strength, shield = shield, morale = morale, rounds = rounds, heading = heading, order = order, goalX = goalX, goalY = goalY,
            target = target, cooldown = cooldown, suppressed = suppressed, calm = calm, shaken = shaken, reserve = reserve, gone = gone, escort = escort, dealt = dealt, moved = moved)
    }

    private val squads = session.squads.mapIndexed { i, s -> Squad(s, i) }
    private val byId = squads.associateBy { it.id }
    private val points = session.points.toMutableList()
    private val shots = session.shots.toMutableList()
    private val hits = session.hits.toMutableList()
    private val log = session.log.toMutableList()
    private var seenA = session.seenByAttackers
    private var seenD = session.seenByDefenders
    private var now = session.tick
    private var serial = session.serial
    private var held = session.held
    private var nextWave = session.nextWave
    private var berths = session.berths
    private var freed = session.freed
    private var posture = session.posture
    private var defence = session.defence
    private var outcome = session.outcome

    private fun roll(a: Int, b: Int, c: Int): Int {
        var z = session.seed + a * -7046029254386353131L + b * 2685821657736338717L + c * -4417276706812531889L
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return Math.floorMod(z xor (z ushr 31), 100L).toInt()
    }
    private fun line(text: String) { log += text; if (log.size > 60) log.removeAt(0) }
    private fun distance(a: Squad, b: Squad) = Trig.distance(b.x - a.x, b.y - a.y)
    private fun side(attacker: Boolean) = squads.filter { it.attacker == attacker && it.active }
    private fun seen(attacker: Boolean) = if (attacker) seenA else seenD
    private fun automatic(s: Squad) = !s.origin.commanded || session.autopilot
    private fun terrain(s: Squad) = session.terrain(s.x / F, s.y / F)
    private fun base(attacker: Boolean) = if (attacker) GroundBattle.LANDING else GroundBattle.CAMP
    private fun mine(s: Squad) = s.attacker == session.playerAttacks
    private fun label(s: Squad) = GroundUnitCatalog.specs.getValue(s.origin.type).name

    private fun store() = session.copy(tick = now, squads = squads.map { it.store() }, points = points.toList(), shots = if (outcome != null) emptyList() else shots.toList(),
        hits = hits.filter { now - it.tick < 12 }, log = log.takeLast(40), seenByAttackers = seenA, seenByDefenders = seenD, serial = serial, held = held, nextWave = nextWave,
        berths = berths, freed = freed, posture = posture, defence = defence, outcome = outcome)

    private fun step() {
        now++
        arrive()
        if (now % 5 == 0) sight()
        for (s in squads) if (s.active) recover(s)
        for (s in squads) if (s.active && automatic(s) && (now + s.index) % 20 == 0) if (s.attacker) lead(s) else guard(s)
        for (s in squads) { s.moved = false; if (s.active) march(s) }
        apart()
        for (s in squads) if (s.active) fire(s)
        occupy()
        reinforce()
        judge()
    }

    // ---- what everybody knows ------------------------------------------------------------------------------------

    private fun clear(ax: Int, ay: Int, bx: Int, by: Int): Boolean {
        var x = ax / F; var y = ay / F
        val tx = bx / F; val ty = by / F
        val dx = abs(tx - x); val dy = -abs(ty - y); val sx = if (x < tx) 1 else -1; val sy = if (y < ty) 1 else -1
        var error = dx + dy; var wood = 0
        while (x != tx || y != ty) {
            val twice = 2 * error
            if (twice >= dy) { error += dy; x += sx }
            if (twice <= dx) { error += dx; y += sy }
            if (x == tx && y == ty) return true
            when (session.terrain(x, y)) { Terrain.BLOCK -> return false; Terrain.WOOD -> if (++wood > 2) return false; else -> {} }
        }
        return true
    }

    private fun sees(a: Squad, b: Squad): Boolean {
        val cover = terrain(b)
        // Whoever shoots or moves is noticed earlier than somebody who waits in the undergrowth.
        val hidden = if (b.cooldown > 0 || b.moved) 100 else when (cover) { Terrain.WOOD -> 50; Terrain.RUIN -> 70; else -> 100 }
        val reach = (a.profile.sight * F * (if (cover == Terrain.WOOD) 75 else 100) / 100 * hidden / 100).coerceAtLeast(250)
        return distance(a, b) <= reach && clear(a.x, a.y, b.x, b.y)
    }

    private fun sight() {
        val attackers = side(true); val defenders = side(false)
        val before = if (session.playerAttacks) seenA else seenD
        seenA = defenders.filter { d -> attackers.any { sees(it, d) } }.map { it.id }.toSet()
        seenD = attackers.filter { a -> defenders.any { sees(it, a) } }.map { it.id }.toSet()
        val found = (if (session.playerAttacks) seenA else seenD) - before
        if (before.isEmpty() && found.isNotEmpty()) line("Feindkontakt: ${label(byId.getValue(found.first()))}")
    }

    // ---- condition of the troops ---------------------------------------------------------------------------------

    private fun recover(s: Squad) {
        if (s.cooldown > 0) s.cooldown--
        if (s.suppressed > 0) s.suppressed--
        s.calm = (s.calm + 1).coerceAtMost(1_000)
        if (s.calm > 60 && s.shield < s.origin.shieldMax) s.shield = minOf(s.origin.shieldMax, s.shield + 3)
        if (s.calm > 40) s.morale = (s.morale + 2).coerceAtMost(maxOf(s.origin.steady, 700))
        if (!s.shaken && s.morale < 250) { s.shaken = true; if (mine(s)) line("${label(s)} weicht zurück") }
        else if (s.shaken && s.morale >= 430 && s.calm > 60) { s.shaken = false; s.order = SquadOrder.IDLE; s.goalX = s.x; s.goalY = s.y; if (mine(s)) line("${label(s)} hat sich gesammelt") }
        // Ammunition comes from the own landing zone, as long as transports reach it, and from the camp of the garrison.
        if (now % 15 == 0 && s.rounds < s.origin.roundsMax && (if (s.attacker) session.lift > 0 else true) && near(s, base(s.attacker), 450)) s.rounds++
    }

    private fun near(s: Squad, place: Pair<Int, Int>, reach: Int) = Trig.distance(place.first - s.x, place.second - s.y) <= reach

    private fun arrive() {
        val due = shots.filter { it.arrival <= now }
        if (due.isEmpty()) return
        shots.removeAll(due.toSet())
        for (shot in due) {
            val target = byId[shot.to]
            if (target == null || !target.active) { hits += GroundHit(now, shot.toX, shot.toY, GroundHitKind.LOST, shot.heavy); continue }
            if (shot.damage == 0) { hits += GroundHit(now, shot.toX + roll(shot.id, 5, 1) - 50, shot.toY + roll(shot.id, 6, 1) - 50, GroundHitKind.MISS, shot.heavy); if (shot.heavy) target.suppressed = maxOf(target.suppressed, 6); continue }
            var left = shot.damage
            val absorbed = minOf(left, target.shield)
            target.shield -= absorbed; left -= absorbed
            hits += GroundHit(now, target.x, target.y, if (left == 0) GroundHitKind.SHIELD else GroundHitKind.HIT, shot.heavy, target.id)
            target.calm = 0
            target.suppressed = 12
            if (left == 0) continue
            val done = minOf(left, target.strength)
            target.strength -= done
            byId[shot.from]?.let { it.dealt += done }
            target.morale = (target.morale - done * (if (target.droid) 700 else 1_000) / target.origin.strengthMax - if (shot.heavy) 12 else 0).coerceAtLeast(0)
            if (target.strength <= 0) {
                line(if (mine(target)) "${label(target)} aufgerieben" else "Gegner ausgeschaltet: ${label(target)}")
                for (friend in squads) if (friend.active && friend.attacker == target.attacker && distance(friend, target) <= 500) friend.morale = (friend.morale - 70).coerceAtLeast(0)
                if (target.escort) passOn(target)
            }
        }
    }

    /** Somebody else takes over the people from the camp, or they have to be fetched again. */
    private fun passOn(lost: Squad) {
        lost.escort = false
        val next = squads.filter { it.active && it.attacker && !it.profile.vehicle && distance(it, lost) <= 450 }.minByOrNull { distance(it, lost) }
        if (next != null) { next.escort = true; line("${label(next)} übernimmt die Befreiten") }
        else { freed = false; for ((i, p) in points.withIndex()) if (p.kind == GroundPointKind.CAMP) points[i] = p.copy(hold = 0); line("Die Befreiten sind zurück im Lager") }
    }

    // ---- movement ------------------------------------------------------------------------------------------------

    private fun open(x: Int, y: Int, vehicle: Boolean): Boolean {
        if (x < 0 || y < 0 || x >= W * F || y >= H * F) return false
        val t = session.terrain(x / F, y / F)
        return (if (vehicle) t.wheels else t.foot) > 0
    }

    private fun march(s: Squad) {
        val vehicle = s.profile.vehicle
        val home = base(s.attacker)
        val retreat = s.order == SquadOrder.RETREAT
        val (gx, gy) = when {
            s.shaken || retreat -> home
            s.order == SquadOrder.MOVE -> s.goalX to s.goalY
            s.order == SquadOrder.ATTACK -> {
                val target = s.target?.let { byId[it] }
                if (target == null || !target.active || target.id !in seen(s.attacker)) { s.order = SquadOrder.IDLE; s.target = null; return }
                if (distance(s, target) <= s.profile.range * F * 85 / 100 && clear(s.x, s.y, target.x, target.y)) return
                target.x to target.y
            }
            else -> return
        }
        val left = Trig.distance(gx - s.x, gy - s.y)
        if (left <= (if (retreat) 180 else 30)) {
            if (retreat && (!s.attacker || session.lift > 0)) { if (s.attacker && session.goal == GroundGoal.EVACUATE) { s.order = SquadOrder.HOLD; return }; s.gone = true; if (s.escort) rescued(s); if (mine(s)) line("${label(s)} abgezogen") }
            else if (s.order == SquadOrder.MOVE) s.order = SquadOrder.HOLD
            return
        }
        // Officers let their people stop and shoot on the way. Who leads in person decides that alone.
        if (automatic(s) && !retreat && !s.shaken && s.order == SquadOrder.MOVE && !(s.escort) && pick(s) != null) {
            val press = (if (s.attacker) posture else defence) == TacticalDirective.PRESS
            if ((now + s.index * 7) % 60 < (if (session.goal == GroundGoal.EVACUATE && s.attacker) 8 else if (press) 22 else 38)) return
        }
        val cost = terrain(s).let { if (vehicle) it.wheels else it.foot }.coerceAtLeast(60)
        var speed = s.profile.speed * 100 / cost
        if (s.suppressed > 0 && !vehicle) speed = speed * 70 / 100
        if (s.escort) speed = speed * 85 / 100
        speed = speed.coerceAtLeast(1)
        val field = flow(session.tiles, (gy / F).coerceIn(0, H - 1) * W + (gx / F).coerceIn(0, W - 1), vehicle)
        var tx = gx; var ty = gy
        if (s.cell != (gy / F) * W + gx / F) {
            val next = descend(field, s.cell) ?: return
            tx = next % W * F + 50; ty = next / W * F + 50
            // Cutting the corner is allowed when the field after the next one can be walked to directly.
            val after = descend(field, next)
            if (after != null && straight(s, after % W * F + 50, after / W * F + 50, vehicle)) { tx = after % W * F + 50; ty = after / W * F + 50 }
        }
        val d = Trig.distance(tx - s.x, ty - s.y).coerceAtLeast(1)
        val stepX = (tx - s.x) * minOf(speed, d) / d; val stepY = (ty - s.y) * minOf(speed, d) / d
        val nx = s.x + if (stepX == 0 && stepY == 0) Integer.signum(tx - s.x) else stepX; val ny = s.y + if (stepX == 0 && stepY == 0) Integer.signum(ty - s.y) else stepY
        if (open(nx, ny, vehicle)) { s.x = nx; s.y = ny }
        else if (open(nx, s.y, vehicle) && nx != s.x) s.x = nx
        else if (open(s.x, ny, vehicle) && ny != s.y) s.y = ny
        else { val c = s.cell; s.x += Integer.signum(c % W * F + 50 - s.x) * 4; s.y += Integer.signum(c / W * F + 50 - s.y) * 4 }
        s.heading = Math.floorMod(Trig.bearing(tx - s.x, ty - s.y), 360)
        s.moved = true
    }

    private fun straight(s: Squad, x: Int, y: Int, vehicle: Boolean): Boolean {
        val parts = (Trig.distance(x - s.x, y - s.y) / 25).coerceAtLeast(1)
        for (i in 1..parts) if (!open(s.x + (x - s.x) * i / parts, s.y + (y - s.y) * i / parts, vehicle)) return false
        return true
    }

    private fun apart() {
        val list = squads.filter { it.active }
        for (i in list.indices) for (j in i + 1 until list.size) {
            val a = list[i]; val b = list[j]
            val dx = b.x - a.x; val dy = b.y - a.y
            val room = if (a.attacker == b.attacker) 75 else 95
            if (abs(dx) >= room || abs(dy) >= room) continue
            val d = Trig.distance(dx, dy)
            if (d >= room) continue
            val push = ((room - d) / 4).coerceIn(1, 6)
            val ux = if (d == 0) (if ((a.salt xor b.salt) and 1 == 0) 1 else -1) * push else dx * push / d; val uy = if (d == 0) push else dy * push / d
            if (open(b.x + ux, b.y + uy, b.profile.vehicle)) { b.x += ux; b.y += uy }
            if (open(a.x - ux, a.y - uy, a.profile.vehicle)) { a.x -= ux; a.y -= uy }
        }
    }

    // ---- fire ----------------------------------------------------------------------------------------------------

    private fun pick(s: Squad): Squad? {
        val known = seen(s.attacker)
        val reach = s.profile.range * F
        s.target?.let { byId[it] }?.takeIf { s.order == SquadOrder.ATTACK && it.active && it.id in known && distance(s, it) <= reach && clear(s.x, s.y, it.x, it.y) }?.let { return it }
        var best: Squad? = null; var value = Int.MAX_VALUE
        for (t in squads) {
            if (t.attacker == s.attacker || !t.active || t.id !in known) continue
            val d = distance(s, t)
            if (d > reach) continue
            // Near, exposed and worth the shot: rifles do not waste time on a walker when there is something better.
            val v = d + terrain(t).cover * 4 + (100 - pierce(s, t)) * 5 + t.percent + if (t.shield > 0) 80 else 0
            if (v < value && clear(s.x, s.y, t.x, t.y)) { value = v; best = t }
        }
        return best
    }

    /** Percent of the damage that gets through the armor. */
    private fun pierce(s: Squad, t: Squad) = if (t.profile.armor == 0) 100 else (100 - t.profile.armor * (140 - minOf(s.profile.piercing, 140)) / 100).coerceIn(12, 100)

    private fun prepared(s: Squad) = !s.attacker && !s.moved && !s.profile.vehicle && points.any { it.defenders && it.kind != GroundPointKind.ZONE && near(s, it.x to it.y, GroundSession.REACH + 60) }

    private fun fire(s: Squad) {
        if (s.cooldown > 0) return
        val target = pick(s) ?: return
        val d = distance(s, target)
        val empty = s.rounds <= 0
        val cover = terrain(target).cover * (if (s.profile.heavy) 65 else 100) / 100 * (if (target.profile.vehicle) 30 else 100) / 100 * (if (target.moved) 60 else 100) / 100
        // The garrison has prepared its positions. Whoever leaves them fights on equal terms.
        val dug = (if (prepared(target)) 28 else 0) - if (prepared(s)) 10 else 0
        val aim = (84 - cover - dug - ((d / F - 3).coerceAtLeast(0)) * 4 + s.origin.experience / 8 - (if (s.moved) 22 else 0) - (if (s.suppressed > 0) 12 else 0) - if (s.shaken) 20 else 0).coerceIn(8, 95)
        val hit = roll(s.salt, now, serial) < aim
        val damage = if (!hit) 0 else (s.profile.damage.toLong() * (40 + 60 * s.percent / 100) / 100 * s.origin.power / 100 * pierce(s, target) / 100 * (90 + roll(s.salt, now, 77) / 5) / 100 * (if (empty) 35 else 100) / 100).toInt().coerceAtLeast(1)
        shots += GroundShot(serial++, s.id, target.id, s.x, s.y, target.x, target.y, now, now + 1 + d / 170, damage, s.profile.heavy, s.attacker)
        s.cooldown = s.profile.reload * (if (empty) 2 else 1)
        if (!empty) s.rounds--
        if (!s.moved) s.heading = Math.floorMod(Trig.bearing(target.x - s.x, target.y - s.y), 360)
    }

    // ---- positions, waves and the end ----------------------------------------------------------------------------

    private fun occupy() {
        for ((i, p) in points.withIndex()) {
            if (p.kind == GroundPointKind.ZONE) { if (session.goal == GroundGoal.EVACUATE) board(p); continue }
            var a = 0; var d = 0
            for (s in squads) if (s.active && !s.shaken && s.order != SquadOrder.RETREAT && near(s, p.x to p.y, GroundSession.REACH)) if (s.attacker) a++ else d++
            val change = if (a > 0 && d > 0) 0 else if (a > 0) 4 * minOf(a, 3) else if (d > 0) -4 * minOf(d, 3) else 0
            val hold = (p.hold + change).coerceIn(-1_000, 1_000)
            if (hold == p.hold && (a > 0 && d > 0) == p.contested) continue
            points[i] = p.copy(hold = hold, contested = a > 0 && d > 0)
            if (hold == 1_000 && p.hold < 1_000) { line("${p.name} eingenommen"); if (p.kind == GroundPointKind.CAMP && !freed) free(p) }
            if (hold == -1_000 && p.hold > -1_000) line("${p.name} von den Verteidigern gehalten")
        }
        val strong = points.count { it.kind != GroundPointKind.ZONE && it.attackers && !it.contested }
        val need = if (session.goal.conquers) 2 else 1
        if (session.goal.conquers || session.goal == GroundGoal.SUPPORT) {
            val met = if (session.goal == GroundGoal.SUPPORT) points.any { it.kind == GroundPointKind.RELAY && it.attackers && !it.contested } else strong >= need
            held = if (met) held + 1 else (held - 2).coerceAtLeast(0)
        }
    }

    private fun free(p: GroundPoint) {
        val escort = squads.filter { it.active && it.attacker && !it.profile.vehicle }.minByOrNull { Trig.distance(p.x - it.x, p.y - it.y) } ?: return
        freed = true; escort.escort = true
        line("Gefangene befreit. ${label(escort)} begleitet sie zur Landezone")
    }

    private fun rescued(s: Squad) { s.escort = false; if (outcome == null) end(GroundGrade.SUCCESS, "Die Gefangenen sind in Sicherheit", false) }

    private fun board(p: GroundPoint) {
        if (session.lift == 0) return
        if (now >= nextWave) { berths = session.lift; nextWave = now + GroundSession.WAVE_TICKS }
        for (s in squads) if (s.active && s.attacker && near(s, p.x to p.y, GroundSession.REACH)) {
            val weight = GroundUnitCatalog.specs.getValue(s.origin.type).transportWeight
            if (weight > berths) continue
            berths -= weight; s.gone = true; line("${label(s)} abgeholt")
        }
    }

    private fun reinforce() {
        if (now % 50 != 0) return
        // The garrison calls in its own reserves from the rear. They belong to the same formations.
        if (squads.any { !it.attacker && it.reserve }) {
            var room = GroundSession.WAVE - side(false).size
            for (s in squads) if (room > 0 && !s.attacker && s.reserve) { s.reserve = false; room--; place(s) }
        }
        if (squads.none { it.attacker && it.reserve } || !(session.autopilot || squads.none { it.attacker && it.origin.commanded })) return
        if (GroundBattle.waveObstacle(store()) == null) wave()
    }

    private fun place(s: Squad) {
        val taken = squads.filter { it !== s && it.active }.map { it.cell }.toMutableSet()
        val (x, y) = base(s.attacker).let { GroundBattle.spot(session, it.first, it.second, s.profile.vehicle, taken) }
        s.x = x; s.y = y; s.goalX = x; s.goalY = y; s.order = SquadOrder.IDLE
    }

    private fun wave() {
        var weight = session.lift; var room = GroundSession.WAVE - side(true).size; var count = 0
        for (s in squads) if (s.attacker && s.reserve && room > 0) {
            val w = GroundUnitCatalog.specs.getValue(s.origin.type).transportWeight
            if (w > weight) continue
            weight -= w; room--; count++; s.reserve = false; place(s)
        }
        if (count > 0) { nextWave = now + GroundSession.WAVE_TICKS; line("Verstärkung gelandet: $count ${if (count == 1) "Trupp" else "Trupps"}") }
    }

    private fun end(grade: GroundGrade, cause: String, field: Boolean) { outcome = GroundOutcome(grade, cause, field); line(cause) }

    private fun judge() {
        if (outcome != null) return
        val attackers = squads.filter { it.attacker }
        val onField = attackers.count { it.active }
        val aboard = attackers.any { it.reserve } && session.lift > 0
        val defenders = squads.any { !it.attacker && (it.active || it.reserve) }
        val brought = attackers.count { it.gone }
        when {
            session.goal == GroundGoal.EVACUATE -> if (onField == 0 || !defenders || now >= GroundSession.MAX_TICKS) {
                val safe = if (!defenders && session.lift > 0) brought + onField else brought
                if (!defenders) for (s in attackers) if (s.active && session.lift > 0) s.gone = true
                val share = 100 * safe / attackers.size.coerceAtLeast(1)
                end(if (share >= 60) GroundGrade.SUCCESS else if (share >= 25) GroundGrade.PARTIAL else GroundGrade.FAILED, "$safe von ${attackers.size} Trupps evakuiert", false)
            }
            !defenders -> {
                if (session.goal == GroundGoal.RESCUE) freed = true
                end(GroundGrade.SUCCESS, if (squads.any { !it.attacker && it.gone }) "Die Garnison hat den Kampf aufgegeben" else "Kein Widerstand mehr", session.goal.conquers)
            }
            session.goal == GroundGoal.RESCUE && squads.any { it.active && it.escort && near(it, GroundBattle.LANDING, 220) } -> end(GroundGrade.SUCCESS, "Die Gefangenen sind in Sicherheit", false)
            session.goal.conquers && held >= GroundSession.HOLD_SEIZE -> end(GroundGrade.SUCCESS, "Die Stellungen sind gesichert", true)
            session.goal == GroundGoal.SUPPORT && held >= GroundSession.HOLD_RELAY -> end(GroundGrade.SUCCESS, "Das Relais ist ausgeschaltet", false)
            // Whoever calls everybody back has given up the attack. Troops that still wait on board do not keep an empty field going.
            onField == 0 && (!aboard || brought > 0) -> end(GroundGrade.FAILED, if (brought > 0) "Die Angreifer haben sich zurückgezogen" else "Der Angriff ist zusammengebrochen", false)
            onField == 0 && attackers.none { it.strength > 0 && it.reserve && session.lift > 0 } -> end(GroundGrade.FAILED, "Der Angriff ist zusammengebrochen", false)
            now >= GroundSession.MAX_TICKS -> {
                val some = points.any { it.kind != GroundPointKind.ZONE && it.attackers } || freed
                end(if (some) GroundGrade.PARTIAL else GroundGrade.FAILED, if (some) "Ein Teil der Ziele ist erreicht, der Rest blieb in der Hand der Verteidiger" else "Die Stellungen waren nicht zu nehmen", false)
            }
        }
    }

    // ---- the officers --------------------------------------------------------------------------------------------

    private fun go(s: Squad, x: Int, y: Int) {
        val taken = squads.filter { it !== s && it.active && it.attacker == s.attacker }.map { if (it.order == SquadOrder.MOVE) (it.goalY / F) * W + it.goalX / F else it.cell }.toMutableSet()
        val (gx, gy) = GroundBattle.spot(session, x, y, s.profile.vehicle, taken)
        if (Trig.distance(gx - s.x, gy - s.y) < 60) { if (s.order == SquadOrder.MOVE) s.order = SquadOrder.HOLD; return }
        if (s.order == SquadOrder.MOVE && Trig.distance(gx - s.goalX, gy - s.goalY) < 160) return
        s.order = SquadOrder.MOVE; s.goalX = gx; s.goalY = gy; s.target = null
    }

    private fun power(list: List<Squad>) = list.sumOf { it.strength.toLong() + it.shield / 2 }

    /** The attacking officers: first position first, keep what has been taken, and stop before nothing is left. */
    private fun lead(s: Squad) {
        val own = side(true)
        val rank = own.indexOf(s)
        val all = squads.filter { it.attacker }
        if (posture != TacticalDirective.WITHDRAW && session.goal != GroundGoal.EVACUATE && session.lift > 0) {
            val known = power(squads.filter { !it.attacker && it.active && it.id in seenA })
            val left = power(all.filter { !it.gone && it.strength > 0 }) * 100 / all.sumOf { it.origin.strengthMax.toLong() }.coerceAtLeast(1)
            if (left < (if (posture == TacticalDirective.PRESS) 18 else 30) && known * 100 > power(own) * 80 && held < 100) { posture = TacticalDirective.WITHDRAW; line(if (session.playerAttacks) "Die Offiziere brechen den Angriff ab" else "Der Gegner zieht sich zur Landezone zurück") }
        }
        if (posture == TacticalDirective.WITHDRAW && session.goal != GroundGoal.EVACUATE) { if (session.lift > 0) { s.order = SquadOrder.RETREAT; return } }
        if (session.goal == GroundGoal.EVACUATE) { points.first().let { go(s, it.x, it.y) }; return }
        if (freed) { GroundBattle.LANDING.let { go(s, it.first, it.second) }; return }
        val posts = points.filter { it.kind != GroundPointKind.ZONE }
        val taken = posts.filter { it.attackers }
        val need = if (session.goal.conquers) 2 else posts.size
        val main = posts.lastOrNull { it.kind != GroundPointKind.POSITION }
        val target = when {
            session.goal.conquers && taken.size >= need -> taken[rank % taken.size]
            session.goal.conquers && rank < taken.size && own.size > 3 -> taken[rank]
            session.goal.conquers -> posts.filter { !it.attackers }.minByOrNull { p -> flow(session.tiles, (p.y / F) * W + p.x / F, false).let { f -> own.minOf { f[it.cell] } } }
            // On the way to the camp or the relay the outpost is taken only if it lies in the line of fire.
            else -> main
        } ?: return
        // Nobody storms a position alone: the first ones wait in cover for the rest.
        val gathered = own.count { distance(it, s) <= 600 }
        val ahead = Trig.distance(target.x - s.x, target.y - s.y)
        if (posture != TacticalDirective.PRESS && ahead in 500..800 && gathered * 2 < own.size && now < 2_400 && own.any { it !== s && Trig.distance(target.x - it.x, target.y - it.y) > ahead + 400 }) { if (s.order == SquadOrder.MOVE) { s.order = SquadOrder.HOLD }; return }
        go(s, target.x, target.y)
    }

    /** The garrison: a part stays at every position, the rest goes where it is needed. It only reacts to what it can see. */
    private fun guard(s: Squad) {
        val own = side(false)
        val rank = own.indexOf(s)
        val known = squads.filter { it.attacker && it.active && it.id in seenD }
        val all = squads.filter { !it.attacker }
        if (defence != TacticalDirective.WITHDRAW) {
            val left = power(all.filter { !it.gone && it.strength > 0 }) * 100 / all.sumOf { it.origin.strengthMax.toLong() }.coerceAtLeast(1)
            if (left < (if (defence == TacticalDirective.PRESS) 10 else 22) && power(known) > power(own) * 2) { defence = TacticalDirective.WITHDRAW; line(if (session.playerAttacks) "Die Garnison räumt ihre Stellungen" else "Die Offiziere geben die Stellungen auf") }
        }
        if (defence == TacticalDirective.WITHDRAW) { s.order = SquadOrder.RETREAT; return }
        if (session.goal == GroundGoal.EVACUATE) {
            val prey = known.minByOrNull { distance(s, it) }
            // They are still closing the ring: only every third squad leaves its place, the others wait where they are.
            if (prey != null && rank % 3 == 0 && distance(s, prey) < 900) go(s, prey.x, prey.y - 250) else if (rank % 4 == 1) points.first().let { go(s, it.x + (rank % 5 - 2) * 150, it.y + 500) }
            return
        }
        val posts = points.filter { it.kind != GroundPointKind.ZONE }
        val escort = known.firstOrNull { it.escort }
        if (escort != null && rank % 3 != 0) { go(s, escort.x, escort.y); return }
        fun threat(p: GroundPoint) = known.filter { Trig.distance(p.x - it.x, p.y - it.y) <= 700 }
        val lost = posts.filter { !it.defenders }
        val home = posts[GroundBattle.post(s.index, posts.size)]
        val mobile = s.index % 4 == 3 || s.profile.vehicle
        val bold = if (defence == TacticalDirective.PRESS) 70 else 100
        if (lost.isNotEmpty()) {
            val goal = lost.minByOrNull { p -> own.sumOf { Trig.distance(p.x - it.x, p.y - it.y).toLong() } }!!
            val enough = power(own) * 100 >= power(threat(goal)) * bold
            // Time works for the garrison only as long as it holds something.
            if (enough && (mobile || goal == home || posts.count { it.attackers } >= 2)) { go(s, goal.x, goal.y); return }
        }
        val danger = posts.filter { it.defenders && threat(it).isNotEmpty() }.maxByOrNull { power(threat(it)) }
        fun near(p: GroundPoint) = own.filter { Trig.distance(p.x - it.x, p.y - it.y) <= 700 }
        // A position nobody threatens sends help, but never all of its people, and only where the help can turn the fight.
        val hopeful = danger != null && power(threat(danger)) * 10 <= power((near(danger) + own.filter { threat(home).isEmpty() }).distinct()) * 14
        val relief = danger != null && hopeful && threat(home).isEmpty() && own.count { GroundBattle.post(it.index, posts.size) == GroundBattle.post(s.index, posts.size) } > 1 && (s.index / posts.size) % 3 != 2
        if ((mobile && hopeful || relief) && danger != null) { go(s, danger.x, danger.y); return }
        // Too few to hold: fall back on the next position and fight there together instead of being beaten one after the other.
        if (defence == TacticalDirective.HOLD && home.defenders && power(threat(home)) * 10 > power(near(home)) * 16)
            posts.filter { it !== home && it.defenders && threat(it).isEmpty() }.maxByOrNull { p -> power(near(p)) }?.let { go(s, it.x, it.y); return }
        if (mobile) { if (s.order != SquadOrder.MOVE && known.isEmpty() && session.goal != GroundGoal.EVACUATE) posts[(s.index / 4 + now / 900) % posts.size].let { go(s, it.x, it.y - 150) }; return }
        if (home.defenders || home.contested) go(s, home.x, home.y) else posts.filter { it.defenders }.minByOrNull { Trig.distance(it.x - s.x, it.y - s.y) }?.let { go(s, it.x, it.y) }
    }

    companion object {
        private const val W = GroundSession.WIDTH
        private const val H = GroundSession.HEIGHT
        private const val F = GroundSession.FIELD

        fun run(session: GroundSession, ticks: Int): GroundSession {
            val field = GroundField(session)
            var left = ticks
            while (left-- > 0 && field.outcome == null) field.step()
            return field.store()
        }

        fun look(session: GroundSession): GroundSession = GroundField(session).also { it.sight() }.store()
        fun land(session: GroundSession, now: Boolean): GroundSession = GroundField(session).also { if (now) it.wave() }.store()

        private class Key(val tiles: String, val goal: Int, val vehicle: Boolean) {
            override fun hashCode() = (tiles.hashCode() * 31 + goal) * 2 + if (vehicle) 1 else 0
            override fun equals(other: Any?) = other is Key && goal == other.goal && vehicle == other.vehicle && tiles == other.tiles
        }
        private val fields = object : LinkedHashMap<Key, IntArray>(64, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, IntArray>) = size > 256 }

        /** Travel time from every field to [goal]. The map never changes during a battle, so it is calculated once. */
        fun flow(tiles: String, goal: Int, vehicle: Boolean): IntArray = synchronized(fields) { fields.getOrPut(Key(tiles, goal, vehicle)) { spread(tiles, goal, vehicle) } }

        private const val FAR = 1 shl 28
        private fun spread(tiles: String, goal: Int, vehicle: Boolean): IntArray {
            fun cost(cell: Int) = Terrain.of(tiles[cell]).let { if (vehicle) it.wheels else it.foot }
            val time = IntArray(W * H) { FAR }
            val queue = java.util.PriorityQueue<Long>()
            time[goal] = 0; queue += goal.toLong()
            while (queue.isNotEmpty()) {
                val head = queue.remove(); val cell = (head and 0xFFFF).toInt(); val at = (head shr 16).toInt()
                if (at != time[cell]) continue
                val x = cell % W; val y = cell / W
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val i = x + dx; val j = y + dy
                    if (i !in 0 until W || j !in 0 until H) continue
                    val next = j * W + i; val price = cost(next)
                    if (price == 0 || dx != 0 && dy != 0 && (cost(y * W + i) == 0 || cost(j * W + x) == 0)) continue
                    val t = at + (if (dx != 0 && dy != 0) price * 141 / 100 else price) * 10 + (if (cost(cell) == 0) 5_000 else 0)
                    if (t < time[next]) { time[next] = t; queue += t.toLong() shl 16 or next.toLong() }
                }
            }
            return time
        }

        private fun descend(field: IntArray, cell: Int): Int? {
            val x = cell % W; val y = cell / W
            var best: Int? = null; var value = field[cell]
            for (dy in -1..1) for (dx in -1..1) {
                val i = x + dx; val j = y + dy
                if (i !in 0 until W || j !in 0 until H) continue
                val next = j * W + i
                if (dx != 0 && dy != 0 && (field[y * W + i] >= FAR || field[j * W + x] >= FAR)) continue
                if (field[next] < value) { value = field[next]; best = next }
            }
            return best
        }
    }
}
