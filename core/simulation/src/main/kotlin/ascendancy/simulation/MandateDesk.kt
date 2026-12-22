package ascendancy.simulation

import ascendancy.model.*

/**
 * A deputy takes routine work off the player: several tasks, chosen units, a budget, a reserve and a limit for risk. Every action is an
 * ordinary order in the deputy's own name and fails if the deputy has no right to it. No promotion, no foreign account, no unit given away.
 */
object MandateDesk {
    const val ACTIONS = 4
    const val ACTIVE = 6
    val limits = listOf(Resources(3_000, 80, 250), Resources(10_000, 240, 700), Resources(25_000, 600, 1_600))
    val reserves = listOf(Resources(0, 0, 0), Resources(1_000, 20, 60), Resources(4_000, 80, 200))
    private const val DAY = GalacticCalendar.DAY

    /** People who may do at least something with units the player commands as well. */
    fun deputies(w: WorldState): List<Person> {
        val duties = w.responsibilities(w.playerId)
        val fleets = duties.flatMap { it.fleets }; val troops = duties.flatMap { it.formations }; val yards = duties.flatMap { it.yards }
        return w.people.filter { p -> p.id != w.playerId && p.factionId == w.player.factionId && p.important && p.id !in w.captivity && p.id !in w.unmet && GalacticCalendar.age(p, w.hour) >= 18 &&
            (fleets.any { w.canCommand(p.id, it) } || troops.any { w.canCommandGround(p.id, it) } || yards.any { w.canCommission(p.id, it) }) }
    }

    /** Every unit both the player and the deputy may give orders to. */
    fun reach(w: WorldState, actor: EntityId, deputy: EntityId): RoutineScope = RoutineScope(RoutineKind.entries.toSet(),
        w.fleets.filter { w.canCommand(actor, it) && w.canCommand(deputy, it) && !w.shipsByFleet[it.id].isNullOrEmpty() }.map { it.id }.toSet(),
        w.groundFormations.filter { !it.garrison && w.canCommandGround(actor, it) && w.canCommandGround(deputy, it) }.map { it.id }.toSet(),
        w.shipyards.filter { w.canCommission(actor, it) && w.canCommission(deputy, it) }.map { it.id }.toSet(),
        w.facilities.filter { w.canTrainAt(actor, it) && w.canTrainAt(deputy, it) }.map { it.id }.toSet())

    fun check(w: WorldState, order: SocietyOrder.Entrust): Rejection? {
        val s = order.scope
        if (order.deputy == order.actor || order.deputy !in w.peopleById || order.limit !in limits || s.reserve !in reserves || order.days !in 1..60 || s.kinds.isEmpty()) return Rejection.INVALID
        if (order.deputy in w.captivity) return Rejection.CAPTIVE
        if (w.standingOrders.count { it.scope != null && it.status == RoutineStatus.ACTIVE } >= ACTIVE) return Rejection.QUEUE_FULL
        if (s.fleets.isEmpty() && s.formations.isEmpty() && s.yards.isEmpty() && s.schools.isEmpty()) return Rejection.INVALID
        val mine = reach(w, order.actor, order.actor)
        if (!mine.fleets.containsAll(s.fleets) || !mine.formations.containsAll(s.formations) || !mine.yards.containsAll(s.yards) || !mine.schools.containsAll(s.schools)) return Rejection.AUTHORITY
        val theirs = reach(w, order.actor, order.deputy)
        if (!theirs.fleets.containsAll(s.fleets) || !theirs.formations.containsAll(s.formations) || !theirs.yards.containsAll(s.yards) || !theirs.schools.containsAll(s.schools)) return Rejection.QUALIFICATIONS
        val taken = w.standingOrders.filter { it.status == RoutineStatus.ACTIVE }.flatMap { it.scope?.fleets.orEmpty() }.toSet()
        return if (s.fleets.any { it in taken }) Rejection.ALREADY_EXISTS else null
    }

