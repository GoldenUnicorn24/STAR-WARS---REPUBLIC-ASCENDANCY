package ascendancy.simulation

import ascendancy.model.*

/** Orders for a whole operation. The steps inside are the ordinary orders for ships and troops, with their own checks and costs. */
sealed interface OperationOrder : Order {
    data class Plan(override val id: EntityId, override val actor: EntityId, val kind: OperationKind, val target: EntityId, val fleets: Set<EntityId>, val formations: Set<EntityId>, val delegated: Boolean) : OperationOrder
    /** Carries out the next step, or tells the staff to go on although it has doubts. */
    data class Proceed(override val id: EntityId, override val actor: EntityId, val operation: EntityId) : OperationOrder
    data class Delegate(override val id: EntityId, override val actor: EntityId, val operation: EntityId, val on: Boolean) : OperationOrder
    data class Reinforce(override val id: EntityId, override val actor: EntityId, val operation: EntityId, val fleets: Set<EntityId>, val formations: Set<EntityId>) : OperationOrder
    /** More time before the force has to be at its target. */
    data class Postpone(override val id: EntityId, override val actor: EntityId, val operation: EntityId) : OperationOrder
    data class Abort(override val id: EntityId, override val actor: EntityId, val operation: EntityId) : OperationOrder
}

/** Follows the operations of both sides. It reads what has happened and never invents a result. */
object OperationDesk {
    /** Hours between two looks of the staff at a delegated operation. */
    const val WATCH = 6L

    enum class StepKind(val label: String) {
        GATHER("Verbände zusammenziehen"), EMBARK("Truppen einschiffen"), DEPART("Aufbrechen"), WAIT("Unterwegs"), SPACE("Raumgefecht entscheiden"), CLEAR("Orbit freikämpfen"),
        LAND("Landung befehlen"), GROUND("Bodengefecht entscheiden"), GARRISON("Garnison ausschiffen"), REFIT("Truppen versorgen"), HOLD("Lage halten"), RETURN("Heimkehr befehlen"),
    }

    /** [orders] is empty while there is nothing to order. [obstacle] says why the step cannot be taken now. */
    data class Step(val kind: StepKind, val text: String, val orders: List<(EntityId) -> Order> = emptyList(), val obstacle: Rejection? = null, val battle: EntityId? = null, val landing: EntityId? = null, val until: Long? = null)

    /** What the staff expects before anything is ordered. */
    data class Outlook(val hours: Int, val cost: Resources, val room: Int, val weight: Int, val space: CombatForecast?, /** Own strength in percent of the known garrison, null: none known. */ val ground: Int?, val risks: List<String>)

    private fun ships(w: WorldState, op: JointOperation) = op.fleets.filter { !w.shipsByFleet[it].isNullOrEmpty() }.toSet()
    private fun hostiles(w: WorldState, op: JointOperation) = WarDesk.hostiles(w, op.factionId, op.target)
    private fun troops(w: WorldState, op: JointOperation) = op.formations.mapNotNull { w.formationsById[it] }.filter { it.totalElements > 0 }

    /** Who can order something for this force: the commander, or whoever stands in for them. */
    fun leader(w: WorldState, op: JointOperation): EntityId? {
        val fleet = ships(w, op).firstOrNull()?.let { w.fleetsById[it] }
        fun fit(p: EntityId) = p !in w.captivity && (fleet == null || w.canCommand(p, fleet)) && troops(w, op).all { w.canCommandGround(p, it) }
        if (fit(op.commanderId)) return op.commanderId
        return w.appointments.firstOrNull { it.actingFor == op.commanderId && fit(it.personId) }?.personId
    }

    // ---- planning ------------------------------------------------------------------------------------------------

    fun goal(w: WorldState, kind: OperationKind, side: EntityId, target: EntityId): GroundGoal? = if (kind == OperationKind.CONQUEST && w.systemsById[target]?.ownerId == side) GroundGoal.LIBERATE else kind.goal

    /** Targets that make sense for this kind right now. */
    fun targets(w: WorldState, kind: OperationKind, side: EntityId): List<StarSystem> = w.systems.filter { s ->
        val foreign = MilitaryRules.isHostileFaction(w, side, s.controllerId)
        when (kind) {
            OperationKind.CONQUEST, OperationKind.RAID -> foreign
            OperationKind.RELIEF -> s.controllerId == side && (s.id in w.blockades || WarDesk.hostiles(w, side, s.id).isNotEmpty() || w.groundOperations.any { it.systemId == s.id } || w.groundFormations.none { it.systemId == s.id && it.factionId == side && it.embarkedFleetId == null && it.totalElements > 0 })
            OperationKind.EVACUATION -> foreign && w.groundFormations.any { it.systemId == s.id && it.factionId == side && it.embarkedFleetId == null && it.totalElements > 0 }
            OperationKind.RESCUE -> foreign && Custody.heldAt(w, s.id, side).any { it.known(w.hour) }
        }
    }

