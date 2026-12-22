package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

sealed interface SuccessionOrder : Order {
    data class Stand(override val id: EntityId, override val actor: EntityId, val post: EntityId, val pledge: Pledge) : SuccessionOrder
    data class StandBack(override val id: EntityId, override val actor: EntityId) : SuccessionOrder
}

/**
 * The late step of every career: from the second or third grade to the lead of the own organization. A review of [ServiceReview] cannot reach these posts,
 * because somebody already holds them. Here the holder hands over, when the player is ready and wins against the best of the others.
 */
object SuccessionDesk {
    private const val SERVICE = 720L
    private const val EXPERIENCE = 36
    private const val ASSESSMENT = 62
    private const val REPUTATION = 25

    data class Chance(val post: Position, val rank: Rank?, val holder: Person?, val source: Appointment, val needs: List<ServiceReview.Need>) { val open get() = needs.all { it.met } }

    /** Enlisted people do not become head of the army. Their late step is a commission as an officer. */
    private fun target(w: WorldState, office: Appointment): Position? {
        val post = w.positionsById[office.positionId] ?: return null
        if (post.kind == PositionKind.LEAD) return null
        val m = CareerRules.membership(w, w.playerId, post.organizationId) ?: return null; val rank = w.ranksById[m.rankId]
        if (rank?.track == ServiceTrack.ENLISTED) return w.positions.firstOrNull { it.organizationId == post.organizationId && it.kind == PositionKind.STAFF && w.ranksById[it.requiredRankId]?.track == ServiceTrack.ARMY && !it.exclusive }
        val lead = w.positions.filter { it.organizationId == post.organizationId && it.kind == PositionKind.LEAD }.minByOrNull { it.id.value } ?: return null
        val need = w.ranksById[lead.requiredRankId]
        // In wartime the lead comes with the grade it needs. What counts is the highest grade that exists below it.
        return lead.takeIf { need == null || rank?.track == need.track }
    }

