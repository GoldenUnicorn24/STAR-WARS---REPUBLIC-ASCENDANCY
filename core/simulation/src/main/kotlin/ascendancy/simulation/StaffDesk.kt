package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/** Orders around one task of the staff. The steps inside are ordinary orders in the name of whoever leads it. */
sealed interface StaffOrder : Order {
    data class Assign(override val id: EntityId, override val actor: EntityId, val kind: StaffTaskKind, val fleet: EntityId, val target: EntityId, val leader: EntityId, val approach: StaffApproach) : StaffOrder
    data class Answer(override val id: EntityId, override val actor: EntityId, val task: EntityId, val answer: StaffAnswer) : StaffOrder
    /** Somebody else takes over, or the player does it in person. */
    data class HandOver(override val id: EntityId, override val actor: EntityId, val task: EntityId, val leader: EntityId) : StaffOrder
    data class Abort(override val id: EntityId, override val actor: EntityId, val task: EntityId) : StaffOrder
    data class Debrief(override val id: EntityId, override val actor: EntityId, val task: EntityId, val followUp: StaffFollowUp) : StaffOrder
}

/**
 * Situation, decision, task, report, debriefing. The desk watches what really happens to the fleet and never decides a battle.
 * A deputy leads in the own name and needs the own mandate, so nothing happens that the person could not have ordered anyway.
 */
object StaffDesk {
    private const val WORN = 75
    private const val SCARCE = 45
    /** Below this a system can use a delivery even without a shortage. */
    private const val POOR = 70

    // ---- people --------------------------------------------------------------------------------------------------

    /** Officers of the player with a mandate of their own over at least one of the player's fleets. */
    fun officers(w: WorldState): List<Person> { val above = ChatDesk.supervisors(w).map { it.id }.toSet()
        // The admiral over the player may command the same fleet, but takes no orders from a captain.
        return MandateDesk.deputies(w).filter { p -> p.id !in above && fleets(w).any { w.canCommand(p.id, it) } }
        .sortedWith(compareByDescending<Person> { p -> w.officialAssignments.any { it.companionId == p.id } }.thenBy { it.id.value }) }

    /** Everybody the staff page shows: officers, students and whoever was posted to the player's office. */
    fun staff(w: WorldState): List<Person> { val above = ChatDesk.supervisors(w).map { it.id }.toSet(); return (ServiceDesk.partners(w) + officers(w)).distinctBy { it.id }.filter { it.id !in above } }

    fun leaders(w: WorldState, fleet: Fleet): List<Person> = listOf(w.player) + officers(w).filter { w.canCommand(it.id, fleet) }

    data class Duty(val free: Boolean, val text: String)

    /** What the person is doing at the moment, read from the systems it belongs to. */
    fun duty(w: WorldState, person: EntityId): Duty {
        val p = w.peopleById[person] ?: return Duty(false, "Nicht mehr im Dienst")
        val task = w.staffTaskLed(person)
        val date = w.servicePlan.open.firstOrNull { it.personId == person && w.hour >= it.hour }
        val rest = w.staffTasks.filter { it.leaderId == person && it.followUp == StaffFollowUp.REST }.maxOfOrNull { it.endHour!! + StaffTask.REST }?.takeIf { it > w.hour }
        val journey = w.journeys.firstOrNull { it.personId == person }
        return when {
            person in w.captivity -> Duty(false, "In Gefangenschaft")
            task != null -> Duty(false, "${task.kind.label} · ${w.system(task.targetId).name}")
            date != null -> Duty(false, date.kind.label)
            journey != null -> Duty(false, "Auf Reise nach ${w.system(journey.legs.last()).name}")
            rest != null -> Duty(false, "Hat dienstfrei bis ${ChatDesk.moment(w, rest)}")
            p.condition.health < 50 -> Duty(false, "Nicht dienstfähig")
            p.condition.stress >= WORN -> Duty(false, "Überlastet, braucht Ruhe")
            w.standingOrders.any { it.deputyId == person && it.status == RoutineStatus.ACTIVE } -> Duty(true, "Verfügbar · führt eine Vollmacht")
            else -> Duty(true, "Verfügbar")
        }
    }

    // ---- planning ------------------------------------------------------------------------------------------------

    /** Fleets with warships that wait for the player's word. */
    fun fleets(w: WorldState): List<Fleet> = w.fleets.filter { w.attended(it) && w.warships(it.id).isNotEmpty() }

    fun targets(w: WorldState, fleet: Fleet, kind: StaffTaskKind): List<StarSystem> = w.systems.filter { s -> s.controllerId == fleet.factionId && s.id != fleet.systemId &&
        when (kind) {
            StaffTaskKind.GUARD -> threatened(w, s)
            StaffTaskKind.SUPPLY -> s.economy?.let { it.shortage || it.rebuild != null || it.infrastructure < POOR } == true
            StaffTaskKind.SUPPORT -> troops(w, s.id).any(::needy)
            else -> true
        } }

