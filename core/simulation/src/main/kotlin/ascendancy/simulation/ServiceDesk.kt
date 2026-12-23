package ascendancy.simulation

import ascendancy.model.*
import ascendancy.model.assignment.Arrival
import kotlin.random.Random

/** Agreed duty with other people, and the steps of the opening day. The interface only sends these, nothing changes the plan directly. */
sealed interface ServiceOrder : Order {
    data class Plan(override val id: EntityId, override val actor: EntityId, val person: EntityId, val kind: ServiceDateKind, val hour: Long, val focus: MentoringFocus? = null) : ServiceOrder
    data class Postpone(override val id: EntityId, override val actor: EntityId, val date: EntityId, val hours: Int = 24) : ServiceOrder
    data class Cancel(override val id: EntityId, override val actor: EntityId, val date: EntityId) : ServiceOrder
    /** The other person does it alone and reports back. Needs the authority of their own office. */
    data class HandOver(override val id: EntityId, override val actor: EntityId, val date: EntityId) : ServiceOrder
    data class Acknowledge(override val id: EntityId, override val actor: EntityId) : ServiceOrder
    data class Receive(override val id: EntityId, override val actor: EntityId, val welcome: Welcome) : ServiceOrder
    /** Ends the opening day, after the review or at any earlier point. The assignment itself stays as it is. */
    data class CloseDay(override val id: EntityId, override val actor: EntityId) : ServiceOrder
    /** Agrees on a goal for the coming days, see [PathDesk]. */
    data class BeginPath(override val id: EntityId, override val actor: EntityId, val person: EntityId) : ServiceOrder
    data class Assess(override val id: EntityId, override val actor: EntityId, val person: EntityId, val verdict: PathVerdict) : ServiceOrder
}

/**
 * The plan of shared duty. A date is only made if both can keep it, it takes its hours of the campaign, and its result comes from the people:
 * skill, strain and character decide. Lessons run through the same rules as every other lesson, see [LivingCompanionsDesk].
 */
object ServiceDesk {
    /** Nobody plans further ahead than this. */
    const val AHEAD = 14 * GalacticCalendar.DAY
    private const val STRAINED = 85

    // ---- who and what ----------------------------------------------------------------------------------------------

