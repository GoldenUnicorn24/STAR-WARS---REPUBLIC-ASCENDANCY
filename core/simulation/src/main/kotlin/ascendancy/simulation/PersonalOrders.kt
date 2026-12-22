package ascendancy.simulation

import ascendancy.model.*

/** Personal movement, first meetings, offered commissions and routine jobs for deputies. */
object TravelRules {
    private const val FARE = 20L

    data class Trip(val legs: List<EntityId>, val hours: Int, val fare: Long)

    /** Trips a running assignment requires are paid by the service. Everything else is private money. */
    fun official(w: WorldState, person: EntityId, destination: EntityId): Boolean {
        val duty = w.service.active?.takeIf { person == w.playerId && !it.phase.terminal } ?: return false
        return duty.steps.any { it.system == destination }
    }

    fun quote(w: WorldState, person: EntityId, destination: EntityId): Quote<Trip> {
        val traveller = w.peopleById[person] ?: return Quote.Blocked(Rejection.INVALID)
        if (destination !in w.systemsById) return Quote.Blocked(Rejection.INVALID)
        if (person in w.captivity) return Quote.Blocked(Rejection.CAPTIVE)
        if (w.travelling(person)) return Quote.Blocked(Rejection.IN_TRANSIT)
        val fleet = traveller.aboard?.let { w.fleetsById[it] }
        if (fleet != null && fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (fleet != null && w.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (traveller.locationId == destination) return Quote.Blocked(Rejection.ALREADY_THERE)
        val path = Rules.shortestPath(w, traveller.factionId, traveller.locationId, destination) ?: return Quote.Blocked(Rejection.NO_ROUTE)
        val free = official(w, person, destination) || w.rules.unlimitedResources && person == w.playerId
        val fare = if (free) 0 else FARE * (path.legs.size - 1)
        val purse = w.accounts.find { it.id == traveller.accountId }?.balance?.credits ?: 0
        return if (purse < fare) Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES) else Quote.Available(Trip(path.legs, path.hours, fare))
    }

    fun board(w: WorldState, person: EntityId, fleetId: EntityId?): Rejection? {
        val traveller = w.peopleById[person] ?: return Rejection.INVALID
        if (person in w.captivity) return Rejection.CAPTIVE
        if (w.travelling(person)) return Rejection.IN_TRANSIT
        val current = traveller.aboard?.let { w.fleetsById[it] }
        if (current != null) {
            if (current.voyage != null) return Rejection.IN_TRANSIT
            if (w.inBattle(current)) return Rejection.IN_BATTLE
        }
        if (fleetId == null) return if (traveller.aboard == null) Rejection.INVALID else null
        val fleet = w.fleetsById[fleetId] ?: return Rejection.INVALID
        return when {
            traveller.aboard == fleetId -> Rejection.ALREADY_EXISTS
            !w.canCommand(person, fleet) -> Rejection.AUTHORITY
            w.shipsByFleet[fleetId].isNullOrEmpty() -> Rejection.INVALID
            fleet.voyage != null -> Rejection.IN_TRANSIT
            fleet.systemId != traveller.locationId -> Rejection.NOT_PRESENT
            else -> null
        }
    }

    internal fun depart(w: WorldState, person: EntityId, trip: Trip): WorldState {
        val traveller = w.peopleById.getValue(person)
        return w.copy(
            nextId = w.nextId + 1,
            journeys = w.journeys + Journey(EntityId("journey.run.${w.nextId}"), person, trip.legs, w.hour, w.hour + trip.hours),
            people = w.people.map { if (it.id == person) it.copy(aboard = null) else it },
            accounts = if (trip.fare == 0L) w.accounts else w.accounts.map {
                if (it.id == traveller.accountId) it.copy(balance = it.balance - Resources(trip.fare, 0, 0)) else it
            },
        )
    }

    internal fun arrive(start: WorldState): WorldState {
        val arrived = start.journeys.filter { it.arrivalHour <= start.hour }
        if (arrived.isEmpty()) return start
        val places = arrived.associate { it.personId to it.legs.last() }
        var w = start.copy(journeys = start.journeys - arrived.toSet(),
            people = start.people.map { p -> places[p.id]?.let { p.copy(locationId = it) } ?: p })
        places[w.playerId]?.let { place ->
            w = w.recordEvent(EventKind.PERSONNEL_RECORD, arrived.first { it.personId == w.playerId }.id, "Reise",
                "Ankunft auf ${w.system(place).name}", setOf(w.playerId), systemId = place)
        }
        return w
    }

    /** People with a life of their own change place now and then, on the same routes and in the same time as everyone. */
    internal fun wander(start: WorldState): WorldState {
        var w = start
        val day = w.hour / GalacticCalendar.DAY
        for (encounter in w.encounters.filter { it.authored }) {
            val person = w.peopleById[encounter.personId] ?: continue
            if (person.id == w.playerId || w.travelling(person.id) || w.rendezvous.any { it.personId == person.id } || w.servicePlan.open.any { it.personId == person.id } || w.ships.any { it.commanderId == person.id } ||
                ServicePosts.current(w, person.id) != null || w.wish?.let { it.personId == person.id && it.orderedBy != null } == true) continue
            val random = kotlin.random.Random(w.seed xor day * 31 xor person.id.value.hashCode().toLong())
            if (day % 12 != Math.floorMod(person.name.hashCode(), 12).toLong()) continue
            val post = w.membershipsByPerson[person.id].orEmpty().firstNotNullOfOrNull { w.organizationsById[it.organizationId]?.systemId }
            val near = w.routesBySystem[person.locationId].orEmpty().map { if (it.from == person.locationId) it.to else it.from }
            val places = (listOfNotNull(post, post, person.origin) + near).filter { it != person.locationId }
            val choice = places.getOrNull(if (places.isEmpty()) 0 else random.nextInt(places.size)) ?: continue
            val trip = (quote(w, person.id, choice) as? Quote.Available)?.value ?: continue
            w = depart(w, person.id, trip)
        }
        return w
    }
}

enum class MeetingAnswer(val label: String) { OPEN("Offen zugehen"), RESERVED("Höflich bleiben"), DECLINE("Weitergehen") }

object EncounterDesk {
    private const val WINDOW = 72L
    private const val RECALL_AFTER = 14 * GalacticCalendar.DAY

