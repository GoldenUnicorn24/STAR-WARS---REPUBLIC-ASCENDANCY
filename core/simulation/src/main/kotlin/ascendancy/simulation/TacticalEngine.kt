package ascendancy.simulation

import ascendancy.model.*

/** Low-frequency transactions of an actively led battle. Movement and fire run through [TacticalEngine]. */
sealed interface TacticalOrder : Order {
    data class Begin(override val id: EntityId, override val actor: EntityId, val battleId: EntityId) : TacticalOrder

    /** Writes the finished session into the campaign exactly once and then moves campaign time on. */
    /** The staff leads the whole battle: the same ships, rules and seed as on the map, only without orders from the player. */
    data class Resolve(override val id: EntityId, override val actor: EntityId, val battleId: EntityId) : TacticalOrder
    data class Conclude(override val id: EntityId, override val actor: EntityId, val battleId: EntityId) : TacticalOrder
}

data class TacticalCommand(
    val actor: EntityId, val units: Set<EntityId>,
    /** Null changes only [stance] or [aim] and leaves the current order alone. */
    val kind: TacticalOrderKind?,
    val x: Int = 0, val y: Int = 0, val target: EntityId? = null,
    val formation: Formation = Formation.LINE, val stance: Stance? = null, val aim: AimPoint? = null, val energy: Energy? = null,
)

object TacticalEngine {
    /** Hull points of one craft before 0.3.5. */
    private const val LEGACY_CRAFT = 30
    /** Hull and shield points count ten times finer than before, so that single bolts have whole numbers. */
    private const val SCALE = 10

