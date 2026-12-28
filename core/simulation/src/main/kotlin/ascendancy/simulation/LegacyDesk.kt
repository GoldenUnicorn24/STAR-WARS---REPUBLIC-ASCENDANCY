package ascendancy.simulation

import ascendancy.model.*

/** Orders of the systems of 1.5. Whatever moves ships, builds or pays for repairs runs through the ordinary orders behind them. */
sealed interface LegacyOrder : Order {
    data class Appoint(override val id: EntityId, override val actor: EntityId, val post: OfficePost, val person: EntityId?) : LegacyOrder
    data class Entrust(override val id: EntityId, override val actor: EntityId, val post: OfficePost, val on: Boolean) : LegacyOrder
    data class KeepTemplate(override val id: EntityId, override val actor: EntityId, val fleet: EntityId, val name: String) : LegacyOrder
    data class DropTemplate(override val id: EntityId, override val actor: EntityId, val template: EntityId) : LegacyOrder
    data class PlanSequence(override val id: EntityId, override val actor: EntityId, val name: String, val fleet: EntityId, val leader: EntityId, val stages: List<SequenceStage>, val hour: Long) : LegacyOrder
    data class SteerSequence(override val id: EntityId, override val actor: EntityId, val sequence: EntityId, val step: SequenceStep) : LegacyOrder
    /** The staff leads the exercise on both sides. Same engine as a real battle. */
    data class Drill(override val id: EntityId, override val actor: EntityId, val fleet: EntityId, val kind: DrillKind, val level: DrillLevel) : LegacyOrder
    /** An exercise the player has led on the map. [session] is the finished battle on the copy. */
    data class DrillLed(override val id: EntityId, override val actor: EntityId, val fleet: EntityId, val kind: DrillKind, val level: DrillLevel, val session: TacticalSession) : LegacyOrder
    data class Build(override val id: EntityId, override val actor: EntityId, val kind: WorkKind, val system: EntityId) : LegacyOrder
    data class Close(override val id: EntityId, override val actor: EntityId, val work: EntityId) : LegacyOrder
    data class Choose(override val id: EntityId, override val actor: EntityId, val chain: EntityId, val option: String) : LegacyOrder
    data class TakePortfolio(override val id: EntityId, override val actor: EntityId, val ressort: Ressort, val region: String) : LegacyOrder
    data class LeavePortfolio(override val id: EntityId, override val actor: EntityId) : LegacyOrder
    data class StartProject(override val id: EntityId, override val actor: EntityId, val kind: ProjectKind, val place: EntityId, val other: EntityId? = null) : LegacyOrder
    data class SetDifficulty(override val id: EntityId, override val actor: EntityId, val difficulty: Difficulty) : LegacyOrder
}

enum class SequenceStep(val label: String) { RETRY("Schritt wiederholen"), SKIP("Weiter mit dem nächsten"), STOP("Folge beenden") }

/** Why something is closed, in the words the player reads. Null means it is open. */
object LegacyDesk {
    fun block(w: WorldState, order: LegacyOrder): String? = when (order) {
        is LegacyOrder.Appoint -> if (order.person == null) (if (w.legacy.office.none { it.post == order.post }) "Der Posten ist nicht besetzt." else null) else OfficeDesk.block(w, order.post, order.person)
        is LegacyOrder.Entrust -> if (w.legacy.office.none { it.post == order.post && it.delegated != order.on }) "Der Posten ist nicht besetzt." else if (order.post == OfficePost.RECON) "Die Aufklärung meldet, sie erteilt keine Aufträge." else null
        is LegacyOrder.KeepTemplate -> TemplateDesk.block(w, order.fleet, order.name)
        is LegacyOrder.DropTemplate -> if (w.legacy.templates.none { it.id == order.template }) "Diese Vorlage gibt es nicht mehr." else null
        is LegacyOrder.PlanSequence -> SequenceDesk.block(w, order)
        is LegacyOrder.SteerSequence -> SequenceDesk.block(w, order)
        is LegacyOrder.Drill -> DrillDesk.block(w, order.fleet, order.kind)
        is LegacyOrder.DrillLed -> DrillDesk.block(w, order.fleet, order.kind) ?: if (DrillDesk.genuine(w, order)) null else "Diese Übung passt nicht mehr zum Verband."
        is LegacyOrder.Build -> WorksDesk.block(w, order.kind, order.system)
        is LegacyOrder.Close -> if (w.legacy.works.none { it.id == order.work }) "Das gibt es nicht mehr." else if (!WorksDesk.leads(w, w.legacy.works.first { it.id == order.work }.systemId)) "Dazu fehlt dir das Amt an diesem Ort." else null
        is LegacyOrder.Choose -> RegionDesk.block(w, order.chain, order.option)
        is LegacyOrder.TakePortfolio -> PortfolioDesk.block(w) ?: if (order.region !in PortfolioDesk.regions(w)) "In dieser Region hat deine Seite keine Welten." else null
        is LegacyOrder.LeavePortfolio -> if (w.legacy.portfolio == null) "Du hast kein Ressort." else null
        is LegacyOrder.StartProject -> PortfolioDesk.block(w, order.kind, order.place, order.other)
        is LegacyOrder.SetDifficulty -> if (w.rules.difficulty == order.difficulty) "So ist es bereits eingestellt." else null
    }

    internal fun handle(w: WorldState, order: LegacyOrder): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (w.playerId in w.captivity && order !is LegacyOrder.SetDifficulty) return OrderResult.Refused(Rejection.CAPTIVE)
        if (block(w, order) != null) return OrderResult.Refused(Rejection.INVALID)
        val next = when (order) {
            is LegacyOrder.Appoint -> OfficeDesk.appoint(w, order.post, order.person)
            is LegacyOrder.Entrust -> w.legacy { copy(office = office.map { if (it.post == order.post) it.copy(delegated = order.on, weekStart = w.hour, spent = 0) else it }) }
            is LegacyOrder.KeepTemplate -> TemplateDesk.keep(w, order.fleet, order.name)
            is LegacyOrder.DropTemplate -> w.legacy { copy(templates = templates.filterNot { it.id == order.template }) }
            is LegacyOrder.PlanSequence -> SequenceDesk.plan(w, order)
            is LegacyOrder.SteerSequence -> SequenceDesk.steer(w, order)
            is LegacyOrder.Drill -> DrillDesk.hold(w, order.fleet, order.kind, order.level)
            is LegacyOrder.DrillLed -> DrillDesk.settle(w, order.fleet, order.kind, order.level, order.session, true)
            is LegacyOrder.Build -> WorksDesk.build(w, order.kind, order.system)
            is LegacyOrder.Close -> WorksDesk.close(w, order.work)
            is LegacyOrder.Choose -> return RegionDesk.choose(w, order.chain, order.option)
            is LegacyOrder.TakePortfolio -> PortfolioDesk.take(w, order.ressort, order.region)
            is LegacyOrder.LeavePortfolio -> PortfolioDesk.leave(w)
            is LegacyOrder.StartProject -> PortfolioDesk.start(w, order.kind, order.place, order.other)
            is LegacyOrder.SetDifficulty -> w.copy(rules = w.rules.copy(difficulty = order.difficulty))
                .recordEvent(EventKind.READINESS, order.id, "Schwierigkeit", "Die Schwierigkeit steht jetzt auf „${order.difficulty.label}“", setOf(w.playerId))
        }
        // An exercise takes the hours it takes. The clock moves on with everything else that happens in them.
        return OrderResult.Applied(if (order is LegacyOrder.Drill || order is LegacyOrder.DrillLed) Simulation.advance(next, DrillRecord.HOURS.toInt(), pauseAtCrisis = false).world else next)
    }

    internal fun next(w: WorldState): Long? = listOfNotNull(SequenceDesk.next(w), RegionDesk.next(w), WorksDesk.next(w), PortfolioDesk.next(w)).filter { it > w.hour }.minOrNull()

    /** True in the second value when something needs the player. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        val (sequenced, halted) = SequenceDesk.tick(start)
        val (told, asked) = RegionDesk.tick(sequenced)
        return PortfolioDesk.tick(WorksDesk.tick(told)) to (halted || asked)
    }

    /** Once a day, at midnight. */
    internal fun day(start: WorldState): WorldState {
        val day = start.hour / GalacticCalendar.DAY; if (start.legacy.lastDay >= day) return start
        return NpcLifeDesk.day(WorksDesk.day(OfficeDesk.day(start.legacy { copy(lastDay = day) })))
    }
}

