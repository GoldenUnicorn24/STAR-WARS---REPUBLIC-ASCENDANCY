package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/**
 * The officers of both sides who lead a command of their own. Once a day each of them looks at the situation, plans and gives up to
 * [ORDERS] ordinary orders. These go through [Simulation.dispatch] like every order of the player: same authority, same costs, same
 * travel times, paid from the account of the command. Nothing here creates ships, troops or money.
 */
object WarDesk {
    /** Orders one command may give per day. */
    const val ORDERS = 3
    /** Upper bound for a whole day, checked when a save is read. */
    const val DAILY_LIMIT = 24
    /** How long the enemy may hold an orbit next to the player's own ships before others step in. */
    const val GRACE = 5 * 24L
    private const val HOLDINGS = 2
    /** Upper bound for the savings of a command. */
    val RESERVE = Resources(45_000, 900, 1_500)

    fun orderId(day: Long, actor: EntityId, number: Int) = EntityId("${WorldScheduler.commandId(day, actor).value}-$number")

    // ---- situation ------------------------------------------------------------------------------------------------

    private fun faction(w: WorldState, c: SectorCommand) = w.organizationsById.getValue(c.organizationId).factionId

    internal fun area(w: WorldState, c: SectorCommand): List<StarSystem> = w.areas[faction(w, c)].orEmpty().let { map -> w.systems.filter { map[it.id] == c.id } }

    /** Warships in this orbit that are hostile to [side]. */
    internal fun hostiles(w: WorldState, side: EntityId, system: EntityId): Set<EntityId> = w.fleets.filter {
        it.systemId == system && it.voyage == null && MilitaryRules.isHostileFaction(w, side, it.factionId) && w.warships(it.id).isNotEmpty()
    }.map { it.id }.toSet()

    private fun power(w: WorldState, fleets: Set<EntityId>) = if (fleets.isEmpty()) 0 else CombatEngine.fleetPower(w, fleets)

    private fun home(w: WorldState, c: SectorCommand): EntityId? {
        val side = faction(w, c)
        if (w.systemsById[c.home]?.controllerId == side) return c.home
        val area = area(w, c).filter { it.controllerId == side }
        return (area.firstOrNull { LogisticsDesk.base(w, it.id, side) } ?: area.maxWithOrNull(compareBy({ it.strategicValue }, { it.id.value }))
            ?: w.systems.filter { LogisticsDesk.base(w, it.id, side) }.minByOrNull { it.id.value })?.id
    }

    /** Fleets the command may use. An order the player gave in person stays in force until they cancel it. */
    fun fleets(w: WorldState, c: SectorCommand) = w.fleets.filter { f ->
        f.organizationId == c.organizationId && w.shipsByFleet[f.id].orEmpty().isNotEmpty() &&
            w.missions.none { it.fleetId == f.id && it.status == MissionStatus.ACTIVE && it.issuedBy == w.playerId }
    }

    private fun idle(w: WorldState, f: Fleet) = f.voyage == null && !w.inBattle(f) && w.shipsByFleet[f.id].orEmpty().none { w.inRepair(it) }

    private fun fit(w: WorldState, f: Fleet): Boolean = w.warships(f.id).let { ships ->
        ships.isNotEmpty() && ships.sumOf { it.condition } / ships.size >= 62 && ships.sumOf { it.readiness } / ships.size >= 60 && ships.minOf { it.stock } >= 45 && ships.all { it.canJump }
    }

    /** A single ship above an own garrison stays on its station. So does everything the player has been sent against. */
    private fun picket(w: WorldState, f: Fleet, side: EntityId) = w.service.active?.takeUnless { it.phase.terminal }?.system == f.systemId && side != w.player.factionId ||
        w.shipsByFleet[f.id].orEmpty().size == 1 && w.groundFormations.any { !it.garrison && it.systemId == f.systemId && it.factionId == side && it.embarkedFleetId == null && it.totalElements > 0 }

    private fun worn(w: WorldState, f: Fleet): Boolean = w.warships(f.id).let { ships -> ships.isNotEmpty() && (ships.sumOf { it.condition } / ships.size < 48 || ships.minOf { it.stock } < 18) }

    // ---- the day --------------------------------------------------------------------------------------------------

    fun day(start: WorldState): WorldState {
        if (start.commands.isEmpty()) return start
        var w = garrisons(allocate(blockade(start.copy(commandOrders = emptySet()))))
        val day = w.hour / GalacticCalendar.DAY
        if (day < 5 || w.tactical != null) return w
        for (command in w.commands) w = act(w, command.id, day)
        return w
    }