    private fun craftHull(spec: SquadronSpec) = 40 + spec.defense * 6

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
        val sides = listOf(true to battle.attackerFleetIds, false to battle.defenderFleetIds).map { (attacker, fleets) ->
            // Line ships and escorts in front, transports and carriers behind them.
            attacker to world.ships.filter { it.fleetId in fleets && it.combatant }.sortedWith(compareBy<Ship> { depth(it) }.thenByDescending { it.profile.strength }.thenBy { it.id.value })
        }
        val rows = sides.maxOf { (_, ships) -> maxOf(minOf(ships.size, 5), StrictMath.ceil(StrictMath.sqrt(ships.size * 2.0)).toInt()) }.coerceAtLeast(1)
        val columns = sides.maxOf { (_, ships) -> (ships.size + rows - 1) / rows }.coerceAtLeast(1)
        // The field grows with the fleets. The distance between the two fronts is always the same.
        val height = maxOf(TacticalSession.HEIGHT, rows * LANE + 1_800)
        val edge = 2_200 + (columns - 1) * COLUMN
        val width = edge * 2 + FRONT
        val seed = world.seed xor battle.id.value.hashCode().toLong() xor battle.startHour
        // No fleet arrives in perfect order and no crew is the same every day. Both come from the seed, so they are fixed once the battle starts.
        fun chance(ship: Ship, salt: Int, bound: Int): Int {
            var z = seed + ship.id.value.hashCode() * -7046029254386353131L + salt * 2685821657736338717L
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return Math.floorMod(z xor (z ushr 31), (bound * 2 + 1).toLong()).toInt() - bound
        }
        val units = buildList {
            for ((attacker, ships) in sides) ships.forEachIndexed { index, ship ->
                val fleet = world.fleet(ship.fleetId)
                val commanded = attacker == playerAttacks && world.canCommand(actor, fleet)
                val lead = maxOf(CombatEngine.commandBonus(world, fleet), if (commanded) CombatEngine.leadership(world.peopleById.getValue(actor)) else 0)
                val weapons = WeaponCatalog.of(ship.hullId)
                val profile = ship.profile
                val crew = (100 * ship.systems.crew / profile.crew.coerceAtLeast(1)).coerceIn(25, 100)
                val hullMax = hullPoints(profile.strength) * SCALE
                val shieldsMax = profile.shields * 12 * SCALE
                val inRow = minOf(rows, ships.size - index / rows * rows)
                val back = index / rows * COLUMN + if (ships.size <= rows) depth(ship) * 350 else 0
                val x = (if (attacker) edge - back else width - edge + back) + chance(ship, 1, 270)
                val y = height / 2 + (index % rows * 2 - (inRow - 1)) * LANE / 2 + chance(ship, 2, 160)
                val form = 100 + chance(ship, 3, 8)
                val heading = if (attacker) 0 else 1_800
                add(TacticalUnit(
                    ship.id, fleet.id, ship.hullId, ship.name, attacker, commanded, x = x, y = y,
                    hull = (hullMax * ship.condition / 100).coerceAtLeast(1), hullMax = hullMax,
                    shields = shieldsMax * ship.systems.shields / 100, shieldsMax = shieldsMax,
                    damage = 0, range = weapons.mainRange, speed = (weapons.speed * ship.systems.engines.coerceAtLeast(30) / 100).coerceAtLeast(3),
                    reload = 0, canJump = ship.canJump, headingX = if (attacker) 100 else -100, heading = heading,
                    turn = (weapons.turn * ship.systems.engines.coerceAtLeast(40) / 100).coerceAtLeast(2),
                    power = (ship.systems.weapons * crew * lead / 10_000 * form / 100).coerceAtLeast(5),
                    weapons = weapons.hardpoints.map { BatteryState(it.id, ammo = it.ammo * ship.systems.ammo / 100) },
                    ammoAtStart = weapons.hardpoints.sumOf { it.ammo * ship.systems.ammo / 100 },
                    // Two loads for every slot on a full magazine.
                    magazine = profile.hangar * 2 * ship.systems.ammo / 100,
                    hangarLoss = if (profile.hangar == 0) 0 else 100 - (ship.systems.hangar ?: 100), sensorLoss = 100 - ship.systems.sensors, sight = sight(profile.sensors), seen = false,
                    berths = if (ship.canOperateHangar) (profile.hangar - world.usedHangarSlots(ship.id)).coerceAtLeast(0) else 0,
                ))
                if (ship.canOperateHangar) world.squadronsOn(ship.id).filter { it.canSortie }.forEach { group ->
                    val craft = WeaponCatalog.of(group.craftId)
                    val points = craftHull(group.spec)
                    add(TacticalUnit(
                        group.id, fleet.id, group.craftId, group.name, attacker, commanded, carrierId = ship.id, x = x, y = y,
                        hull = group.flyable * points, hullMax = group.maxStrength * points, shields = 0, shieldsMax = 0,
                        damage = 0, range = craft.mainRange, speed = craft.speed, reload = 0, canJump = true,
                        headingX = if (attacker) 100 else -100, heading = heading, turn = craft.turn,
                        power = (40 + group.readiness * 6 / 10).coerceAtMost(100) * lead / 100, docked = true,
                        weapons = craft.hardpoints.map { BatteryState(it.id, ammo = it.ammo * group.flyable / group.maxStrength.coerceAtLeast(1) * group.ammo / 100) },
                        fuel = endurance(group.spec) * group.fuel / 100, fuelMax = endurance(group.spec), sight = SCOUT, seen = false,
                    ))
                }
            }
        }
        return TacticalSession(battle.id, battle.systemId, playerAttacks,
            seed, units = units + BattleTasks.wards(battle, playerAttacks, width, height, edge, SCALE), task = battle.task,
            log = listOfNotNull("Feindkontakt über ${world.system(battle.systemId).name}", battle.task?.let { "${it.kind.label}: ${it.kind.brief}" }), rules = TacticalSession.SYSTEMS, width = width, height = height)
    }

    /** Armour grows faster than the ship. Until 1.0 every hull had the same 400 points on top, and small cruisers were the best answer to everything. */
    internal fun hullPoints(strength: Int) = 320 + strength * 16 + strength * strength / 4

    /** Ticks a full tank lasts. Long-range craft stay out longer. */
    internal fun endurance(spec: SquadronSpec) = when (spec.duty) { SquadronRole.ESCORT -> 2_000; SquadronRole.INTERCEPTOR -> 1_300; else -> 1_500 }

    /** Range at which a class recognises a ship. Squadrons that fly ahead see more than most hulls. */
    internal fun sight(sensors: Int) = 6_400 + sensors * 420
    private const val SCOUT = 4_200

    private const val LANE = 1_450
    private const val COLUMN = 1_500
    private const val FRONT = 11_600
    private fun depth(ship: Ship) = when (WeaponCatalog.of(ship.hullId).role) {
        CombatRole.ESCORT, CombatRole.LINE -> 0
        CombatRole.CARRIER -> 1
        else -> 2
    }

    /** Checks the mandate again for every single unit, then changes only the session. */
    fun command(world: WorldState, session: TacticalSession, order: TacticalCommand): Quote<TacticalSession> {
        if (session.finished || order.units.isEmpty()) return Quote.Blocked(Rejection.INVALID)
        for (id in order.units) {
            val unit = session.unitsById[id] ?: return Quote.Blocked(Rejection.INVALID)
            val fleet = world.fleetsById[unit.fleetId]
            if (unit.attacker != session.playerAttacks || fleet == null || !world.canCommand(order.actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
            if (!unit.active || unit.ward) return Quote.Blocked(Rejection.INVALID)
            if (order.kind == TacticalOrderKind.RETREAT && !unit.squadron && (!unit.canJump || unit.engineLoss >= 70)) return Quote.Blocked(Rejection.SYSTEM_DAMAGED)
            if (order.kind == TacticalOrderKind.RECALL && !unit.squadron || order.kind == TacticalOrderKind.RETREAT && unit.squadron) return Quote.Blocked(Rejection.INVALID)
        }
        if (order.kind == TacticalOrderKind.INTERCEPT || order.kind == TacticalOrderKind.ESCORT) {
            if (session.rules < TacticalSession.HANGARS || order.units.any { session.unitsById[it]?.squadron != true }) return Quote.Blocked(Rejection.INVALID)
            val ward = order.target?.let { session.unitsById[it] }
            if (order.kind == TacticalOrderKind.ESCORT && (ward == null || !ward.active || ward.attacker != session.playerAttacks || ward.id in order.units)) return Quote.Blocked(Rejection.INVALID)
        }
        if (session.rules < TacticalSession.BATTERIES && (order.kind == null || order.kind == TacticalOrderKind.FREE || order.kind == TacticalOrderKind.RECALL)) return Quote.Blocked(Rejection.INVALID)
        if (order.energy != null && (session.rules < TacticalSession.SYSTEMS || order.units.any { session.unitsById[it]?.squadron == true })) return Quote.Blocked(Rejection.INVALID)
        if (order.aim != null && order.aim.ordinal > AimPoint.ENGINES.ordinal && session.rules < TacticalSession.SYSTEMS) return Quote.Blocked(Rejection.INVALID)
        if (order.kind == null && order.stance == null && order.aim == null && order.energy == null) return Quote.Blocked(Rejection.INVALID)
        if (order.kind == TacticalOrderKind.ATTACK) {
            val target = order.target?.let { session.unitsById[it] }
            if (target == null || !target.active || target.docked || target.attacker == session.playerAttacks) return Quote.Blocked(Rejection.INVALID)
        }
        val goals = if (order.kind == TacticalOrderKind.MOVE) formation(session, order) else emptyMap()
        return Quote.Available(session.copy(commands = session.commands + 1, autopilot = false, units = session.units.map { unit ->
            if (unit.id !in order.units) return@map unit
            val set = unit.copy(stance = order.stance ?: unit.stance, aim = order.aim ?: unit.aim, energy = order.energy ?: unit.energy)
            if (order.kind == null) return@map set
            val goal = goals[unit.id]
            set.copy(order = order.kind, target = order.target.takeIf { order.kind == TacticalOrderKind.ATTACK || order.kind == TacticalOrderKind.ESCORT }, resume = null, jump = if (order.kind == TacticalOrderKind.RETREAT) unit.jump else 0,
                goalX = goal?.first ?: unit.goalX, goalY = goal?.second ?: unit.goalY)
        }))
    }

    /** A place of its own for every ship of the group, facing the enemy. Ships keep their order from port to starboard, so courses do not cross. */
    private fun formation(session: TacticalSession, order: TacticalCommand): Map<EntityId, Pair<Int, Int>> {
        val group = session.units.filter { it.id in order.units }
        if (session.rules < TacticalSession.BATTERIES) {
            val rank = group.sortedWith(compareBy<TacticalUnit> { it.y }.thenBy { it.id.value })
            val x = order.x.coerceIn(200, session.width - 200)
            val y = order.y.coerceIn(200, session.height - 200)
            return rank.withIndex().associate { (index, unit) -> unit.id to (x to (y + (index * 2 - rank.lastIndex) * 350).coerceIn(200, session.height - 200)) }
        }
        val facing = if (session.playerAttacks) 1 else -1
        fun size(unit: TacticalUnit) = WeaponCatalog.of(unit.classId).length
        val room = (group.maxOf(::size) * 95 / 100 + 250).coerceAtLeast(700)
        val lanes = ((session.height - 800) / room).coerceAtLeast(1)
        val ahead = group.sortedWith(compareByDescending<TacticalUnit> { size(it) }.thenBy { it.id.value })
        // Slots as (forward, across). The unit order says who may take them.
        val slots: List<Pair<List<TacticalUnit>, List<Pair<Int, Int>>>> = when (order.formation) {
            Formation.LINE -> group.sortedWith(compareBy<TacticalUnit> { it.y }.thenBy { it.id.value }).chunked(lanes).mapIndexed { row, units ->
                units to units.indices.map { -row * room to (it * 2 - units.lastIndex) * room / 2 } }
            Formation.WEDGE -> ahead.chunked(lanes).mapIndexed { row, units ->
                units to units.indices.map { i -> val arm = (i + 1) / 2; -(row * 2 + arm) * room * 6 / 10 to (if (i % 2 == 0) arm else -arm) * room * 8 / 10 } }
            Formation.SCREEN -> {
                val (guard, core) = group.partition { WeaponCatalog.of(it.classId).role.let { role -> role == CombatRole.ESCORT || role == CombatRole.LINE } }
                fun line(units: List<TacticalUnit>, forward: Int) = units.chunked(lanes).mapIndexed { row, part ->
                    part to part.indices.map { i -> val off = (i * 2 - part.lastIndex) * room / 2; forward - row * room - kotlin.math.abs(off) / 5 to off } }
                line(guard, if (core.isEmpty()) 0 else 1_300 + (guard.size - 1) / lanes * room) + line(core, 0)
            }
        }
        val all = slots.flatMap { it.second }
        val depth = all.maxOf { kotlin.math.abs(it.first) }.coerceAtMost(session.width / 2 - 300)
        val breadth = all.maxOf { kotlin.math.abs(it.second) }.coerceAtMost(session.height / 2 - 300)
        val x = order.x.coerceIn(300 + depth, session.width - 300 - depth)
        val y = order.y.coerceIn(300 + breadth, session.height - 300 - breadth)
        return slots.flatMap { (units, places) ->
            val order1 = if (order.formation == Formation.WEDGE) units.zip(places) else units.sortedWith(compareBy<TacticalUnit> { it.y }.thenBy { it.id.value }).zip(places.sortedBy { it.second })
            order1.map { (unit, place) -> unit.id to ((x + place.first * facing).coerceIn(200, session.width - 200) to (y + place.second).coerceIn(200, session.height - 200)) }
        }.toMap()
    }

    /** Hands the rest of the battle to the officers on the bridge. Same session, same rules. */
    fun delegate(session: TacticalSession) = session.copy(autopilot = true)

    fun advance(session: TacticalSession, ticks: Int): TacticalSession {
        if (session.finished || ticks <= 0) return session
        if (session.rules >= TacticalSession.BATTERIES) return BatteryEngine.run(session, ticks)
        var state = session
        repeat(ticks) { if (state.finished) return state; state = LegacyTactics.tick(state) }
        return state
    }

    private fun percent(value: Int, max: Int) = if (max == 0) 0 else ((100L * value + max - 1) / max).toInt()

    /** Compares the campaign before and after, so the report shows exactly what was booked. */
    private fun record(before: WorldState, after: WorldState, session: TacticalSession, victory: Boolean) = BattleRecord(
        session.tick / TacticalSession.TICKS_PER_SECOND, session.commands, session.playerAttacks,
        session.units.filter { !it.ward }.map { unit ->
            if (unit.squadron) UnitRecord(unit.id, unit.classId, unit.name, unit.attacker, unit.carrierId,
                before.squadronsById[unit.id]?.strength ?: 0, after.squadronsById[unit.id]?.strength ?: 0, escaped = unit.escaped,
                damaged = (after.squadronsById[unit.id]?.damaged ?: 0) - (before.squadronsById[unit.id]?.damaged ?: 0).coerceAtMost(after.squadronsById[unit.id]?.damaged ?: 0), sorties = unit.sorties)
            else {
                val old = before.ships.first { it.id == unit.id }
                val new = after.ships.firstOrNull { it.id == unit.id }
                UnitRecord(unit.id, unit.classId, unit.name, unit.attacker, null, old.condition, new?.condition ?: 0, new?.systems?.shields ?: 0,
                    unit.weapons.count { it.out }, unit.weaponLoss, unit.engineLoss, shieldsLost = unit.shieldLoss,
                    hangarLost = (unit.hangarLoss - (100 - (old.systems.hangar ?: 100))).coerceAtLeast(0), sensorsLost = (unit.sensorLoss - (100 - old.systems.sensors)).coerceAtLeast(0),
                    crewLost = old.systems.crew - (new?.systems?.crew ?: 0), supplySpent = if (new == null) 0 else old.systems.ammo - new.systems.ammo, escaped = unit.escaped)
            }
        }, session.tallies, experience(victory), STRESS, session.marks, thin(session.curve))

    /** At most forty points are kept, always with the first and the last one. */
    private fun thin(curve: List<CurvePoint>) = if (curve.size <= 40) curve else (0 until 40).map { curve[it * (curve.size - 1) / 39] }

    /** What a battle does to the person who led it. */
    internal fun experience(victory: Boolean) = if (victory) 6 else 3
    internal const val STRESS = 6

    /** Craft of a squadron that are still flying. */
    fun crafts(unit: TacticalUnit): Int = craftPoints(unit).let { (unit.hull + it - 1) / it }
    fun craftsMax(unit: TacticalUnit): Int = unit.hullMax / craftPoints(unit)
    private fun craftPoints(unit: TacticalUnit) = if (unit.weapons.isEmpty()) LEGACY_CRAFT else craftHull(SquadronCatalog.specs.getValue(unit.classId))

    /** Supply points for torpedoes that were fired. A full load is worth twelve. */
    private fun spent(unit: TacticalUnit): Int {
        val profile = WeaponCatalog.of(unit.classId)
        val load = profile.hardpoints.sumOf { it.ammo }
        if (load == 0 || unit.weapons.isEmpty()) return 0
        val fired = (unit.ammoAtStart - unit.weapons.sumOf { it.ammo }).coerceAtLeast(0)
        return (fired * 12 + load - 1) / load
    }

    fun hours(session: TacticalSession) =
        ((session.tick + TacticalSession.TICKS_PER_HOUR - 1) / TacticalSession.TICKS_PER_HOUR).coerceAtLeast(1)

    internal fun conclude(world: WorldState, session: TacticalSession, staff: Boolean = false, nextId: (String) -> EntityId): Pair<WorldState, BattleReport> {
        val battle = world.battles.single { it.id == session.battleId }
        val units = session.unitsById
        val destroyed = world.ships.filter { units[it.id]?.destroyed == true }
        val destroyedIds = destroyed.map { it.id }.toSet()
        val damaged = mutableListOf<String>()
        val ships = world.ships.mapNotNull { ship ->
            val unit = units[ship.id] ?: return@mapNotNull ship
            if (unit.destroyed) return@mapNotNull null
            // Rounding never repairs a ship: the new value is bounded by the one it entered the battle with.
            val left = if (unit.weapons.isEmpty()) unit.hullPct else percent(unit.hull, unit.hullMax)
            val condition = left.coerceIn(1, ship.condition.coerceAtLeast(1))
            val loss = ship.condition - condition
            if (loss >= 6) damaged += ship.name
            val system = ship.systems
            fun worn(value: Int, share: Int, floor: Int) = (value - loss / share).coerceAtLeast(minOf(value, floor))
            // Silenced batteries and aimed fire stay damaged until the yard repairs them. Spent torpedoes come out of the supplies.
            val silent = if (unit.weapons.isEmpty()) 0 else unit.weapons.count { it.out } * 40 / unit.weapons.size
            fun hurt(value: Int, loss: Int) = (value - loss).coerceAtLeast(minOf(value, 5))
            ship.copy(condition = condition, systems = system.copy(
                shields = minOf(system.shields, if (unit.weapons.isEmpty()) unit.shieldPct else percent(unit.shields, unit.shieldsMax)).let { if (session.rules < TacticalSession.SYSTEMS) it else minOf(it, 100 - unit.shieldLoss / 2) }, weapons = hurt(worn(system.weapons, 2, 10), silent + unit.weaponLoss / 2),
                engines = hurt(worn(system.engines, 3, 10), unit.engineLoss * 2 / 3),
                hyperdrive = worn(system.hyperdrive, 4, 15), sensors = hurt(worn(system.sensors, 3, 15), (unit.sensorLoss - (100 - system.sensors)).coerceAtLeast(0) * 2 / 3),
                hangar = system.hangar?.let { hurt(worn(it, 3, 10), (unit.hangarLoss - (100 - it)).coerceAtLeast(0) * 2 / 3) },
                crew = (system.crew - (ship.profile.crew * loss / 260).coerceAtMost(system.crew / 3)).coerceAtLeast(1),
                ammo = (system.ammo - 4 * hours(session) - spent(unit)).coerceAtLeast(0),
            )).logged(ship, world.hour, DamageCause.BATTLE, "Gefecht über ${world.system(battle.systemId).name}, ${if (staff) "vom Stab" else "persönlich"} geführt", battle.systemId, battle.id)
        }
        var squadronLosses = 0
        val squadrons = world.squadrons.mapNotNull { group ->
            val unit = units[group.id]
            // Without their carrier the crews are lost as well. This is the rule of the strategic battle.
            // A squadron that was in the air can have found another deck.
            val carrier = if (unit != null && session.rules >= TacticalSession.HANGARS) unit.carrierId else group.carrierShipId
            val strength = if (carrier in destroyedIds) 0 else unit?.let { crafts(it).coerceAtMost(group.strength) } ?: group.strength
            squadronLosses += group.strength - strength
            when {
                carrier in destroyedIds -> null
                unit == null -> group
                session.rules >= TacticalSession.HANGARS -> {
                    val shot = (group.flyable - crafts(unit)).coerceIn(0, group.strength)
                    squadronLosses -= shot / 3
                    if (unit.sorties == 0 && shot == 0) group.copy(carrierShipId = carrier) else {
                        val ammoMax = unit.weapons.sumOf { state -> WeaponCatalog.of(unit.classId).byId[state.id]?.ammo ?: 0 }
                        CombatEngine.flown(group, shot, 0, 0).copy(carrierShipId = carrier, fuel = minOf(group.fuel, unit.fuel * 100 / unit.fuelMax.coerceAtLeast(1)),
                            ammo = if (ammoMax == 0) (group.ammo - 25 * unit.sorties).coerceAtLeast(0) else minOf(100, unit.weapons.sumOf { it.ammo } * 100 / ammoMax))
                    }
                }
                else -> group.copy(strength = strength, readiness = (group.readiness - 8).coerceAtLeast(minOf(group.readiness, 30)),
                    experience = (group.experience + 6).coerceAtMost(100))
            }
        }
        fun remaining(attacker: Boolean) = session.units.filter { it.attacker == attacker && it.warship && it.active }
        val attackers = remaining(true)
        val defenders = remaining(false)
        val victor = when {
            attackers.isNotEmpty() && defenders.isEmpty() -> battle.attackerFactionId
            defenders.isNotEmpty() && attackers.isEmpty() -> battle.defenderFactionId
            else -> null
        }
        val leaving = (if (attackers.isEmpty()) battle.attackerFleetIds else emptySet()) +
            if (defenders.isEmpty()) battle.defenderFleetIds else emptySet()
        fun survivors(attacker: Boolean) = session.units.count { it.attacker == attacker && it.warship && !it.destroyed }
        val escaped = session.units.filter { it.escaped && it.warship }.map { it.name }
        val outcome = BattleTasks.result(session, victor == world.player.factionId)?.let { BattleTasks.told(world, battle, it) }
        val rounds = battle.roundLog + session.log + buildList {
            if (escaped.isNotEmpty()) add("Abgesetzt: ${escaped.joinToString()}")
            if (outcome != null) add("${outcome.kind.label}: ${outcome.text}")
            add("${if (staff) "Vom Stab" else "Persönlich"} geführt · ${session.tick / TacticalSession.TICKS_PER_SECOND} s Gefecht · ${hours(session)} h Einsatzzeit · ${session.commands} Befehle")
        }
        return CombatEngine.settle(world.copy(ships = ships, squadrons = squadrons, tactical = null, orders = world.orders.filterNot { it.repairOf in destroyedIds }, emergencyOrders = world.emergencyOrders.filterNot { it.shipId in destroyedIds },
            groundFormations = CombatEngine.stranded(world, ships, battle.attackerFleetIds + battle.defenderFleetIds)), battle, victor, leaving,
            survivors(true), survivors(false), destroyed.map { it.name }, damaged, squadronLosses, rounds, nextId)
            .let { (state, report) ->
                val led = report.copy(led = !staff, task = outcome, durationHours = hours(session),
                    record = if (session.rules < TacticalSession.BATTERIES) null else record(world, state, session, victor == world.player.factionId).let { if (staff) it.copy(experience = 0, stress = 0) else it })
                BattleTasks.settle(state, battle, outcome).copy(battleReports = state.battleReports.map { if (it.id == led.id) led else it }) to led
            }
    }
}