    /** Troops at a place that belong to the player's own mandate. Neither rank nor friendship opens others. */
    private fun troops(w: WorldState, place: EntityId) = w.groundFormations.filter { it.systemId == place && it.embarkedFleetId == null && it.totalElements > 0 && w.canCommandGround(w.playerId, it) && w.autonomous(it.organizationId) == null && w.activeGroundOpFor(it.id) == null }
    private fun needy(f: GroundFormation) = f.supply < 90 || f.readiness < 90 || f.wounded > 0
    /** The formation a task would help: the one in the worst state that its leader may command as well. */
    fun supported(w: WorldState, place: EntityId, leader: EntityId): GroundFormation? = troops(w, place).filter { needy(it) && w.canCommandGround(leader, it) }.minWithOrNull(compareBy({ it.supply + it.readiness }, { it.id.value }))

    /** Own systems the enemy blocks or could reach next. */
    private fun threatened(w: WorldState, s: StarSystem) = s.id in w.blockades || w.routesBySystem[s.id].orEmpty().any { r -> MilitaryRules.isHostileFaction(w, s.controllerId, w.system(if (r.from == s.id) r.to else r.from).controllerId) }

    data class Outlook(val voyage: Int, val total: Int, val fuel: Long, val supply: Resources, val risks: List<String>)

    fun outlook(w: WorldState, kind: StaffTaskKind, fleet: EntityId, target: EntityId, leader: EntityId, approach: StaffApproach): Outlook? {
        val plan = (MilitaryRules.issueMission(w, leader, fleet, kind.mission, target) as? Quote.Available)?.value ?: return null
        val ships = w.shipsByFleet[fleet].orEmpty()
        val supply = if (approach == StaffApproach.SWIFT) Resources(0, 0, 0) else ships.filter { it.stock < 90 }.mapNotNull { (NavalRules.service(w, Maintain(EntityId("cmd.preview"), leader, it.id, null)) as? Quote.Available)?.value?.cost }.fold(Resources(0, 0, 0), Resources::plus)
        val person = w.peopleById.getValue(leader)
        return Outlook(plan.hours, plan.hours * 2 + kind.hours + if (approach == StaffApproach.SUPPLIED) StaffTask.PREPARATION else 0, plan.fuel * 2, supply, buildList {
            val funds = w.accountForFaction(w.fleet(fleet).factionId)?.balance
            if (funds != null && !w.rules.unlimitedResources && !funds.covers(supply + kind.goods + Resources(0, 0, plan.fuel * 2))) add("Das Dienstkonto reicht nicht für Nachschub und Hin- und Rückflug.")
            if (WarDesk.hostiles(w, w.fleet(fleet).factionId, target).isNotEmpty()) add("Gegnerische Kriegsschiffe stehen bereits dort.")
            if (approach == StaffApproach.SWIFT && ships.any { it.stock < SCARCE }) add("Mindestens ein Schiff hat wenig Vorrat.")
            if (ships.any { it.condition < 60 }) add("Mindestens ein Schiff ist beschädigt.")
            if (person.condition.stress >= 55) add("${person.name} ist angespannt.")
            if (skill(person) < 45) add("${person.name} hat in dieser Aufgabe wenig Erfahrung.")
        })
    }

    /** A delivery is a matter of administration, everything else one of tactics. */
    private fun skill(p: Person, kind: StaffTaskKind) = if (kind == StaffTaskKind.SUPPLY) (p.skills[Skill.ADMINISTRATION] + p.skills[Skill.LEADERSHIP]) / 2 else skill(p)
    private fun skill(p: Person) = (p.skills[Skill.TACTICS] + p.skills[Skill.LEADERSHIP]) / 2

    /** Everything that stands against the task, or null. The form shows the same answer the order would get. */
    fun check(w: WorldState, order: StaffOrder.Assign): Rejection? {
        if (order.actor != w.playerId) return Rejection.AUTHORITY
        if (w.playerId in w.captivity) return Rejection.CAPTIVE
        val fleet = w.fleetsById[order.fleet] ?: return Rejection.INVALID
        if (!w.canCommand(w.playerId, fleet) || !w.attended(fleet)) return Rejection.AUTHORITY
        if (w.staffTasks.count { it.running } >= StaffTask.RUNNING) return Rejection.QUEUE_FULL
        if (bound(w, fleet.id)) return Rejection.COMMITTED
        if (targets(w, fleet, order.kind).none { it.id == order.target }) return Rejection.INVALID
        leader(w, fleet, order.leader)?.let { return it }
        if (order.kind == StaffTaskKind.SUPPORT && supported(w, order.target, order.leader) == null) return Rejection.AUTHORITY
        if (!w.rules.unlimitedResources && w.accountForFaction(fleet.factionId)?.balance?.covers(order.kind.goods) == false) return Rejection.INSUFFICIENT_RESOURCES
        return (MilitaryRules.issueMission(w, order.leader, fleet.id, order.kind.mission, order.target) as? Quote.Blocked)?.reason
    }

    /** Ships serve one order at a time. */
    private fun bound(w: WorldState, fleet: EntityId) = w.staffTaskOf(fleet) != null || w.operationOf(fleet) != null || w.scheduledHoloMissions.any { it.fleetId == fleet } ||
        w.standingOrders.any { it.status == RoutineStatus.ACTIVE && (it.fleetId == fleet || fleet in it.scope?.fleets.orEmpty()) } || w.service.active?.takeUnless { it.phase.terminal }?.fleet == fleet