internal inline fun WorldState.legacy(change: Legacy.() -> Legacy) = copy(legacy = legacy.change())

/** A page of the app a proposal leads to when it is more than one order. */
enum class DeskPlace { FLEET, FORMATION, PERSON, SYSTEM, ACADEMY, TASK_PLAN, YARD, OFFICE }

/**
 * The commander's staff. Every post reads one part of the campaign, says what is wrong in real figures and offers the order that would help.
 * Appointed people keep their own duties, may be absent, and do nothing without the player's word or a standing permission with a budget.
 */
object OfficeDesk {
    data class Proposal(val post: OfficePost, val title: String, val why: String, val cost: Resources? = null, val order: ((EntityId) -> Order)? = null, val place: DeskPlace? = null, val target: EntityId? = null)

    fun needed(w: WorldState) = w.responsibilities(w.playerId).any { it.military }
    fun seat(w: WorldState, post: OfficePost) = w.legacy.office.firstOrNull { it.post == post }

    /** Grown members of the own organizations and commanders of own ships, who are nobody's superior here and hold no command that is larger than the player's. */
    fun candidates(w: WorldState, post: OfficePost): List<Person> {
        if (!needed(w)) return emptyList()
        val own = w.responsibilities(w.playerId); val orgs = own.map { it.post.organizationId }.toSet()
        val above = ChatDesk.supervisors(w).map { it.id }.toSet(); val leads = w.commands.mapNotNull { w.leaderOf(it)?.id }.toSet()
        val ships = own.flatMap { it.fleets }.flatMap { w.shipsByFleet[it.id].orEmpty() }.mapNotNull { it.commanderId }.toSet()
        val near = (w.memberships.filter { it.organizationId in orgs }.map { it.personId } + ships + ServiceDesk.partners(w).map { it.id }).distinct()
        val seated = w.legacy.office.map { it.personId }.toSet()
        return near.mapNotNull { w.peopleById[it] }.filter { p -> p.id != w.playerId && p.factionId == w.player.factionId && p.id !in above && p.id !in leads && p.id !in w.captivity && p.id !in w.unmet && p.id !in seated &&
            (GalacticCalendar.age(p, w.hour) ?: p.age).let { it >= 18 || p.isClone } }
            .sortedWith(compareByDescending<Person> { it.skills[post.skill] + it.condition.experience.coerceAtMost(40) / 2 + (w.bondWith(it.id)?.trust ?: 0) / 5 }.thenBy { it.id.value })
    }

    fun block(w: WorldState, post: OfficePost, person: EntityId): String? = when {
        !needed(w) -> "Einen Stab hat nur, wer Schiffe, Truppen oder Werften führt."
        w.legacy.office.any { it.personId == person } -> "Diese Person hat schon einen Posten in deinem Stab."
        candidates(w, post).none { it.id == person } -> "Diese Person kann den Posten nicht übernehmen."
        else -> null
    }

    internal fun appoint(w: WorldState, post: OfficePost, person: EntityId?): WorldState {
        val old = seat(w, post); val rest = w.legacy.office.filterNot { it.post == post }
        if (person == null) return w.legacy { copy(office = rest) }.recordEvent(EventKind.TRANSFER, old?.personId, "Stab", "${w.peopleById[old?.personId]?.name ?: "Jemand"} gibt den Posten ${post.label} ab", setOfNotNull(old?.personId))
        return w.acquainted(person, 20).legacy { copy(office = (rest + OfficeSeat(post, person, w.hour)).sortedBy { it.post }) }.bound(person, trust = 2, respect = 2)
            .recordEvent(EventKind.APPOINTMENT, person, "Stab", "${w.peopleById.getValue(person).name} übernimmt in deinem Stab: ${post.label}", setOf(w.playerId, person))
    }

    /** Null when the officer can work today, otherwise why not. */
    fun absent(w: WorldState, seat: OfficeSeat): String? {
        val p = w.peopleById[seat.personId] ?: return "nicht mehr im Dienst"
        return when { p.id in w.captivity -> "in Gefangenschaft"; p.condition.health < 50 -> "dienstunfähig"; p.condition.stress >= 80 -> "überlastet"; else -> null }
    }

    private fun fleets(w: WorldState) = StaffDesk.fleets(w).filter { it.voyage == null && !w.inBattle(it) }
    private fun home(w: WorldState, f: Fleet) = w.system(f.systemId).controllerId == f.factionId

    /** What the post sees, in figures that are read and not estimated. One line for the page, whoever sits there. */
    fun report(w: WorldState, post: OfficePost): String {
        val mine = StaffDesk.fleets(w); val ships = mine.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val troops = w.responsibilities(w.playerId).flatMap { it.formations }.distinctBy { it.id }.filter { it.totalElements > 0 }
        return when (post) {
            OfficePost.XO -> { val people = ships.mapNotNull { it.commanderId }.distinct().mapNotNull { w.peopleById[it] }; val tired = people.count { it.condition.stress >= 60 }
                "${ships.sumOf { it.systems.crew }} von ${ships.sumOf { it.profile.crew }} Besatzung an Bord" + (if (troops.isNotEmpty()) " · ${troops.size} Truppenverbände, Bereitschaft ${troops.sumOf { it.readiness } / troops.size} %" else "") + if (tired > 0) " · $tired stark belastet" else "" }
            OfficePost.OPERATIONS -> { val out = w.staffTasks.count { it.running }; val free = fleets(w).count { w.staffTaskOf(it.id) == null && w.operationOf(it.id) == null }
                "$free von ${mine.size} Verbänden frei · $out Stabsaufträge laufen · ${FrontDesk.of(w).size} Brennpunkte" }
            OfficePost.LOGISTICS -> if (ships.isEmpty()) "Keine Schiffe unter deinem Befehl" else "Vorrat im Mittel ${ships.sumOf { it.stock } / ships.size} % · ${ships.count { it.condition < 80 }} beschädigt · ${missing(w).sumOf { it.missing }} Maschinen fehlen"
            OfficePost.RECON -> { val near = enemies(w); if (near.isEmpty()) "Kein gegnerischer Verband in den nächsten zwei Sprüngen" else "${near.size} gegnerische Verbände in den nächsten zwei Sprüngen, zusammen ${near.sumOf { w.warships(it.id).size }} Kriegsschiffe" }
            OfficePost.TRAINING -> mine.map { f -> w.legacy.drills.lastOrNull { it.fleetId == f.id }?.hour }.let { list -> if (mine.isEmpty()) "Kein Verband für Übungen" else "${list.count { it != null && w.hour - it < 30 * 24 }} von ${mine.size} Verbänden haben im letzten Monat geübt" }
        }
    }