    internal fun entrust(w: WorldState, order: SocietyOrder.Entrust): OrderResult {
        check(w, order)?.let { return OrderResult.Refused(it) }
        val clean = RoutineScope(order.scope.kinds, order.scope.fleets, order.scope.formations, order.scope.yards, order.scope.schools, order.scope.regions, order.scope.reserve, order.scope.risk,
            homes = order.scope.fleets.associateWith { w.fleet(it).systemId }, strength = order.scope.fleets.sumOf { w.warships(it).size })
        val job = StandingOrder(EntityId("routine.run.${w.nextId}"), order.actor, order.deputy, order.scope.fleets.minByOrNull { it.value } ?: order.actor, order.scope.kinds.minBy { it.ordinal }, order.limit,
            startHour = w.hour, endsHour = w.hour + order.days * DAY, report = "Beginnt mit der nächsten Tagesbesprechung.", scope = clean)
        val closed = w.standingOrders.filter { it.status != RoutineStatus.ACTIVE }.takeLast(15)
        return OrderResult.Applied(w.copy(nextId = w.nextId + 1, standingOrders = closed + w.standingOrders.filter { it.status == RoutineStatus.ACTIVE } + job)
            .recordEvent(EventKind.DELEGATION, order.id, "Vollmacht", "${w.peopleById.getValue(order.deputy).name} übernimmt: ${order.scope.kinds.joinToString { it.label }}", setOf(order.actor, order.deputy)))
    }