    private fun leader(w: WorldState, fleet: Fleet, person: EntityId): Rejection? {
        if (person == w.playerId) return null
        if (officers(w).none { it.id == person } || !w.canCommand(person, fleet)) return Rejection.QUALIFICATIONS
        if (!duty(w, person).free) return Rejection.COOLDOWN
        // Agreed duty with the player goes first. It can be moved or cancelled.
        if (w.servicePlan.open.any { it.personId == person }) return Rejection.ALREADY_EXISTS
        val p = w.peopleById.getValue(person)
        return if (p.aboard == fleet.id || fleet.voyage == null && p.locationId == fleet.systemId) null else Rejection.NOT_PRESENT
    }

    // ---- an officer's own idea -----------------------------------------------------------------------------------

    data class Suggestion(val order: StaffOrder.Assign, val outlook: Outlook, val security: Int)

    /**
     * What a free officer would do with the own fleet: a threatened system first, otherwise the least secure one that can be reached in a few days.
     * Nothing is suggested without a reason in the world, and nothing the order itself would refuse.
     */
    fun suggest(w: WorldState, officer: Person): Suggestion? {
        if (officers(w).none { it.id == officer.id } || !duty(w, officer.id).free || officer.condition.stress >= 55 || w.staffTasks.count { it.running } >= StaffTask.RUNNING - 1) return null
        val fleet = fleets(w).filter { w.canCommand(officer.id, it) && it.voyage == null && !w.inBattle(it) && !bound(w, it.id) }
            .maxWithOrNull(compareBy<Fleet> { f -> w.shipsByFleet[f.id].orEmpty().any { it.commanderId == officer.id } }.thenByDescending { it.id.value }) ?: return null
        val ships = w.shipsByFleet[fleet.id].orEmpty()
        if (hull(ships) < 60) return null
        val approach = if (ships.any { it.stock < 60 }) StaffApproach.SUPPLIED else StaffApproach.SWIFT
        val visited = w.staffTasks.filter { w.hour - it.startHour < 10 * 24 }.map { it.targetId }.toSet()
        fun best(kind: StaffTaskKind, limit: Int) = targets(w, fleet, kind).filter { it.id !in visited && (it.economy?.security ?: 100) < limit }.sortedWith(compareBy({ it.economy?.security ?: 100 }, { it.id.value })).take(6).firstNotNullOfOrNull { s ->
            val order = StaffOrder.Assign(EntityId("cmd.preview"), w.playerId, kind, fleet.id, s.id, officer.id, approach)
            if (check(w, order) != null) return@firstNotNullOfOrNull null
            val view = outlook(w, kind, fleet.id, s.id, officer.id, approach)?.takeIf { it.total <= 9 * 24 } ?: return@firstNotNullOfOrNull null
            val funds = w.accountForFaction(fleet.factionId)?.balance
            if (funds != null && !w.rules.unlimitedResources && !funds.covers(view.supply + Resources(0, 0, view.fuel))) null else Suggestion(order, view, s.economy?.security ?: 100)
        }
        // Careful people escort, bold ones stand where it may become serious.
        return (if (officer.personality.risk >= 45) best(StaffTaskKind.GUARD, 60) else null) ?: best(if (officer.personality.empathy >= 65) StaffTaskKind.ESCORT else StaffTaskKind.PATROL, 70)
    }

    // ---- orders --------------------------------------------------------------------------------------------------