    fun check(w: WorldState, actor: EntityId, kind: OperationKind, target: EntityId, fleets: Set<EntityId>, formations: Set<EntityId>): Rejection? {
        val side = w.peopleById[actor]?.factionId ?: return Rejection.INVALID
        val system = w.systemsById[target] ?: return Rejection.INVALID
        if (w.jointOperations.count { it.open } >= JointOperation.OPEN || fleets.isEmpty() || system !in targets(w, kind, side)) return Rejection.INVALID
        if (kind.goal != null && formations.isEmpty()) return Rejection.TRANSPORT_REQUIRED
        force(w, actor, fleets, formations, if (kind == OperationKind.EVACUATION) target else null)?.let { return it }
        return null
    }

    private fun force(w: WorldState, actor: EntityId, fleets: Set<EntityId>, formations: Set<EntityId>, cutOff: EntityId?): Rejection? {
        val list = fleets.map { w.fleetsById[it] ?: return Rejection.INVALID }
        for (f in list) {
            if (!w.canCommand(actor, f)) return Rejection.AUTHORITY
            if (w.shipsByFleet[f.id].isNullOrEmpty()) return Rejection.INVALID
            if (w.inBattle(f)) return Rejection.IN_BATTLE
            if (f.voyage != null) return Rejection.IN_TRANSIT
            if (w.operationOf(f.id) != null || w.staffTaskOf(f.id) != null || w.commands.any { f.id in it.campaign?.fleets.orEmpty() }) return Rejection.COMMITTED
        }
        val troops = formations.map { w.formationsById[it] ?: return Rejection.INVALID }
        for (t in troops) {
            if (!w.canCommandGround(actor, t)) return Rejection.AUTHORITY
            if (t.totalElements <= 0) return Rejection.INVALID
            if (t.garrison) return Rejection.GARRISON
            if (w.activeGroundOpFor(t.id) != null) return Rejection.IN_BATTLE
            if (w.operationOf(t.id) != null || w.commands.any { it.campaign?.formation == t.id }) return Rejection.COMMITTED
            if (cutOff != null) { if (t.systemId != cutOff || t.embarkedFleetId != null) return Rejection.NOT_PRESENT }
            else if (t.embarkedFleetId !in fleets && list.none { it.systemId == t.systemId }) return Rejection.NOT_PRESENT
        }
        return if (seats(w, list, troops, cutOff) == null) Rejection.TRANSPORT_REQUIRED else null
    }

    /** Which fleet takes which troops. Null when not everybody finds a place. */
    private fun seats(w: WorldState, fleets: List<Fleet>, troops: List<GroundFormation>, cutOff: EntityId?): Map<EntityId, EntityId>? {
        val room = fleets.associate { f -> f.id to w.fleetTroopCapacity(f.id) - w.groundFormations.filter { it.embarkedFleetId == f.id && it !in troops }.sumOf { it.transportWeight } }.toMutableMap()
        val plan = mutableMapOf<EntityId, EntityId>()
        for (t in troops.sortedWith(compareByDescending<GroundFormation> { it.needsHeavyLift }.thenByDescending { it.transportWeight }.thenBy { it.id.value })) {
            val place = t.embarkedFleetId?.takeIf { id -> fleets.any { it.id == id } } ?: fleets.filter { f -> (cutOff != null || f.systemId == t.systemId) && room.getValue(f.id) >= t.transportWeight && (!t.needsHeavyLift || w.fleetHasHeavyLift(f.id)) }
                .maxByOrNull { room.getValue(it.id) }?.id ?: return null
            if (room.getValue(place) < t.transportWeight) return null
            room[place] = room.getValue(place) - t.transportWeight; plan[t.id] = place
        }
        return plan
    }