    internal fun missing(w: WorldState): List<AirGroup> { val ids = StaffDesk.fleets(w).flatMap { w.shipsByFleet[it.id].orEmpty() }.map { it.id }.toSet(); return w.squadrons.filter { it.carrierShipId in ids && it.missing > 0 } }

    /** Enemy fleets within two jumps of an own fleet, whose position the side knows from its own worlds and ships. */
    fun enemies(w: WorldState): List<Fleet> {
        fun around(ids: Set<EntityId>) = ids + ids.flatMap { id -> w.routesBySystem[id].orEmpty().map { if (it.from == id) it.to else it.from } }
        val reach = around(around(StaffDesk.fleets(w).map { it.systemId }.toSet().ifEmpty { setOf(w.player.locationId) }))
        return w.fleets.filter { it.systemId in reach && it.voyage == null && MilitaryRules.isHostileFaction(w, w.player.factionId, it.factionId) && w.warships(it.id).isNotEmpty() }.sortedByDescending { w.warships(it.id).size }
    }

    /** The orders this post would give now, the most useful one first. */
    fun proposals(w: WorldState, post: OfficePost): List<Proposal> {
        val me = w.playerId; val free = fleets(w)
        fun bulk(ships: List<Ship>, care: Care): Resources? = (BulkRules.preview(w, BulkOrder.Maintenance(EntityId("cmd.preview"), me, ships.map { it.id }.toSet(), care)) as? Quote.Available)?.value?.cost
        return when (post) {
            OfficePost.XO -> buildList {
                for (f in free.filter { home(w, it) }) { val thin = w.shipsByFleet[f.id].orEmpty().filter { it.systems.crew * 10 < it.profile.crew * 9 && !w.inRepair(it) }
                    val cost = if (thin.isEmpty()) null else bulk(thin, Care.CREW)
                    if (cost != null) add(Proposal(post, "Besatzung ergänzen: ${f.name}", "${thin.sumOf { it.missingCrew }} Leute fehlen auf ${thin.size} ${if (thin.size == 1) "Schiff" else "Schiffen"}.", cost, { BulkOrder.Maintenance(it, me, thin.map { s -> s.id }.toSet(), Care.CREW) })) }
                w.responsibilities(me).flatMap { it.formations }.distinctBy { it.id }.filter { it.totalElements > 0 && (it.supply < 60 || it.wounded > 0) && w.activeGroundOpFor(it.id) == null }.take(2).forEach { u ->
                    val order = BulkOrder.Refit(EntityId("cmd.preview"), me, setOf(u.id)); val cost = (BulkRules.preview(w, order) as? Quote.Available)?.value?.cost
                    if (cost != null) add(Proposal(post, "${u.name} auffrischen", "Versorgung ${u.supply} %, ${u.wounded} Verwundete.", cost, { BulkOrder.Refit(it, me, setOf(u.id)) })) }
                StaffDesk.staff(w).filter { it.condition.stress >= 60 }.take(1).forEach { p -> add(Proposal(post, "${p.name} braucht eine Pause", "Belastung ${p.condition.stress} von 100. Ein Gespräch oder freie Tage helfen.", place = DeskPlace.PERSON, target = p.id)) }
            }
            OfficePost.LOGISTICS -> buildList {
                for (f in free) { val low = w.shipsByFleet[f.id].orEmpty().filter { it.stock < 75 && !w.inRepair(it) }; val cost = if (low.isEmpty()) null else bulk(low, Care.SUPPLY)
                    if (cost != null) add(Proposal(post, "Vorräte auffüllen: ${f.name}", "${low.size} ${if (low.size == 1) "Schiff liegt" else "Schiffe liegen"} unter 75 %, das niedrigste bei ${low.minOf { it.stock }} %.", cost, { BulkOrder.Maintenance(it, me, low.map { s -> s.id }.toSet(), Care.SUPPLY) })) }
                for (f in free) { val hurt = w.shipsByFleet[f.id].orEmpty().filter { it.damage >= 10 && !w.inRepair(it) }.sortedByDescending { it.damage }
                    // The yard has a queue. What does not fit today is proposed again tomorrow.
                    val fit = (hurt.size downTo 1).firstNotNullOfOrNull { n -> bulk(hurt.take(n), Care.REPAIR)?.let { hurt.take(n) to it } }
                    if (fit != null) add(Proposal(post, "Schäden beheben: ${f.name}", "${fit.first.size} von ${hurt.size} beschädigten Schiffen passen jetzt in die Werft.", fit.second, { BulkOrder.Maintenance(it, me, fit.first.map { s -> s.id }.toSet(), Care.REPAIR) })) }
                missing(w).firstNotNullOfOrNull { s -> (MilitaryRules.replenishSquadron(w, me, s.id) as? Quote.Available)?.value?.let { s to it } }?.let { (s, plan) ->
                    add(Proposal(post, "Ersatz für ${s.name}", "${s.missing} Maschinen fehlen. ${if (plan.hours == 0) "Sie liegen im Depot bereit." else "Die Werft baut sie."}", plan.cost, { MilitaryOrder.ReplenishSquadron(it, me, s.id) })) }
                if (isEmpty()) free.firstOrNull { f -> w.shipsByFleet[f.id].orEmpty().any { it.damage >= 25 } && !home(w, f) }?.let { f -> add(Proposal(post, "${f.name} braucht eine Werft", "Hier kann niemand reparieren. Eine Notreparatur oder der Weg nach Hause hilft.", place = DeskPlace.FLEET, target = f.id)) }
            }
            OfficePost.OPERATIONS -> buildList {
                val leaders = StaffDesk.officers(w).sortedByDescending { it.id == seat(w, post)?.personId }
                leaders.firstNotNullOfOrNull { StaffDesk.suggest(w, it) }?.let { s -> val o = s.order
                    add(Proposal(post, "${o.kind.label}: ${w.system(o.target).name}", "${w.fleet(o.fleet).name} unter ${w.peopleById.getValue(o.leader).name}, rund ${(s.outlook.total + 12) / 24} Tage. Sicherheit dort ${s.security} %.", s.outlook.supply + Resources(0, 0, s.outlook.fuel), { StaffOrder.Assign(it, me, o.kind, o.fleet, o.target, o.leader, o.approach) })) }
                if (isEmpty()) free.firstOrNull { w.staffTaskOf(it.id) == null && w.operationOf(it.id) == null }?.let { f -> add(Proposal(post, "${f.name} hat keinen Auftrag", "Du kannst einen Einsatz planen oder mehrere nacheinander.", place = DeskPlace.TASK_PLAN, target = f.id)) }
            }
            OfficePost.RECON -> enemies(w).take(3).map { f -> val ships = w.warships(f.id); Proposal(post, "${w.system(f.systemId).name}: ${f.name}", "${ships.size} Kriegsschiffe, darunter ${ships.maxBy { it.profile.strength }.let { w.hull(it.hullId).name }}.", place = DeskPlace.SYSTEM, target = f.systemId) }
            OfficePost.TRAINING -> free.filter { DrillDesk.block(w, it.id, DrillKind.DUEL) == null }.sortedBy { f -> w.legacy.drills.lastOrNull { it.fleetId == f.id }?.hour ?: -1 }.take(2).map { f ->
                Proposal(post, "Übung für ${f.name}", w.legacy.drills.lastOrNull { it.fleetId == f.id }?.let { "Letzte Übung vor ${(w.hour - it.hour) / 24} Tagen." } ?: "Dieser Verband hat noch nie geübt.", Resources(DrillRecord.COST, 0, 0), { LegacyOrder.Drill(it, me, f.id, DrillKind.DUEL, DrillLevel.REGULAR) }, DeskPlace.ACADEMY, f.id) }
        }
    }