    /** Keeps the list of held orbits and lets the yards and academies below them stand still for the day. */
    private fun blockade(start: WorldState): WorldState {
        val now = start.systems.filter { s -> hostiles(start, s.controllerId, s.id).isNotEmpty() && start.battles.none { it.systemId == s.id } }.map { it.id }.toSet()
        var w = start
        if (now.isEmpty() && start.blockades.isEmpty()) return w
        for (id in now - start.blockades.keys) {
            val s = w.system(id)
            val fleets = hostiles(w, s.controllerId, id)
            w = w.recordEvent(EventKind.BLOCKADE, fleets.minByOrNull { it.value }, "Blockade", "${w.factions.first { it.id == w.fleet(fleets.first()).factionId }.name}: Der Orbit von ${s.name} ist gesperrt",
                organizations = fleets.mapNotNull { w.fleet(it).organizationId }.toSet(), systemId = id)
        }
        for (id in start.blockades.keys - now) w = w.recordEvent(EventKind.BLOCKADE, id, "Blockade", "Der Orbit von ${w.system(id).name} ist wieder frei", systemId = id)
        val since = now.sortedBy { it.value }.associateWith { start.blockades[it] ?: w.hour }
        val yards = w.shipyards.filter { it.systemId in start.blockades.keys && it.systemId in now }.map { it.id }.toSet()
        val schools = w.facilities.filter { it.systemId in start.blockades.keys && it.systemId in now }.map { it.id }.toSet()
        val day = GalacticCalendar.DAY
        return w.copy(blockades = since,
            orders = if (yards.isEmpty()) w.orders else w.orders.map { if (it.shipyardId in yards && it.status == OrderStatus.ACTIVE) it.copy(startHour = it.startHour + day, readyHour = it.readyHour + day) else it },
            trainingOrders = if (schools.isEmpty()) w.trainingOrders else w.trainingOrders.map { if (it.facilityId in schools && it.status == OrderStatus.ACTIVE) it.copy(startHour = it.startHour + day, readyHour = it.readyHour + day) else it })
    }

    /**
     * Who answers for a world also answers for its garrison. Where none exists the command sets one up: at first only on paper, one world a day.
     * The soldiers are trained and paid like all others, see [production]. Garrisons of lost worlds are struck off when nobody is left of them.
     */
    private fun garrisons(start: WorldState): WorldState {
        val gone = start.groundFormations.filter { it.garrison && it.totalElements == 0 && it.wounded == 0 && it.returned.isEmpty() && start.system(it.systemId).controllerId != it.factionId && start.activeGroundOpFor(it.id) == null && start.trainingOrders.none { o -> o.targetFormationId == it.id } }.map { it.id }.toSet()
        var w = if (gone.isEmpty()) start else start.copy(groundFormations = start.groundFormations.filterNot { it.id in gone })
        for (c in w.commands) {
            if (!w.independent(c)) continue
            val side = faction(w, c)
            val place = area(w, c).filter { it.controllerId == side && Defence.wanted(w, it) > 0 && it.id !in w.blockades && Defence.of(w, it.id) == null && w.groundFormations.none { g -> g.systemId == it.id && g.factionId == side && (g.id.value.startsWith("cis.garrison") || g.id.value.startsWith("cis.army")) } }
                .maxWithOrNull(compareBy({ it.strategicValue }, { it.id.value })) ?: continue
            val first = w.groundFormations.none { it.garrison && it.organizationId == c.organizationId }
            val shell = Defence.shell(w, place, EntityId("garrison.run.${w.nextId}")) ?: continue
            w = w.copy(nextId = w.nextId + 1, groundFormations = w.groundFormations + shell)
            if (first) w = w.recordEvent(EventKind.ORGANIZATION, shell.id, c.name, "${c.name} stellt ständige Garnisonen auf, aus eigener Ausbildung und eigenem Budget", setOfNotNull(w.leaderOf(c)?.id), setOf(c.organizationId), place.id)
        }
        return w
    }

    /** Daily means of one command. They follow the systems it can really use: lost and blockaded ones pay nothing. */
    fun income(w: WorldState, c: SectorCommand): Resources {
        val side = faction(w, c)
        val value = area(w, c).filter { it.controllerId == side && it.id !in w.blockades }.sumOf { it.strategicValue * Recovery.yield(it) / 100 }.toLong()
        val percent = when (w.rules.funding) { Funding.BUILDUP -> 100; Funding.RESERVE -> 60; Funding.STANDARD -> 45 }.let { if (MilitaryRules.isHostileFaction(w, w.player.factionId, side)) it * w.rules.difficulty.enemyIncome / 100 else it }
        val credits = (if (value == 0L) 120 else 420 + value * 13 / 10) * percent / 100
        return Resources(credits, credits / 48, credits / 40)
    }

    private fun allocate(w: WorldState): WorldState {
        val paid = w.commands.filter { w.independent(it) }.associate { it.accountId to income(w, it) }
        // What a command does not need goes back to its government. Nobody hoards money for a hundred ships.
        fun top(have: Long, plus: Long, limit: Long) = maxOf(have, minOf(limit, have + plus))
        return w.copy(accounts = w.accounts.map { account -> paid[account.id]?.let { account.copy(balance = Resources(top(account.balance.credits, it.credits, RESERVE.credits),
            top(account.balance.alloy, it.alloy, RESERVE.alloy), top(account.balance.fuel, it.fuel, RESERVE.fuel))) } ?: account })
    }

    private fun act(start: WorldState, id: EntityId, day: Long): WorldState {
        val first = start.commands.first { it.id == id }
        if (!start.independent(first)) return if (first.campaign == null && first.help == null) start else start.command(first.copy(campaign = null, help = null))
        val leader = start.leaderOf(first) ?: return start
        var w = plan(review(start, first), id, leader, day)
        val refused = mutableSetOf<Order>()
        for (number in 1..ORDERS) {
            val c = w.commands.first { it.id == id }
            val order = candidates(w.copy(payer = c.accountId), c, leader, orderId(day, leader.id, number), day).filter { it !in refused }.take(8).firstNotNullOfOrNull { order ->
                when (val result = Simulation.dispatch(w.copy(payer = c.accountId), order)) {
                    is OrderResult.Applied -> order to result.world.copy(payer = null)
                    else -> null.also { refused += order }
                }
            } ?: break
            w = order.second
            // The task force that has just been formed belongs to the operation it was formed for.
            val made = order.first
            if (made is Reform && made.kind == ReformKind.SPLIT && c.campaign != null && c.campaign!!.fleets.isEmpty())
                w = w.command(c.copy(campaign = c.campaign!!.copy(fleets = setOf(w.fleets.last().id))))
        }
        return w
    }