    fun outlook(w: WorldState, actor: EntityId, kind: OperationKind, target: EntityId, fleets: Set<EntityId>, formations: Set<EntityId>): Outlook {
        val side = w.peopleById.getValue(actor).factionId
        val list = fleets.mapNotNull { w.fleetsById[it] }
        val plans = list.filter { it.systemId != target }.map { MilitaryRules.issueMission(w, actor, it.id, if (kind == OperationKind.RELIEF) MissionKind.DEFEND else MissionKind.ATTACK, target).let { q -> (q as? Quote.Available)?.value } }
        val enemy = WarDesk.hostiles(w, side, target)
        val garrison = w.groundFormations.filter { it.systemId == target && it.embarkedFleetId == null && it.totalElements > 0 && MilitaryRules.isHostileFaction(w, side, it.factionId) }.map { it.id }.toSet()
        val space = if (enemy.isEmpty() || fleets.none { w.warships(it).isNotEmpty() }) null else CombatEngine.forecast(w, fleets, enemy, target)
        val ground = if (kind.goal == null || garrison.isEmpty() || formations.isEmpty()) null else GroundEngine.formationPower(w, formations) * 100 / GroundEngine.formationPower(w, garrison).coerceAtLeast(1)
        val ships = list.flatMap { w.shipsByFleet[it.id].orEmpty() }
        return Outlook(plans.maxOfOrNull { it?.hours ?: 0 } ?: 0, plans.filterNotNull().fold(Resources(0, 0, 0)) { sum, p -> sum + Resources(0, 0, p.fuel.toLong()) },
            list.sumOf { w.fleetTroopCapacity(it.id) }, formations.mapNotNull { w.formationsById[it] }.sumOf { it.transportWeight }, space, ground, buildList {
                if (plans.any { it == null }) add("Mindestens ein Verband erreicht das Ziel im Moment nicht.")
                if (space != null && space.maxWinPct < 50) add("Gegnerische Schiffe im Orbit sind überlegen.")
                if (ground != null && ground < 80) add("Die bekannte Garnison ist stärker als die Landungstruppen.") else if (ground != null && ground < 120) add("Die Garnison ist etwa gleich stark und kämpft aus Stellungen.")
                if (ships.any { it.stock < 45 }) add("Einzelne Schiffe haben wenig Vorrat.")
                if (ships.any { it.condition < 60 }) add("Einzelne Schiffe sind beschädigt.")
                if (formations.mapNotNull { w.formationsById[it] }.any { it.supply < 50 || it.readiness < 55 }) add("Die Truppen sind nicht voll einsatzbereit.")
                if (list.flatMap { w.shipsByFleet[it.id].orEmpty() }.none { it.tender }) add("Kein Versorger dabei. Nachschub gibt es nur am Stützpunkt.")
                if (kind == OperationKind.CONQUEST && w.system(target).ownerId != side) add("Eigentümer bleibt ${w.factions.first { it.id == w.system(target).ownerId }.name}. Ein Sieg bringt militärische Kontrolle, keinen Besitz.")
            })
    }

    // ---- the next step -------------------------------------------------------------------------------------------

    private fun goalMet(w: WorldState, op: JointOperation): Boolean = when (op.kind) {
        OperationKind.CONQUEST -> w.system(op.target).controllerId == op.factionId && w.groundOperations.none { it.systemId == op.target }
        OperationKind.RELIEF -> w.system(op.target).controllerId == op.factionId && hostiles(w, op).isEmpty() && w.battles.none { it.systemId == op.target } && w.groundOperations.none { it.systemId == op.target } && ships(w, op).any { w.fleet(it).let { f -> f.systemId == op.target && f.voyage == null } }
        else -> w.groundReports.any { it.id in op.landings && it.grade != GroundGrade.FAILED }
    }