    /** The meeting waiting for an answer, if any. */
    fun open(w: WorldState): Encounter? = w.encounters.find { it.phase == EncounterPhase.ELIGIBLE }

    fun opening(w: WorldState, e: Encounter): String {
        val place = w.systemsById[e.systemId]?.name.orEmpty()
        return when (e.kind) {
            MeetingKind.BRIEFING -> "Bei der ersten Lagebesprechung auf $place bleibt nach der Vorstellung jemand aus deiner Einheit am Kartentisch stehen."
            MeetingKind.ACADEMY -> "Im Dienstgebäude auf $place fragt dich jemand nach dem Weg. Ihr tragt dasselbe Abzeichen."
            MeetingKind.SERVICE -> "Beim Abschluss deines Auftrags auf $place nimmt dich jemand beiseite und stellt eine kluge Frage."
            MeetingKind.ENEMY -> "Nach dem Gefecht über $place öffnet die Gegenseite einen Kanal. Es geht um die Bergung Verletzter."
            else -> "Am Transitterminal auf $place teilt ihr euch den letzten freien Tisch."
        }
    }

    private fun update(w: WorldState, e: Encounter) = w.copy(encounters = w.encounters.map { if (it.id == e.id) e else it })

    private fun notify(w: WorldState, e: Encounter, text: String): WorldState = w.copy(nextId = w.nextId + 1, dispatches = w.dispatches +
        Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.ENCOUNTER, w.playerId, e.systemId, text, e.id))