    private fun WorldState.command(c: SectorCommand) = copy(commands = commands.map { if (it.id == c.id) c else it })

    private fun close(start: WorldState, c: SectorCommand, result: CampaignResult, note: String, rest: Int): WorldState {
        val plan = checkNotNull(c.campaign)
        val w = start.command(c.copy(campaign = null, restUntil = maxOf(c.restUntil, start.hour + rest * 24L * (if (MilitaryRules.isHostileFaction(start, start.player.factionId, faction(start, c))) start.rules.difficulty.rest else 100) / 100)))
            .copy(operations = (start.operations + CampaignRecord(plan.id, c.id, plan.kind, plan.target, plan.startHour, start.hour, result, note)).takeLast(Commands.RECORDS))
        // A quiet patrol is no news.
        if (plan.kind == CampaignKind.PATROL) return w
        return w.recordEvent(if (plan.kind == CampaignKind.BLOCKADE) EventKind.BLOCKADE else EventKind.OFFENSIVE, plan.id, c.name, note,
            setOfNotNull(w.leaderOf(c)?.id), setOf(c.organizationId), plan.target)
    }

    private fun open(start: WorldState, c: SectorCommand, kind: CampaignKind, target: EntityId, fleets: Set<EntityId>, strength: Int, formation: EntityId? = null, note: String?): WorldState {
        val campaign = Campaign(EntityId("campaign.run.${start.nextId}"), kind, target, start.hour, fleets, strength, formation)
        val w = start.copy(nextId = start.nextId + 1).command(c.copy(campaign = campaign, help = if (kind == CampaignKind.DEFENCE) null else c.help)).let { OperationDesk.follow(it, c, campaign) }
        if (note == null) return w
        return w.recordEvent(if (kind == CampaignKind.BLOCKADE) EventKind.BLOCKADE else EventKind.OFFENSIVE, campaign.id, c.name, note, setOfNotNull(w.leaderOf(c)?.id), setOf(c.organizationId), target)
    }

    // ---- how the running operation stands ------------------------------------------------------------------------

    private fun review(start: WorldState, first: SectorCommand): WorldState {
        var c = first
        if (c.help != null && (c.help !in start.blockades)) c = c.copy(help = null)
        var w = if (c == first) start else start.command(c)
        val plan = c.campaign ?: return w
        val side = faction(w, c)
        val target = w.system(plan.target)
        val force = plan.fleets.mapNotNull { w.fleetsById[it] }.filter { w.warships(it.id).isNotEmpty() }
        val age = w.hour - plan.startHour
        val there = force.filter { it.systemId == target.id && it.voyage == null }
        if (plan.arrived == null && there.isNotEmpty()) { c = c.copy(campaign = plan.copy(arrived = w.hour)); w = w.command(c) }
        val arrived = c.campaign!!.arrived
        val fighting = w.battles.any { it.systemId == target.id } || w.groundOperations.any { it.systemId == target.id }
        if (plan.fleets.isNotEmpty() && force.isEmpty()) return close(w, c, CampaignResult.FAILED, "${plan.kind.label} bei ${target.name} gescheitert, der eingesetzte Verband ist verloren", 10)
        if (fighting) return w
        val beaten = arrived != null && force.isNotEmpty() && there.isEmpty() && force.none { it.voyage != null }
        return when (plan.kind) {
            CampaignKind.DEFENCE -> when {
                target.controllerId != side -> close(w, c, CampaignResult.FAILED, "${target.name} konnte nicht gehalten werden", 4)
                target.id !in w.blockades && (there.isNotEmpty() || force.none { it.voyage != null }) ->
                    close(w, c, if (arrived == null) CampaignResult.ENDED else CampaignResult.SUCCESS, if (arrived == null) "Der Gegner hat ${target.name} verlassen, bevor der Verband eintraf" else "${target.name} ist wieder sicher", 2)
                beaten || age > 15 * 24 -> close(w, c, CampaignResult.FAILED, "Der Entsatz von ${target.name} ist gescheitert", 5)
                else -> w
            }
            CampaignKind.PATROL -> if (age > 14 * 24 || arrived != null && w.hour - arrived >= 72 || beaten) close(w, c, CampaignResult.ENDED, "Patrouille bei ${target.name} beendet", 1) else w
            CampaignKind.BLOCKADE -> when {
                target.controllerId == side -> close(w, c, CampaignResult.SUCCESS, "${target.name} hat die Seite gewechselt, die Blockade endet", 3)
                beaten -> close(w, c, CampaignResult.FAILED, "Die Blockade von ${target.name} wurde gebrochen", 8)
                arrived != null && w.hour - arrived >= 6 * 24 -> close(w, c, CampaignResult.SUCCESS, "Blockade von ${target.name} planmäßig beendet", 6)
                arrived == null && age > 12 * 24 -> close(w, c, CampaignResult.BROKEN_OFF, "Die Blockade von ${target.name} kam nicht zustande", 4)
                else -> w
            }
            CampaignKind.OFFENSIVE -> {
                val troops = w.formationsById[plan.formation]
                when {
                    target.controllerId == side -> {
                        val freed = target.ownerId == side
                        val done = close(w, c, CampaignResult.SUCCESS, if (freed) "${target.name} ist zurückerobert" else "${target.name} ist besetzt", 12)
                        // The regiment stays as garrison. At home the next cadre is opened, without soldiers: they have to be trained first.
                        if (done.groundFormations.count { !it.garrison && it.organizationId == c.organizationId } < 4 && troops?.systemId == target.id) cadre(done, c) else done
                    }
                    beaten -> close(w, c, CampaignResult.FAILED, "Der Angriff auf ${target.name} wurde abgewiesen", 14)
                    troops == null || troops.totalElements == 0 || arrived != null && troops.embarkedFleetId == null -> close(w, c, CampaignResult.FAILED, "Die Landung auf ${target.name} ist gescheitert", 14)
                    arrived == null && age > 10 * 24 && force.none { it.voyage != null } || age > 30 * 24 -> close(w, c, CampaignResult.BROKEN_OFF, "Die Offensive gegen ${target.name} wurde abgebrochen", 6)
                    else -> w
                }
            }
        }
    }