    /** Permanent permission: once a day the first proposal that is an order, as long as the week's budget lasts. */
    internal fun day(start: WorldState): WorldState {
        var w = start.legacy { copy(office = office.filter { it.personId in start.peopleById }) }
        if (w.legacy.office.isEmpty() || !needed(w)) return w
        for (post in w.legacy.office.map { it.post }) {
            var seat = seat(w, post) ?: continue
            if (w.hour - seat.weekStart >= OfficeSeat.WEEK) { seat = seat.copy(weekStart = w.hour, spent = 0); w = w.put(seat) }
            // An exercise moves the clock, so nobody holds one unasked.
            if (!seat.delegated || post == OfficePost.TRAINING || post == OfficePost.RECON || absent(w, seat) != null || w.tactical != null || w.ground != null || w.playerId in w.captivity) continue
            val left = OfficeSeat.BUDGET - seat.spent
            val pick = proposals(w, post).firstOrNull { it.order != null && (it.cost?.credits ?: 0) <= left } ?: continue
            val id = EntityId("cmd.office-${w.hour / 24}-${post.name.lowercase()}")
            val done = (Simulation.dispatch(w, pick.order!!(id)) as? OrderResult.Applied)?.world ?: continue
            if (done.hour != w.hour) continue
            val fresh = seat.copy(spent = seat.spent + (pick.cost?.credits ?: 0), done = seat.done + 1, log = (seat.log + StaffNote(w.hour, pick.title)).takeLast(OfficeSeat.LOG))
            // The number is unique by day and post, so it need not be remembered for ever.
            w = done.copy(acceptedCommands = done.acceptedCommands.filterNotTo(LinkedHashSet()) { it.value.startsWith(id.value) }).put(fresh).formed(seat.personId, experience = 1)
        }
        return w
    }

    private fun WorldState.put(seat: OfficeSeat) = legacy { copy(office = office.map { if (it.post == seat.post) seat else it }) }
}

/** Templates remember what a fleet looked like and say what another one lacks. They order nothing by themselves. */
object TemplateDesk {
    data class Gap(val hull: EntityId, val wanted: Int, val have: Int)

    fun block(w: WorldState, fleet: EntityId, name: String): String? = when {
        w.fleetsById[fleet]?.let { w.canCommand(w.playerId, it) } != true -> "Diesen Verband führst du nicht."
        w.shipsByFleet[fleet].isNullOrEmpty() -> "Ein leerer Verband ergibt keine Vorlage."
        name.trim().length !in 2..FleetTemplate.NAME || name.any(Char::isISOControl) -> "Der Name braucht 2 bis ${FleetTemplate.NAME} Zeichen."
        w.legacy.templates.any { it.name.equals(name.trim(), true) } -> "So heißt schon eine Vorlage."
        w.legacy.templates.size >= FleetTemplate.KEPT -> "Mehr als ${FleetTemplate.KEPT} Vorlagen werden nicht aufbewahrt. Lösche zuerst eine."
        else -> null
    }

    internal fun keep(w: WorldState, fleet: EntityId, name: String): WorldState { val ships = w.shipsByFleet.getValue(fleet); val ids = ships.map { it.id }.toSet()
        return w.copy(nextId = w.nextId + 1).legacy { copy(templates = templates + FleetTemplate(EntityId("template.run.${w.nextId}"), name.trim(), ships.groupingBy { it.hullId }.eachCount(), w.squadrons.filter { it.carrierShipId in ids }.groupingBy { it.craftId }.eachCount(), w.hour)) } }

    fun gaps(w: WorldState, t: FleetTemplate, fleet: EntityId): List<Gap> { val have = w.shipsByFleet[fleet].orEmpty().groupingBy { it.hullId }.eachCount(); return t.ships.map { (hull, n) -> Gap(hull, n, have[hull] ?: 0) }.sortedByDescending { it.wanted - it.have } }

    /** Ships of other own fleets at the same place that would close a gap, without tearing a hole of the same kind. */
    fun transfer(w: WorldState, t: FleetTemplate, fleet: EntityId): Reform? {
        val target = w.fleetsById[fleet] ?: return null
        for (gap in gaps(w, t, fleet).filter { it.have < it.wanted }) for (other in w.fleets) {
            if (other.id == fleet || other.systemId != target.systemId || other.voyage != null || !w.canCommand(w.playerId, other)) continue
            val ship = w.shipsByFleet[other.id].orEmpty().firstOrNull { it.hullId == gap.hull } ?: continue
            val order = Reform(EntityId("cmd.preview"), w.playerId, other.id, ReformKind.TRANSFER, setOf(ship.id), fleet)
            if (NavalRules.check(w, order) == null) return order
        }
        return null
    }

    /** The yard order that brings the fleet one ship closer to the template. */
    fun build(w: WorldState, t: FleetTemplate, fleet: EntityId): Pair<Order.Commission, BuildPlan>? {
        val org = w.fleetsById[fleet]?.organizationId
        for (gap in gaps(w, t, fleet).filter { g -> g.have + w.orders.count { it.hullId == g.hull && it.repairOf == null && it.squadronClassId == null && w.yardsById[it.shipyardId]?.organizationId == org } < g.wanted }) for (yard in w.shipyards.filter { w.canCommission(w.playerId, it) }.sortedByDescending { it.organizationId == org }) {
            val plan = (Rules.commission(w, w.playerId, yard.id, gap.hull) as? Quote.Available)?.value ?: continue
            return Order.Commission(EntityId("cmd.preview"), w.playerId, yard.id, gap.hull) to plan
        }
        return null
    }
}

/** Leads one fleet through several tasks of the staff, one after the other. Every stage is an ordinary task with its own report. */
object SequenceDesk {
    fun of(w: WorldState, fleet: EntityId) = w.legacy.sequences.firstOrNull { it.open && it.fleetId == fleet }

    fun block(w: WorldState, o: LegacyOrder.PlanSequence): String? {
        val fleet = w.fleetsById[o.fleet] ?: return "Diesen Verband gibt es nicht mehr."
        return when {
            StaffDesk.fleets(w).none { it.id == fleet.id } -> "Diesen Verband führst du nicht."
            StaffDesk.leaders(w, fleet).none { it.id == o.leader } -> "Diese Person darf den Verband nicht führen."
            o.stages.size !in 2..OperationSequence.STAGES -> "Eine Einsatzfolge hat zwei bis ${OperationSequence.STAGES} Schritte."
            o.stages.any { it.target !in w.systemsById || w.system(it.target).controllerId != fleet.factionId } -> "Alle Ziele müssen eigene Systeme sein."
            o.stages.zipWithNext().any { (a, b) -> a.kind == b.kind && a.target == b.target } -> "Zweimal derselbe Auftrag hintereinander bringt nichts."
            o.stages.any { it.target == fleet.systemId } -> "Ein Ziel ist der Standort des Verbands."
            o.hour < w.hour || o.hour > w.hour + 60 * 24 -> "Der Beginn liegt in der Vergangenheit oder zu weit in der Zukunft."
            o.name.trim().length !in 2..40 || o.name.any(Char::isISOControl) -> "Der Name braucht 2 bis 40 Zeichen."
            w.legacy.sequences.count { it.open } >= OperationSequence.OPEN -> "Mehr als ${OperationSequence.OPEN} Einsatzfolgen zugleich führt der Stab nicht."
            else -> conflicts(w, o.fleet, o.leader, o.hour).firstOrNull()
        }
    }