    fun next(w: WorldState, op: JointOperation): Step {
        val actor = leader(w, op) ?: return Step(StepKind.HOLD, "Niemand hat im Moment ein gültiges Kommando über diese Verbände.", obstacle = Rejection.AUTHORITY)
        val fleets = ships(w, op).map { w.fleet(it) }
        val troops = troops(w, op)
        val landing = op.formations.firstNotNullOfOrNull { w.activeGroundOpFor(it) }
        if (landing != null) return Step(StepKind.GROUND, "Das Gefecht am Boden läuft. Führe es selbst oder lass die Offiziere entscheiden.", landing = landing.id, until = landing.nextPhaseHour)
        val battle = fleets.firstNotNullOfOrNull { w.activeBattleForFleet(it.id) }
        if (battle != null) return Step(StepKind.SPACE, "Die Schiffe stehen im Gefecht. Führe es selbst oder lass den Stab entscheiden.", battle = battle.id, until = battle.nextPhaseHour)
        fun step(kind: StepKind, text: String, orders: List<(EntityId) -> Order>, check: Rejection?) = Step(kind, text, orders, check)
        if (op.phase == OperationPhase.RETURN) {
            val abroad = fleets.filter { it.voyage == null && it.systemId != op.home }
            if (abroad.isEmpty()) return Step(StepKind.WAIT, "Die Verbände sind auf dem Heimweg.", until = fleets.mapNotNull { it.voyage?.arrivalHour }.maxOrNull())
            val check = abroad.firstNotNullOfOrNull { (Rules.flight(w, actor, it.id, op.home) as? Quote.Blocked)?.reason }
            return step(StepKind.RETURN, "Rückkehr nach ${w.system(op.home).name}.", abroad.map { f -> { id: EntityId -> Order.Move(id, actor, f.id, op.home) } }, check)
        }
        if (op.goalHour != null) {
            val aboard = troops.filter { it.embarkedFleetId in op.fleets && w.system(it.systemId).controllerId == op.factionId && it.systemId == op.target }
            if (aboard.isNotEmpty() && op.kind == OperationKind.RELIEF) return step(StepKind.GARRISON, "Die mitgebrachten Truppen verstärken die Garnison.", aboard.map { t -> { id: EntityId -> MilitaryOrder.DisembarkFormation(id, actor, t.id) } },
                aboard.firstNotNullOfOrNull { MilitaryRules.disembarkFormation(w, actor, it.id) })
            val tired = troops.filter { it.supply < 70 && it.systemId == op.target && MilitaryRules.refitFormation(w, actor, it.id) is Quote.Available }
            if (tired.isNotEmpty()) return step(StepKind.REFIT, "Verwundete versorgen und Bestände auffüllen.", tired.map { t -> { id: EntityId -> MilitaryOrder.RefitFormation(id, actor, t.id) } }, null)
            return Step(StepKind.HOLD, "${w.system(op.target).name} zwei Tage halten. Danach gilt der Einsatz als abgeschlossen.", until = op.goalHour!! + JointOperation.HOLD)
        }
        val moving = fleets.filter { it.voyage != null }
        val away = fleets.filter { it.voyage == null && it.systemId != op.target }
        val there = fleets.filter { it.voyage == null && it.systemId == op.target }
        if (op.kind != OperationKind.EVACUATION) {
            val ashore = troops.filter { it.embarkedFleetId == null && it.systemId != op.target }
            if (ashore.isNotEmpty()) {
                val plan = seats(w, fleets.filter { it.voyage == null }, ashore, null) ?: return Step(StepKind.EMBARK, "Für die Truppen fehlt Platz oder Schwerlast am Ort.", obstacle = Rejection.TRANSPORT_REQUIRED)
                return step(StepKind.EMBARK, "${ashore.joinToString { it.name }} gehen an Bord.", ashore.map { t -> { id: EntityId -> MilitaryOrder.EmbarkFormation(id, actor, t.id, plan.getValue(t.id)) } }, ashore.firstNotNullOfOrNull { MilitaryRules.embarkFormation(w, actor, it.id, plan.getValue(it.id)) })
            }
        }
        if (away.isNotEmpty()) {
            val mission = if (op.kind == OperationKind.RELIEF) MissionKind.DEFEND else MissionKind.ATTACK
            // Tenders wait for the warships: a fleet without guns cannot open the way.
            fun order(f: Fleet): (EntityId) -> Order = { id -> MilitaryOrder.IssueMission(id, actor, f.id, if (w.warships(f.id).isEmpty()) MissionKind.TRANSPORT else mission, op.target) }
            val go = away.filter { w.warships(it.id).isNotEmpty() || there.isNotEmpty() && hostiles(w, op).isEmpty() }.ifEmpty { return Step(StepKind.WAIT, "Die Versorger folgen, sobald der Orbit frei ist.", until = moving.mapNotNull { it.voyage?.arrivalHour }.minOrNull()) }
            return step(StepKind.DEPART, "${go.joinToString { it.name }} ${if (go.size == 1) "bricht" else "brechen"} nach ${w.system(op.target).name} auf.", go.map(::order),
                go.firstNotNullOfOrNull { (MilitaryRules.issueMission(w, actor, it.id, if (w.warships(it.id).isEmpty()) MissionKind.TRANSPORT else mission, op.target) as? Quote.Blocked)?.reason })
        }
        if (there.isEmpty()) return Step(StepKind.WAIT, "Der Verband ist unterwegs.", until = moving.minOfOrNull { it.voyage!!.arrivalHour })
        if (hostiles(w, op).isNotEmpty()) return step(StepKind.CLEAR, "Feindliche Schiffe halten den Orbit.", there.filter { w.warships(it.id).isNotEmpty() }.take(1).map { f -> { id: EntityId -> MilitaryOrder.IssueMission(id, actor, f.id, MissionKind.ATTACK, op.target) } }, null)
        val goal = goal(w, op.kind, op.factionId, op.target) ?: return Step(StepKind.HOLD, "Der Orbit von ${w.system(op.target).name} ist frei.")
        val ready = troops.filter { if (op.kind == OperationKind.EVACUATION) it.embarkedFleetId == null && it.systemId == op.target else it.systemId == op.target }
        val lead = ready.firstOrNull() ?: return Step(StepKind.LAND, "Es sind keine einsatzfähigen Truppen mehr da.", obstacle = Rejection.TRANSPORT_REQUIRED)
        val others = ready.drop(1).map { it.id }.toSet()
        return step(StepKind.LAND, if (op.kind == OperationKind.EVACUATION) "Der Ausbruch zur Abholzone kann beginnen." else "Die Truppen können landen: ${goal.label}.", listOf { id -> MilitaryOrder.StartGroundOp(id, actor, lead.id, op.target, goal, others) },
            MilitaryRules.startGroundOp(w, actor, lead.id, op.target, goal, others))
    }

    // ---- orders --------------------------------------------------------------------------------------------------

    private fun JointOperation.noted(w: WorldState, text: String) = copy(log = (log + "${GalacticCalendar.date(w.hour).let { "${it.day}.${it.month}." }} $text").takeLast(JointOperation.LOG))
    private fun WorldState.put(op: JointOperation) = copy(jointOperations = jointOperations.map { if (it.id == op.id) op else it })

    private fun rights(w: WorldState, actor: EntityId, op: JointOperation) = op.campaignId == null && (op.commanderId == actor || leader(w, op) == actor)