    private fun offer(w: WorldState, e: Encounter, system: EntityId, cause: EntityId?): WorldState {
        val next = e.copy(phase = EncounterPhase.ELIGIBLE, systemId = system, causeId = cause, eligibleHour = w.hour)
        return notify(update(w, next), next, opening(w, next))
    }

    internal fun tick(start: WorldState): WorldState {
        var w = start
        for (e in start.encounters) {
            when (e.phase) {
                EncounterPhase.PLANNED -> {
                    if (w.hour < e.opensHour) continue
                    if (w.hour >= e.closesHour) { w = update(w, e.copy(phase = EncounterPhase.CLOSED)); continue }
                    if (e.kind != MeetingKind.CHANCE && e.kind != MeetingKind.ACADEMY && e.kind != MeetingKind.BRIEFING || !w.together(w.playerId, e.personId)) continue
                    val place = w.player.locationId
                    val shared = w.membershipsByPerson[e.personId].orEmpty().any { m -> CareerRules.membership(w, w.playerId, m.organizationId) != null }
                    if (e.kind == MeetingKind.CHANCE || shared) w = offer(w, e, place, null)
                }
                EncounterPhase.ELIGIBLE -> {
                    val gone = w.hour - (e.eligibleHour ?: w.hour) >= WINDOW || e.kind != MeetingKind.ENEMY && !w.together(w.playerId, e.personId)
                    // Missed, not failed: the same two people can cross paths again later.
                    if (gone) w = update(w, e.copy(phase = EncounterPhase.PLANNED, systemId = null, causeId = null, eligibleHour = null,
                        opensHour = w.hour + 7 * GalacticCalendar.DAY))
                }
                EncounterPhase.MET -> {
                    val due = w.hour - (e.metHour ?: w.hour) >= RECALL_AFTER
                    val person = w.peopleById[e.personId]
                    if (due && person != null && w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == person.id } &&
                        (w.together(w.playerId, person.id) || w.hour - (e.metHour ?: 0) >= 40 * GalacticCalendar.DAY)) w = recall(w, e, person)
                }
                else -> Unit
            }
        }
        return w
    }

    /** A finished assignment in the place where the person works or stays. */
    internal fun afterDuty(w: WorldState, duty: Duty): WorldState {
        val e = w.encounters.find { it.phase == EncounterPhase.PLANNED && it.kind == MeetingKind.SERVICE } ?: return w
        if (w.hour < e.opensHour || duty.phase != DutyPhase.SUCCESS && duty.phase != DutyPhase.PARTIAL) return w
        if (!w.together(w.playerId, e.personId) || w.peopleById[e.personId]?.factionId != w.player.factionId) return w
        return offer(w, e, w.player.locationId, EntityId("duty.${duty.serial}"))
    }

    /** Both were in this battle, on opposite sides, and both ships or fleets came out of it. */
    internal fun afterBattle(before: WorldState, w: WorldState, report: BattleReport): WorldState {
        val e = w.encounters.find { it.phase == EncounterPhase.PLANNED && it.kind == MeetingKind.ENEMY } ?: return w
        val fleet = before.player.aboard ?: return w
        val ship = before.ships.find { it.commanderId == e.personId } ?: return w
        val opposed = fleet in report.attackerFleetIds && ship.fleetId in report.defenderFleetIds ||
            fleet in report.defenderFleetIds && ship.fleetId in report.attackerFleetIds
        if (!opposed || w.ships.none { it.id == ship.id } || w.shipsByFleet[fleet].isNullOrEmpty()) return w
        return offer(w, e, report.systemId, report.id)
    }

    internal fun answer(w: WorldState, order: SocietyOrder.Meet): OrderResult {
        val e = w.encounters.find { it.id == order.encounter } ?: return OrderResult.Refused(Rejection.INVALID)
        if (e.phase != EncounterPhase.ELIGIBLE || order.actor != w.playerId) return OrderResult.Refused(Rejection.INVALID)
        val person = w.peopleById[e.personId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.answer == MeetingAnswer.DECLINE) {
            val closed = update(w, e.copy(phase = EncounterPhase.CLOSED))
            return OrderResult.Applied(closed.recordEvent(EventKind.PERSONNEL_RECORD, order.id, "Begegnung", "Du gehst deiner Wege.", setOf(w.playerId)))
        }
        // Their view depends on who they are and where you stand, not on the fact that you wrote them.
        val mood = person.personality.empathy / 2 + w.player.skills[Skill.DIPLOMACY] / 4 - person.condition.stress / 3 +
            (if (order.answer == MeetingAnswer.OPEN) person.personality.risk / 6 else person.personality.integrity / 8) -
            (if (e.kind == MeetingKind.ENEMY) 14 else 0)
        val warm = mood >= 38
        val known = w.relationshipsByPerson[w.playerId].orEmpty().find { it.to == person.id }
        val base = if (warm) 18 else 6
        fun bond(id: Long, from: EntityId, to: EntityId, trust: Int) = Relationship(EntityId("relation.run.$id"), from, to,
            trust = trust, sympathy = base + if (order.answer == MeetingAnswer.OPEN) 4 else 0, respect = base + if (order.answer == MeetingAnswer.RESERVED) 4 else 0,
            types = setOf(RelationshipType.ACQUAINTANCE), lastInteractionHour = w.hour, cooldownUntil = w.hour + 24)
        val relations = if (known != null) w.relationships else w.relationships +
            bond(w.nextId, w.playerId, person.id, base) + bond(w.nextId + 1, person.id, w.playerId, if (warm) base - 2 else 3)
        val kind = if (warm) EventKind.RELATIONSHIP else EventKind.CONFLICT
        fun meeting(p: Person, other: EntityId) = p.remembering(CharacterMemory(w.hour, other, kind, if (warm) 6 else -1, e.systemId))
        val met = update(w.copy(nextId = w.nextId + 2, relationships = relations, people = w.people.map {
            when (it.id) { w.playerId -> meeting(it, person.id); person.id -> meeting(it, w.playerId); else -> it }
        }), e.copy(phase = EncounterPhase.MET, metHour = w.hour))
        return OrderResult.Applied(met.recordEvent(kind, order.id, "Begegnung",
            if (warm) "${person.name} und du kommen ins Gespräch." else "${person.name} bleibt auf Abstand. Ihr kennt jetzt eure Namen.",
            setOf(w.playerId, person.id), systemId = e.systemId))
    }

    private fun recall(w: WorldState, e: Encounter, person: Person): WorldState {
        val place = w.systemsById[e.systemId]?.name ?: "eurer ersten Begegnung"
        val text = when (e.kind) {
            MeetingKind.CHILDHOOD -> "${person.name} schreibt dir zum ersten Mal seit der Kindheit auf $place. Die Gesichter von damals sind noch da."
            MeetingKind.FRIENDS -> "${person.name} fragt, ob du noch an eure Abende vor dem Krieg denkst."
            MeetingKind.PROFESSIONAL -> "${person.name} kommt auf den gemeinsamen Lehrgang zurück und hat eine fachliche Frage, die keine ist."
            MeetingKind.BRIEFING -> "${person.name} spricht die erste Besprechung auf $place an. Der Kartentisch steht noch immer schief."
            MeetingKind.EXISTING -> "${person.name} erinnert dich daran, wie ihr euch auf $place ein gemeinsames Ziel gesetzt habt."
            MeetingKind.ENEMY -> "${person.name} meldet sich über einen neutralen Kanal. Seit dem Gefecht über $place geht die Frage nicht weg, wozu es gut war."
            MeetingKind.SERVICE -> "${person.name} kommt auf euren gemeinsamen Auftrag auf $place zurück und bittet um deinen Rat."
            else -> "${person.name} spricht dich auf den Tag auf $place an. Den Tisch habt ihr beide nicht vergessen."
        }
        val next = notify(update(w, e.copy(phase = EncounterPhase.RECALLED)), e, text)
        return next.copy(relationships = next.relationships.map {
            if (setOf(it.from, it.to) == setOf(w.playerId, person.id)) it.copy(sympathy = (it.sympathy + 4).coerceAtMost(100)) else it
        }).recordEvent(EventKind.RELATIONSHIP, e.id, "Erinnerung", text, setOf(w.playerId, person.id))
    }
}