    internal fun handle(w: WorldState, order: StaffOrder): OrderResult {
        fun no(reason: Rejection) = OrderResult.Refused(reason)
        if (order.actor != w.playerId) return no(Rejection.AUTHORITY)
        fun task(id: EntityId) = w.staffTasks.firstOrNull { it.id == id }
        return when (order) {
            is StaffOrder.Assign -> {
                check(w, order)?.let { return no(it) }
                val fleet = w.fleet(order.fleet)
                val ships = w.shipsByFleet.getValue(fleet.id)
                val task = StaffTask(EntityId("stafftask.run.${w.nextId}"), order.kind, fleet.id, order.leader, order.target, fleet.systemId, order.approach, w.hour,
                    StaffBaseline(ships.map { it.id }.toSet(), hull(ships), stock(ships)), log = listOf(StaffNote(w.hour, "Auftrag erteilt: ${order.kind.label}, ${w.system(order.target).name}. ${order.approach.label}.")))
                var next = w.copy(nextId = w.nextId + 1, staffTasks = trimmed(w.staffTasks) + task).lead(order.leader, fleet.id)
                    .recordEvent(EventKind.DELEGATION, order.id, "Stabsauftrag", "${w.peopleById.getValue(order.leader).name} führt ${fleet.name}: ${order.kind.label}, ${w.system(order.target).name}",
                        setOf(w.playerId, order.leader), setOfNotNull(fleet.organizationId), order.target)
                next = if (order.approach == StaffApproach.SUPPLIED) prepare(next, task) else depart(next, task)
                // An order that cannot even begin is refused as a whole.
                next.task(task.id)?.takeIf { it.outcome != null }?.let { return no(Rejection.NO_ROUTE) }
                OrderResult.Applied(next)
            }
            is StaffOrder.Answer -> {
                val old = task(order.task)?.takeIf { it.running && it.question?.answers?.contains(order.answer) == true } ?: return no(Rejection.INVALID)
                val clear = old.copy(question = null, settled = old.settled + old.question!!).noted(w, "Entscheidung: ${order.answer.label}.")
                OrderResult.Applied(when (order.answer) {
                    StaffAnswer.WITHDRAW -> recall(w, clear, "Auf Befehl abgezogen")
                    StaffAnswer.RESUPPLY -> prepare(w, clear)
                    StaffAnswer.GO_ON -> if (clear.phase == StaffPhase.PREPARING) depart(w, clear) else w.put(clear)
                    StaffAnswer.SHORT -> w.put(clear.copy(untilHour = w.hour + clear.kind.hours))
                    StaffAnswer.THOROUGH -> w.put(clear.copy(untilHour = w.hour + clear.kind.hours * 3 / 2, thorough = true))
                })
            }
            is StaffOrder.HandOver -> {
                val old = task(order.task)?.takeIf { it.running && it.leaderId != order.leader } ?: return no(Rejection.INVALID)
                val fleet = w.fleetsById[old.fleetId] ?: return no(Rejection.INVALID)
                leader(w, fleet, order.leader)?.let { return no(it) }
                OrderResult.Applied(w.put(old.copy(leaderId = order.leader).noted(w, "${w.peopleById.getValue(order.leader).name} übernimmt die Führung.")).lead(order.leader, fleet.id))
            }
            is StaffOrder.Abort -> {
                val old = task(order.task)?.takeIf { it.running && it.outcome == null } ?: return no(Rejection.INVALID)
                if (w.fleetsById[old.fleetId]?.let { w.inBattle(it) } == true) return no(Rejection.IN_BATTLE)
                OrderResult.Applied(recall(w, old.copy(question = null), "Auf Befehl abgebrochen"))
            }
            is StaffOrder.Debrief -> {
                val old = task(order.task)?.takeIf { it.phase == StaffPhase.DEBRIEF } ?: return no(Rejection.INVALID)
                if (old.leaderId == w.playerId) return no(Rejection.INVALID)
                val after = when (order.followUp) {
                    StaffFollowUp.PRAISE -> w.bond(old.leaderId, 4, 2, 1).condition(old.leaderId, morale = 5)
                    StaffFollowUp.CRITIQUE -> w.bond(old.leaderId, 1, 0, 4).condition(old.leaderId, morale = -2, experience = 4)
                    StaffFollowUp.REST -> w.bond(old.leaderId, 2, 2, 0).condition(old.leaderId, morale = 3, stress = -25)
                }
                OrderResult.Applied(after.put(old.copy(phase = StaffPhase.CLOSED, phaseHour = w.hour, followUp = order.followUp, endHour = w.hour).noted(w, "${order.followUp.label}.")))
            }
        }
    }

    /** A report the player led in person has nobody to talk to and is simply filed. */
    fun mayDebrief(w: WorldState, task: StaffTask) = task.phase == StaffPhase.DEBRIEF && task.leaderId != w.playerId && task.leaderId in w.peopleById

    private fun trimmed(all: List<StaffTask>): List<StaffTask> { val gone = all.filter { !it.open }.dropLast(StaffTask.KEPT - 1).toSet(); return all.filterNot { it in gone } }

    // ---- small tools ---------------------------------------------------------------------------------------------