    internal fun handle(w: WorldState, order: OperationOrder): OrderResult {
        if (order is OperationOrder.Plan) return plan(w, order)
        val op = w.jointOperations.find { it.id == when (order) { is OperationOrder.Proceed -> order.operation; is OperationOrder.Delegate -> order.operation; is OperationOrder.Reinforce -> order.operation; is OperationOrder.Postpone -> order.operation; is OperationOrder.Abort -> order.operation; is OperationOrder.Plan -> order.id } }
            ?: return OrderResult.Refused(Rejection.INVALID)
        if (!op.open) return OrderResult.Refused(Rejection.INVALID)
        if (!rights(w, order.actor, op)) return OrderResult.Refused(Rejection.AUTHORITY)
        return when (order) {
            is OperationOrder.Proceed -> proceed(w, op.copy(question = null, accepted = op.question != null || op.accepted), order.id.value)
            is OperationOrder.Delegate -> OrderResult.Applied(w.put(op.copy(delegated = order.on, question = null).noted(w, if (order.on) "Der Stab führt die Schritte aus" else "Der Kommandeur entscheidet jeden Schritt selbst")))
            is OperationOrder.Postpone -> if (op.deadline - op.startHour >= 2 * JointOperation.WINDOW || op.phase > OperationPhase.MARCH) OrderResult.Refused(Rejection.INVALID) else OrderResult.Applied(w.put(op.copy(deadline = op.deadline + 10 * 24).noted(w, "Zeitfenster um zehn Tage verlängert")))
            is OperationOrder.Reinforce -> {
                if (op.phase >= OperationPhase.SECURE || order.fleets.isEmpty() && order.formations.isEmpty()) return OrderResult.Refused(Rejection.INVALID)
                // Troops on their own cannot follow. They need a ship that comes along.
                force(w, order.actor, order.fleets, order.formations, null)?.let { return OrderResult.Refused(it) }
                OrderResult.Applied(w.put(op.copy(fleets = op.fleets + order.fleets, formations = op.formations + order.formations, shipsBefore = op.shipsBefore + order.fleets.flatMap { w.shipsByFleet[it].orEmpty() }.map { it.id },
                    elementsBefore = op.elementsBefore + order.formations.associateWith { w.formationsById.getValue(it).totalElements }).noted(w, "Verstärkung zugeteilt")))
            }
            is OperationOrder.Abort -> {
                if (op.formations.any { w.activeGroundOpFor(it) != null } || ships(w, op).any { w.inBattle(w.fleet(it)) }) return OrderResult.Refused(Rejection.IN_BATTLE)
                OrderResult.Applied(close(w, op, OperationOutcome.ABORTED, "Vom Kommando abgebrochen"))
            }
            is OperationOrder.Plan -> OrderResult.Refused(Rejection.INVALID)
        }
    }

    private fun plan(w: WorldState, order: OperationOrder.Plan): OrderResult {
        check(w, order.actor, order.kind, order.target, order.fleets, order.formations)?.let { return OrderResult.Refused(it) }
        val actor = w.peopleById.getValue(order.actor)
        val lead = order.fleets.map { w.fleet(it) }.maxWith(compareBy({ w.warships(it.id).size }, { it.id.value }))
        val home = if (LogisticsDesk.base(w, lead.systemId, actor.factionId) || w.system(lead.systemId).controllerId == actor.factionId) lead.systemId else w.systems.filter { LogisticsDesk.base(w, it.id, actor.factionId) }.minByOrNull { it.id.value }?.id ?: lead.systemId
        val op = create(w, EntityId("operation.run.${w.nextId}"), order.kind, actor, order.target, home, order.fleets, order.formations, order.delegated, null)
        return OrderResult.Applied(observe(w.copy(nextId = w.nextId + 1, jointOperations = w.jointOperations + op), op.id)
            .recordEvent(EventKind.OFFENSIVE, op.id, op.name, "${actor.name} plant: ${op.name}", setOf(actor.id), order.fleets.mapNotNull { w.fleet(it).organizationId }.toSet(), order.target))
    }

    private fun create(w: WorldState, id: EntityId, kind: OperationKind, commander: Person, target: EntityId, home: EntityId, fleets: Set<EntityId>, formations: Set<EntityId>, delegated: Boolean, campaign: EntityId?) =
        JointOperation(id, "${kind.label} · ${w.system(target).name}", kind, commander.factionId, commander.id, target, home, fleets, formations, w.hour, w.hour + JointOperation.WINDOW, delegated = delegated, campaignId = campaign,
            shipsBefore = fleets.flatMap { w.shipsByFleet[it].orEmpty() }.map { it.id }.toSet(), elementsBefore = formations.associateWith { w.formationsById.getValue(it).totalElements }, controllerBefore = w.system(target).controllerId)