    private fun student(w: WorldState, person: EntityId) = w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == person && it.status == MentorStatus.ACTIVE }
    private fun jedi(w: WorldState, person: EntityId) = w.membershipsByPerson[person].orEmpty().any { it.organizationId == JointCommand.jediOrder }
    private fun offices(w: WorldState, person: EntityId) = w.appointmentsByPerson[person].orEmpty().filter { it.active(w.hour) }.mapNotNull { w.positionsById[it.positionId]?.organizationId }.toSet()

    /** People the player shares duty with: the own students, the own staff, and whoever was posted to the same office. */
    fun partners(w: WorldState): List<Person> {
        val own = offices(w, w.playerId)
        val posted = w.officialAssignments.map { it.companionId }.filter { person -> offices(w, person).any { it in own } }
        return (w.mentorRelationships.filter { it.mentorId == w.playerId && it.status == MentorStatus.ACTIVE }.map { it.studentId } + posted + ChatDesk.staff(w).map { it.id })
            .distinct().filter { it != w.playerId && it !in w.unmet && it !in w.captivity }.mapNotNull { w.peopleById[it] }
    }

    /** The unit an inspection looks at: troops first, otherwise the fleet the player leads at this place. */
    fun unit(w: WorldState, person: EntityId): EntityId? {
        val place = w.peopleById[person]?.locationId ?: return null
        val troops = w.groundFormations.filter { it.systemId == place && it.totalElements > 0 && w.canCommandGround(w.playerId, it) && w.autonomous(it.organizationId) == null && w.activeGroundOpFor(it.id) == null }
        return troops.maxWithOrNull(compareBy<GroundFormation> { it.commanderId == person }.thenBy { it.manpower })?.id
            ?: w.fleets.firstOrNull { it.systemId == place && it.voyage == null && w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() && !w.inBattle(it) }?.id
    }

    fun unitName(w: WorldState, unit: EntityId?) = w.formationsById[unit]?.name ?: w.fleetsById[unit]?.name

    /** People at the same place the player knows and does not teach. Whoever has no staff practises with them. */
    fun colleagues(w: WorldState): List<Person> = w.relationshipsByPerson[w.playerId].orEmpty().sortedWith(compareByDescending<Relationship> { it.trust + it.respect }.thenBy { it.to.value })
        .mapNotNull { w.peopleById[it.to] }.filter { p -> p.id !in w.unmet && p.id !in w.hidden && p.id !in w.captivity && student(w, p.id) == null && w.together(w.playerId, p.id) && w.membershipsByPerson[p.id].orEmpty().isNotEmpty() }.distinct().take(8)
    /** The organisation both serve in. */
    fun sameHouse(w: WorldState, person: EntityId): Organization? { val own = w.membershipsByPerson[w.playerId].orEmpty().map { it.organizationId }.toSet(); return w.membershipsByPerson[person].orEmpty().firstOrNull { it.organizationId in own }?.let { w.organizationsById[it.organizationId] } }
    /** Whose word counts before a vote. */
    private fun voices(w: WorldState) = if (w.council.seat == CouncilSeat.NONE) emptyList() else w.council.members.mapNotNull { w.peopleById[it.personId] }.filter { it.id != w.playerId && it.id !in w.captivity }
    /** Everybody there is some shared duty with, the own people first. */
    fun people(w: WorldState): List<Person> = (partners(w) + ChatDesk.supervisors(w) + colleagues(w) + voices(w)).distinct().filter { kinds(w, it.id).isNotEmpty() }

    /** The ships at this place that lack something, and the depot that can help. */
    fun needy(w: WorldState): Fleet? = w.fleets.filter { w.attended(it) && it.voyage == null && it.systemId == w.player.locationId && !w.inBattle(it) && w.system(it.systemId).controllerId == w.player.factionId }
        .filter { f -> w.warships(f.id).any { it.stock < 96 } }.minWithOrNull(compareBy({ f -> w.warships(f.id).minOf { it.stock } }, { it.id.value }))
    data class Filling(val ships: Map<EntityId, Int>, val alloy: Long, val fuel: Long)
    /** What the lists would bring: at most [gain] points for every ship, and never more than the depot holds. */
    fun filling(w: WorldState, fleet: EntityId, gain: Int): Filling {
        val stock = w.system(w.fleet(fleet).systemId).economy?.stock ?: return Filling(emptyMap(), 0, 0)
        val want = w.warships(fleet).associate { it.id to (100 - it.stock).coerceIn(0, gain) }.filterValues { it > 0 }; val points = want.values.sum(); if (points == 0) return Filling(emptyMap(), 0, 0)
        val part = minOf(100L, stock.fuel * 100 * 4 / points, stock.alloy * 100 * 8 / points).toInt()
        val given = want.mapValues { it.value * part / 100 }.filterValues { it > 0 }; val sum = given.values.sum()
        return Filling(given, (sum + 7L) / 8, (sum + 3L) / 4)
    }
    /** Not only a date ago: how long some duty needs before it is worth its hours again. */
    private fun pause(kind: ServiceDateKind) = when (kind) { ServiceDateKind.COUNSEL -> 5 * 24L; ServiceDateKind.OUTREACH -> 3 * 24L; ServiceDateKind.EXERCISE, ServiceDateKind.STORES, ServiceDateKind.SHIFT -> 2 * 24L; else -> 24L }
    /** A talk about the own work also works over a distance, everything else needs both at one place. */
    fun remote(kind: ServiceDateKind) = kind == ServiceDateKind.COUNSEL || kind == ServiceDateKind.OUTREACH

    fun kinds(w: WorldState, person: EntityId): List<ServiceDateKind> = ServiceDateKind.entries.filter { allowed(w, person, it) == null }

    /** Why this duty does not exist between the two. Null if it does. */
    fun allowed(w: WorldState, person: EntityId, kind: ServiceDateKind): Rejection? {
        when (kind) {
            ServiceDateKind.COUNSEL -> return if (ChatDesk.supervisors(w).any { it.id == person }) null else Rejection.RELATIONSHIP_REQUIRED
            ServiceDateKind.EXERCISE -> return if (colleagues(w).any { it.id == person }) null else Rejection.RELATIONSHIP_REQUIRED
            ServiceDateKind.SHIFT -> return if (colleagues(w).any { it.id == person && sameHouse(w, person) != null }) null else Rejection.RELATIONSHIP_REQUIRED
            ServiceDateKind.OUTREACH -> return if (voices(w).any { it.id == person }) null else Rejection.AUTHORITY
            else -> Unit
        }
        if (partners(w).none { it.id == person }) return Rejection.RELATIONSHIP_REQUIRED
        return when (kind) {
            ServiceDateKind.STORES -> if (needy(w) != null) null else Rejection.AUTHORITY
            ServiceDateKind.COUNSEL, ServiceDateKind.EXERCISE, ServiceDateKind.OUTREACH, ServiceDateKind.SHIFT -> null
            ServiceDateKind.LESSON -> if (student(w, person) != null) null else Rejection.QUALIFICATIONS
            ServiceDateKind.MEDITATION -> if (jedi(w, person) && jedi(w, w.playerId)) null else Rejection.QUALIFICATIONS
            ServiceDateKind.BRIEFING -> if (offices(w, w.playerId).isNotEmpty()) null else Rejection.AUTHORITY
            ServiceDateKind.INSPECTION -> if (unit(w, person) != null) null else Rejection.AUTHORITY
            ServiceDateKind.PERSONNEL -> if (unit(w, person)?.let { it in w.formationsById } == true) null else Rejection.AUTHORITY
            ServiceDateKind.TRIAL -> if (student(w, person) != null && PathDesk.of(w, person)?.step == PathStep.TRIAL) null else Rejection.QUALIFICATIONS
        }
    }

    /** The first free hour from [from] on in which neither of the two has something else to do. */
    fun slot(w: WorldState, person: EntityId, kind: ServiceDateKind, from: Long): Long? =
        (from..from + 96).firstOrNull { check(w, person, kind, it) == null }

    /** Everything that stands against a date, or null. The form shows the same answer the order would get. */
    fun check(w: WorldState, person: EntityId, kind: ServiceDateKind, hour: Long, except: EntityId? = null): Rejection? {
        allowed(w, person, kind)?.let { return it }
        if (hour <= w.hour || hour > w.hour + AHEAD) return Rejection.INVALID
        if (w.playerId in w.captivity) return Rejection.CAPTIVE
        if (w.staffTaskLed(person) != null) return Rejection.COMMITTED
        val end = hour + kind.hours
        if (w.servicePlan.open.any { it.id != except && it.hour < end && hour < it.end }) return Rejection.COMMITTED
        if (w.rendezvous.any { it.hour in hour until end }) return Rejection.COMMITTED
        if (w.servicePlan.open.count { it.id != except } >= ServicePlan.OPEN) return Rejection.QUEUE_FULL
        if (kind == ServiceDateKind.LESSON) {
            // The same day of rest that every lesson needs, counted to the end of the new one.
            val last = maxOf(student(w, person)?.lastSessionHour ?: Long.MIN_VALUE, w.mentoringLog.lastOrNull { it.mentorId == w.playerId && it.studentId == person }?.hour ?: Long.MIN_VALUE)
            if (last != Long.MIN_VALUE && end - last < LivingCompanionsDesk.MENTORING_COOLDOWN_HOURS) return Rejection.COOLDOWN
            if (w.servicePlan.open.any { it.id != except && it.kind == kind && it.personId == person && kotlin.math.abs(it.hour - hour) < LivingCompanionsDesk.MENTORING_COOLDOWN_HOURS }) return Rejection.COOLDOWN
        } else if (kind == ServiceDateKind.TRIAL && PathDesk.of(w, person)?.let { hour < it.stepHour + 24 } == true) return Rejection.COOLDOWN
        else if (w.servicePlan.dates.any { it.id != except && it.kind == kind && it.personId == person && it.state !in setOf(ServiceDateState.CANCELLED, ServiceDateState.MISSED) && kotlin.math.abs(it.hour - hour) < pause(kind) }) return Rejection.COOLDOWN
        return if (present(w, person, kind)) null else Rejection.NOT_PRESENT
    }

    private fun present(w: WorldState, person: EntityId, kind: ServiceDateKind) = person !in w.captivity && w.playerId !in w.captivity && (w.together(w.playerId, person) || remote(kind))

    fun mayHandOver(w: WorldState, date: ServiceDate): Boolean {
        if (date.state != ServiceDateState.PLANNED || date.kind !in setOf(ServiceDateKind.INSPECTION, ServiceDateKind.PERSONNEL)) return false
        return w.formationsById[date.unitId]?.let { w.canCommandGround(date.personId, it) } ?: w.fleetsById[date.unitId]?.let { w.canCommand(date.personId, it) } ?: false
    }

    /** What two people practise: what the other one does best among the things service asks for. */
    fun practised(w: WorldState, person: Person): Skill = listOf(Skill.COMBAT, Skill.TACTICS, Skill.DISCIPLINE, Skill.LEADERSHIP, Skill.ADMINISTRATION, Skill.DIPLOMACY).maxWithOrNull(compareBy<Skill>({ person.skills[it] }, { -it.ordinal }))!!

    // ---- orders ----------------------------------------------------------------------------------------------------

    internal fun handle(w: WorldState, order: ServiceOrder): OrderResult {
        fun no(reason: Rejection) = OrderResult.Refused(reason)
        if (order.actor != w.playerId) return no(Rejection.AUTHORITY)
        val plan = w.servicePlan
        val day = plan.firstDay
        fun save(next: ServicePlan, base: WorldState = w) = OrderResult.Applied(base.copy(servicePlan = next))
        fun date(id: EntityId) = plan.dates.firstOrNull { it.id == id && it.state.open && w.hour < it.hour }
        fun WorldState.changed(date: ServiceDate) = copy(servicePlan = servicePlan.copy(dates = servicePlan.dates.map { if (it.id == date.id) date else it }))
        return when (order) {
            is ServiceOrder.Plan -> {
                check(w, order.person, order.kind, order.hour)?.let { return no(it) }
                val focus = if (order.kind != ServiceDateKind.LESSON) null else order.focus ?: student(w, order.person)?.plan?.firstOrNull { !it.completed }?.focus ?: MentoringFocus.DISCIPLINE
                val unit = if (order.kind == ServiceDateKind.INSPECTION || order.kind == ServiceDateKind.PERSONNEL) unit(w, order.person) else if (order.kind == ServiceDateKind.STORES) needy(w)?.id else null
                val date = ServiceDate(EntityId("servicedate.run.${w.nextId}"), order.kind, order.person, order.hour, w.player.locationId, focus, unit)
                val first = if (day?.step == FirstDayStep.PLANNING && day.personId == order.person) day.copy(step = FirstDayStep.SERVICE, dateId = date.id) else day
                val finished = plan.dates.filterNot { it.state.open }.takeLast(ServicePlan.KEEP)
                save(plan.copy(dates = finished + plan.open + date, firstDay = first), w.copy(nextId = w.nextId + 1))
            }
            is ServiceOrder.Postpone -> {
                val old = date(order.date) ?: return no(Rejection.INVALID)
                if (old.moves >= ServicePlan.MOVES || order.hours !in 1..72) return no(Rejection.COMMITTED)
                val hour = old.hour + order.hours
                check(w, old.personId, old.kind, hour, except = old.id)?.let { return no(it) }
                OrderResult.Applied(w.changed(old.copy(hour = hour, moves = old.moves + 1)))
            }
            is ServiceOrder.Cancel -> {
                val old = date(order.date) ?: return no(Rejection.INVALID)
                val next = w.changed(old.copy(state = ServiceDateState.CANCELLED, report = "Rechtzeitig abgesagt."))
                // Without its shared task the opening day goes back to planning instead of getting stuck.
                OrderResult.Applied(if (day?.dateId == old.id && day.step == FirstDayStep.SERVICE) next.copy(servicePlan = next.servicePlan.copy(firstDay = day.copy(step = FirstDayStep.PLANNING, dateId = null))) else next)
            }
            is ServiceOrder.HandOver -> {
                val old = date(order.date) ?: return no(Rejection.INVALID)
                if (!mayHandOver(w, old)) return no(Rejection.AUTHORITY)
                OrderResult.Applied(w.changed(old.copy(state = ServiceDateState.DELEGATED)))
            }
            is ServiceOrder.Acknowledge -> if (day?.step != FirstDayStep.NOTICE) no(Rejection.INVALID) else save(plan.copy(firstDay = day.copy(step = FirstDayStep.GREETING)))
            is ServiceOrder.Receive -> {
                if (day == null || day.step !in setOf(FirstDayStep.NOTICE, FirstDayStep.GREETING)) return no(Rejection.INVALID)
                val person = w.peopleById[day.personId] ?: return no(Rejection.INVALID)
                val (trust, sympathy, respect) = when (order.welcome) {
                    Welcome.WARM -> Triple(2, if (person.personality.empathy >= 55) 6 else 3, 0)
                    Welcome.CLEAR -> Triple(2, if (person.personality.empathy >= 70) 0 else 1, if (person.personality.ambition >= 60) 6 else 4)
                    Welcome.FORMAL -> Triple(2, 1, 3)
                }
                val met = w.bond(person.id, trust, sympathy, respect).copy(
                    people = w.people.map { if (it.id == person.id) it.remembering(CharacterMemory(w.hour, w.playerId, EventKind.APPOINTMENT, 6, w.player.locationId, "Dienstantritt bei ${w.player.name}")) else it },
                    servicePlan = plan.copy(firstDay = day.copy(step = FirstDayStep.PLANNING, welcome = order.welcome)),
                )
                OrderResult.Applied(met.recordEvent(EventKind.PERSONNEL_RECORD, order.id, "Dienstantritt", "${Arrival.titled(w, person)} tritt den Dienst bei ${w.player.name} an", setOf(w.playerId, person.id), systemId = w.player.locationId).let(StoryDesk::day))
            }
            is ServiceOrder.CloseDay -> if (day == null || day.step == FirstDayStep.CLOSED) no(Rejection.INVALID)
                // The first goal follows from the first day. Leaving the introduction early does not take it away.
                else OrderResult.Applied(w.copy(servicePlan = plan.copy(firstDay = day.copy(step = FirstDayStep.CLOSED))).let { if (PathDesk.mayBegin(it, day.personId)) PathDesk.begin(it, day.personId) else it }.let(StoryDesk::day))
            is ServiceOrder.BeginPath -> if (!PathDesk.mayBegin(w, order.person)) no(Rejection.COOLDOWN) else OrderResult.Applied(PathDesk.begin(w, order.person))
            is ServiceOrder.Assess -> PathDesk.assess(w, order.person, order.verdict)
        }
    }

    /** Only existing files of the two are changed. Duty never makes strangers into friends. */
    private fun WorldState.bond(person: EntityId, trust: Int, sympathy: Int, respect: Int) = copy(relationships = relationships.map { r ->
        if (setOf(r.from, r.to) != setOf(playerId, person)) r else r.copy(trust = (r.trust + trust).coerceIn(0, 100), sympathy = (r.sympathy + sympathy).coerceIn(0, 100),
            respect = (r.respect + respect).coerceIn(0, 100), lastInteractionHour = hour)
    })

    // ---- time passes -----------------------------------------------------------------------------------------------

    internal fun next(w: WorldState): Long? = w.servicePlan.open.flatMap { listOf(it.hour, it.end) }.filter { it > w.hour }.minOrNull()

    internal fun tick(start: WorldState): WorldState {
        var w = start
        for (date in start.servicePlan.open.sortedBy { it.hour }) {
            if (w.hour < date.hour) continue
            val reason = obstacle(w, date)
            w = when {
                reason != null -> close(w, date, ServiceDateState.MISSED, reason)
                w.hour >= date.end -> hold(w, date)
                else -> w
            }
        }
        // The opening day must not hang on a duty that is gone: whoever leaves the service ends it.
        val day = w.servicePlan.firstDay
        if (day != null && day.step != FirstDayStep.CLOSED && (day.personId !in w.peopleById || day.personId in w.captivity || w.hour >= 7 * GalacticCalendar.DAY))
            w = w.copy(servicePlan = w.servicePlan.copy(firstDay = day.copy(step = FirstDayStep.CLOSED)))
        return w
    }

    /** What keeps the date from happening. Service comes first and is nobody's fault. */
    private fun obstacle(w: WorldState, date: ServiceDate): String? {
        val person = w.peopleById[date.personId] ?: return "Die Person ist nicht mehr im Dienst."
        val alone = date.state == ServiceDateState.DELEGATED
        val unit = date.unitId
        return when {
            person.id in w.captivity || !alone && w.playerId in w.captivity -> "Gefangenschaft"
            !alone && !remote(date.kind) && !w.together(w.playerId, person.id) -> "Ihr wart nicht am selben Ort."
            alone && w.travelling(person.id) -> "${person.name} war unterwegs."
            unit != null && (w.formationsById[unit]?.systemId ?: w.fleetsById[unit]?.systemId) != person.locationId -> "${unitName(w, unit) ?: "Der Verband"} war nicht vor Ort."
            unit != null && (w.fleetsById[unit]?.voyage != null || w.activeGroundOpFor(unit) != null) -> "${unitName(w, unit)} war im Einsatz."
            alone && !mayHandOver(w, date.copy(state = ServiceDateState.PLANNED)) -> "Das Mandat dafür ist erloschen."
            date.kind == ServiceDateKind.STORES && allowed(w, person.id, date.kind) == Rejection.AUTHORITY -> "Es fehlte an nichts mehr. Die Listen konnten warten."
            allowed(w, person.id, date.kind) != null -> "Der gemeinsame Dienst besteht nicht mehr."
            person.condition.stress >= STRAINED -> "${person.name} ist überlastet und braucht Ruhe."
            else -> null
        }
    }

    private fun close(w: WorldState, date: ServiceDate, state: ServiceDateState, report: String): WorldState {
        val day = w.servicePlan.firstDay
        val first = if (day?.dateId == date.id && day.step == FirstDayStep.SERVICE)
            day.copy(step = if (state == ServiceDateState.MISSED) FirstDayStep.PLANNING else FirstDayStep.REVIEW, dateId = date.id.takeIf { state != ServiceDateState.MISSED }) else day
        return w.copy(servicePlan = w.servicePlan.copy(dates = w.servicePlan.dates.map { if (it.id == date.id) it.copy(state = state, report = report) else it }, firstDay = first))
    }

    /** Skill, experience and form of the day. The same campaign always gives the same result. */
    private fun outcome(w: WorldState, date: ServiceDate, person: Person, skill: Skill, support: Int): ServiceDateState {
        val luck = Random(w.seed xor date.id.value.hashCode() * 7_919L xor date.hour).nextInt(-14, 15)
        val score = person.skills[skill] + support + person.condition.experience.coerceAtMost(40) / 4 + (person.condition.morale - 60) / 5 - person.condition.stress / 4 + luck
        return when { score >= 48 -> ServiceDateState.SUCCESS; score >= 32 -> ServiceDateState.PARTIAL; else -> ServiceDateState.FAILURE }
    }

    private fun WorldState.strain(person: EntityId, stress: Int, morale: Int = 0, experience: Int = 0) = copy(people = people.map { if (it.id != person) it else it.copy(condition = it.condition.copy(
        stress = (it.condition.stress + stress).coerceIn(0, 100), morale = (it.condition.morale + morale).coerceIn(0, 100), experience = (it.condition.experience + experience).coerceIn(0, 10_000))) })

    private fun hold(w: WorldState, date: ServiceDate): WorldState {
        val person = w.peopleById.getValue(date.personId)
        val alone = date.state == ServiceDateState.DELEGATED
        fun <T> of(result: ServiceDateState, good: T, half: T, bad: T) = when (result) { ServiceDateState.SUCCESS -> good; ServiceDateState.PARTIAL -> half; else -> bad }
        // The player helps with own knowledge, but only when there.
        val support = if (alone) person.skills[Skill.LEADERSHIP] / 10 else w.player.skills[Skill.LEADERSHIP] / 10
        return when (date.kind) {
            ServiceDateKind.LESSON -> {
                val focus = date.focus ?: MentoringFocus.DISCIPLINE
                val result = outcome(w, date, person, focus.skill, support)
                // A failed exercise is no session of the plan. It costs strength and is repeated.
                val taught = if (result == ServiceDateState.FAILURE) null else LivingCompanionsDesk.handle(w, CompanionCommand.RunMentoring(date.id, w.playerId, person.id, focus))
                when (taught) {
                    is OrderResult.Refused -> close(w, date, ServiceDateState.MISSED, "Die Lektion war an diesem Tag nicht möglich.")
                    is OrderResult.Applied -> {
                        val step = taught.world.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == person.id }?.plan?.firstOrNull { it.focus == focus }
                        val text = of(result, "${person.name} löst die praktische Aufgabe selbstständig.", "${person.name} braucht zwei Anläufe und deine Hilfe.", "") +
                            (step?.let { " ${focus.label}: ${it.completedSessions} von ${it.requiredSessions} Lektionen." } ?: " ${focus.label} geübt.")
                        val shut = close(taught.world.strain(person.id, 0, of(result, 2, 0, 0), of(result, 2, 1, 0)), date, result, text)
                        val said = Reactions.after(w, date, result); StoryDesk.shared(remembered(shut, date, result, EventKind.TRAINING).copy(servicePlan = shut.servicePlan.copy(dates = shut.servicePlan.dates.map { if (it.id == date.id) it.copy(reaction = said) else it })), date.copy(state = result, report = text, reaction = said))
                    }
                    else -> finished(w.strain(person.id, 8, -2).bond(person.id, 1, 0, 0), date, result, EventKind.TRAINING,
                        "${person.name} scheitert an der praktischen Aufgabe (${focus.label}). Die Lektion wird wiederholt.")
                }
            }
            ServiceDateKind.TRIAL -> {
                val result = outcome(w, date, person, Skill.DISCIPLINE, support + 4)
                finished(w.strain(person.id, 6, of(result, 5, 1, -4), of(result, 6, 3, 2)).bond(person.id, of(result, 2, 1, 1), 1, of(result, 3, 1, 0)), date, result, EventKind.TRAINING, of(result,
                    "${person.name} besteht die praktische Prüfung ohne Hilfe.", "${person.name} besteht die praktische Prüfung mit einem Hinweis von dir.", "${person.name} besteht die praktische Prüfung noch nicht. Ein neuer Versuch ist nach einem Tag möglich."))
            }
            ServiceDateKind.MEDITATION -> finished(w.strain(person.id, -12, 2).strain(w.playerId, -12, 2).bond(person.id, 2, 2, 1), date, ServiceDateState.SUCCESS, EventKind.TRAINING,
                "${person.name} und ${w.player.name} finden in der Meditation Ruhe.")
            ServiceDateKind.BRIEFING -> {
                val facts = facts(w)
                finished(w.strain(person.id, 1, 0, 1).bond(person.id, 3, 1, 3), date, ServiceDateState.SUCCESS, EventKind.PERSONNEL_RECORD, "Lagebesprechung mit ${person.name}. $facts")
            }
            ServiceDateKind.COUNSEL -> {
                val work = w.membershipsByPerson[w.playerId].orEmpty().maxByOrNull { w.ranksById[it.rankId]?.level ?: 0 }?.assessment ?: 50
                val result = if (work >= 58) ServiceDateState.SUCCESS else if (work >= 38) ServiceDateState.PARTIAL else ServiceDateState.FAILURE
                val next = Milestones.missing(w)?.let { " $it" }.orEmpty()
                finished(w.assessed(of(result, 2, 1, 1)).formed(w.playerId, morale = of(result, 3, 1, -2), experience = of(result, 1, 2, 3)).bond(person.id, of(result, 2, 1, 1), of(result, 1, 0, 0), of(result, 2, 1, 0)), date, result, EventKind.PERSONNEL_RECORD,
                    of(result, "${person.name} ist mit deiner Arbeit zufrieden und hält es in der Akte fest.", "${person.name} nennt, was gut lief, und was noch fehlt.", "${person.name} spricht Mängel offen an. Unangenehm, aber brauchbar.") + next)
            }
            ServiceDateKind.EXERCISE -> {
                val skill = practised(w, person); val result = outcome(w, date, person, skill, w.player.skills[skill] / 6)
                val fresh = w.servicePlan.dates.count { it.id != date.id && it.kind == date.kind && it.state != ServiceDateState.CANCELLED && it.state != ServiceDateState.MISSED && w.hour - it.end < 7 * 24 } < 2
                val gain = if (result == ServiceDateState.SUCCESS && fresh) 1 else 0; val before = w.player.skills[skill]
                val next = w.skilled(w.playerId, skill, gain).formed(w.playerId, stress = 3, experience = of(result, 2, 1, 1)).strain(person.id, 3, of(result, 1, 0, 0), of(result, 2, 1, 1)).bond(person.id, of(result, 2, 1, 0), of(result, 1, 1, 0), of(result, 1, 1, 0))
                finished(next, date, result, EventKind.TRAINING, of(result, "Mit ${person.name} sitzt am Ende jeder Griff.", "Mit ${person.name} klappt die Hälfte. Der Rest bleibt für das nächste Mal.", "Mit ${person.name} will heute nichts gelingen. Auch das gehört dazu.") +
                    (if (next.player.skills[skill] > before) " ${skill.label} $before → ${next.player.skills[skill]}." else if (!fresh) " Zum dritten Mal in einer Woche bringt es nichts Neues." else " ${skill.label} geübt."))
            }
            ServiceDateKind.SHIFT -> {
                val house = sameHouse(w, person.id)?.name ?: "Dienst"; val score = (w.player.skills[Skill.DISCIPLINE] + person.skills[Skill.DISCIPLINE]) / 2 - w.player.condition.stress / 5 + Random(w.seed xor date.id.value.hashCode() * 5_381L xor date.hour).nextInt(-12, 13)
                val result = if (score >= 42) ServiceDateState.SUCCESS else if (score >= 24) ServiceDateState.PARTIAL else ServiceDateState.FAILURE
                // A good shift is noticed, but not every one of them.
                val noticed = result == ServiceDateState.SUCCESS && w.servicePlan.dates.none { it.id != date.id && it.kind == date.kind && it.state == ServiceDateState.SUCCESS && w.hour - it.end < 5 * 24 }
                finished(w.assessed(if (noticed) 1 else 0).formed(w.playerId, stress = 5, experience = of(result, 3, 2, 1)).strain(person.id, 4, of(result, 1, 0, -1), of(result, 2, 1, 1)).bond(person.id, of(result, 2, 1, 0), of(result, 2, 1, 0), of(result, 1, 1, 0)), date, result, EventKind.PERSONNEL_RECORD,
                    "$house: " + of(result, "Vier Stunden mit ${person.name}, und alles läuft.", "Vier Stunden mit ${person.name}. Einiges bleibt für die Ablösung liegen.", "Vier Stunden mit ${person.name}, und nichts greift ineinander.") + if (noticed) " Der Dienst wird in deiner Akte vermerkt." else "")
            }
            ServiceDateKind.STORES -> {
                val fleet = date.unitId?.let { w.fleetsById[it] } ?: return close(w, date, ServiceDateState.MISSED, "Der Verband war nicht vor Ort.")
                val result = outcome(w, date, person, Skill.ADMINISTRATION, support + 10); val low = w.warships(fleet.id).minOfOrNull { it.stock } ?: 100
                val fill = filling(w, fleet.id, of(result, 18, 10, 5)); val add: (Int, Int) -> Int = { value, more -> (value + more).coerceAtMost(100) }
                val next = w.copy(ships = w.ships.map { s -> fill.ships[s.id]?.let { n -> s.copy(systems = s.systems.copy(supply = add(s.systems.supply, n), ammo = add(s.systems.ammo, n), fuel = add(s.systems.fuel, n))) } ?: s }).stocked(fleet.systemId, -fill.alloy, -fill.fuel)
                finished(next.strain(person.id, 2, 0, of(result, 2, 1, 1)).bond(person.id, of(result, 2, 1, 0), 0, of(result, 2, 1, 0)), date, if (fill.ships.isEmpty()) ServiceDateState.PARTIAL else result, EventKind.READINESS,
                    if (fill.ships.isEmpty()) "${fleet.name}: Das Lager von ${w.system(fleet.systemId).name} gibt nichts her. Der Bedarf ist jetzt wenigstens gemeldet."
                    else "${fleet.name}: niedrigster Vorrat $low → ${next.warships(fleet.id).minOf { it.stock }} %. Aus dem Lager von ${w.system(fleet.systemId).name}: ${fill.fuel} Treibstoff, ${fill.alloy} Legierung.")
            }
            ServiceDateKind.OUTREACH -> {
                val luck = Random(w.seed xor date.id.value.hashCode() * 6_151L xor date.hour).nextInt(-12, 13); val score = w.player.skills[Skill.DIPLOMACY] + (w.bondWith(person.id)?.respect ?: 0) / 4 + luck
                val result = if (score >= 50) ServiceDateState.SUCCESS else if (score >= 30) ServiceDateState.PARTIAL else ServiceDateState.FAILURE; val before = w.council.influence; val next = w.heard(of(result, 2, 1, 0))
                finished(next.formed(w.playerId, stress = 2, experience = 1).bond(person.id, of(result, 2, 1, 0), of(result, 1, 0, 0), of(result, 2, 1, -1)), date, result, EventKind.PERSONNEL_RECORD, of(result, "${person.name} hört zu und sagt zu, sich für dich umzuhören.", "${person.name} bleibt höflich und lässt vieles offen.", "${person.name} hat die Meinung schon mitgebracht.") +
                    if (next.council.influence > before) " Einfluss $before → ${next.council.influence}." else " Der Einfluss bleibt bei $before.")
            }
            ServiceDateKind.INSPECTION, ServiceDateKind.PERSONNEL -> {
                val inspection = date.kind == ServiceDateKind.INSPECTION
                val result = outcome(w, date, person, if (inspection) Skill.TACTICS else Skill.LEADERSHIP, support + 6)
                val unit = w.formationsById[date.unitId]
                val gain = of(result, 3, 1, -1)
                val ready = unit?.let { if (inspection) (it.readiness + gain.coerceAtLeast(0)).coerceAtMost(100) else it.readiness }
                val morale = unit?.let { if (inspection && result != ServiceDateState.FAILURE) it.morale else (it.morale + gain).coerceIn(0, 100) }
                val changed = if (unit == null) w else w.copy(groundFormations = w.groundFormations.map { if (it.id == unit.id) it.copy(readiness = ready!!, morale = morale!!) else it })
                val name = unitName(w, date.unitId) ?: "Verband"
                val effect = when {
                    unit == null -> "Keine Mängel, die nicht schon in den Schiffsakten stehen."
                    inspection && ready != unit.readiness -> "Bereitschaft ${unit.readiness} → $ready %."
                    morale != unit.morale -> "Moral ${unit.morale} → $morale %."
                    else -> "Der Stand bleibt unverändert."
                }
                val how = when (result) {
                    ServiceDateState.SUCCESS -> if (inspection) "findet die wunden Punkte und stellt sie gleich ab" else "findet den richtigen Ton"
                    ServiceDateState.PARTIAL -> if (inspection) "arbeitet die Liste ab, ein Teil bleibt offen" else "hört zu, manche Fragen bleiben offen"
                    else -> if (inspection) "verliert sich in Einzelheiten" else "trifft den Ton nicht"
                }
                finished(changed.strain(person.id, 3, of(result, 1, 0, -1), of(result, 2, 1, 1)).bond(person.id, of(result, 2, 1, 0), 0, of(result, if (alone) 4 else 3, 1, -1)), date, result, EventKind.READINESS,
                    "$name: ${person.name} $how. $effect")
            }
        }
    }

    private fun remembered(w: WorldState, date: ServiceDate, result: ServiceDateState, kind: EventKind) = if (result == ServiceDateState.FAILURE) w else w.copy(people = w.people.map { p -> if (p.id != date.personId) p else
        p.remembering(CharacterMemory(w.hour, w.playerId, kind, if (result == ServiceDateState.SUCCESS) 3 else 1, p.locationId, "${date.kind.label} mit ${w.player.name}")) })

    /** Closes the date, writes it down once, and lets the person report if they were alone. */
    private fun finished(w: WorldState, date: ServiceDate, result: ServiceDateState, kind: EventKind, report: String): WorldState {
        val together = date.state != ServiceDateState.DELEGATED
        // What two people have done together is remembered by both: as a line in the plan and as a memory of the other one.
        val said = if (!together) null else Reactions.after(w, date, result); val known = if (together) remembered(w, date, result, kind) else w
        val shut = close(known, date, result, report); val told = shut.copy(servicePlan = shut.servicePlan.copy(dates = shut.servicePlan.dates.map { if (it.id == date.id) it.copy(reaction = said) else it }))
        val closed = StoryDesk.shared(told, told.servicePlan.dates.first { it.id == date.id }).recordEvent(kind, date.id, date.kind.label, report, setOf(w.playerId, date.personId), systemId = w.peopleById[date.personId]?.locationId)
        return if (together) closed else ChatDesk.reported(closed, date.personId, "Bericht zu „${date.kind.label}“. $report", date.id)
    }

    /** One sentence about the real situation of the own command. */
    private fun facts(w: WorldState): String {
        val fleets = w.fleets.filter { w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }
        val troops = w.groundFormations.filter { w.canCommandGround(w.playerId, it) && w.autonomous(it.organizationId) == null }
        val damaged = fleets.flatMap { w.shipsByFleet[it.id].orEmpty() }.count { it.damage >= 20 }
        return listOfNotNull(
            fleets.size.takeIf { it > 0 }?.let { if (it == 1) "Ein Flottenverband" else "$it Flottenverbände" },
            troops.size.takeIf { it > 0 }?.let { "${if (it == 1) "ein Bodenverband" else "$it Bodenverbände"} mit ${troops.sumOf { t -> t.readiness } / it} % Bereitschaft" },
            if (fleets.isEmpty()) null else if (damaged == 0) "keine größeren Schäden" else if (damaged == 1) "ein beschädigtes Schiff" else "$damaged beschädigte Schiffe",
        ).joinToString(", ").let { if (it.isEmpty()) "Aufgaben und Zuständigkeiten sind geklärt." else "${it.replaceFirstChar { c -> c.uppercase() }}." }
    }
}