    /** What the same ships or the same person are already planned for. */
    fun conflicts(w: WorldState, fleet: EntityId, leader: EntityId, from: Long): List<String> = buildList {
        w.legacy.sequences.firstOrNull { it.open && it.fleetId == fleet }?.let { add("Der Verband ist schon in der Einsatzfolge „${it.name}“ eingeplant.") }
        w.legacy.sequences.firstOrNull { it.open && it.leaderId == leader && it.fleetId != fleet }?.let { add("${w.peopleById.getValue(leader).name} führt bereits „${it.name}“.") }
        if (from <= w.hour) w.staffTaskOf(fleet)?.let { add("Der Verband hat noch einen Auftrag: ${it.kind.label}, ${w.system(it.targetId).name}.") }
        w.operationOf(fleet)?.let { add("Der Verband gehört zu einer laufenden Operation.") }
        w.scheduledHoloMissions.firstOrNull { it.fleetId == fleet }?.let { add("Für den Verband ist schon ein Einsatz ${ChatDesk.moment(w, it.hour)} vorgemerkt.") }
        w.service.active?.takeIf { it.fleet == fleet && !it.phase.terminal && it.phase != DutyPhase.OFFER }?.let { add("Der Verband wird für den Dienstauftrag „${it.title}“ gebraucht.") }
    }

    internal fun plan(w: WorldState, o: LegacyOrder.PlanSequence): WorldState = w.copy(nextId = w.nextId + 1).legacy { copy(sequences = kept(sequences) +
        OperationSequence(EntityId("sequence.run.${w.nextId}"), o.name.trim(), o.fleet, o.leader, o.stages.map { it.copy(outcome = null, task = null) }, o.hour)) }
        .recordEvent(EventKind.DELEGATION, o.id, "Einsatzfolge", "„${o.name.trim()}“ ist geplant: ${o.stages.joinToString(", dann ") { "${it.kind.label} ${w.system(it.target).name}" }}", setOf(w.playerId, o.leader), systemId = o.stages.first().target)

    private fun kept(list: List<OperationSequence>) = list.filter { it.open } + list.filter { !it.open }.takeLast(OperationSequence.KEPT)

    fun block(w: WorldState, o: LegacyOrder.SteerSequence): String? { val s = w.legacy.sequences.firstOrNull { it.id == o.sequence && it.open } ?: return "Diese Einsatzfolge ist schon zu Ende."
        return when (o.step) { SequenceStep.STOP -> null; else -> if (s.state != SequenceState.HALTED) "Die Folge läuft und braucht keine Entscheidung." else if (o.step == SequenceStep.SKIP && s.index >= s.stages.lastIndex) "Das war der letzte Schritt." else null } }

    internal fun steer(w: WorldState, o: LegacyOrder.SteerSequence): WorldState { val s = w.legacy.sequences.first { it.id == o.sequence }
        return w.put(when (o.step) {
            SequenceStep.STOP -> s.copy(state = SequenceState.STOPPED, reason = "Auf deinen Befehl beendet.", endHour = w.hour)
            SequenceStep.RETRY -> s.copy(state = SequenceState.WAITING, startHour = w.hour, reason = "", stages = s.stages.mapIndexed { i, x -> if (i == s.index) x.copy(outcome = null, task = null) else x })
            SequenceStep.SKIP -> s.copy(state = SequenceState.WAITING, startHour = w.hour, reason = "", index = s.index + 1)
        }).let { tick(it).first } }

    private fun WorldState.put(s: OperationSequence) = legacy { copy(sequences = sequences.map { if (it.id == s.id) s else it }) }

    internal fun next(w: WorldState): Long? = w.legacy.sequences.filter { it.state == SequenceState.WAITING }.minOfOrNull { it.startHour }

    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        if (start.legacy.sequences.none { it.state == SequenceState.WAITING || it.state == SequenceState.RUNNING }) return start to false
        var w = start; var asks = false
        fun halt(s: OperationSequence, why: String) { w = w.put(s.copy(state = SequenceState.HALTED, reason = why)); asks = true }
        for (id in w.legacy.sequences.filter { it.open }.map { it.id }) {
            var s = w.legacy.sequences.first { it.id == id }
            if (s.state == SequenceState.RUNNING) {
                val stage = s.stage ?: continue; val task = w.staffTasks.firstOrNull { it.id == stage.task }
                if (task == null) { halt(s, "Zu diesem Schritt gibt es keinen Bericht mehr."); continue }
                if (task.running) continue
                val outcome = task.report?.outcome ?: task.outcome ?: StaffOutcome.ABORTED
                s = s.copy(stages = s.stages.mapIndexed { i, x -> if (i == s.index) x.copy(outcome = outcome) else x })
                if (outcome == StaffOutcome.FAILED || outcome == StaffOutcome.ABORTED) { halt(s, "${stage.kind.label} ${w.system(stage.target).name}: ${task.report?.cause ?: outcome.label}"); continue }
                if (s.index == s.stages.lastIndex) { w = w.put(s.copy(state = SequenceState.DONE, endHour = w.hour)).recordEvent(EventKind.READINESS, s.id, "Einsatzfolge", "„${s.name}“ ist abgeschlossen: ${s.stages.count { it.outcome == StaffOutcome.SUCCESS }} von ${s.stages.size} Schritten gelungen", setOf(w.playerId, s.leaderId), systemId = stage.target); continue }
                s = s.copy(index = s.index + 1, state = SequenceState.WAITING, startHour = w.hour); w = w.put(s)
            }
            if (s.state == SequenceState.WAITING && s.startHour <= w.hour) {
                if (w.tactical != null || w.ground != null) continue
                val stage = s.stage ?: continue
                val order = StaffOrder.Assign(EntityId("cmd.sequence-${s.id.value.substringAfterLast('.')}-${s.index}-${w.hour}"), w.playerId, stage.kind, s.fleetId, stage.target, s.leaderId, stage.approach)
                val why = StaffDesk.check(w, order)
                when (val result = if (why == null) StaffDesk.handle(w, order) else OrderResult.Refused(why)) {
                    is OrderResult.Applied -> { val task = result.world.staffTasks.last { it.fleetId == s.fleetId }; w = result.world.put(s.copy(state = SequenceState.RUNNING, stages = s.stages.mapIndexed { i, x -> if (i == s.index) x.copy(task = task.id) else x })) }
                    else -> halt(s, "${stage.kind.label} ${w.system(stage.target).name} kann nicht beginnen: ${ChatDesk.reason(why ?: Rejection.NO_ROUTE)}")
                }
            }
        }
        return w to asks
    }
}

/**
 * Exercises run on a copy of the campaign: own ships at full strength against a made-up opponent of the same engine. Ships, stocks and people of the campaign
 * stay as they are, apart from the hours, the cost and what the crews have learned.
 */
object DrillDesk {
    private val RED = EntityId("fleet.drill-red"); private val BATTLE = EntityId("battle.drill")