    /** All orders of a step or none of them. */
    private fun proceed(start: WorldState, op: JointOperation, key: String): OrderResult {
        val step = next(start, op)
        step.obstacle?.let { return OrderResult.Refused(it) }
        if (step.orders.isEmpty()) return if (op != start.jointOperations.first { it.id == op.id }) OrderResult.Applied(start.put(op)) else OrderResult.Refused(Rejection.INVALID)
        var w = start
        val funds = start.accountForFaction(op.factionId)?.balance
        step.orders.forEachIndexed { i, make ->
            when (val result = Simulation.dispatch(w, make(EntityId("$key-$i")))) {
                is OrderResult.Applied -> w = result.world
                is OrderResult.Refused -> return result
                else -> return OrderResult.Refused(Rejection.INVALID)
            }
        }
        val left = w.accountForFaction(op.factionId)?.balance
        val cost = if (funds == null || left == null) Resources(0, 0, 0) else Resources((funds.credits - left.credits).coerceAtLeast(0), (funds.alloy - left.alloy).coerceAtLeast(0), (funds.fuel - left.fuel).coerceAtLeast(0))
        // Steps belong to the operation. They are no entries of their own in the list of commands.
        w = w.copy(acceptedCommands = start.acceptedCommands).put(op.copy(spent = op.spent + cost).noted(start, step.kind.label))
        return OrderResult.Applied(observe(w, op.id))
    }

    // ---- what has happened ---------------------------------------------------------------------------------------

    /** True in the second value when the commander has to decide something now. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        if (start.jointOperations.none { it.open }) return start to false
        var w = start; var ask = false
        for (id in start.jointOperations.filter { it.open }.map { it.id }) {
            val before = w.jointOperations.first { it.id == id }
            w = observe(w, id)
            var op = w.jointOperations.first { it.id == id }
            if (!op.open) { if (op.commanderId == w.playerId) ask = true; continue }
            if (op.campaignId != null) continue
            if (op.delegated && op.question == null) {
                // Fixed watches, so that the same campaign never depends on how far somebody lets the clock run at once.
                if (w.hour % WATCH != 0L) continue
                val step = next(w, op)
                val doubt = if (op.accepted) null else doubt(w, op, step)
                if (doubt != null) { w = w.put(op.copy(question = doubt).noted(w, "Rückfrage: $doubt")); ask = true; w = post(w, op, "Rückfrage zu ${op.name}: $doubt") }
                else if (step.orders.isNotEmpty() && step.obstacle == null) {
                    val result = proceed(w, op, "cmd.op-${op.id.value.substringAfterLast('.')}-${w.nextId}")
                    if (result is OrderResult.Applied) w = result.world
                } else if (step.obstacle != null && w.hour % 24 == 0L && w.hour - op.phaseHour >= 72) {
                    val text = "Seit drei Tagen geht es nicht weiter: ${step.text}"
                    w = post(w.put(op.copy(question = text).noted(w, "Rückfrage: $text")), op, "Rückfrage zu ${op.name}: $text"); ask = true
                }
            } else if (!op.delegated && op.phase != before.phase && op.commanderId == w.playerId && op.phase in setOf(OperationPhase.LANDING, OperationPhase.SECURE, OperationPhase.RETURN)) ask = true
            op = w.jointOperations.first { it.id == id }
        }
        return w to ask
    }

    /** The staff does not walk into a defeat without asking. */
    private fun doubt(w: WorldState, op: JointOperation, step: Step): String? = when (step.kind) {
        StepKind.DEPART, StepKind.CLEAR -> { val enemy = hostiles(w, op); if (enemy.isEmpty()) null else CombatEngine.forecast(w, ships(w, op), enemy, op.target).takeIf { it.maxWinPct < 45 }?.let { "Im Orbit stehen überlegene Schiffe. Aussicht höchstens ${it.maxWinPct} %." } }
        StepKind.LAND -> {
            val garrison = w.groundFormations.filter { it.systemId == op.target && it.embarkedFleetId == null && it.totalElements > 0 && it.factionId != op.factionId }.map { it.id }.toSet()
            val own = GroundEngine.formationPower(w, troops(w, op).map { it.id }.toSet())
            if (w.groundReports.any { it.id in op.landings && it.grade == GroundGrade.FAILED }) "Die erste Landung ist gescheitert. Noch ein Versuch oder abbrechen?"
            else if (garrison.isNotEmpty() && own * 100 < GroundEngine.formationPower(w, garrison) * 85) "Die Garnison ist stärker als die Landungstruppen." else null
        }
        else -> null
    }