    private fun atHome(w: WorldState, c: SectorCommand, home: EntityId) = w.groundFormations.firstOrNull { !it.garrison && it.organizationId == c.organizationId && it.systemId == home && it.embarkedFleetId == null && it.totalElements >= 4 }

    private fun cadre(w: WorldState, c: SectorCommand): WorldState {
        val number = w.groundFormations.count { !it.garrison && it.organizationId == c.organizationId } + 1
        val home = home(w, c) ?: return w
        return w.copy(nextId = w.nextId + 1, groundFormations = w.groundFormations + GroundFormation(EntityId("cadre.run.${w.nextId}"), "$number. Landungsregiment · ${c.name}", faction(w, c), c.organizationId, systemId = home))
    }

    // ---- what to do next -----------------------------------------------------------------------------------------

    /** Own systems whose orbit the enemy holds. Near the player's ships the player has the first say. */
    private fun threats(w: WorldState, side: EntityId): List<StarSystem> {
        val reserved = w.commands.firstOrNull { it.id == Commands.FIRST && !w.independent(it) }?.id
        val first = if (side == w.player.factionId && reserved != null) w.areas[side].orEmpty().filterValues { it == reserved }.keys else emptySet()
        return w.blockades.filter { (id, since) -> w.system(id).controllerId == side && (id !in first || w.hour - since >= GRACE) }.keys.map(w::system).sortedWith(compareByDescending<StarSystem> { it.strategicValue }.thenBy { it.id.value })
    }

    private fun plan(start: WorldState, id: EntityId, leader: Person, day: Long): WorldState {
        val c = start.commands.first { it.id == id }
        val w = start
        val side = faction(w, c)
        val home = home(w, c) ?: return w
        val current = c.campaign
        // The force in Kuat guards the player's own corner. Its officers build and repair, but they do not sail away with the player aboard.
        if (c.id == Commands.FIRST) return w
        val underway = current != null && (current.arrived != null || current.fleets.any { w.fleetsById[it]?.voyage != null })
        val free = fleets(w, c).filter { idle(w, it) && fit(w, it) && (current == null || !underway || it.id !in current.fleets) }

        // 1. Defence goes first, and may stop everything that has not left yet.
        if (current?.kind != CampaignKind.DEFENCE && !underway) {
            val area = area(w, c).map { it.id }.toSet()
            val open = threats(w, side).filter { t -> w.commands.none { it.campaign?.kind == CampaignKind.DEFENCE && it.campaign?.target == t.id } }
            val mine = open.firstOrNull { it.id in area }
            val others = open.firstOrNull { it.id !in area && (w.commands.any { c -> c.help == it.id } || w.commands.any { c -> !w.independent(c) && w.areas[side]?.get(it.id) == c.id }) }
            for (threat in listOfNotNull(mine, others)) {
                val enemy = power(w, hostiles(w, side, threat.id))
                val force = assemble(w, free, enemy * 115 / 100)
                if (force.isNotEmpty()) return open(w, c, CampaignKind.DEFENCE, threat.id, force, 0, note = if (threat == mine) "${c.name} eilt ${threat.name} zu Hilfe" else "${c.name} schickt Verstärkung nach ${threat.name}")
                if (threat == mine && c.help != threat.id) return w.command(c.copy(help = threat.id)).recordEvent(EventKind.OFFENSIVE, threat.id, c.name,
                    "${leader.name} fordert Verstärkung für ${threat.name} an", setOf(leader.id), setOf(c.organizationId), threat.id)
            }
        }
        if (current != null || w.hour < c.restUntil || threats(w, side).any { w.areas[side]?.get(it.id) == c.id }) return w

        // 2. Operations of its own start from home, with ships and crews that are ready for it.
        val main = free.filter { it.systemId == home }.maxByOrNull { w.warships(it.id).size } ?: return w
        val ships = w.warships(main.id)
        val dice = Random(w.seed xor id.value.hashCode() * 7919L xor day * 104729L).nextInt(100)
        // The character of the leader and what the whole side can afford right now.
        val drive = 22 + leader.personality.ambition / 5 + Strategy.of(w, side).aim.drive
        if (dice < drive) {
            offensive(w, c, leader, main, side)?.let { (target, troops) -> return open(w, c, CampaignKind.OFFENSIVE, target.id, setOf(main.id), ships.size, troops.id,
                if (target.ownerId == side) "${leader.name} führt ${if (c.name.endsWith("kommando")) "das" else "die"} ${c.name} zur Rückeroberung von ${target.name}" else "${leader.name} führt ${if (c.name.endsWith("kommando")) "das" else "die"} ${c.name} gegen ${target.name}") }
            if (ships.size >= 4) lane(w, c, leader, main, side)?.let { return open(w, c, CampaignKind.BLOCKADE, it.id, if (ships.size < 6) setOf(main.id) else emptySet(), 3, note = "${c.name} will den Orbit von ${it.name} sperren") }
        }
        // No troops left at home and no room for another cadre: the fleet fetches the regiment that has been away longest.
        if (atHome(w, c, home) == null && w.groundFormations.none { !it.garrison && it.organizationId == c.organizationId && it.systemId == home })
            w.groundFormations.firstOrNull { !it.garrison && it.organizationId == c.organizationId && it.embarkedFleetId == null && it.totalElements > 0 && w.system(it.systemId).controllerId == side && w.activeGroundOpFor(it.id) == null && flight(w, c, leader, main, it.systemId) != null }
                ?.let { return open(w, c, CampaignKind.PATROL, it.systemId, setOf(main.id), ships.size, note = null) }
        if (dice >= 60 && ships.size >= 3) {
            val taken = w.fleets.filter { w.warships(it.id).isNotEmpty() }.map { it.voyage?.legs?.last() ?: it.systemId }.toSet()
            val route = area(w, c).filter { it.controllerId == side && it.id != home && it.id !in taken }.filter { flight(w, c, leader, main, it.id)?.let { plan -> plan.hours <= 144 } == true }
            if (route.isNotEmpty()) return open(w, c, CampaignKind.PATROL, route[((day + id.value.length) % route.size).toInt()].id, emptySet(), 1, note = null)
        }
        return w
    }