    fun block(w: WorldState, fleet: EntityId, kind: DrillKind): String? { val f = w.fleetsById[fleet] ?: return "Diesen Verband gibt es nicht mehr."
        val last = w.legacy.drills.lastOrNull { it.fleetId == fleet }
        return when {
            StaffDesk.fleets(w).none { it.id == fleet } -> "Diesen Verband führst du nicht."
            f.voyage != null -> "Der Verband ist unterwegs."
            w.inBattle(f) || w.tactical != null || w.ground != null -> "Der Verband steht im Gefecht."
            w.system(f.systemId).controllerId != f.factionId -> "Geübt wird nur über eigenen Welten."
            f.systemId in w.blockades -> "Der Orbit ist gesperrt."
            w.staffTaskOf(fleet) != null || w.operationOf(fleet) != null -> "Der Verband hat gerade einen Auftrag."
            last != null && w.hour - last.hour < DrillRecord.PAUSE -> "Die Besatzungen brauchen nach der letzten Übung noch ${(DrillRecord.PAUSE - (w.hour - last.hour) + 23) / 24} Tage."
            !w.rules.unlimitedResources && (w.accountForFaction(f.factionId)?.balance?.credits ?: 0) < DrillRecord.COST -> "Dem Dienstkonto fehlen ${DrillRecord.COST} Credits für die Übung."
            kind == DrillKind.ESCORT && w.fleetSquadrons(fleet).isEmpty() && w.warships(fleet).size < 2 -> "Für den Trägerschutz braucht es mindestens zwei Schiffe oder eine Staffel."
            else -> null
        } }

    private fun full(s: Ship) = s.copy(condition = 100, wear = 0, systems = ShipSystems.initial(s.hullId, 100))

    /** The copy on which the exercise is fought. [red] is chosen from the classes of the other side, so that its strength matches the level. */
    fun stage(w: WorldState, fleet: EntityId, kind: DrillKind, level: DrillLevel): WorldState {
        val f = w.fleet(fleet); val own = w.warships(fleet).map(::full)
        val target = own.sumOf { it.profile.strength } * level.strength / 100 * (if (kind == DrillKind.BREAKTHROUGH) 115 else 100) / 100
        val side = w.factions.first { it.id == f.factionId }.allegiance; val other = if (side == Allegiance.SEPARATIST) Allegiance.REPUBLIC else Allegiance.SEPARATIST
        val classes = NavalCatalog.profiles.values.filter { it.allegiance == other && it.strength > 0 && it.cargo < 12 }.sortedByDescending { it.strength }
        val red = mutableListOf<ClassProfile>(); var left = target
        val carrier = classes.filter { it.hangar > 0 }
        if (kind == DrillKind.ESCORT) carrier.minByOrNull { kotlin.math.abs(it.strength - left) }?.let { red += it; left -= it.strength }
        while (left > 10 && red.size < 24) { val pick = classes.firstOrNull { it.strength <= left } ?: classes.last(); red += pick; left -= pick.strength }
        if (red.isEmpty()) red += classes.last()
        // As many craft as the own side can send up, in proportion to the level. Practising carrier defence means meeting twice as many.
        val craft = w.fleetSquadrons(fleet).filter { it.spec.duty != SquadronRole.TRANSPORT }.sumOf { it.maxStrength } * level.strength / 100
        return arena(w, own, w.fleetSquadrons(fleet), f, red.map { it.hull.id }, other, if (kind == DrillKind.ESCORT) maxOf(24, craft * 2) else craft)
    }

    /** Two freely chosen sides for the laboratory. No fleet of the campaign takes part. */
    fun laboratory(w: WorldState, blue: Map<EntityId, Int>, red: Map<EntityId, Int>, seed: Long): WorldState? {
        fun list(side: Map<EntityId, Int>) = side.toSortedMap(compareBy { it.value }).flatMap { (hull, n) -> List(n) { hull } }
        val a = list(blue); val b = list(red); if (a.isEmpty() || b.isEmpty() || a.size > LAB || b.size > LAB || (a + b).any { it !in NavalCatalog.profiles }) return null
        val home = w.fleets.firstOrNull { it.factionId == w.player.factionId } ?: return null
        // Everybody may try things out here. On the copy, and only there, the player holds a post for the blue side.
        val org = w.organizations.firstOrNull { it.factionId == w.player.factionId } ?: return null; val role = w.roles.firstOrNull { Permission.ISSUE_FLIGHT_ORDERS in it.permissions } ?: return null
        val post = Position(EntityId("position.drill"), org.id, role.id, "Gefechtslabor", exclusive = false)
        val base = home.copy(id = BLUE, name = "Blau", voyage = null, organizationId = org.id)
        val ships = a.mapIndexed { i, hull -> Ship(EntityId("ship.drill-blue-$i"), "Blau ${i + 1}", hull, base.id, null, 100, 0) }
        val other = if (w.playerFaction.allegiance == Allegiance.SEPARATIST) Allegiance.REPUBLIC else Allegiance.SEPARATIST
        return arena(w.copy(seed = seed, custody = emptyList(), positions = w.positions + post, appointments = w.appointments + Appointment(EntityId("office.drill"), w.playerId, w.player.factionId, role.id, post.id),
            memberships = w.memberships + OrganizationMembership(EntityId("membership.drill"), w.playerId, org.id, 0), fleets = w.fleets + base), ships, null, base, b, other)
    }
    const val LAB = 16

    private fun arena(w: WorldState, own: List<Ship>, wings: List<AirGroup>?, fleet: Fleet, red: List<EntityId>, side: Allegiance, most: Int = Int.MAX_VALUE): WorldState {
        val foe = w.factions.first { it.allegiance == side }
        val ships = red.mapIndexed { i, hull -> Ship(EntityId("ship.drill-red-$i"), "Übungsgegner ${i + 1}", hull, RED, null, 100, 0) }
        fun squads(list: List<Ship>, faction: EntityId, tag: String, limit: Int): List<AirGroup> { var left = limit; return list.flatMap { ship ->
            val specs = SquadronCatalog.specs.values.filter { it.allegiance == NavalCatalog.profiles.getValue(ship.hullId).allegiance && it.duty != SquadronRole.TRANSPORT }.sortedBy { it.id.value }; var room = ship.profile.hangar; var n = 0
            buildList { while (specs.isNotEmpty() && n < 6) { val spec = specs[n % specs.size]; if (spec.hangarSlots > room || left <= 0) break; room -= spec.hangarSlots; val strength = minOf(spec.maxStrength, left); left -= strength
                add(AirGroup(EntityId("wing.drill-$tag-${ship.id.value.substringAfterLast('-')}-$n"), "${spec.name} ${n + 1}", spec.id, faction, ship.id, fleet.systemId, strength, spec.maxStrength)); n++ } } } }
        val blue = wings?.map { it.copy(strength = it.maxStrength, pilots = it.maxStrength, damaged = 0, readiness = 100, fuel = 100, ammo = 100) } ?: squads(own, fleet.factionId, "blue", most)
        val keep = w.squadrons.filter { s -> blue.none { it.id == s.id } }
        val others = w.ships.filterNot { s -> own.any { it.id == s.id } }
        val battle = SpaceBattle(BATTLE, fleet.systemId, w.hour, w.hour + 4, BattlePhase.entries.first(), fleet.factionId, foe.id, setOf(fleet.id), setOf(RED), initialAttackerShips = own.size, initialDefenderShips = ships.size)
        return w.copy(ships = others + own + ships, squadrons = keep + blue + squads(ships, foe.id, "red", most), fleets = w.fleets.map { if (it.id == fleet.id) it.copy(voyage = null) else it } + Fleet(RED, "Übungsgegner", foe.id, fleet.systemId),
            battles = w.battles + battle, tactical = null, people = w.people.map { if (it.id == w.playerId) it.copy(locationId = fleet.systemId, aboard = fleet.id) else it }, journeys = w.journeys.filterNot { it.personId == w.playerId })
    }