    private fun post(w: WorldState, op: JointOperation, text: String): WorldState = if (op.commanderId != w.playerId) w else
        w.copy(nextId = w.nextId + 1, dispatches = w.dispatches + Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.OPERATION, op.target, op.target, text, op.id))

    /** Brings the record in line with the world. Calling it twice changes nothing the second time. */
    internal fun observe(start: WorldState, id: EntityId): WorldState {
        val w = start
        var op = w.jointOperations.first { it.id == id }
        if (!op.open) return w
        op = op.copy(battles = op.battles + w.battleReports.filter { it.startHour >= op.startHour && (it.attackerFleetIds + it.defenderFleetIds).any { f -> f in op.fleets } }.map { it.id },
            landings = op.landings + w.groundReports.filter { it.startHour >= op.startHour && it.systemId == op.target && it.formations.any { f -> f in op.formations } }.map { it.id })
        val fleets = ships(w, op).map { w.fleet(it) }
        val troops = troops(w, op)
        val fighting = op.formations.any { w.activeGroundOpFor(it) != null }
        if (op.campaignId == null && fleets.isEmpty() && !fighting) return close(w, op, OperationOutcome.FAILED, if (troops.any { it.embarkedFleetId == null && it.systemId == op.target && w.system(op.target).controllerId != op.factionId }) "Der Verband ist verloren, die gelandeten Truppen sind abgeschnitten" else "Der eingesetzte Verband ist verloren")
        if (op.phase != OperationPhase.RETURN && !fighting && op.goalHour == null && goalMet(w, op) && (op.kind != OperationKind.CONQUEST || op.controllerBefore != op.factionId)) {
            val partly = op.kind != OperationKind.CONQUEST && op.kind != OperationKind.RELIEF && w.groundReports.none { it.id in op.landings && it.grade == GroundGrade.SUCCESS }
            op = op.copy(goalHour = w.hour, partly = partly).noted(w, if (partly) "Das Ziel ist zum Teil erreicht" else "Das Ziel ist erreicht")
        }
        if (op.campaignId != null) return campaign(w, op)
        val conquered = op.kind == OperationKind.CONQUEST || op.kind == OperationKind.RELIEF
        val phase = when {
            op.phase == OperationPhase.RETURN -> OperationPhase.RETURN
            fighting -> OperationPhase.GROUND
            op.goalHour != null && conquered && w.system(op.target).controllerId != op.factionId -> return close(w, op, OperationOutcome.FAILED, "${w.system(op.target).name} ging wieder verloren")
            op.goalHour != null && conquered -> OperationPhase.SECURE
            op.goalHour != null -> OperationPhase.RETURN
            fleets.any { w.inBattle(it) } || fleets.any { it.systemId == op.target && it.voyage == null } && hostiles(w, op).isNotEmpty() -> OperationPhase.ORBIT
            fleets.any { it.systemId == op.target && it.voyage == null } -> if (op.kind == OperationKind.RELIEF) OperationPhase.SECURE else OperationPhase.LANDING
            fleets.any { it.voyage?.legs?.last() == op.target } -> OperationPhase.MARCH
            op.phase == OperationPhase.ORBIT || op.phase == OperationPhase.LANDING -> return close(w, op, OperationOutcome.FAILED, "Der Verband musste sich von ${w.system(op.target).name} zurückziehen")
            else -> if (op.phase == OperationPhase.MARCH) OperationPhase.MARCH else OperationPhase.BRIEFING
        }
        if (phase != op.phase) op = op.copy(phase = phase, phaseHour = w.hour, accepted = false, question = null).noted(w, phase.label)
        val watch = w.hour % WATCH == 0L
        if (watch && phase == OperationPhase.SECURE && op.goalHour != null && w.hour - op.goalHour!! >= JointOperation.HOLD) return close(w, op, OperationOutcome.SUCCESS, if (op.kind == OperationKind.RELIEF) "${w.system(op.target).name} ist gesichert" else "${w.system(op.target).name} steht unter eigener Kontrolle")
        if (phase == OperationPhase.RETURN && fleets.all { it.voyage == null && it.systemId == op.home }) return close(w, op, if (op.partly) OperationOutcome.PARTIAL else OperationOutcome.SUCCESS, "Alle Verbände sind zurück")
        if (watch && phase <= OperationPhase.MARCH && w.hour >= op.deadline) return close(w, op, OperationOutcome.FAILED, "Das Zeitfenster ist verstrichen")
        // Nobody left who could land. The ships are still there, the goal is not.
        if (phase == OperationPhase.LANDING && troops.none { it.systemId == op.target }) return close(w, op, OperationOutcome.FAILED, "Die Landungstruppen sind nicht mehr einsatzfähig")
        return if (op == w.jointOperations.first { it.id == id }) w else w.put(op)
    }

    /** Officers of the world plan in [WarDesk]. Their operation follows the same phases, read from the same world. */
    private fun campaign(w: WorldState, first: JointOperation): WorldState {
        var op = first
        val record = w.operations.lastOrNull { it.id == op.campaignId }
        if (record != null) return close(w, op, when (record.result) { CampaignResult.SUCCESS -> OperationOutcome.SUCCESS; CampaignResult.FAILED -> OperationOutcome.FAILED; CampaignResult.BROKEN_OFF -> OperationOutcome.ABORTED; CampaignResult.ENDED -> OperationOutcome.PARTIAL }, record.note)
        val plan = w.commands.firstNotNullOfOrNull { c -> c.campaign?.takeIf { it.id == op.campaignId } } ?: return close(w, op, OperationOutcome.ABORTED, "Das Kommando hat neue Befehle erhalten")
        if (plan.fleets != op.fleets) op = op.copy(fleets = op.fleets + plan.fleets, shipsBefore = op.shipsBefore + plan.fleets.flatMap { w.shipsByFleet[it].orEmpty() }.map { it.id })
        val fleets = ships(w, op).map { w.fleet(it) }
        val phase = when {
            op.formations.any { w.activeGroundOpFor(it) != null } -> OperationPhase.GROUND
            op.goalHour != null -> OperationPhase.SECURE
            fleets.any { w.inBattle(it) } || fleets.any { it.systemId == op.target && it.voyage == null } && hostiles(w, op).isNotEmpty() -> OperationPhase.ORBIT
            fleets.any { it.systemId == op.target && it.voyage == null } -> if (op.kind.goal == null) OperationPhase.SECURE else OperationPhase.LANDING
            fleets.any { it.voyage != null } -> OperationPhase.MARCH
            else -> OperationPhase.BRIEFING
        }
        if (phase != op.phase) op = op.copy(phase = phase, phaseHour = w.hour).noted(w, phase.label)
        return if (op == w.jointOperations.first { it.id == op.id }) w else w.put(op)
    }

    /** A command of an officer has opened a campaign with ships and troops. */
    internal fun follow(w: WorldState, c: SectorCommand, plan: Campaign): WorldState {
        if (plan.kind != CampaignKind.OFFENSIVE && plan.kind != CampaignKind.DEFENCE || w.jointOperations.count { it.open } >= JointOperation.OPEN) return w
        val leader = w.leaderOf(c) ?: return w
        val op = create(w, EntityId("operation.run.${w.nextId}"), if (plan.kind == CampaignKind.OFFENSIVE) OperationKind.CONQUEST else OperationKind.RELIEF, leader, plan.target, c.home, plan.fleets, setOfNotNull(plan.formation), true, plan.id)
        return w.copy(nextId = w.nextId + 1, jointOperations = w.jointOperations + op)
    }

    // ---- the end -------------------------------------------------------------------------------------------------

    /** The only place where an operation ends. A closed record is never opened or paid again. */
    private fun close(start: WorldState, op: JointOperation, outcome: OperationOutcome, cause: String): WorldState {
        val stored = start.jointOperations.first { it.id == op.id }
        if (!stored.open) return start
        var w = start
        val landings = w.groundReports.filter { it.id in op.landings }
        val attacker = { r: GroundReport -> r.attackerFactionId == op.factionId }
        val fought = op.battles.isNotEmpty() || landings.isNotEmpty()
        val mine = op.campaignId == null && op.commanderId == w.playerId && fought
        val share = when (outcome) { OperationOutcome.SUCCESS -> 2; OperationOutcome.PARTIAL -> 1; else -> 0 }
        val reward = if (mine && !w.rules.unlimitedResources) Resources(350L * share, 0, 0) else Resources(0, 0, 0)
        val fame = if (mine) share * 2 else 0
        val report = OperationReport(outcome, cause, (w.hour - op.startHour).toInt(), op.shipsBefore.count { id -> w.ships.none { it.id == id } },
            landings.sumOf { if (attacker(it)) it.attackerLosses else it.defenderLosses }, landings.sumOf { if (attacker(it)) it.attackerWounded else it.defenderWounded }, landings.sumOf { if (attacker(it)) it.attackerMissing else it.defenderMissing }, landings.sumOf { it.freed },
            op.spent, op.controllerBefore != w.system(op.target).controllerId, w.system(op.target).ownerId != op.factionId, reward, fame)
        val done = op.copy(phase = OperationPhase.CLOSED, phaseHour = w.hour, question = null, report = report, endHour = w.hour).noted(w, "${outcome.label}: $cause")
        w = w.put(done)
        if (reward.credits > 0) w = w.booked(reward, LedgerReason.MISSION_GRANT, op.id)
        if (fame > 0) w = w.copy(people = w.people.map { if (it.id == op.commanderId) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation + fame).coerceAtMost(100), experience = (it.condition.experience + 20 * share).coerceAtMost(10_000))) else it })
        val closed = w.jointOperations.filter { !it.open }
        if (closed.size > JointOperation.KEPT) { val gone = closed.sortedWith(compareBy({ it.commanderId == w.playerId }, { it.endHour })).take(closed.size - JointOperation.KEPT).map { it.id }.toSet(); w = w.copy(jointOperations = w.jointOperations.filterNot { it.id in gone }) }
        if (op.campaignId == null) w = w.recordEvent(EventKind.OFFENSIVE, op.id, op.name, "${op.name}: ${outcome.label}. $cause", setOf(op.commanderId), op.fleets.mapNotNull { w.fleetsById[it]?.organizationId }.toSet(), op.target)
        return post(w, done, "${op.name}: ${outcome.label}. $cause.")
    }
}