    fun chances(w: WorldState): List<Chance> = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { office ->
        val post = target(w, office) ?: return@mapNotNull null
        val holder = w.appointmentsByPosition[post.id]?.personId?.takeIf { post.exclusive }?.let { w.peopleById[it] }
        if (holder != null && CanonRegister.forPerson(holder.id) != null) return@mapNotNull null
        val rank = w.ranksById[post.requiredRankId]; val m = CareerRules.membership(w, w.playerId, post.organizationId)!!; val held = w.ranksById[m.rankId]; val c = w.player.condition
        // The grade before the lead has to be held, a beginner does not take over.
        val senior = w.positions.filter { it.organizationId == post.organizationId && it.kind != PositionKind.LEAD }.mapNotNull { w.ranksById[it.requiredRankId] }.filter { it.track == held?.track }.maxByOrNull { it.level }
        fun number(label: String, have: Long, need: Long, unit: String = "") = ServiceReview.Need(label, "$have$unit", "$need$unit", have >= need)
        Chance(post, rank, holder, office, buildList {
            if (senior != null) add(ServiceReview.Need("Dienstgrad", held?.name ?: "keiner", senior.name, (held?.level ?: 0) >= senior.level))
            val step = rank?.takeIf { it.track == held?.track && it.level > (held?.level ?: 0) }
            add(number("Dienstzeit", w.hour - m.joinedHour, maxOf(SERVICE, step?.serviceHours?.toLong() ?: 0), " h"))
            add(number("Beurteilung", m.assessment.toLong(), maxOf(ASSESSMENT, step?.assessment ?: 0).toLong())); add(number("Erfahrung", c.experience.toLong(), maxOf(EXPERIENCE, step?.experience ?: 0).toLong())); add(number("Ruf", c.reputation.toLong(), REPUTATION.toLong()))
            // Nobody leads two organizations at once.
            if (post.exclusive) w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) && it.id != office.id }.mapNotNull { w.positionsById[it.positionId] }.firstOrNull { it.exclusive }?.let { add(ServiceReview.Need("Anderes Führungsamt", it.name, "zuerst niedergelegt", false)) }
            if (w.service.active != null) add(ServiceReview.Need("Laufender Auftrag", "offen", "abgeschlossen", false))
            w.succession?.takeIf { it.won == false && w.hour - it.decideHour < Succession.REST * 24L }?.let { add(ServiceReview.Need("Letzte Bewerbung", "vor ${(w.hour - it.decideHour) / 24} Tagen", "${Succession.REST} Tage Abstand", false)) }
        })
    }

    private fun rival(w: WorldState, c: Chance): Person? = w.memberships.filter { it.organizationId == c.post.organizationId && it.personId != w.playerId && it.personId != c.holder?.id && it.personId !in w.captivity && it.personId !in w.unmet }.mapNotNull { w.peopleById[it.personId] }
        .filter { it.age >= 21 && CanonRegister.forPerson(it.id) == null }.maxWithOrNull(compareBy({ strength(it) }, { it.id.value }))
    private fun strength(p: Person) = (p.skills[Skill.LEADERSHIP] + p.skills[Skill.ADMINISTRATION]) / 2 + p.condition.experience.coerceAtMost(60) / 4

    /** The own weight and the one of the rival, before chance. */
    fun outlook(w: WorldState, c: Chance, pledge: Pledge): Pair<Int, Int> {
        val m = CareerRules.membership(w, w.playerId, c.post.organizationId)!!
        val bonds = w.memberships.filter { it.organizationId == c.post.organizationId && it.personId != w.playerId }.mapNotNull { w.bondWith(it.personId) }.sortedByDescending { it.trust }.take(4)
        val trust = if (bonds.isEmpty()) 15 else bonds.sumOf { it.trust } / bonds.size
        val base = strength(w.player) + w.player.condition.reputation.coerceAtMost(60) / 6 + 8
        return base + when (pledge) { Pledge.CONTINUITY -> (m.assessment - 50) / 3; Pledge.REFORM -> (w.player.skills[Skill.LEADERSHIP] - 45) / 3; Pledge.PEOPLE -> (trust - 25) / 3 } to (rival(w, c)?.let(::strength) ?: 40)
    }

    internal fun handle(w: WorldState, order: SuccessionOrder): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (w.playerId in w.captivity) return OrderResult.Refused(Rejection.CAPTIVE)
        return when (order) {
            is SuccessionOrder.Stand -> {
                if (w.succession?.won == null && w.succession != null) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
                val c = chances(w).firstOrNull { it.post.id == order.post } ?: return OrderResult.Refused(Rejection.INVALID)
                if (!c.open) return OrderResult.Refused(Rejection.QUALIFICATIONS)
                val s = Succession(c.post.id, c.source.id, c.holder?.id, rival(w, c)?.id, order.pledge, w.hour, w.hour + Succession.DAYS * 24)
                OrderResult.Applied(w.copy(succession = s).recordEvent(EventKind.APPLICATION, order.id, c.post.name, "${w.player.name} bewirbt sich um ${c.post.name}", setOf(w.playerId), setOf(c.post.organizationId)))
            }
            is SuccessionOrder.StandBack -> if (w.succession?.won != null || w.succession == null) OrderResult.Refused(Rejection.INVALID) else OrderResult.Applied(w.copy(succession = null))
        }
    }

    internal fun next(w: WorldState): Long? = w.succession?.takeIf { it.won == null && it.decideHour > w.hour }?.decideHour

    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        val s = start.succession ?: return start to false
        if (s.won != null || start.hour < s.decideHour || start.playerId in start.captivity) return start to false
        val (w, post) = start.positionsById[s.postId]?.let { ServiceReview.room(start, it) } ?: (start to null); val c = chances(w).firstOrNull { it.post.id == s.postId && it.source.id == s.sourceId }
        if (post == null || c == null) return w.copy(succession = s.copy(won = false, result = "Die Stelle steht nicht mehr zur Wahl")) to true
        val (mine, theirs) = outlook(w, c, s.pledge); val luck = Random(w.seed xor s.postId.value.hashCode() * 179_424_673L xor s.startHour).nextInt(-8, 9)
        val rival = s.rivalId?.let { w.peopleById[it]?.name } ?: "jemand anderes"
        if (mine + luck <= theirs) {
            val text = "$rival bekommt den Vorzug für ${post.name}"
            return w.copy(succession = s.copy(won = false, result = text)).recordEvent(EventKind.APPLICATION, null, post.name, text, setOfNotNull(w.playerId, s.rivalId), setOf(post.organizationId)) to true
        }
        val holder = w.appointmentsByPosition[post.id]?.takeIf { post.exclusive }
        val rank = w.ranksById[post.requiredRankId]; val m = CareerRules.membership(w, w.playerId, post.organizationId)!!; val held = w.ranksById[m.rankId]
        val rise = rank != null && (held?.track != rank.track || held.level < rank.level)
        val text = "${w.player.name} übernimmt ${post.name}" + (holder?.let { a -> w.peopleById[a.personId] }?.let { " von ${it.name}" } ?: "")
        // The former head stays in the organization and in the same place, only without the post.
        var next = w.copy(nextId = w.nextId + 1, succession = s.copy(won = true, result = text),
            appointments = w.appointments.filterNot { it.id == holder?.id || it.id == s.sourceId } + Appointment(EntityId("office.run.${w.nextId}"), w.playerId, w.player.factionId, post.roleId, post.id, w.hour),
            applications = w.applications.filterNot { it.positionId == post.id }, recommendations = w.recommendations.filterNot { it.positionId == post.id },
            memberships = if (rise) w.memberships.map { if (it.id == m.id) it.copy(rankId = rank!!.id) else it } else w.memberships,
            people = w.people.map { p -> when (p.id) { w.playerId -> p.copy(duty = post.name); holder?.personId -> p.copy(duty = "Beratung · ${w.organizationsById[post.organizationId]?.name.orEmpty()}"); else -> p } })
        s.rivalId?.let { r -> next = next.acquainted(r).bound(r, trust = if (s.pledge == Pledge.PEOPLE) 2 else -4, respect = 3) }
        next = next.recordEvent(EventKind.APPOINTMENT, null, post.name, text, setOfNotNull(w.playerId, holder?.personId), setOf(post.organizationId))
        if (rise) next = next.recordEvent(EventKind.PROMOTION, null, post.name, "${w.player.name} wird ${rank!!.name}", setOf(w.playerId), setOf(post.organizationId))
        return next to true
    }
}