/** A military command offered next to the Order's own ranks. The player may always decline and stay in the temple. */
object CommissionBoard {
    data class Offer(val post: Position, val rank: Rank, val issuer: EntityId?, val reason: String?)

    fun offer(w: WorldState): Offer? {
        val jedi = CareerRules.membership(w, w.playerId, JointCommand.jediOrder) ?: return null
        val level = w.ranksById[jedi.rankId]?.level ?: return null
        val held = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { it.positionId }.toSet()
        if (JointCommand.general in held) return null
        val knight = level >= 3
        val post = w.positionsById[if (knight) JointCommand.general else JointCommand.fieldCommander] ?: return null
        if (post.id in held || level < 2) return null
        val rank = w.ranksById[post.requiredRankId] ?: return null
        val issuer = w.people.firstOrNull { it.id != w.playerId && w.hasMandate(it.id, post.organizationId, Permission.APPOINT) }?.id
        val age = GalacticCalendar.age(w.player, w.hour)
        val condition = w.player.condition
        val service = w.hour - jedi.joinedHour
        val reason = when {
            JointCommand.knight !in held && knight || held.none { w.positionsById[it]?.organizationId == JointCommand.jediOrder } -> "Aktiver Ordensdienst fehlt"
            post.id in w.appointmentsByPosition -> "Stelle besetzt"
            issuer == null -> "Keine Ernennungsbefugnis verfügbar"
            age < 18 -> "Für ein militärisches Mandat zu jung"
            !w.service.qualified -> "Fachqualifikation fehlt"
            knight && service < rank.serviceHours -> "Dienstzeit im Orden: $service/${rank.serviceHours} h"
            knight && condition.experience < rank.experience -> "Erfahrung: ${condition.experience}/${rank.experience}"
            knight && jedi.assessment < rank.assessment -> "Beurteilung: ${jedi.assessment}/${rank.assessment}"
            condition.reputation < 15 -> "Mindestens 15 Ruf nötig"
            w.service.active != null -> "Erst den laufenden Auftrag abschließen"
            w.hour < w.service.commissionAfter -> "Nach deiner Absage wird das Angebot frühestens in ${(w.service.commissionAfter - w.hour + 23) / 24} Tagen erneuert"
            else -> null
        }
        return Offer(post, rank, issuer, reason)
    }

