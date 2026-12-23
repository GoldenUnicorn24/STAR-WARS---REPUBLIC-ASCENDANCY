package ascendancy.simulation

import ascendancy.model.*

/** A single transaction through the ordinary recommendation, application and transfer checks. */
object ServiceReview {
    data class Review(val position: Position, val rank: Rank, val supervisor: EntityId?, val source: Appointment,
        val reason: String?)

    /** One condition of a promotion with its present value. The same limits as in [next], all of them instead of only the first that is missing. */
    data class Need(val label: String, val have: String, val need: String, val met: Boolean)

    /** Whole days that are behind, and days that are asked for. A begun day counts for neither side. */
    private fun days(hours: Long) = hours / 24
    private fun needed(hours: Long) = (hours + 23) / 24

    fun needs(w: WorldState, review: Review): List<Need> {
        val org = review.position.organizationId
        val membership = CareerRules.membership(w, w.playerId, org) ?: return emptyList()
        val next = review.rank
        fun number(label: String, have: Long, need: Long, unit: String = "") = Need(label, "$have$unit", "$need$unit", have >= need)
        return buildList {
            add(Need("Freie Stelle", if (taken(w, review.position)) "besetzt" else "frei", "frei", !taken(w, review.position)))
            if (review.supervisor == null) add(Need("Vorgesetzte Person", "keine", "mit Ernennungsrecht", false))
            if (next.track in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK)) add(number("Erfolgreiche Dienste", w.service.successes.toLong(), 8))
            else add(Need("Ausbilderqualifikation", if (w.service.instructor) "vorhanden" else "fehlt", "nötig", w.service.instructor))
            add(days(w.hour - membership.joinedHour).let { have -> Need("Dienstzeit", if (have == 1L) "1 Tag" else "$have Tage", "${needed(next.serviceHours.toLong())} Tage", w.hour - membership.joinedHour >= next.serviceHours) })
            add(number("Beurteilung", membership.assessment.toLong(), next.assessment.toLong()))
            add(number("Erfahrung", w.player.condition.experience.toLong(), next.experience.toLong()))
            add(number("Ruf", w.player.condition.reputation.toLong(), 15))
            w.relationships.firstOrNull { it.to == w.playerId && it.id.value == "rel.origin.mentor-player" }?.trust?.let { add(number("Vertrauen der vorgesetzten Person", it.toLong(), 25)) }
            if (w.service.active != null) add(Need("Laufender Auftrag", "offen", "abgeschlossen", false))
        }
    }

    /** A leading post has room for one. For the staff another post of the same kind is set up, so that a career never waits for a colleague to leave. */
    private fun taken(w: WorldState, post: Position) = post.exclusive && post.id in w.appointmentsByPosition
    internal fun room(w: WorldState, post: Position): Pair<WorldState, Position> = if (post.exclusive || post.id !in w.appointmentsByPosition) w to post else
        post.copy(id = EntityId("position.run.${w.nextId}")).let { w.copy(nextId = w.nextId + 1, positions = w.positions + it) to it }

    /** One review per office. A second office never hides or replaces the career of the first. */
    fun all(w: WorldState): List<Review> = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { next(w, it) }

    fun next(w: WorldState): Review? = all(w).firstOrNull()

    private fun next(w: WorldState, source: Appointment): Review? {
        val org = w.positionsById[source.positionId]?.organizationId ?: return null
        val membership = CareerRules.membership(w, w.playerId, org) ?: return null
        val held = w.ranksById[membership.rankId] ?: return null
        val next = w.ranks.find { it.track == held.track && it.level == held.level + 1 } ?: return null
        val post = w.positions.filter { it.organizationId == org && it.kind != PositionKind.LEAD && it.requiredRankId == next.id }
            .minByOrNull { if (taken(w, it)) 2 else if (it.id in w.appointmentsByPosition) 1 else 0 } ?: return null
        val boss = w.people.firstOrNull { it.id != w.playerId && it.factionId == w.player.factionId &&
            w.hasAuthority(it.id, org, Permission.APPOINT) && w.hasAuthority(it.id, org, Permission.RECOMMEND) }?.id
        val trust = w.relationships.firstOrNull { it.to == w.playerId && it.id.value == "rel.origin.mentor-player" }?.trust
        val reason = when {
            taken(w, post) -> "Stelle besetzt"
            boss == null -> "Keine Ernennungsbefugnis verfügbar"
            next.track in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK) && w.service.successes < 8 -> "Erfolgreiche Dienste: ${w.service.successes}/8"
            next.track !in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK) && !w.service.instructor -> "Ausbilderqualifikation fehlt"
            w.hour - membership.joinedHour < next.serviceHours -> "Dienstzeit: ${days(w.hour - membership.joinedHour)} von ${needed(next.serviceHours.toLong())} Tagen"
            membership.assessment < next.assessment -> "Beurteilung: ${membership.assessment}/${next.assessment}"
            w.player.condition.experience < next.experience -> "Erfahrung: ${w.player.condition.experience}/${next.experience}"
            w.player.condition.reputation < 15 -> "Mindestens 15 Ruf nötig"
            trust != null && trust < 25 -> "Vertrauen unter 25"
            w.service.active != null -> "Erst Bericht abgeben"
            else -> null
        }
        return Review(post, next, boss, source, reason)
    }

    internal fun apply(w: WorldState, command: SocietyOrder.Review): OrderResult {
        val denied = OrderResult.Refused(Rejection.QUALIFICATIONS)
        val review = all(w).find { it.position.id == command.position } ?: return denied
        val boss = review.supervisor ?: return denied
        if (review.reason != null || command.actor != w.playerId || command.position != review.position.id) return denied
        val (roomy, post) = room(w, review.position)
        var state = roomy
        fun execute(order: SocietyOrder): Boolean {
            val result = SocietyChange(state, order).apply() as? OrderResult.Applied ?: return false
            state = result.world
            return true
        }
        if (review.rank.recommendations > 0 && w.recommendations.none {
                it.positionId == post.id && it.candidateId == w.playerId && it.authorId == boss
            } && !execute(SocietyOrder.Recommend(command.id, boss, w.playerId, post.id))) return denied
        if (w.applications.none { it.personId == w.playerId && it.positionId == post.id } &&
            !execute(SocietyOrder.Apply(command.id, w.playerId, post.id))) return denied
        if (!execute(SocietyOrder.Appoint(command.id, boss, w.playerId, post.id, transferFrom = review.source.id))) return denied
        return OrderResult.Applied(state.copy(people = state.people.map { if (it.id == w.playerId) it.copy(duty = post.name) else it }))
    }
}