    private fun WorldState.task(id: EntityId) = staffTasks.firstOrNull { it.id == id }
    private fun WorldState.put(task: StaffTask) = copy(staffTasks = staffTasks.map { if (it.id == task.id) task else it })
    private fun StaffTask.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text)).takeLast(StaffTask.LOG))
    private fun hull(ships: List<Ship>) = if (ships.isEmpty()) 0 else ships.sumOf { it.condition } / ships.size
    private fun stock(ships: List<Ship>) = if (ships.isEmpty()) 0 else ships.sumOf { it.stock } / ships.size

    /** An officer leads from the bridge. The player may lead from anywhere and only boards by an own order. */
    private fun WorldState.lead(person: EntityId, fleet: EntityId) = if (person == playerId) this else copy(people = people.map { if (it.id == person && it.locationId == fleet(fleet).systemId) it.copy(aboard = fleet) else it })

    private fun WorldState.bond(person: EntityId, trust: Int, sympathy: Int, respect: Int) = copy(relationships = relationships.map { r ->
        if (setOf(r.from, r.to) != setOf(playerId, person)) r else r.copy(trust = (r.trust + trust).coerceIn(0, 100), sympathy = (r.sympathy + sympathy).coerceIn(0, 100), respect = (r.respect + respect).coerceIn(0, 100), lastInteractionHour = hour) })

    private fun WorldState.condition(person: EntityId, morale: Int = 0, stress: Int = 0, experience: Int = 0) = copy(people = people.map { p -> if (p.id != person) p else p.copy(condition = p.condition.let {
        it.copy(morale = (it.morale + morale).coerceIn(0, 100), stress = (it.stress + stress).coerceIn(0, 100), experience = (it.experience + experience).coerceIn(0, 10_000)) }) })

    /** Runs one ordinary order for the task and books what it has really cost. Null if it was refused. */
    private fun run(w: WorldState, task: StaffTask, make: (EntityId) -> Order): Pair<WorldState, StaffTask>? {
        val side = w.fleet(task.fleetId).factionId
        val result = Simulation.dispatch(w, make(EntityId("cmd.staff-${task.id.value.substringAfterLast('.')}-${w.nextId}"))) as? OrderResult.Applied ?: return null
        val funds = w.accountForFaction(side)?.balance; val left = result.world.accountForFaction(side)?.balance
        val cost = if (funds == null || left == null) Resources(0, 0, 0) else Resources((funds.credits - left.credits).coerceAtLeast(0), (funds.alloy - left.alloy).coerceAtLeast(0), (funds.fuel - left.fuel).coerceAtLeast(0))
        val next = task.copy(spent = task.spent + cost)
        // Steps belong to the task. They are no entries of their own in the list of commands.
        return result.world.copy(acceptedCommands = w.acceptedCommands).put(next) to next
    }

    // ---- the way of a task ---------------------------------------------------------------------------------------

    private fun prepare(start: WorldState, first: StaffTask): WorldState {
        var w = start; var task = first; var served = 0
        // The way there and back comes first. Full holds are of no use to a fleet that cannot leave.
        val flight = ((MilitaryRules.issueMission(w, task.leaderId, task.fleetId, task.kind.mission, task.targetId) as? Quote.Available)?.value?.fuel ?: 0) * 2
        val side = w.fleet(task.fleetId).factionId
        for (ship in w.shipsByFleet[task.fleetId].orEmpty().filter { it.stock < 90 }.sortedBy { it.stock }) {
            val (next, booked) = run(w, task) { id -> Maintain(id, task.leaderId, ship.id, null) } ?: continue
            if (!w.rules.unlimitedResources && (next.accountForFaction(side)?.balance?.fuel ?: 0) < flight) break
            w = next; task = booked; served++
        }
        val short = w.shipsByFleet[task.fleetId].orEmpty().count { it.stock < 90 }
        val text = when { served == 0 && short == 0 -> "Die Schiffe sind bereits versorgt."; short == 0 -> "$served ${if (served == 1) "Schiff" else "Schiffe"} versorgt."; else -> "Nachschub reicht nicht für alle: $short ${if (short == 1) "Schiff bleibt" else "Schiffe bleiben"} knapp." }
        return w.put(task.copy(phase = StaffPhase.PREPARING, untilHour = w.hour + StaffTask.PREPARATION).noted(w, text))
    }

    private fun depart(w: WorldState, task: StaffTask): WorldState {
        val fleet = w.fleet(task.fleetId)
        val leader = w.peopleById.getValue(task.leaderId)
        // A careful officer asks before leaving with half empty holds. The player has seen the warning in the form.
        if (task.leaderId != w.playerId && StaffQuestion.LOW_STOCK !in task.settled && w.shipsByFleet[fleet.id].orEmpty().any { it.stock < SCARCE } && leader.personality.risk < 70) return ask(w, task.copy(untilHour = null), StaffQuestion.LOW_STOCK)
        val (next, sent) = run(w, task) { id -> MilitaryOrder.IssueMission(id, task.leaderId, fleet.id, task.kind.mission, task.targetId) }
            ?: return end(w, task.copy(untilHour = null), StaffOutcome.FAILED, "Der Verband konnte nicht aufbrechen")
        val loaded = load(next, sent) ?: return end(w, task.copy(untilHour = null), StaffOutcome.FAILED, "Das Dienstkonto deckt die Ladung nicht mehr")
        return loaded.first.put(loaded.second.copy(phase = StaffPhase.EN_ROUTE, phaseHour = w.hour, untilHour = null).noted(w, "Aufbruch nach ${w.system(task.targetId).name}, Ankunft ${next.fleet(fleet.id).voyage?.arrivalHour?.let { ChatDesk.moment(w, it) } ?: "sofort"}."))
    }

    /** Takes the goods on board and pays for them once. Null when the money is gone in the meantime. */
    private fun load(w: WorldState, task: StaffTask): Pair<WorldState, StaffTask>? {
        val goods = task.kind.goods
        if (goods == Resources(0, 0, 0) || w.rules.unlimitedResources) return w to task
        val side = w.fleet(task.fleetId).factionId; val account = w.accountForFaction(side) ?: return null
        if (!account.balance.covers(goods)) return null
        val cost = Resources(-goods.credits, -goods.alloy, -goods.fuel)
        val paid = if (account.id == w.account.id) w.booked(cost, LedgerReason.RESUPPLY, task.id) else w.copy(accounts = w.accounts.map { if (it.id == account.id) it.copy(balance = it.balance + cost) else it })
        return paid to task.copy(spent = task.spent + goods).noted(w, "Ladung an Bord: ${goods.credits} Credits Warenwert, ${goods.alloy} Legierung" + (if (goods.fuel > 0) ", ${goods.fuel} Treibstoff" else "") + ".")
    }

    /** What a delivery or a day with the troops has changed, next to the security every task may bring. */
    private fun deliver(w: WorldState, task: StaffTask, outcome: StaffOutcome): Pair<WorldState, String?> {
        val name = w.system(task.targetId).name
        if (outcome == StaffOutcome.FAILED) return w to null
        val full = outcome == StaffOutcome.SUCCESS
        if (task.kind == StaffTaskKind.SUPPLY) {
            val old = w.system(task.targetId).economy ?: return w to null
            val part = if (full) 1 else 2
            val goods = Resources(task.kind.goods.credits / part, task.kind.goods.alloy / part, task.kind.goods.fuel / part)
            val now = old.copy(stock = old.stock + goods, infrastructure = (old.infrastructure + 4 / part).coerceAtMost(100), shortage = old.shortage && !(old.stock + goods).covers(old.demand))
            return w.copy(systems = w.systems.map { if (it.id == task.targetId) it.copy(economy = now) else it }) to
                (if (full) "Lieferung in $name verteilt" else "Nur ein Teil der Lieferung kam in $name an") + ", Infrastruktur ${old.infrastructure} → ${now.infrastructure} %" + if (old.shortage) (if (now.shortage) ", der Engpass bleibt" else ", Engpass behoben") else ""
        }
        if (task.kind == StaffTaskKind.SUPPORT) {
            val unit = supported(w, task.targetId, task.leaderId) ?: return w to "In $name brauchte kein unterstellter Verband mehr Hilfe"
            val now = unit.copy(supply = (unit.supply + if (full) 30 else 15).coerceAtMost(100), readiness = (unit.readiness + if (full) 8 else 4).coerceAtMost(100), morale = (unit.morale + if (full) 4 else 1).coerceAtMost(100), wounded = if (full) unit.wounded / 2 else unit.wounded * 3 / 4)
            return w.copy(groundFormations = w.groundFormations.map { if (it.id == unit.id) now else it }) to "${unit.name}: Bereitschaft ${unit.readiness} → ${now.readiness} %, Versorgung ${unit.supply} → ${now.supply} %"
        }
        return w to null
    }

    private fun ask(w: WorldState, task: StaffTask, question: StaffQuestion): WorldState {
        val next = w.put(task.copy(question = question).noted(w, question.text))
        return if (task.leaderId == w.playerId) next else ChatDesk.reported(next, task.leaderId, "${task.kind.label} ${w.system(task.targetId).name}: ${question.text}", task.id)
    }

    /** The fleet turns around as soon as it can. A voyage in hyperspace ends first. */
    private fun recall(w: WorldState, task: StaffTask, cause: String): WorldState {
        val stopped = task.copy(outcome = StaffOutcome.ABORTED, cause = cause, untilHour = null)
        return if (task.phase == StaffPhase.EN_ROUTE && w.fleetsById[task.fleetId]?.voyage != null) w.put(stopped.noted(w, "$cause. Der Verband kehrt nach der Ankunft um.")) else home(w, stopped.noted(w, "$cause."))
    }

    private fun home(start: WorldState, first: StaffTask): WorldState {
        var w = start; var task = first
        w.missions.firstOrNull { it.fleetId == task.fleetId && it.status == MissionStatus.ACTIVE }?.let { m -> w = w.copy(missions = w.missions.map { if (it.id != m.id) it else it.copy(status = if (task.outcome == null || task.outcome == StaffOutcome.SUCCESS || task.outcome == StaffOutcome.PARTIAL) MissionStatus.COMPLETED else MissionStatus.CANCELLED) }) }
        val fleet = w.fleetsById[task.fleetId]
        if (fleet == null || fleet.voyage != null || fleet.systemId == task.homeId) return debrief(w, task)
        val sent = run(w.put(task), task) { id -> Order.Move(id, task.leaderId, fleet.id, task.homeId) }
        if (sent == null) return debrief(w, task.noted(w, "Der Rückflug nach ${w.system(task.homeId).name} ist im Moment nicht möglich. Der Verband bleibt vor Ort."))
        w = sent.first; task = sent.second
        return w.put(task.copy(phase = StaffPhase.RETURNING, phaseHour = w.hour).noted(w, "Rückflug nach ${w.system(task.homeId).name}."))
    }

    /** Ends the task where it stands, without a way home. */
    private fun end(w: WorldState, task: StaffTask, outcome: StaffOutcome, cause: String) = debrief(w, task.copy(outcome = outcome, cause = cause).noted(w, "$cause."))

    private fun debrief(w: WorldState, task: StaffTask): WorldState {
        val ships = w.shipsByFleet[task.fleetId].orEmpty().filter { it.id in task.before.ships }
        val outcome = task.outcome ?: StaffOutcome.SUCCESS
        val leader = w.peopleById[task.leaderId]
        val lost = task.before.ships.count { id -> w.ships.none { it.id == id } }
        val report = StaffReport(outcome, task.cause.ifBlank { "Der Auftrag ist erfüllt" }, (w.hour - task.startHour).toInt(), task.before.ships.size, lost, task.before.hull, hull(ships), task.before.stock, stock(ships), task.spent, task.security)
        val told = report.copy(comment = comment(w, leader, report))
        val self = task.leaderId == w.playerId
        // A report of the own command needs no talk. It is filed at once and only shown.
        val done = task.copy(phase = if (self) StaffPhase.CLOSED else StaffPhase.DEBRIEF, phaseHour = w.hour, question = null, untilHour = null, report = told, outcome = outcome, endHour = if (self) w.hour else null).noted(w, "${outcome.label}: ${report.cause}.")
        val gain = when (outcome) { StaffOutcome.SUCCESS -> 8; StaffOutcome.PARTIAL -> 4; StaffOutcome.FAILED -> 2; StaffOutcome.ABORTED -> 0 }
        var next = w.put(done)
        if (leader != null) next = next.condition(leader.id, morale = when (outcome) { StaffOutcome.SUCCESS -> 2; StaffOutcome.FAILED -> -4; else -> 0 }, stress = if (outcome == StaffOutcome.ABORTED) 2 else 6, experience = gain)
            .let { base -> base.copy(people = base.people.map { if (it.id != leader.id || self) it else it.remembering(CharacterMemory(w.hour, w.playerId, EventKind.READINESS, when (outcome) { StaffOutcome.SUCCESS -> 6; StaffOutcome.FAILED -> -4; else -> 1 }, task.targetId, "${task.kind.label} ${w.system(task.targetId).name}: ${outcome.label}")) }) }
        next = next.recordEvent(EventKind.READINESS, task.id, "Stabsauftrag", "${task.kind.label} ${w.system(task.targetId).name}: ${outcome.label}. ${report.cause}", setOfNotNull(w.playerId, leader?.id), setOfNotNull(w.fleetsById[task.fleetId]?.organizationId), task.targetId)
        return if (self || leader == null || leader.id in w.captivity) next else ChatDesk.reported(next, leader.id, "${task.kind.label} ${w.system(task.targetId).name}, ${outcome.label.lowercase()}. ${told.comment}", task.id)
    }

    /** The leader's own words, built from the figures of the report and from character. */
    private fun comment(w: WorldState, leader: Person?, r: StaffReport): String {
        if (leader == null || leader.id == w.playerId) return ""
        val facts = when {
            r.shipsLost > 0 -> "Wir haben ${r.shipsLost} ${if (r.shipsLost == 1) "Schiff" else "Schiffe"} verloren."
            r.hullAfter <= r.hullBefore - 5 -> "Die Hüllen sind von ${r.hullBefore} auf ${r.hullAfter} % gefallen."
            r.stockAfter < SCARCE -> "Unsere Vorräte liegen nur noch bei ${r.stockAfter} %."
            else -> "Alle Schiffe sind einsatzfähig."
        }
        val view = when (r.outcome) {
            StaffOutcome.SUCCESS -> if (leader.personality.ambition >= 60) "Geben Sie mir gern den nächsten Auftrag." else "Die Besatzungen haben gute Arbeit geleistet."
            StaffOutcome.PARTIAL -> if (leader.personality.integrity >= 60) "Ein Teil davon geht auf meine Einteilung." else "Mehr war in der Zeit nicht zu machen."
            StaffOutcome.FAILED -> if (leader.personality.integrity >= 50) "Ich übernehme die Verantwortung." else "Die Lage war anders als angekündigt."
            StaffOutcome.ABORTED -> "Wir sind wie befohlen umgekehrt."
        }
        return "$facts $view"
    }

    // ---- time passes ---------------------------------------------------------------------------------------------

    internal fun next(w: WorldState): Long? = w.staffTasks.asSequence().filter { it.open }.mapNotNull { if (it.phase == StaffPhase.DEBRIEF) it.phaseHour + StaffTask.FILED else it.untilHour }.filter { it > w.hour }.minOrNull()

    /** True in the second value when the player has to know or decide something now. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        if (start.staffTasks.none { it.open }) return start to false
        var w = start; var stop = false
        for (id in start.staffTasks.filter { it.open }.map { it.id }) {
            val before = w.task(id) ?: continue
            w = step(w, before)
            val now = w.task(id) ?: continue
            if (now.question != null && before.question == null || before.running && !now.running) stop = true
        }
        return w to stop
    }

    private fun step(w: WorldState, task: StaffTask): WorldState {
        if (task.phase == StaffPhase.DEBRIEF) return if (w.hour >= task.phaseHour + StaffTask.FILED) w.put(task.copy(phase = StaffPhase.CLOSED, phaseHour = w.hour, endHour = w.hour).noted(w, "Ohne Nachbesprechung abgelegt.")) else w
        val fleet = w.fleetsById[task.fleetId]?.takeIf { w.shipsByFleet[it.id].orEmpty().isNotEmpty() } ?: return end(w, task, StaffOutcome.FAILED, "Der Verband besteht nicht mehr")
        // Who falls out is replaced by the player at once. Nobody's fleet drifts without an order.
        if (task.leaderId != w.playerId && (task.leaderId !in w.peopleById || task.leaderId in w.captivity || !w.canCommand(task.leaderId, fleet)))
            return if (w.canCommand(w.playerId, fleet)) w.put(task.copy(leaderId = w.playerId).noted(w, "Die Führung ist ausgefallen. Du übernimmst.")) else end(w, task, StaffOutcome.FAILED, "Niemand führt den Verband mehr")
        if (w.inBattle(fleet) || task.question != null) return w
        return when (task.phase) {
            StaffPhase.PREPARING -> if (w.hour >= (task.untilHour ?: w.hour)) depart(w, task) else w
            StaffPhase.EN_ROUTE -> when {
                fleet.voyage != null -> w
                fleet.systemId != task.targetId -> home(w, task.copy(outcome = task.outcome ?: StaffOutcome.FAILED, cause = task.cause.ifBlank { "Der Verband hat ${w.system(task.targetId).name} nicht erreicht" }))
                task.outcome != null -> home(w, task)
                else -> arrive(w, task, fleet)
            }
            StaffPhase.ON_STATION -> when {
                fleet.voyage != null || fleet.systemId != task.targetId -> end(w, task, StaffOutcome.ABORTED, "Der Verband hat andere Befehle erhalten")
                StaffQuestion.ENEMY !in task.settled && WarDesk.hostiles(w, fleet.factionId, fleet.systemId).isNotEmpty() -> ask(w, task, StaffQuestion.ENEMY)
                w.hour >= (task.untilHour ?: Long.MAX_VALUE) -> finish(w, task)
                else -> w
            }
            StaffPhase.RETURNING -> if (fleet.voyage == null) debrief(w, if (fleet.systemId == task.homeId) task else task.noted(w, "Der Verband steht jetzt bei ${w.system(fleet.systemId).name}.")) else w
            else -> w
        }
    }

    private fun arrive(w: WorldState, task: StaffTask, fleet: Fleet): WorldState {
        val ships = w.shipsByFleet[fleet.id].orEmpty()
        val place = w.system(task.targetId)
        val there = task.copy(phase = StaffPhase.ON_STATION, phaseHour = w.hour).noted(w, "Ankunft bei ${place.name}. Vorrat ${stock(ships)} %, Sicherheit im System ${place.economy?.security ?: 0} %.")
        if (task.leaderId == w.playerId) return ask(w, there, StaffQuestion.PACE)
        // Officers decide themselves how thorough they are, by character and by the state of their ships.
        val p = w.peopleById.getValue(task.leaderId)
        val thorough = p.personality.integrity >= 60 && stock(ships) >= 60 && p.condition.stress < 50
        val hours = if (thorough) task.kind.hours * 3 / 2 else task.kind.hours
        val text = "Zwischenmeldung: ${fleet.name} steht bei ${place.name}. Vorrat ${stock(ships)} %, Hülle ${hull(ships)} %. ${if (thorough) "Ich nehme mir etwas mehr Zeit" else "Wir arbeiten nach Plan"}, Abschluss ${ChatDesk.moment(w, w.hour + hours)}."
        return ChatDesk.reported(w.put(there.copy(untilHour = w.hour + hours, thorough = thorough).noted(w, "Zwischenmeldung gesendet.")), p.id, text, task.id)
    }

    /** Skill, condition of ships and people, and the form of the day. The same campaign always gives the same result. */
    private fun finish(w: WorldState, task: StaffTask): WorldState {
        val p = w.peopleById.getValue(task.leaderId)
        val ships = w.shipsByFleet[task.fleetId].orEmpty()
        val luck = Random(w.seed xor task.id.value.hashCode() * 104_729L xor task.startHour).nextInt(-12, 13)
        val score = skill(p, task.kind) + p.condition.experience.coerceAtMost(80) / 8 + (p.condition.morale - 60) / 5 - p.condition.stress / 4 + (hull(ships) + stock(ships) - 150) / 5 + (if (task.thorough) 8 else 0) + luck
        val outcome = when { score >= 42 -> StaffOutcome.SUCCESS; score >= 26 -> StaffOutcome.PARTIAL; else -> StaffOutcome.FAILED }
        val gain = when (outcome) { StaffOutcome.SUCCESS -> task.kind.security; StaffOutcome.PARTIAL -> task.kind.security / 2; else -> 0 }
        val old = w.system(task.targetId).economy
        val now = old?.let { (it.security + gain).coerceAtMost(100) }
        val better = if (old == null || now == old.security) w else w.copy(systems = w.systems.map { if (it.id == task.targetId) it.copy(economy = old.copy(security = now!!)) else it })
        val name = w.system(task.targetId).name
        var delivered = better
        val cause = when (outcome) {
            StaffOutcome.SUCCESS -> if (old != null && now != old.security) "Sicherheit bei $name ${old.security} → $now %" else "$name ist und bleibt sicher"
            StaffOutcome.PARTIAL -> "Ein Teil des Raums um $name blieb unbeobachtet"
            else -> if (stock(ships) < SCARCE) "Mangel an Bord zwang zum Abbruch bei $name" else "Die Einteilung bei $name ging nicht auf"
        }.let { usual -> deliver(better, task, outcome).let { (changed, text) -> delivered = changed; text ?: usual } }
        return home(delivered, task.copy(outcome = outcome, cause = cause, security = (now ?: 0) - (old?.security ?: 0), untilHour = null).noted(w, "$cause."))
    }
}