    /** The battle on the copy, ready to be led or to be run by the staff. */
    /** In the laboratory only the ships count: both sides shoot equally well, whoever commands them. */
    fun session(arena: WorldState): TacticalSession = TacticalEngine.begin(arena, arena.battles.single { it.id == BATTLE }, arena.playerId).let { s ->
        if (s.units.any { it.fleetId == BLUE }) s.copy(units = s.units.map { it.copy(power = 100) }) else s }
    private val BLUE = EntityId("fleet.drill-blue")

    internal fun genuine(w: WorldState, o: LegacyOrder.DrillLed) = o.session.finished && o.session.battleId == BATTLE && o.session.units.filter { it.warship && it.fleetId == o.fleet }.map { it.id }.toSet() == w.warships(o.fleet).map { it.id }.toSet()

    fun won(s: TacticalSession): Boolean {
        fun left(own: Boolean) = s.units.filter { it.warship && it.active && (it.attacker == s.playerAttacks) == own }
        val a = left(true); val b = left(false)
        return if (a.isNotEmpty() && b.isEmpty()) true else if (a.isEmpty()) false else a.sumOf { it.hull.toLong() } > b.sumOf { it.hull.toLong() } }

    fun hull(s: TacticalSession, own: Boolean): Int { val list = s.units.filter { it.warship && (it.attacker == s.playerAttacks) == own }; val max = list.sumOf { it.hullMax.toLong() }.coerceAtLeast(1); return (list.sumOf { if (it.escaped) 0L else it.hull.toLong() } * 100 / max).toInt() }

    /** One sentence that follows from what the session has counted. */
    fun lesson(s: TacticalSession): String { val own = s.units.filter { it.attacker == s.playerAttacks }; val foe = s.units.filter { it.attacker != s.playerAttacks }
        val wings = own.filter { it.squadron }; val lost = wings.sumOf { TacticalEngine.craftsMax(it) - TacticalEngine.crafts(it) }; val all = wings.sumOf { TacticalEngine.craftsMax(it) }
        val down = s.marks.filter { m -> m.kind == MarkKind.SHIELDS_DOWN && own.any { it.id == m.unit } }.map { it.unit }.distinct().size; val seen = s.marks.filter { it.kind == MarkKind.SEEN }.minOfOrNull { it.tick }
        val main = s.tallies.filter { it.attacker == s.playerAttacks }.maxByOrNull { it.hullDamage + it.shieldDamage }
        return when {
            all > 0 && lost * 2 > all -> "Die Staffeln haben $lost von $all Maschinen verloren. Mit Abfangen oder Eskorte kommen mehr zurück."
            down >= 2 -> "Bei $down Schiffen sind die Schilde ausgefallen. Wer sich zurückziehen und laden kann, hält länger durch."
            foe.any { it.squadron && it.active } && own.none { it.squadron } -> "Ohne eigene Staffeln kamen die gegnerischen Jäger ungestört heran."
            seen != null && seen > 400 -> "Der Gegner wurde erst nach ${seen / 10} Sekunden erkannt. Staffeln voraus sehen früher."
            main != null -> "Den größten Schaden machte: ${main.type.label}, ${main.hits} Treffer aus ${main.bolts} Schüssen."
            else -> "Beide Seiten blieben auf Abstand."
        } }

    internal fun hold(w: WorldState, fleet: EntityId, kind: DrillKind, level: DrillLevel): WorldState =
        settle(w, fleet, kind, level, TacticalEngine.advance(TacticalEngine.delegate(session(stage(w, fleet, kind, level))), TacticalSession.MAX_TICKS), false)

    internal fun settle(w: WorldState, fleet: EntityId, kind: DrillKind, level: DrillLevel, s: TacticalSession, led: Boolean): WorldState {
        val f = w.fleet(fleet); val won = won(s); val gain = level.gain + if (won) 1 else 0
        val crew = w.shipsByFleet[fleet].orEmpty().mapNotNull { it.commanderId }.toSet(); val wings = w.fleetSquadrons(fleet).map { it.id }.toSet()
        val record = DrillRecord(EntityId("drill.run.${w.nextId}"), w.hour, fleet, f.name, kind, level, won, led, hull(s, true), hull(s, false), s.tick / TacticalSession.TICKS_PER_SECOND, gain, lesson(s))
        var x = w.copy(nextId = w.nextId + 1, people = w.people.map { p -> if (p.id in crew) p.copy(condition = p.condition.copy(experience = (p.condition.experience + gain).coerceAtMost(10_000))) else p },
            squadrons = w.squadrons.map { if (it.id in wings) it.copy(experience = (it.experience + gain).coerceAtMost(100)) else it })
        x = x.formed(w.playerId, stress = 2, experience = if (led) gain else 1).legacy { copy(drills = (drills + record).takeLast(DrillRecord.KEPT)) }
        // Three exercises with one fleet sharpen the player's own tactics by a point, up to sixty. War teaches the rest.
        if (led && x.legacy.drills.count { it.led } % 3 == 0 && x.player.skills[Skill.TACTICS] < 60) x = x.skilled(w.playerId, Skill.TACTICS, 1)
        crew.filter { it != w.playerId }.forEach { p -> if (x.bondWith(p) != null) x = x.bound(p, trust = 1, respect = if (won) 2 else 1) }
        return x.spendService(Resources(-DrillRecord.COST, 0, 0), record.id, LedgerReason.EXERCISE)
            .recordEvent(EventKind.TRAINING, record.id, "Übung", "${f.name}: ${kind.label}, ${level.label.lowercase()}. ${if (won) "Übungsziel erreicht" else "Übungsziel verfehlt"}, Rumpf ${record.ownHull} zu ${record.enemyHull} %", crew + w.playerId, setOfNotNull(f.organizationId), f.systemId)
    }
}

/** Works at bases the player answers for: paid at the start, built over days, kept up every week. */
object WorksDesk {
    /** The player holds a yard, a school or a base command at this place, or commands troops of its garrison. */
    fun leads(w: WorldState, system: EntityId): Boolean = w.system(system).controllerId == w.player.factionId && w.responsibilities(w.playerId).any { r -> r.yards.any { it.systemId == system } || r.facilities.any { it.systemId == system } }
    fun places(w: WorldState): List<StarSystem> = w.systems.filter { leads(w, it.id) }.sortedBy { it.name }
    fun at(w: WorldState, system: EntityId) = w.legacy.works.filter { it.systemId == system }