    /** The smallest set of fleets that should be enough. Empty when all of them together are too weak. */
    private fun assemble(w: WorldState, free: List<Fleet>, need: Int): Set<EntityId> {
        val sorted = free.map { it.id to power(w, setOf(it.id)) }.sortedWith(compareBy({ it.second }, { it.first.value }))
        sorted.firstOrNull { it.second >= need }?.let { return setOf(it.first) }
        val all = sorted.map { it.first }.toSet()
        return if (all.isNotEmpty() && power(w, all) >= need) all else emptySet()
    }

    private fun flight(w: WorldState, c: SectorCommand, leader: Person, fleet: Fleet, target: EntityId) =
        (Rules.flight(w.copy(payer = c.accountId), leader.id, fleet.id, target, null, allowHostileDestination = true) as? Quote.Available)?.value

    private fun offensive(w: WorldState, c: SectorCommand, leader: Person, main: Fleet, side: EntityId): Pair<StarSystem, GroundFormation>? {
        if (w.warships(main.id).size < 3) return null
        // A freshly occupied world ties down troops and staff. A command can settle only a few of them at a time, and far less when its side already holds many.
        val foreign = w.systems.count { it.controllerId == side && it.ownerId != side }
        val held = w.operations.count { it.commandId == c.id && it.kind == CampaignKind.OFFENSIVE && it.result == CampaignResult.SUCCESS && w.system(it.target).ownerId != side && w.hour - it.endHour < (60 + 25L * foreign) * 24 }
        if (w.commands.count { it.campaign?.kind == CampaignKind.OFFENSIVE && faction(w, it) == side } >= 2) return null
        val troops = w.groundFormations.filter { !it.garrison && it.organizationId == c.organizationId && it.systemId == main.systemId && it.embarkedFleetId == null && it.totalElements >= 4 && it.supply >= 60 && it.readiness >= 60 &&
            it.transportWeight <= w.fleetTroopCapacity(main.id) && (!it.needsHeavyLift || w.fleetHasHeavyLift(main.id)) }.maxByOrNull { it.totalElements } ?: return null
        val own = power(w, setOf(main.id))
        val landing = GroundEngine.formationPower(w, setOf(troops.id))
        return w.systems.asSequence().filter { MilitaryRules.isHostileFaction(w, side, it.controllerId) && w.groundOperations.none { op -> op.systemId == it.id } }
            .filter { (it.ownerId == side || held < HOLDINGS) && !fortress(w, it) && !avoided(w, c, side, it.id) }
            .filter { t ->
                val fleet = power(w, hostiles(w, side, t.id))
                val garrison = w.groundFormations.filter { it.systemId == t.id && it.factionId == t.controllerId && it.embarkedFleetId == null && it.totalElements > 0 }.map { it.id }.toSet()
                own * 100 >= (fleet * 130).coerceAtLeast(6_000) && landing * 100 >= (if (garrison.isEmpty()) 0 else GroundEngine.formationPower(w, garrison) * 140)
            }
            .sortedByDescending { it.strategicValue + (if (it.ownerId == side) 60 else 0) + unsettled(it) }.take(10)
            .mapNotNull { t -> flight(w, c, leader, main, t.id)?.let { t to t.strategicValue + (if (t.ownerId == side) 60 else 0) + unsettled(t) - it.hours / 2 } }
            .maxWithOrNull(compareBy({ it.second }, { it.first.id.value }))?.first?.let { it to troops }
    }

    /**
     * Capitals and worlds with yards, academies or bases of their defender are too strong for one command. Officers of the world
     * only blockade them. Who wants to take such a world has to do it in person.
     */
    private fun fortress(w: WorldState, s: StarSystem) = s.strategicValue >= 98 || LogisticsDesk.base(w, s.id, s.controllerId)

