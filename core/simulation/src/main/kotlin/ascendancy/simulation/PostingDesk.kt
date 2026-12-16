package ascendancy.simulation

import ascendancy.model.*

/** Orders that give an officer a place in the player's command, move them there or release them again. */
object PostingDesk {
    sealed interface Answer {
        /** [travel] hours pass before the officer arrives and takes over. */
        data class Ready(val name: String, val travel: Int) : Answer
        data class Blocked(val reason: String) : Answer
    }

    private fun path(w: WorldState, person: Person, to: EntityId) = Rules.shortestPath(w, person.factionId, person.locationId, to)

    private fun outcome(w: WorldState, actor: EntityId, person: EntityId, posting: ServicePosting, tag: String) =
        ServicePosts.place(ServicePosts.release(w, person), actor, person, posting, tag)

    fun check(w: WorldState, actor: EntityId, person: EntityId, posting: ServicePosting): Answer {
        val officer = w.peopleById[person] ?: return Answer.Blocked("Person ist nicht bekannt.")
        if (person == actor || person in w.hidden && w.wish?.personId != person) return Answer.Blocked("Person ist nicht bekannt.")
        val current = ServicePosts.current(w, person)
        if (posting == ServicePosting.INDEPENDENT) return when {
            current == null -> Answer.Blocked("${officer.name} hat keinen Posten in deinem Kommando.")
            !w.hasAuthority(actor, current.organizationId, Permission.APPOINT) -> Answer.Blocked("Über diesen Posten entscheidet eine andere Stelle.")
            w.fleets.any { it.id == officer.aboard && (it.voyage != null || w.inBattle(it)) } -> Answer.Blocked("${officer.name} ist im Einsatz. Eine Ablösung ist nach der Rückkehr möglich.")
            w.groundFormations.any { it.commanderId == person && (w.activeGroundOpFor(it.id) != null || it.embarkedFleetId != null) } -> Answer.Blocked("Der Bodenverband ist im Einsatz oder eingeschifft.")
            else -> Answer.Ready(current.name, 0)
        }
        if (posting == ServicePosting.OWN_FORCE) return Answer.Blocked("Eine eigene Kompanie lässt sich nur zu Beginn der Kampagne abstellen.")
        val command = ServicePosts.command(w, actor) ?: return Answer.Blocked("Dafür brauchst du das Kommando über einen Verband.")
        if (!w.hasAuthority(actor, command.post.organizationId, Permission.APPOINT)) return Answer.Blocked("Dein Amt umfasst keine Ernennungen.")
        if (current != null) (check(w, actor, person, ServicePosting.INDEPENDENT) as? Answer.Blocked)?.let { return it }
        if (w.travelling(person)) return Answer.Blocked("${officer.name} ist gerade auf Reisen.")
        return when (val result = outcome(w, actor, person, posting, "preview")) {
            is PostingResult.Refused -> Answer.Blocked(result.reason)
            is PostingResult.Waiting -> Answer.Blocked(result.reason)
            is PostingResult.Placed -> {
                val place = result.world.peopleById.getValue(person).locationId
                val name = ServicePosts.current(result.world, person)?.name.orEmpty()
                if (place == officer.locationId) Answer.Ready(name, 0)
                else path(w, officer, place)?.let { Answer.Ready(name, it.hours) } ?: Answer.Blocked("Es gibt derzeit keinen sicheren Reiseweg.")
            }
        }
    }

    internal fun apply(w: WorldState, order: SocietyOrder.Post): OrderResult {
        if (check(w, order.actor, order.person, order.posting) !is Answer.Ready) return OrderResult.Refused(Rejection.QUALIFICATIONS)
        val person = w.peopleById.getValue(order.person)
        val released = ServicePosts.release(w, order.person)
        if (order.posting == ServicePosting.INDEPENDENT) return OrderResult.Applied(released.recordEvent(EventKind.TRANSFER, order.id, "Versetzung",
            "${person.name} verlässt das Kommando. Rang und Laufbahn bleiben.", setOf(order.actor, person.id)))
        return OrderResult.Applied(settle(released.copy(wish = PostingWish(person.id, order.posting, order.actor)), order.id))
    }

    /** Takes the post if the officer is on site, otherwise sends them there first. */
    private fun settle(w: WorldState, cause: EntityId?): WorldState {
        val wish = w.wish ?: return w
        val actor = wish.orderedBy ?: return w
        val person = w.peopleById[wish.personId] ?: return w.copy(wish = null)
        if (w.travelling(person.id)) return w
        if (ServicePosts.command(w, actor) == null) return w.copy(wish = null)
        val result = ServicePosts.place(w, actor, person.id, wish.posting, "run-${w.nextId}") as? PostingResult.Placed ?: return w
        val place = result.world.peopleById.getValue(person.id).locationId
        if (place == person.locationId) {
            val post = ServicePosts.current(result.world, person.id)
            return result.world.copy(wish = null, nextId = w.nextId + 1).recordEvent(EventKind.APPOINTMENT, cause ?: post?.id, post?.name ?: wish.posting.label,
                "${person.name} übernimmt: ${post?.name ?: wish.posting.label}", setOf(actor, person.id), setOfNotNull(post?.organizationId), place)
        }
        val route = path(w, person, place) ?: return w
        return TravelRules.depart(w, person.id, TravelRules.Trip(route.legs, route.hours, 0))
    }

    /** Officers stay with their unit. A post whose ship or formation is gone ends. */
    internal fun tick(start: WorldState): WorldState {
        var w = follow(start)
        val waiting = w.wish
        if (waiting?.orderedBy != null && !w.travelling(waiting.personId)) w = settle(w, null)
        for (office in w.appointments.filter { it.id.value.startsWith("office.service.") }) {
            val units = w.positionsById[office.positionId]?.units.orEmpty()
            if (units.isEmpty() || units.any { id -> id in w.formationsById || w.ships.any { it.id == id } }) continue
            val person = w.peopleById.getValue(office.personId)
            w = ServicePosts.release(w, person.id).recordEvent(EventKind.PERSONNEL_RECORD, office.id, "Personal",
                "${person.name} verliert mit der Einheit auch den Posten und steht zur Verfügung.", setOf(person.id))
        }
        return w
    }

    internal fun follow(w: WorldState): WorldState {
        val places = w.groundFormations.filter { it.commanderId != null && w.peopleById[it.commanderId]?.let { p -> p.locationId != it.systemId } == true &&
            ServicePosts.current(w, it.commanderId!!) != null }.associate { it.commanderId!! to it.systemId }
        return if (places.isEmpty()) w else w.copy(people = w.people.map { p -> places[p.id]?.let { p.copy(locationId = it) } ?: p })
    }
}