    internal fun instruct(w: WorldState, order: SocietyOrder.Instruct): OrderResult {
        val job = w.standingOrders.find { it.id == order.routine && it.status == RoutineStatus.ACTIVE && it.grantorId == order.actor } ?: return OrderResult.Refused(Rejection.INVALID)
        var scope = job.scope ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.deputy != null) {
            val test = SocietyOrder.Entrust(order.id, order.actor, order.deputy, scope, job.limit, 1)
            check(w.copy(standingOrders = w.standingOrders - job), test)?.let { return OrderResult.Refused(it) }
        }
        scope = scope.copy(paused = order.paused ?: scope.paused, question = null, known = scope.known + threats(w, scope).map { it.first })
        return OrderResult.Applied(w.put(job.copy(deputyId = order.deputy ?: job.deputyId, scope = scope.noted(w, if (order.deputy != null) "Vertretung gewechselt" else if (scope.paused) "Angehalten" else "Fortgesetzt"))))
    }

    private fun WorldState.put(job: StandingOrder) = copy(standingOrders = standingOrders.map { if (it.id == job.id) job else it })
    private fun RoutineScope.noted(w: WorldState, text: String) = copy(log = (log + "${GalacticCalendar.date(w.hour).let { "${it.day}.${it.month}." }} $text").takeLast(12))

    private fun allowed(w: WorldState, s: RoutineScope, system: StarSystem) = s.regions.isEmpty() || system.region in s.regions

    /** Own systems inside the limits where the enemy stands, and how strong. */
    private fun threats(w: WorldState, s: RoutineScope): List<Pair<EntityId, Int>> {
        val side = w.player.factionId
        val places = (s.fleets.mapNotNull { w.fleetsById[it]?.systemId } + s.formations.mapNotNull { w.formationsById[it]?.systemId } + if (RoutineKind.REINFORCE in s.kinds) w.systems.filter { it.controllerId == side && it.id in w.blockades && allowed(w, s, it) }.map { it.id } else emptyList()).distinct()
        return places.mapNotNull { id -> WarDesk.hostiles(w, side, id).takeIf { it.isNotEmpty() }?.let { id to CombatEngine.fleetPower(w, it) } }
    }

    // ---- what it will cost ---------------------------------------------------------------------------------------

    data class Forecast(val now: Resources, val weekly: Resources, val lines: List<String>)

    /** Prices of what is due today, from the same quotes as the orders themselves, and a rough week of routine after that. */
    fun forecast(w: WorldState, deputy: EntityId, s: RoutineScope): Forecast {
        var now = Resources(0, 0, 0); var week = Resources(0, 0, 0); val lines = mutableListOf<String>()
        fun add(label: String, count: Int, cost: Resources) { if (count > 0) { now += cost; lines += "$label: $count" } }
        val ships = s.fleets.flatMap { w.shipsByFleet[it].orEmpty() }
        if (RoutineKind.SUPPLY in s.kinds) ships.mapNotNull { (NavalRules.service(w, Maintain(EntityId("cmd.preview"), deputy, it.id, null)) as? Quote.Available)?.value?.cost.takeIf { _ -> it.systems.supply < 90 } }.let { l -> add("Schiffe zu versorgen", l.size, l.fold(Resources(0, 0, 0), Resources::plus)) }
        if (RoutineKind.REPAIR in s.kinds) ships.filter { it.damage >= 10 }.mapNotNull { ship -> yardAt(w, deputy, w.fleet(ship.fleetId))?.let { y -> (NavalRules.service(w, Maintain(EntityId("cmd.preview"), deputy, ship.id, y.id)) as? Quote.Available)?.value?.cost } }.let { l -> add("Reparaturen", l.size, l.fold(Resources(0, 0, 0), Resources::plus)) }
        if (RoutineKind.GARRISON in s.kinds) s.formations.mapNotNull { (MilitaryRules.refitFormation(w, deputy, it) as? Quote.Available)?.value }.let { l -> add("Truppen aufzufrischen", l.size, l.fold(Resources(0, 0, 0), Resources::plus)) }
        if (RoutineKind.TRAINING in s.kinds) s.formations.mapNotNull { w.formationsById[it] }.filter { it.totalElements < GOAL }.let { l -> val price = GroundUnitCatalog.specs.getValue(recruit(w)).cost
            val n = l.sumOf { GOAL - it.totalElements }; if (n > 0 && s.schools.isNotEmpty()) { lines += "Trupps auszubilden: $n"; repeat(minOf(n, 7)) { week += price } } }
        if (RoutineKind.PATROL in s.kinds || RoutineKind.ESCORT in s.kinds) { val fuel = s.fleets.mapNotNull { id -> w.fleetsById[id]?.let { f -> trip(w, deputy, s, f)?.second?.fuel } }.sum(); week += Resources(0, 0, fuel * 2); if (fuel > 0) lines += "Fahrten je Woche: etwa ${s.fleets.size}" }
        if (lines.isEmpty()) lines += "Im Moment ist nichts zu tun."
        return Forecast(now, week, lines)
    }

    // ---- the day -------------------------------------------------------------------------------------------------

    private const val GOAL = 8
    private fun recruit(w: WorldState) = EntityId(if (w.playerFaction.allegiance == Allegiance.SEPARATIST) "unit.b1" else "unit.clone-p1")
    private fun yardAt(w: WorldState, deputy: EntityId, f: Fleet) = w.shipyards.firstOrNull { it.systemId == f.systemId && it.factionId == f.factionId && w.canCommission(deputy, it) }
    private fun idle(w: WorldState, f: Fleet) = f.voyage == null && !w.inBattle(f) && w.operationOf(f.id) == null && w.staffTaskOf(f.id) == null && w.shipsByFleet[f.id].orEmpty().let { l -> l.isNotEmpty() && l.none { w.inRepair(it) } } &&
        // An assignment of the player and an order given in person go first.
        w.service.active?.takeUnless { it.phase.terminal }?.fleet != f.id

    /** Where a routine voyage leads, with its price. Null when there is no suitable target. */
    private fun trip(w: WorldState, deputy: EntityId, s: RoutineScope, f: Fleet): Pair<StarSystem, FlightPlan>? {
        val side = f.factionId
        val escort = RoutineKind.ESCORT in s.kinds && (RoutineKind.PATROL !in s.kinds || w.hour / DAY % 2 == 1L)
        fun hostileNear(id: EntityId) = w.routesBySystem[id].orEmpty().any { r -> val other = if (r.from == id) r.to else r.from; w.system(other).let { MilitaryRules.isHostileFaction(w, side, it.controllerId) } || WarDesk.hostiles(w, side, other).isNotEmpty() }
        return w.systems.asSequence().filter { it.controllerId == side && it.id != f.systemId && allowed(w, s, it) && WarDesk.hostiles(w, side, it.id).isEmpty() && (s.risk != RoutineRisk.LOW || !hostileNear(it.id)) }
            .sortedWith(if (escort) compareBy({ it.economy?.security ?: 100 }, { it.id.value }) else compareBy({ (it.id.value.hashCode() xor (w.hour / DAY / 5).toInt() * 7_919) and 0xFFFF }, { it.id.value })).take(12)
            .firstNotNullOfOrNull { t -> (MilitaryRules.issueMission(w, deputy, f.id, if (escort) MissionKind.ESCORT else MissionKind.PATROL, t.id) as? Quote.Available)?.value?.takeIf { it.hours <= 96 }?.let { t to it } }
    }

    private fun actions(w: WorldState, job: StandingOrder): Sequence<Pair<String, (EntityId) -> Order>> = sequence {
        val s = checkNotNull(job.scope); val d = job.deputyId
        val fleets = s.fleets.mapNotNull { w.fleetsById[it] }.filter { idle(w, it) }
        if (RoutineKind.SUPPLY in s.kinds) for (f in fleets) for (ship in w.shipsByFleet[f.id].orEmpty()) if (ship.systems.supply < 90) yield("${ship.name} versorgt" to { id -> Maintain(id, d, ship.id, null) })
        if (RoutineKind.REPAIR in s.kinds) for (f in fleets) yardAt(w, d, f)?.let { yard -> for (ship in w.shipsByFleet[f.id].orEmpty().sortedByDescending { it.damage }) if (ship.damage >= 10) yield("${ship.name} in der Werft" to { id -> Maintain(id, d, ship.id, yard.id) }) }
        // No yard here: badly damaged ships go to the nearest one, and home again when they are mended.
        if (RoutineKind.REPAIR in s.kinds) for (f in fleets) if (yardAt(w, d, f) == null && w.shipsByFleet[f.id].orEmpty().any { it.damage >= 20 })
            w.shipyards.filter { it.factionId == f.factionId && it.id in s.yards && w.canCommission(d, it) && w.system(it.systemId).controllerId == f.factionId && it.systemId !in w.blockades }
                .mapNotNull { y -> (Rules.flight(w, d, f.id, y.systemId) as? Quote.Available)?.value?.let { y to it.hours } }.minByOrNull { it.second }?.takeIf { it.second <= 240 }
                ?.let { (yard, _) -> yield("${f.name} läuft ${yard.name} zur Reparatur an" to { id -> Order.Move(id, d, f.id, yard.systemId) }) }
        val troops = s.formations.mapNotNull { w.formationsById[it] }.filter { w.activeGroundOpFor(it.id) == null && w.operationOf(it.id) == null }
        if (RoutineKind.GARRISON in s.kinds) for (t in troops) {
            if (t.totalElements > 0 && (t.supply < 70 || t.readiness < 70 || t.wounded > 0)) yield("${t.name} aufgefrischt" to { id -> MilitaryOrder.RefitFormation(id, d, t.id) })
            if (t.embarkedFleetId != null && t.embarkedFleetId in s.fleets && w.system(t.systemId).controllerId == t.factionId && w.groundFormations.none { it.id != t.id && it.systemId == t.systemId && it.factionId == t.factionId && it.embarkedFleetId == null && it.totalElements > 0 })
                yield("${t.name} als Garnison auf ${w.system(t.systemId).name}" to { id -> MilitaryOrder.DisembarkFormation(id, d, t.id) })
        }
        if (RoutineKind.TRAINING in s.kinds) for (t in troops.filter { it.embarkedFleetId == null }.sortedBy { it.totalElements }) {
            val pending = w.trainingOrders.count { it.targetFormationId == t.id }
            val school = w.facilities.firstOrNull { it.id in s.schools } ?: break
            if (t.totalElements + pending < GOAL && pending < 2) yield("Ausbildung für ${t.name}" to { id -> MilitaryOrder.TrainGroundUnit(id, d, school.id, recruit(w), t.id) })
        }
        if (RoutineKind.PRODUCTION in s.kinds) {
            val carriers = s.fleets.flatMap { w.shipsByFleet[it].orEmpty() }.map { it.id }.toSet()
            for (wing in w.squadrons) if (wing.carrierShipId in carriers && wing.missing > 0) yield("${wing.name} aufgefüllt" to { id -> MilitaryOrder.ReplenishSquadron(id, d, wing.id) })
            val have = s.fleets.sumOf { w.warships(it).size } + w.orders.count { it.shipyardId in s.yards && it.repairOf == null && it.squadronClassId == null }
            if (have < s.strength) for (yard in w.shipyards.filter { it.id in s.yards }) {
                val hull = (if (w.playerFaction.allegiance == Allegiance.SEPARATIST) listOf("munificent", "recusant") else listOf("arquitens", "acclamator")).map { EntityId("hull.$it") }.firstOrNull { it in w.hullsById } ?: break
                yield("Ersatzschiff auf ${yard.name}" to { id -> Order.Commission(id, d, yard.id, hull) })
            }
        }
        if (RoutineKind.PATROL in s.kinds || RoutineKind.ESCORT in s.kinds) for (f in fleets) {
            val home = s.homes[f.id] ?: f.systemId
            val since = w.hour - (s.trips[f.id] ?: -10_000)
            val ships = w.shipsByFleet[f.id].orEmpty()
            if (f.systemId != home) { if (since >= 2 * DAY && (RoutineKind.REPAIR !in s.kinds || ships.none { it.damage >= 10 } || yardAt(w, d, f) == null)) yield("${f.name} kehrt nach ${w.system(home).name} zurück" to { id -> Order.Move(id, d, f.id, home) }) }
            else if (since >= 5 * DAY && ships.all { it.systems.supply >= 70 && it.condition >= 70 }) trip(w, d, s, f)?.let { (t, _) -> yield("${f.name} fährt nach ${t.name}" to { id -> MilitaryOrder.IssueMission(id, d, f.id, if (RoutineKind.ESCORT in s.kinds && (RoutineKind.PATROL !in s.kinds || w.hour / DAY % 2 == 1L)) MissionKind.ESCORT else MissionKind.PATROL, t.id) }) }
        }
    }

    internal fun day(start: WorldState, first: StandingOrder): WorldState {
        var w = start; var job = first; var s = checkNotNull(job.scope)
        fun ask(text: String): WorldState {
            val next = job.copy(report = text, scope = s.copy(question = text).noted(w, "Rückfrage: $text"))
            return w.put(next).copy(nextId = w.nextId + 1, dispatches = w.dispatches + Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.ROUTINE, job.deputyId, w.peopleById[job.deputyId]?.locationId, "Rückfrage deiner Vertretung: $text", job.id))
        }
        if (w.hour >= job.endsHour) return RoutineDesk.close(w, job.copy(report = "Frist abgelaufen nach ${job.completed} Maßnahmen."), RoutineStatus.DONE)
        if (w.playerId != job.grantorId) return RoutineDesk.close(w, job.copy(report = "Der Auftraggeber ist nicht mehr zuständig."), RoutineStatus.INVALID)
        // Units that were lost or have left the command drop out. If nothing is left, the mandate ends.
        val grantor = w.appointments.firstOrNull { it.actingFor == job.grantorId }?.personId?.takeIf { Custody.absent(w, job.grantorId) } ?: job.grantorId
        val both = reach(w, grantor, job.deputyId)
        val mine = reach(w, grantor, grantor)
        val kept = s.copy(fleets = s.fleets intersect mine.fleets, formations = s.formations intersect mine.formations, yards = s.yards intersect mine.yards, schools = s.schools intersect mine.schools)
        if (kept.fleets.isEmpty() && kept.formations.isEmpty() && kept.yards.isEmpty() && kept.schools.isEmpty()) return RoutineDesk.close(w, job.copy(report = "Kein zugewiesener Verband steht mehr unter deinem Kommando."), RoutineStatus.INVALID)
        if (kept.fleets.size < s.fleets.size && s.fleets.any { it !in w.fleetsById || w.shipsByFleet[it].isNullOrEmpty() }) { s = kept; job = job.copy(scope = s); if (s.question == null) return ask("Ein zugewiesener Verband ist verloren. Soll ich mit dem Rest weitermachen?") }
        s = kept; job = job.copy(scope = s)
        if (s.question != null || s.paused) return if (job == first) w else w.put(job)
        if (job.deputyId in w.captivity) return ask("Deine Vertretung ist in Gewahrsam der Gegenseite. Bestimme jemand anderen.")
        if (both.fleets.intersect(s.fleets).isEmpty() && both.formations.intersect(s.formations).isEmpty() && both.yards.intersect(s.yards).isEmpty() && both.schools.intersect(s.schools).isEmpty())
            return RoutineDesk.close(w, job.copy(report = "Die Vertretung hat kein gültiges Mandat mehr."), RoutineStatus.INVALID)
        for ((place, strength) in threats(w, s)) if (place !in s.known) {
            s = s.copy(known = s.known + place); job = job.copy(scope = s)
            val own = CombatEngine.fleetPower(w, w.fleets.filter { it.systemId == place && it.voyage == null && it.factionId == w.player.factionId && w.warships(it.id).isNotEmpty() }.map { it.id }.toSet().ifEmpty { setOf() })
            if (RoutineKind.REINFORCE in s.kinds) {
                val help = w.commands.filter { w.independent(it) && w.organizationsById[it.organizationId]?.factionId == w.player.factionId }.firstNotNullOfOrNull { c -> WarDesk.request(w, c, place) as? WarDesk.Help.Coming }
                if (help != null) { w = help.world; s = s.noted(w, "Verstärkung für ${w.system(place).name} angefordert, ${help.ships} Schiffe kommen"); job = job.copy(scope = s, completed = job.completed + 1, report = s.log.last()); continue }
            }
            if (s.risk == RoutineRisk.LOW || strength > own) return ask("Gegnerische Schiffe über ${w.system(place).name}. Wie soll es weitergehen?")
        }
        s = s.copy(known = s.known intersect threats(w, s).map { it.first }.toSet()); job = job.copy(scope = s)
        val refused = mutableSetOf<String>(); var done = 0; var blocked: Rejection? = null
        while (done < ACTIONS) {
            val balance = w.account.balance
            var found = false
            for ((text, make) in actions(w, job)) {
                if (text in refused) continue
                val result = Simulation.dispatch(w, make(EntityId("cmd.routine-${job.id.value.substringAfterLast('.')}-${w.nextId}-$done")))
                if (result !is OrderResult.Applied) { refused += text; if (result is OrderResult.Refused) blocked = result.reason; continue }
                val left = result.world.account.balance
                val cost = Resources((balance.credits - left.credits).coerceAtLeast(0), (balance.alloy - left.alloy).coerceAtLeast(0), (balance.fuel - left.fuel).coerceAtLeast(0))
                if (!job.limit.covers(job.spent + cost)) return RoutineDesk.close(w, job.copy(report = "${job.completed} Maßnahmen. Die nächste übersteigt den Rahmen: $text."), RoutineStatus.EXHAUSTED)
                if (cost != Resources(0, 0, 0) && !w.rules.unlimitedResources && !left.covers(s.reserve)) { refused += text; blocked = Rejection.INSUFFICIENT_RESOURCES; continue }
                w = result.world.copy(acceptedCommands = w.acceptedCommands)
                // A voyage starts the rest of its fleet anew, whoever it was.
                val moved = s.fleets.filter { w.fleetsById[it]?.voyage != null && start.fleetsById[it]?.voyage == null }
                s = s.copy(trips = s.trips + moved.associateWith { w.hour }).noted(w, text)
                job = job.copy(spent = job.spent + cost, completed = job.completed + 1, report = "Zuletzt: $text", scope = s)
                found = true; done++; break
            }
            if (!found) break
        }
        if (done == 0 && blocked != null) job = job.copy(report = when (blocked) { Rejection.INSUFFICIENT_RESOURCES -> "Wartet: Die Reserve bleibt unangetastet."; Rejection.QUEUE_FULL, Rejection.YARD_OCCUPIED, Rejection.FACILITY_OCCUPIED -> "Wartet auf einen freien Platz in Werft oder Akademie."; else -> "Im Moment ist nichts möglich, morgen geht es weiter." })
        else if (done == 0) job = job.copy(report = "Alles in Ordnung, nichts zu tun.")
        return w.put(job)
    }
}