    /** A world that has not settled yet is easier to win back. */
    private fun unsettled(s: StarSystem) = if (s.economy?.rebuild != null && s.economy!!.security < 40) 10 else 0

    /** Somebody else is already there, be it the player on an assignment, or the last attempt is not long ago and failed. */
    private fun avoided(w: WorldState, c: SectorCommand, side: EntityId, target: EntityId) =
        CouncilDesk.truce(w, target) != null || w.service.active?.takeUnless { it.phase.terminal }?.system == target || w.commands.any { it.id != c.id && it.campaign?.target == target && faction(w, it) == side } ||
            w.operations.any { it.commandId == c.id && it.target == target && it.result == CampaignResult.FAILED && w.hour - it.endHour < 45 * 24 }

    private fun lane(w: WorldState, c: SectorCommand, leader: Person, main: Fleet, side: EntityId): StarSystem? {
        val own = power(w, setOf(main.id))
        if (w.commands.count { it.campaign?.kind == CampaignKind.BLOCKADE && faction(w, it) == side } >= 2) return null
        return w.systems.asSequence().filter { MilitaryRules.isHostileFaction(w, side, it.controllerId) && it.id !in w.blockades && !avoided(w, c, side, it.id) && power(w, hostiles(w, side, it.id)) * 150 <= own * 100 }
            .sortedByDescending { it.strategicValue }.take(10)
            .mapNotNull { t -> flight(w, c, leader, main, t.id)?.let { t to t.strategicValue - it.hours } }.maxWithOrNull(compareBy({ it.second }, { it.first.id.value }))?.first
    }

    // ---- orders --------------------------------------------------------------------------------------------------

    private fun candidates(w: WorldState, c: SectorCommand, leader: Person, id: EntityId, day: Long): Sequence<Order> = sequence {
        val side = faction(w, c)
        val home = home(w, c) ?: return@sequence
        val own = fleets(w, c)
        val ready = own.filter { idle(w, it) }
        val campaign = c.campaign
        val tasked = campaign?.fleets.orEmpty()

        // Badly hit or starving fleets go home, whatever the plan says.
        for (f in ready) if (f.systemId != home && worn(w, f)) yield(MilitaryOrder.IssueMission(id, leader.id, f.id, MissionKind.RETREAT, home))

        // The running operation.
        if (campaign != null) {
            if (campaign.fleets.isEmpty()) {
                val base = ready.filter { it.systemId == home && fit(w, it) }.maxByOrNull { w.warships(it.id).size }
                val ships = base?.let { w.warships(it.id) }.orEmpty()
                if (base != null && ships.size > campaign.strength) {
                    val part = ships.filter { it.readiness >= 60 }.sortedWith(compareByDescending<Ship> { it.readiness / 10 }.thenBy { it.profile.strength }.thenBy { it.id.value }).take(campaign.strength).map { it.id }.toSet()
                    if (part.isNotEmpty()) yield(Reform(id, leader.id, base.id, ReformKind.SPLIT, part, name = "${if (campaign.kind == CampaignKind.PATROL) "Patrouille" else "Sperrgruppe"} ${w.system(campaign.target).name} ${w.nextId}".take(40)))
                }
            }
            for (f in ready.filter { it.id in tasked }) {
                val troops = w.formationsById[campaign.formation]
                if (f.systemId != campaign.target) {
                    if (campaign.arrived != null) continue
                    if (troops != null && troops.embarkedFleetId == null && troops.systemId == f.systemId) yield(MilitaryOrder.EmbarkFormation(id, leader.id, troops.id, f.id))
                    if (campaign.kind != CampaignKind.OFFENSIVE || troops?.embarkedFleetId == f.id) yield(MilitaryOrder.IssueMission(id, leader.id, f.id, when (campaign.kind) {
                        CampaignKind.DEFENCE -> MissionKind.DEFEND; CampaignKind.BLOCKADE -> MissionKind.BLOCKADE; CampaignKind.OFFENSIVE -> MissionKind.ATTACK; CampaignKind.PATROL -> MissionKind.PATROL }, campaign.target))
                } else if (campaign.kind == CampaignKind.OFFENSIVE && troops?.embarkedFleetId == f.id && w.system(campaign.target).controllerId != side && w.groundOperations.none { it.systemId == f.systemId })
                    yield(MilitaryOrder.StartGroundOp(id, leader.id, troops.id, campaign.target))
            }
        }

        // Ships without a task go home. There they are repaired and join the main fleet.
        for (f in ready) if (f.systemId != home && f.id !in tasked && !picket(w, f, side)) {
            // Regiments that freed an own world, or that are needed at home, come along.
            if (w.groundFormations.none { it.embarkedFleetId == f.id } && w.system(f.systemId).controllerId == side)
                w.groundFormations.filter { !it.garrison && it.organizationId == c.organizationId && it.systemId == f.systemId && it.embarkedFleetId == null && it.totalElements > 0 && (w.system(f.systemId).ownerId == side || atHome(w, c, home) == null) }
                    .maxByOrNull { it.totalElements }?.let { yield(MilitaryOrder.EmbarkFormation(id, leader.id, it.id, f.id)) }
            yield(Order.Move(id, leader.id, f.id, home))
        }
        for (f in ready.filter { it.systemId == home && it.id !in tasked }) for (g in w.groundFormations.filter { it.embarkedFleetId == f.id }) yield(MilitaryOrder.DisembarkFormation(id, leader.id, g.id))
        val docked = ready.filter { it.systemId == home && it.id !in tasked }
        val main = docked.maxWithOrNull(compareBy({ w.shipsByFleet[it.id].orEmpty().size }, { it.id.value }))
        if (main != null) for (f in docked) if (f != main) yield(Reform(id, leader.id, f.id, ReformKind.MERGE, w.shipsByFleet[f.id].orEmpty().map { it.id }.toSet(), main.id))

        val yards = yards(w, c, leader)
        for (f in own.filter { it.voyage == null && !w.inBattle(it) }) {
            val yard = yards.firstOrNull { it.systemId == f.systemId }
            if (yard != null) w.shipsByFleet[f.id].orEmpty().filter { it.damage >= 12 && !w.inRepair(it) }.maxByOrNull { it.damage }?.let { yield(Maintain(id, leader.id, it.id, yard.id)) }
            w.shipsByFleet[f.id].orEmpty().firstOrNull { it.missingCrew > it.profile.crew / 6 && !w.inRepair(it) }?.let { yield(Order.ReplenishCrew(id, leader.id, it.id)) }
        }
        for (g in w.groundFormations.filter { it.organizationId == c.organizationId && it.totalElements > 0 && it.supply < 65 && w.system(it.systemId).controllerId == side }) yield(MilitaryOrder.RefitFormation(id, leader.id, g.id))
        production(w, c, leader, id, day, yards, side)
        if (c.id == Commands.VANGUARD && campaign == null && w.rules.funding == Funding.BUILDUP && day % 3L == 0L) WorldScheduler.raid(w, leader, own, id)?.let { yield(it) }
    }