    internal fun answer(w: WorldState, order: SocietyOrder.Commission): OrderResult {
        val offer = offer(w)
        if (offer == null || order.actor != w.playerId || order.position != offer.post.id || offer.reason != null || offer.issuer == null) {
            return OrderResult.Refused(Rejection.QUALIFICATIONS)
        }
        if (!order.accept) return OrderResult.Applied(w.copy(service = w.service.copy(commissionAfter = w.hour + 30 * GalacticCalendar.DAY))
            .recordEvent(EventKind.PERSONNEL_RECORD, order.id, offer.post.name, "${w.player.name} bleibt im Orden und lehnt das Kommando ab.", setOf(w.playerId)))
        // One command at a time inside the same organization: the general hands over the regiment's post.
        val previous = w.appointmentsByPerson[w.playerId].orEmpty().filter { w.positionsById[it.positionId]?.organizationId == offer.post.organizationId }
        val base = w.copy(appointments = w.appointments - previous.toSet(), nextId = w.nextId + 2)
        val exclusive = offer.post.exclusive && base.appointmentsByPerson[w.playerId].orEmpty().any {
            it.active(w.hour) && w.positionsById[it.positionId]?.exclusive == true
        }
        if (exclusive) return OrderResult.Refused(Rejection.INCOMPATIBLE_POST)
        val next = base.commissioned(w.playerId, offer.post.id, EntityId("office.run.${w.nextId}"), EntityId("membership.run.${w.nextId + 1}"))
        return OrderResult.Applied(next.recordEvent(EventKind.APPOINTMENT, order.id, offer.post.name,
            "${w.player.name} übernimmt als ${offer.rank.name}: ${offer.post.name}", setOf(w.playerId, offer.issuer), setOf(offer.post.organizationId)))
    }
}

