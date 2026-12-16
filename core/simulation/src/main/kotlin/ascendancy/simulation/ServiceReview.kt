package ascendancy.simulation

import ascendancy.model.*

/** A single transaction through the ordinary recommendation, application and transfer checks. */
object ServiceReview {
    data class Review(val position: Position, val rank: Rank, val supervisor: EntityId?, val source: Appointment,
        val reason: String?)

    /** One condition of a promotion with its present value. The same limits as in [next], all of them instead of only the first that is missing. */
    data class Need(val label: String, val have: String, val need: String, val met: Boolean)

    fun needs(w: WorldState, review: Review): List<Need> {
        val org = review.position.organizationId
        val membership = CareerRules.membership(w, w.playerId, org) ?: return emptyList()
        val next = review.rank
        fun number(label: String, have: Long, need: Long, unit: String = "") = Need(label, "$have$unit", "$need$unit", have >= need)
        return buildList {
            add(Need("Freie Stelle", if (review.position.id in w.appointmentsByPosition) "besetzt" else "frei", "frei", review.position.id !in w.appointmentsByPosition))
            if (review.supervisor == null) add(Need("Vorgesetzte Person", "keine", "mit Ernennungsrecht", false))
            if (next.track in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK)) add(number("Erfolgreiche Dienste", w.service.successes.toLong(), 8))
            else add(Need("Ausbilderqualifikation", if (w.service.instructor) "vorhanden" else "fehlt", "nötig", w.service.instructor))
            add(number("Dienstzeit", w.hour - membership.joinedHour, next.serviceHours.toLong(), " h"))
            add(number("Beurteilung", membership.assessment.toLong(), next.assessment.toLong()))
            add(number("Erfahrung", w.player.condition.experience.toLong(), next.experience.toLong()))
            add(number("Ruf", w.player.condition.reputation.toLong(), 15))
            w.relationships.firstOrNull { it.to == w.playerId && it.id.value == "rel.origin.mentor-player" }?.trust?.let { add(number("Vertrauen der vorgesetzten Person", it.toLong(), 25)) }
            if (w.service.active != null) add(Need("Laufender Auftrag", "offen", "abgeschlossen", false))
        }
    }

    /** One review per office. A second office never hides or replaces the career of the first. */
    fun all(w: WorldState): List<Review> = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { next(w, it) }

    fun next(w: WorldState): Review? = all(w).firstOrNull()

    private fun next(w: WorldState, source: Appointment): Review? {
        val org = w.positionsById[source.positionId]?.organizationId ?: return null
        val membership = CareerRules.membership(w, w.playerId, org) ?: return null
        val held = w.ranksById[membership.rankId] ?: return null
        val next = w.ranks.find { it.track == held.track && it.level == held.level + 1 } ?: return null
        val post = w.positions.filter { it.organizationId == org && it.kind != PositionKind.LEAD && it.requiredRankId == next.id }
            .minByOrNull { if (it.id in w.appointmentsByPosition) 1 else 0 } ?: return null
        val boss = w.people.firstOrNull { it.id != w.playerId && it.factionId == w.player.factionId &&
            w.hasAuthority(it.id, org, Permission.APPOINT) && w.hasAuthority(it.id, org, Permission.RECOMMEND) }?.id
        val trust = w.relationships.firstOrNull { it.to == w.playerId && it.id.value == "rel.origin.mentor-player" }?.trust
        val reason = when {
            post.id in w.appointmentsByPosition -> "Stelle besetzt"
            boss == null -> "Keine Ernennungsbefugnis verfügbar"
            next.track in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK) && w.service.successes < 8 -> "Erfolgreiche Dienste: ${w.service.successes}/8"
            next.track !in setOf(ServiceTrack.ENLISTED, ServiceTrack.WORK) && !w.service.instructor -> "Ausbilderqualifikation fehlt"
            w.hour - membership.joinedHour < next.serviceHours -> "Dienstzeit: ${w.hour - membership.joinedHour}/${next.serviceHours} h"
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
        val post = review.position
        val boss = review.supervisor ?: return denied
        if (review.reason != null || command.actor != w.playerId || command.position != post.id) return denied
        var state = w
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