    /** Yards in its own organization and those released to the post, but not the ones released to somebody else. */
    internal fun yards(w: WorldState, c: SectorCommand, leader: Person): List<Shipyard> {
        val released = w.positionsById[c.positionId]?.sites.orEmpty()
        val others = w.commands.filter { it.id != c.id }.flatMap { w.positionsById[it.positionId]?.sites.orEmpty() }.toSet() - released
        return w.shipyards.filter { it.factionId == faction(w, c) && (it.organizationId == c.organizationId && it.id !in others || it.id in released) &&
            w.system(it.systemId).controllerId == it.factionId && it.systemId !in w.blockades && w.canCommission(leader.id, it) }
    }

    fun cap(w: WorldState) = if (w.rules.funding == Funding.BUILDUP) 10 else 7

    private suspend fun SequenceScope<Order>.production(w: WorldState, c: SectorCommand, leader: Person, id: EntityId, day: Long, yards: List<Shipyard>, side: EntityId) {
        val balance = w.accountForFaction(side)?.balance ?: return
        val mine = w.fleets.filter { it.organizationId == c.organizationId }.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val building = w.orders.filter { it.repairOf == null && it.squadronClassId == null && (it.recipient ?: w.yardsById[it.shipyardId]?.organizationId) == c.organizationId }
        val hulls = mine.map { it.hullId } + building.map { it.hullId }
        val republic = w.factions.first { it.id == side }.allegiance == Allegiance.REPUBLIC
        for (group in w.squadrons.filter { it.missing > 0 && it.carrierShipId != null && mine.any { s -> s.id == it.carrierShipId } }) yield(MilitaryOrder.ReplenishSquadron(id, leader.id, group.id))
        // Troops before ships: a fleet alone takes no planet.
        val school = w.facilities.firstOrNull { it.kind == (if (republic) FacilityKind.ACADEMY else FacilityKind.FOUNDRY) && it.systemId !in w.blockades && w.canTrainAt(leader.id, it) }
        // A command fills the places that are free now. The waiting line of a school belongs to everybody, the player first.
        var places = if (school == null) 0 else school.slots - w.trainingOrders.count { it.facilityId == school.id }
        if (school != null && balance.credits > 1_500) for (g in w.groundFormations.filter { !it.garrison && it.organizationId == c.organizationId && it.embarkedFleetId == null && it.id != c.campaign?.formation }.sortedBy { it.id.value }) {
            val goal = if (w.system(g.systemId).ownerId == side) 8 else 5
            val pending = w.trainingOrders.count { it.targetFormationId == g.id }
            if (places <= 0) break
            if (g.totalElements + pending >= goal || pending >= 2) continue
            places--
            val type = if (republic) listOf("clone-p1", "at-rt", "clone-p1", "arc-trooper") else listOf("b1", "b2", "b1", "droideka")
            yield(MilitaryOrder.TrainGroundUnit(id, leader.id, school.id, EntityId("unit.${type[(g.totalElements + pending) % type.size]}"), g.id))
        }
        // Then the garrisons, one squad at a time, only from what is left over and only while the school has nothing else to do.
        // Nobody else, the player least of all, has to wait for them. The weakest important world comes first.
        if (school != null && balance.credits > 3_200 && places == school.slots && w.trainingOrders.none { o -> w.formationsById[o.targetFormationId]?.let { it.garrison && it.organizationId == c.organizationId } == true })
            w.groundFormations.filter { it.garrison && it.organizationId == c.organizationId && w.system(it.systemId).controllerId == side && it.systemId !in w.blockades }
                .map { it to Defence.wanted(w, w.system(it.systemId)) - it.totalElements }.filter { it.second > 0 }
                .maxWithOrNull(compareBy({ it.second }, { w.system(it.first.systemId).strategicValue }, { it.first.id.value }))?.first
                ?.let { g -> yield(MilitaryOrder.TrainGroundUnit(id, leader.id, school.id, Defence.unit(if (republic) Allegiance.REPUBLIC else Allegiance.SEPARATIST, g.totalElements), g.id)) }
        for (yard in yards) {
            if (w.ordersListByYard[yard.id].orEmpty().size >= yard.slots) continue
            if (hulls.size < (if (c.id == Commands.FIRST) 6 else cap(w))) choose(w, yard, hulls, republic, balance)?.let { yield(Order.Commission(id, leader.id, yard.id, it)) }
            // Fighters only where a carrier of this command waits for them in the same orbit.
            val carrier = mine.firstOrNull { s -> s.canOperateHangar && w.usedHangarSlots(s.id) < s.profile.hangar && w.fleet(s.fleetId).let { it.systemId == yard.systemId && it.voyage == null } }
            if (carrier != null && balance.credits > 2_500 && w.squadronsOn(carrier.id).size < 4) yield(MilitaryOrder.BuildSquadron(id, leader.id, yard.id,
                EntityId("craft." + if (republic) listOf("v-19", "arc-170", "v-19", "v-wing")[w.squadronsOn(carrier.id).size % 4] else listOf("vulture", "hyena")[w.squadronsOn(carrier.id).size % 2])))
        }
    }