    private fun site(w: WorldState, kind: WorkKind, system: EntityId): EntityId? = when (kind) {
        WorkKind.DOCK -> w.shipyards.filter { it.systemId == system && it.factionId == w.player.factionId && it.slots < 4 }.maxWithOrNull(compareBy({ w.canCommission(w.playerId, it) }, { -it.slots }, { it.id.value }))?.id
        WorkKind.SCHOOL -> w.facilities.firstOrNull { it.systemId == system && it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) && it.slots < 4 }?.id
        else -> null
    }

    fun block(w: WorldState, kind: WorkKind, system: EntityId): String? = when {
        system !in w.systemsById || !leads(w, system) -> "Dazu brauchst du die Leitung einer Werft oder Ausbildungsstätte an diesem Ort."
        w.system(system).economy == null -> "Hier lebt niemand."
        system in w.blockades -> "Der Orbit ist gesperrt. Es kommt kein Material durch."
        at(w, system).any { it.kind == kind } -> "Das gibt es hier schon."
        at(w, system).size >= BaseWork.PER_SYSTEM -> "Mehr als ${BaseWork.PER_SYSTEM} Ausbauten trägt der Ort nicht."
        w.legacy.works.count { it.state == WorkState.BUILDING } >= BaseWork.BUILDING -> "Der Bautrupp arbeitet schon an ${BaseWork.BUILDING} Vorhaben."
        kind == WorkKind.HOUSING && w.system(system).economy!!.infrastructure >= 85 -> "Der Ort ist schon so gut ausgebaut, dass es nichts mehr bringt."
        kind == WorkKind.WATCH && w.system(system).economy!!.security >= 85 -> "Hier ist es bereits so sicher, wie ein Posten es machen kann."
        kind == WorkKind.DOCK && site(w, kind, system) == null -> "Hier gibt es keine Werft, die noch ein Dock braucht."
        kind == WorkKind.SCHOOL && site(w, kind, system) == null -> "Hier gibt es keine Ausbildungsstätte, die noch Platz hat."
        !w.rules.unlimitedResources && !w.account.balance.covers(kind.cost) -> "Das Dienstkonto reicht nicht."
        else -> null
    }

    internal fun build(w: WorldState, kind: WorkKind, system: EntityId): WorldState { val id = EntityId("work.run.${w.nextId}")
        return w.copy(nextId = w.nextId + 1).legacy { copy(works = works + BaseWork(id, kind, system, site(w, kind, system), w.hour, w.hour + kind.days * 24L)) }
            .spendService(Resources(0, 0, 0) - kind.cost, id, LedgerReason.WORKS).recordEvent(EventKind.PRODUCTION, id, "Ausbau", "${w.system(system).name}: ${kind.label} wird gebaut, fertig in ${kind.days} Tagen", setOf(w.playerId), systemId = system) }

    /** A building site gives back half of its material. What already runs is simply given up. */
    internal fun close(w: WorldState, id: EntityId): WorldState { val work = w.legacy.works.first { it.id == id }
        val x = w.legacy { copy(works = works.filterNot { it.id == id }) }.let { if (work.state == WorkState.RUNNING) undo(it, work) else it }
        return (if (work.state == WorkState.BUILDING) x.spendService(work.kind.cost.let { Resources(it.credits / 2, it.alloy / 2, it.fuel / 2) }, id, LedgerReason.WORKS) else x)
            .recordEvent(EventKind.PRODUCTION, id, "Ausbau", "${w.system(work.systemId).name}: ${work.kind.label} ${if (work.state == WorkState.BUILDING) "wird nicht weitergebaut" else "ist geschlossen"}", setOf(w.playerId), systemId = work.systemId) }

    private fun effect(w: WorldState, work: BaseWork): WorldState = when (work.kind) {
        WorkKind.DOCK -> w.copy(shipyards = w.shipyards.map { if (it.id == work.siteId) it.copy(slots = it.slots + 1, maxQueue = it.maxQueue + 1) else it })
        WorkKind.SCHOOL -> w.copy(facilities = w.facilities.map { if (it.id == work.siteId) it.copy(slots = it.slots + 1) else it })
        // The stock is the material that was paid for, not a gift.
        WorkKind.DEPOT -> w.stocked(work.systemId, work.kind.cost.alloy, work.kind.cost.fuel)
        else -> w
    }
    /** A slot that is in use stays until its work is done, so a closed dock never strands a ship. */
    private fun undo(w: WorldState, work: BaseWork): WorldState = when (work.kind) {
        WorkKind.DOCK -> w.copy(shipyards = w.shipyards.map { y -> if (y.id == work.siteId && y.slots > 1 && w.orders.count { it.shipyardId == y.id && it.status == OrderStatus.ACTIVE } < y.slots && w.orders.count { it.shipyardId == y.id } < y.maxQueue) y.copy(slots = y.slots - 1, maxQueue = y.maxQueue - 1) else y })
        WorkKind.SCHOOL -> w.copy(facilities = w.facilities.map { f -> if (f.id == work.siteId && f.slots > 1 && w.trainingOrders.count { it.facilityId == f.id && it.status == OrderStatus.ACTIVE } < f.slots) f.copy(slots = f.slots - 1) else f })
        else -> w
    }

    internal fun next(w: WorldState): Long? = w.legacy.works.filter { it.state == WorkState.BUILDING }.minOfOrNull { it.readyHour }

    internal fun tick(start: WorldState): WorldState { var w = start
        for (work in start.legacy.works.filter { it.state == WorkState.BUILDING && it.readyHour <= start.hour }) {
            w = effect(w, work).legacy { copy(works = works.map { if (it.id == work.id) it.copy(state = WorkState.RUNNING, paidUntil = w.hour + 7 * 24) else it }) }
                .recordEvent(EventKind.REBUILT, work.id, "Ausbau fertig", "${w.system(work.systemId).name}: ${work.kind.label} ist in Betrieb", setOf(w.playerId), systemId = work.systemId) }
        return w }

    internal fun day(start: WorldState): WorldState { var w = start
        for (old in start.legacy.works) {
            var work = old
            val place = w.system(work.systemId)
            // Whoever loses the world loses what was built there.
            if (place.controllerId != w.player.factionId) { w = w.legacy { copy(works = works.filterNot { it.id == work.id }) }.recordEvent(EventKind.PRODUCTION, work.id, "Verloren", "${place.name}: ${work.kind.label} ist mit dem System verloren", setOf(w.playerId), systemId = place.id); continue }
            if (work.state == WorkState.BUILDING) { if (place.id in w.blockades) w = w.put(work.copy(readyHour = work.readyHour + 24)); continue }
            if (work.paidUntil <= w.hour) { val able = w.rules.unlimitedResources || w.account.balance.credits >= work.kind.upkeep
                if (able) w = w.spendService(Resources(-work.kind.upkeep, 0, 0), work.id, LedgerReason.WORKS)
                work = work.copy(state = if (able) WorkState.RUNNING else WorkState.RESTING, paidUntil = w.hour + 7 * 24); w = w.put(work) }
            if (work.state == WorkState.RESTING) continue
            val e = w.system(work.systemId).economy ?: continue
            w = when (work.kind) {
                WorkKind.WATCH -> if (e.security < 85) w.better(work.systemId, security = 1) else w
                WorkKind.HOUSING -> if (e.infrastructure < 85 && w.hour / 24 % 2 == 0L) w.better(work.systemId, infrastructure = 1) else w
                WorkKind.SICKBAY -> w.copy(people = w.people.map { p -> if (p.locationId == work.systemId && p.condition.health < 100) p.copy(condition = p.condition.copy(health = (p.condition.health + 3).coerceAtMost(100))) else p },
                    groundFormations = w.groundFormations.map { g -> if (g.systemId == work.systemId && g.factionId == w.player.factionId && g.embarkedFleetId == null && g.supply >= 50 && w.activeGroundOpFor(g.id) == null && g.readiness < 95) g.copy(readiness = g.readiness + 1, morale = minOf(100, g.morale + 1)) else g })
                else -> w
            }
        }
        return w }

    private fun WorldState.put(work: BaseWork) = legacy { copy(works = works.map { if (it.id == work.id) work else it }) }
}