/** Routine jobs. The deputy acts with their own authority, through the same orders and the same accounts. */
object RoutineDesk {
    val limits = listOf(Resources(800, 20, 60), Resources(2_500, 60, 200), Resources(6_000, 140, 400))

    fun deputies(w: WorldState, fleet: Fleet): List<Person> =
        w.people.filter { it.id != w.playerId && it.factionId == fleet.factionId && it.important && w.canCommand(it.id, fleet) }

    fun check(w: WorldState, order: SocietyOrder.Assign): Rejection? {
        val fleet = w.fleetsById[order.fleet] ?: return Rejection.INVALID
        if (!w.canCommand(order.actor, fleet)) return Rejection.AUTHORITY
        if (order.deputy == order.actor || order.deputy !in w.peopleById) return Rejection.INVALID
        if (!w.canCommand(order.deputy, fleet)) return Rejection.QUALIFICATIONS
        if (order.limit !in limits || order.days !in 1..60 || order.kind !in RoutineKind.SINGLE) return Rejection.INVALID
        if (w.standingOrders.any { it.fleetId == fleet.id && it.kind == order.kind && it.status == RoutineStatus.ACTIVE }) return Rejection.ALREADY_EXISTS
        return null
    }

    internal fun assign(w: WorldState, order: SocietyOrder.Assign): OrderResult {
        check(w, order)?.let { return OrderResult.Refused(it) }
        val job = StandingOrder(EntityId("routine.run.${w.nextId}"), order.actor, order.deputy, order.fleet, order.kind, order.limit,
            startHour = w.hour, endsHour = w.hour + order.days * GalacticCalendar.DAY, report = "Beginnt mit der nächsten Tagesbesprechung.")
        val closed = w.standingOrders.filter { it.status != RoutineStatus.ACTIVE }.takeLast(15)
        return OrderResult.Applied(w.copy(nextId = w.nextId + 1,
            standingOrders = closed + w.standingOrders.filter { it.status == RoutineStatus.ACTIVE } + job)
            .recordEvent(EventKind.DELEGATION, order.id, order.kind.label,
                "${w.peopleById.getValue(order.deputy).name} übernimmt: ${order.kind.label} · ${w.fleet(order.fleet).name}", setOf(order.actor, order.deputy)))
    }

    internal fun revoke(w: WorldState, order: SocietyOrder.Revoke): OrderResult {
        val job = w.standingOrders.find { it.id == order.routine } ?: return OrderResult.Refused(Rejection.INVALID)
        if (job.status != RoutineStatus.ACTIVE) return OrderResult.Refused(Rejection.INVALID)
        if (job.grantorId != order.actor && (job.scope != null || w.fleetsById[job.fleetId]?.let { w.canCommand(order.actor, it) } != true)) return OrderResult.Refused(Rejection.AUTHORITY)
        return OrderResult.Applied(close(w, job.copy(report = "Widerrufen. ${job.completed} Maßnahmen bleiben wirksam."), RoutineStatus.REVOKED))
    }

