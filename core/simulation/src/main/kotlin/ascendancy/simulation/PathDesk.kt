package ascendancy.simulation

import ascendancy.model.*

/**
 * The way of the first weeks with somebody the player trains or leads. The desk only watches: lessons, inspections, supplies and staff tasks
 * happen in the systems they belong to. A step is done when the campaign really looks that way, and what stands in the way is a real shortage.
 */
object PathDesk {
    const val LESSONS = 2
    /** Nobody goes through the same way twice in a week. */
    const val PAUSE = 3 * GalacticCalendar.DAY

    fun of(w: WorldState, person: EntityId): ServicePath? = w.servicePlan.paths.firstOrNull { it.personId == person }

    private fun student(w: WorldState, person: EntityId) = w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == person && it.status == MentorStatus.ACTIVE }
    private fun sessions(w: WorldState, person: EntityId) = student(w, person)?.plan.orEmpty().sumOf { it.completedSessions }

    /** The way that fits this person, or null when the two have nothing to work on together. */
    fun kind(w: WorldState, person: EntityId): PathKind? = when {
        person in w.captivity || person in w.unmet -> null
        student(w, person) != null -> PathKind.APPRENTICE
        StaffDesk.officers(w).any { it.id == person } && ServiceDesk.partners(w).any { it.id == person } -> PathKind.OFFICER
        else -> null
    }

    fun mayBegin(w: WorldState, person: EntityId): Boolean = of(w, person).let { it == null || it.step == PathStep.DONE && w.hour >= it.stepHour + PAUSE } && kind(w, person) != null

    internal fun begin(w: WorldState, person: EntityId): WorldState {
        val kind = kind(w, person) ?: return w
        val old = of(w, person)
        val path = ServicePath(person, kind, kind.steps.first(), w.hour, w.hour, sessions(w, person), completed = old?.completed ?: 0, log = old?.log.orEmpty())
        return w.copy(servicePlan = w.servicePlan.copy(paths = w.servicePlan.paths.filterNot { it.personId == person }.takeLast(ServicePlan.PATHS - 1) + path))
    }

    /** What is really missing in the fleet and the troops of the player, in plain words. Empty: nothing. */
    fun shortages(w: WorldState, person: EntityId): List<String> = buildList {
        for (f in StaffDesk.fleets(w).filter { w.canCommand(person, it) }) {
            val ships = w.shipsByFleet[f.id].orEmpty()
            ships.filter { it.stock < 80 }.let { if (it.isNotEmpty()) add("${f.name}: ${if (it.size == 1) "${it[0].name} hat" else "${it.size} Schiffe haben"} nur noch ${it.minOf { s -> s.stock }} % Vorrat") }
            ships.filter { it.condition < 80 && !w.inRepair(it) }.let { if (it.isNotEmpty()) add("${f.name}: ${if (it.size == 1) "${it[0].name} ist" else "${it.size} Schiffe sind"} beschädigt, Hülle ${it.minOf { s -> s.condition }} %") }
        }
        for (t in w.groundFormations.filter { !it.garrison && it.totalElements > 0 && w.canCommandGround(w.playerId, it) && w.canCommandGround(person, it) && w.autonomous(it.organizationId) == null }) {
            if (t.supply < 80) add("${t.name}: Versorgung bei ${t.supply} %")
            if (t.wounded > 0) add("${t.name}: ${t.wounded} Verwundete warten auf Behandlung")
        }
    }.take(3)

    /** Where the player finds the thing the current step is about. */
    fun fleetInNeed(w: WorldState, person: EntityId): Fleet? = StaffDesk.fleets(w).filter { w.canCommand(person, it) }.firstOrNull { f -> w.shipsByFleet[f.id].orEmpty().any { it.stock < 80 || it.condition < 80 && !w.inRepair(it) } }

    /** The latest trial or staff task of this way, which the assessment is about. What was proven on an earlier way is not proven for this one. */
    private fun proof(w: WorldState, path: ServicePath): Boolean? = when (path.kind) {
        PathKind.APPRENTICE -> w.servicePlan.dates.lastOrNull { it.personId == path.personId && it.kind == ServiceDateKind.TRIAL && it.hour >= path.startHour && it.state in setOf(ServiceDateState.SUCCESS, ServiceDateState.PARTIAL) }?.let { it.state == ServiceDateState.SUCCESS }
        PathKind.OFFICER -> w.staffTasks.lastOrNull { it.leaderId == path.personId && it.report != null && it.startHour >= path.startHour }?.let { it.report!!.outcome == StaffOutcome.SUCCESS }
    }

    /** A recommendation needs a result that carries it. */
    fun recommendable(w: WorldState, path: ServicePath) = path.step == PathStep.ASSESSMENT && proof(w, path) == true

    private fun WorldState.put(path: ServicePath) = copy(servicePlan = servicePlan.copy(paths = servicePlan.paths.map { if (it.personId == path.personId) path else it }))
    private fun ServicePath.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text)).takeLast(12))

    /** One step further at most per call, so that every step is seen and told once. */
    internal fun tick(start: WorldState): WorldState {
        var w = start
        for (path in start.servicePlan.paths) {
            if (path.step == PathStep.DONE) continue
            // The service of the two has ended. The way ends with it, without blame.
            if (kind(w, path.personId) != path.kind) { if (path.personId !in w.captivity && w.staffTaskLed(path.personId) == null) w = w.put(path.copy(step = PathStep.DONE, stepHour = w.hour).noted(w, "Der gemeinsame Dienst ist beendet.")); continue }
            val person = w.peopleById.getValue(path.personId)
            val met = when (path.step) {
                PathStep.LESSONS -> if (sessions(w, path.personId) >= path.base + LESSONS) "$LESSONS Lektionen gehalten." else null
                PathStep.TRIAL -> w.servicePlan.dates.lastOrNull { it.personId == path.personId && it.kind == ServiceDateKind.TRIAL && it.hour >= path.stepHour && it.state in setOf(ServiceDateState.SUCCESS, ServiceDateState.PARTIAL) }?.let { "Prüfung: ${it.state.label.lowercase()}." }
                PathStep.INSPECTION -> w.servicePlan.dates.lastOrNull { it.personId == path.personId && it.kind in setOf(ServiceDateKind.INSPECTION, ServiceDateKind.PERSONNEL) && it.hour >= path.startHour && it.state in setOf(ServiceDateState.SUCCESS, ServiceDateState.PARTIAL) }?.let { "${it.kind.label}: ${it.state.label.lowercase()}." }
                PathStep.SHORTAGE -> if (shortages(w, path.personId).isEmpty()) "Alle Verbände sind versorgt." else null
                PathStep.TASK -> w.staffTasks.lastOrNull { it.leaderId == path.personId && it.startHour >= path.stepHour && it.phase == StaffPhase.CLOSED && it.report != null }?.let { "${it.kind.label}: ${it.report!!.outcome.label.lowercase()}." }
                PathStep.ASSESSMENT, PathStep.DONE -> null
            } ?: continue
            val next = path.kind.steps[path.kind.steps.indexOf(path.step) + 1]
            w = w.put(path.copy(step = next, stepHour = w.hour, base = sessions(w, path.personId)).noted(w, met))
            w = ChatDesk.reported(w, person.id, line(w, person, path, next), EntityId("path.${path.personId.value.substringAfterLast('.')}.${path.startHour}.${next.name.lowercase()}"))
        }
        return w
    }

    /** The person names the next step in the own way and with the real figures. */
    private fun line(w: WorldState, p: Person, path: ServicePath, next: PathStep): String {
        val open = if (p.personality.ambition >= 60) "Ich bin bereit für mehr. " else if (p.personality.empathy >= 60) "Danke für die Zeit, die Sie sich nehmen. " else ""
        return when (next) {
            PathStep.TRIAL -> "${open}Die Übungen sitzen. Ich möchte zeigen, dass ich es auch ohne Anleitung kann. Wann passt die praktische Prüfung?"
            PathStep.SHORTAGE -> shortages(w, p.id).let { list -> if (list.isEmpty()) "${open}Die Inspektion ist ausgewertet. Es fehlt nichts." else "Die Inspektion hat etwas gezeigt. ${list.joinToString(". ")}. Das sollten wir beheben, bevor jemand aufbricht." }
            PathStep.TASK -> "${open}Die Verbände sind einsatzbereit. Geben Sie mir einen Auftrag, den ich selbst führe."
            PathStep.ASSESSMENT -> if (path.kind == PathKind.APPRENTICE) "Die Prüfung liegt hinter mir. Ich hätte gern Ihr ehrliches Urteil." else "Der Auftrag ist abgeschlossen. Wie bewerten Sie meine Führung?"
            else -> "${open}Womit machen wir weiter?"
        }
    }

    internal fun assess(w: WorldState, person: EntityId, verdict: PathVerdict): OrderResult {
        val path = of(w, person)?.takeIf { it.step == PathStep.ASSESSMENT } ?: return OrderResult.Refused(Rejection.INVALID)
        if (verdict == PathVerdict.RECOMMEND && !recommendable(w, path)) return OrderResult.Refused(Rejection.QUALIFICATIONS)
        val p = w.peopleById.getValue(person)
        val organization = w.appointmentsByPerson[person].orEmpty().firstOrNull { it.active(w.hour) }?.let { w.positionsById[it.positionId]?.organizationId }
        val (assessment, morale, experience) = when (verdict) { PathVerdict.RECOMMEND -> Triple(8, 5, 6); PathVerdict.PRAISE -> Triple(3, 4, 3); PathVerdict.REPEAT -> Triple(0, -2, 5) }
        val (trust, respect) = when (verdict) { PathVerdict.RECOMMEND -> 5 to 3; PathVerdict.PRAISE -> 3 to 1; PathVerdict.REPEAT -> 1 to 4 }
        val judged = w.copy(
            people = w.people.map { if (it.id != person) it else it.copy(condition = it.condition.copy(morale = (it.condition.morale + morale).coerceIn(0, 100), experience = (it.condition.experience + experience).coerceAtMost(10_000)))
                .remembering(CharacterMemory(w.hour, w.playerId, EventKind.RECOMMENDATION, if (verdict == PathVerdict.REPEAT) 1 else 6, w.player.locationId, "Bewertung durch ${w.player.name}: ${verdict.label}")) },
            memberships = w.memberships.map { if (it.personId == person && (organization == null || it.organizationId == organization || it.organizationId == JointCommand.jediOrder)) it.copy(assessment = (it.assessment + assessment).coerceIn(0, 100)) else it },
            relationships = w.relationships.map { r -> if (setOf(r.from, r.to) != setOf(w.playerId, person)) r else r.copy(trust = (r.trust + trust).coerceIn(0, 100), respect = (r.respect + respect).coerceIn(0, 100), lastInteractionHour = w.hour) },
        )
        val done = path.copy(step = PathStep.DONE, stepHour = w.hour, completed = path.completed + if (verdict == PathVerdict.REPEAT) 0 else 1).noted(w, "Bewertung: ${verdict.label}.")
        return OrderResult.Applied(judged.put(done).recordEvent(EventKind.RECOMMENDATION, EntityId("path.${person.value.substringAfterLast('.')}.${path.startHour}"), path.kind.label, "${w.player.name} bewertet ${p.name}: ${verdict.label}", setOf(w.playerId, person), setOfNotNull(organization), w.player.locationId))
    }
}