    /** The next hull of the plan. Null while the command saves up for it. */
    private fun choose(w: WorldState, yard: Shipyard, have: List<EntityId>, republic: Boolean, balance: Resources): EntityId? {
        fun count(key: String) = have.count { it.value == "hull.$key" }
        val wanted = if (republic) when {
            count("pelta") == 0 && have.size >= 4 -> "pelta"
            count("arquitens") < 3 -> "arquitens"
            count("acclamator") + count("venator") < 2 -> if (count("venator") <= count("acclamator")) "venator" else "acclamator"
            count("cr90") < 1 -> "cr90"
            else -> "arquitens"
        } else when {
            count("munificent") < 3 -> "munificent"
            count("recusant") < 3 -> "recusant"
            count("providence") < 1 -> "providence"
            else -> "munificent"
        }
        val order = if (republic) listOf(wanted, "acclamator", "arquitens") else listOf(wanted, "recusant")
        val hull = order.map { EntityId("hull.$it") }.firstNotNullOfOrNull { id -> w.hullsById[id]?.takeIf { NavalCatalog.permitted(w, yard, it) } } ?: return null
        return hull.id.takeIf { balance.covers(hull.cost + Resources(800, 10, 30)) }
    }

    // ---- asked for help ------------------------------------------------------------------------------------------

    sealed interface Help {
        class Coming(val world: WorldState, val ships: Int) : Help
        data object Busy : Help
        data object Weak : Help
        data object Quiet : Help
    }

    /** Somebody asks this command for help at [place]. It comes if it has nothing more important to do and can expect to win. */
    internal fun request(w: WorldState, c: SectorCommand, place: EntityId): Help {
        val side = faction(w, c)
        val enemy = power(w, hostiles(w, side, place))
        if (enemy == 0 || w.systemsById[place]?.controllerId != side) return Help.Quiet
        val plan = c.campaign
        if (plan != null && (plan.kind != CampaignKind.PATROL || plan.arrived == null && plan.fleets.any { w.fleetsById[it]?.voyage != null })) return Help.Busy
        val leader = w.leaderOf(c) ?: return Help.Busy
        val free = fleets(w, c).filter { idle(w, it) && fit(w, it) && flight(w, c, leader, it, place) != null }
        if (free.isEmpty()) return Help.Busy
        val force = assemble(w, free, enemy * 110 / 100)
        if (force.isEmpty()) return Help.Weak
        return Help.Coming(open(w, c.copy(campaign = null), CampaignKind.DEFENCE, place, force, 0, note = "${c.name} folgt der Bitte um Verstärkung für ${w.system(place).name}"), force.sumOf { w.warships(it).size })
    }

    // ---- battles -------------------------------------------------------------------------------------------------

    /** Officers without the player decide in every phase whether they press on or save what is left. */
    internal fun directive(w: WorldState, battle: SpaceBattle): SpaceBattle {
        if (w.commands.isEmpty()) return battle
        fun led(fleets: Set<EntityId>) = fleets.mapNotNull { w.fleetsById[it] }.let { list -> list.isNotEmpty() && list.all { w.autonomous(it.organizationId) != null && !w.aboard(it) } }
        val ours = power(w, battle.attackerFleetIds)
        val theirs = power(w, battle.defenderFleetIds)
        fun choice(own: Int, other: Int) = when { own * 100 < other * 38 -> TacticalDirective.WITHDRAW; own * 100 > other * 110 -> TacticalDirective.PRESS; else -> TacticalDirective.HOLD }
        return battle.copy(attackerDirective = if (led(battle.attackerFleetIds)) choice(ours, theirs) else battle.attackerDirective,
            defenderDirective = if (led(battle.defenderFleetIds)) choice(theirs, ours) else battle.defenderDirective)
    }

    private fun WorldState.aboard(fleet: Fleet) = player.aboard == fleet.id

    /** Fights the player has to hear about at once: their own ships, the fleet they are on, or the orbit of their own base. */
    fun concerns(w: WorldState, fleets: Set<EntityId>): Boolean {
        if (w.commands.isEmpty() || fleets.any { it == w.player.aboard }) return true
        return fleets.mapNotNull { w.fleetsById[it] }.any { it.factionId == w.player.factionId && w.autonomous(it.organizationId) == null && w.canCommand(w.playerId, it) }
    }
}