    internal fun close(w: WorldState, job: StandingOrder, status: RoutineStatus): WorldState {
        val done = job.copy(status = status)
        if (job.scope != null) return w.copy(nextId = w.nextId + 1, standingOrders = w.standingOrders.map { if (it.id == job.id) done else it },
            dispatches = w.dispatches + Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.ROUTINE, job.deputyId, w.peopleById[job.deputyId]?.locationId, "Vollmacht · ${status.label}. ${job.report}", job.id))
        val fleet = w.fleetsById[job.fleetId]
        return w.copy(nextId = w.nextId + 1, standingOrders = w.standingOrders.map { if (it.id == job.id) done else it },
            dispatches = w.dispatches + Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.ROUTINE, job.deputyId, fleet?.systemId,
                "${job.kind.label} · ${fleet?.name ?: "Verband aufgelöst"} · ${status.label}. ${job.report}", job.id))
    }

    internal fun day(start: WorldState): WorldState {
        var w = start
        for (job in start.standingOrders.filter { it.status == RoutineStatus.ACTIVE }) {
            if (job.scope != null) { w = MandateDesk.day(w, job); continue }
            val fleet = w.fleetsById[job.fleetId]
            if (fleet == null || !w.canCommand(job.grantorId, fleet) && !Custody.absent(w, job.grantorId) || !w.canCommand(job.deputyId, fleet)) {
                w = close(w, job.copy(report = "Auftrag oder Vertretung hat kein gültiges Mandat mehr."), RoutineStatus.INVALID); continue
            }
            if (w.hour >= job.endsHour) { w = close(w, job.copy(report = "Frist abgelaufen nach ${job.completed} Maßnahmen."), RoutineStatus.DONE); continue }
            if (fleet.voyage != null || w.inBattle(fleet)) continue
            var current = job
            var blocked: Rejection? = null
            var waiting = false
            for (ship in w.shipsByFleet[fleet.id].orEmpty()) {
                val need = if (job.kind == RoutineKind.SUPPLY) ship.systems.supply < 90 else ship.damage >= 10
                if (!need) continue
                if (w.inRepair(ship)) { waiting = true; continue }
                val yard = if (job.kind == RoutineKind.SUPPLY) null else
                    w.shipyards.firstOrNull { it.systemId == fleet.systemId && it.factionId == fleet.factionId && w.canCommission(job.deputyId, it) }?.id
                if (job.kind == RoutineKind.REPAIR && yard == null) { blocked = Rejection.NOT_PRESENT; break }
                val order = Maintain(EntityId("cmd.routine-${job.id.value.substringAfterLast('.')}-${w.nextId}"), job.deputyId, ship.id, yard)
                val plan = when (val quote = NavalRules.service(w, order)) { is Quote.Available -> quote.value; is Quote.Blocked -> { blocked = quote.reason; null } } ?: continue
                val spent = current.spent + plan.cost
                if (!job.limit.covers(spent)) { blocked = Rejection.MANDATE_LIMIT; break }
                val result = Simulation.dispatch(w, order)
                if (result !is OrderResult.Applied) continue
                current = current.copy(spent = spent, completed = current.completed + 1, report = "Zuletzt: ${ship.name}")
                // The deputy's daily paperwork is not part of the player's command history.
                w = result.world.copy(acceptedCommands = w.acceptedCommands)
                if (yard != null) waiting = true
            }
            w = w.copy(standingOrders = w.standingOrders.map { if (it.id == job.id) current else it })
            when {
                blocked == Rejection.MANDATE_LIMIT -> w = close(w, current.copy(report = "${current.completed} Maßnahmen, der nächste Posten übersteigt den Rahmen."), RoutineStatus.EXHAUSTED)
                blocked != null -> w = w.copy(standingOrders = w.standingOrders.map { if (it.id == job.id) it.copy(report = if (blocked == Rejection.NOT_PRESENT)
                    "Wartet: keine eigene Werft vor Ort." else "Wartet: Mittel oder Werftplatz fehlen.") else it })
                !waiting -> w = close(w, current.copy(report = "${current.completed} Maßnahmen, alle Schiffe in Ordnung."), RoutineStatus.DONE)
            }
        }
        return w
    }
}
