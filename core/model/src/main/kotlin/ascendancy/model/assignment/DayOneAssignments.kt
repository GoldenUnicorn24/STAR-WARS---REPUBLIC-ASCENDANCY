package ascendancy.model.assignment

import ascendancy.model.*

/** Records service that the opening rules actually assigned. This grants no separate rights. */
object DayOneAssignments {
    fun install(world: WorldState, announce: Boolean = true): WorldState {
        if (world.officialAssignments.isNotEmpty()) return world
        val companion = world.peopleById[Encounters.companion] ?: return world
        val mentorship = world.mentorRelationships.firstOrNull {
            it.mentorId == world.playerId && it.studentId == companion.id && it.startedHour == 0L
        }
        val posting = world.appointmentsByPerson[companion.id].orEmpty().firstOrNull {
            it.startsHour == 0L && it.id.value.startsWith("office.service.")
        }
        val post = posting?.positionId?.let { world.positionsById[it] }
        val rank = ServicePosts.rank(world, companion.id)
        val organization = if (mentorship != null) EntityId("org.jedi") else post?.organizationId
        val institution = when {
            mentorship != null -> "Jedi-Rat"
            rank?.track == ServiceTrack.ARMY && companion.factionId.value == "faction.republic" -> "Kommando der Grand Army"
            rank?.track == ServiceTrack.NAVY && companion.factionId.value == "faction.republic" -> "Flottenkommando der Republik"
            else -> world.organizationsById[organization]?.name ?: return world
        }
        if (mentorship == null && post == null) return world

        val role = if (mentorship != null) "Padawan" else rank?.name ?: "Dienstposten"
        val duty = if (mentorship != null) mentorship.responsibility else checkNotNull(post).name
        val superior = if (mentorship != null) world.playerId else post?.let { ServicePosts.superior(world, it, world.playerId) }
        val text = when {
            mentorship != null -> Arrival.council(companion, institution)
            superior != null -> "$institution unterstellt ${Arrival.titled(world, companion)} ab heute ${Arrival.titled(world, world.player)}. Dienstposten: ${duty.removePrefix("Dienstposten · ")}."
            else -> "$institution versetzt ${Arrival.titled(world, companion)} an deine Dienststelle. Dienstposten: ${duty.removePrefix("Dienstposten · ")}. Niemand ist dem anderen unterstellt."
        }
        val assignment = OfficialAssignment(
            id = EntityId("assignment.opening.${companion.id.value}"),
            playerId = world.playerId,
            companionId = companion.id,
            role = role,
            assigningInstitution = institution,
            assignedDay = 0,
            authorities = listOf(duty),
            notes = text,
            appointmentId = posting?.id,
            mentorshipId = mentorship?.id,
            superiorId = superior,
        )
        val withRecord = world.copy(officialAssignments = listOf(assignment))
        if (!announce || world.hour != 0L) return withRecord

        val event = WorldEvent(
            id = EntityId("event.${assignment.id.value}"),
            hour = world.hour,
            kind = if (mentorship != null) EventKind.APPOINTMENT else EventKind.TRANSFER,
            triggerId = assignment.id,
            people = setOf(companion.id, world.playerId),
            organizations = setOfNotNull(organization),
            systemId = companion.locationId,
            cause = institution,
            effect = text,
            featured = true,
        )
        val announced = withRecord.copy(chronicle = world.chronicle.append(event))
        // Someone the player has yet to meet does not write first. That meeting keeps its own opening.
        if (companion.id in world.unmet) return announced
        val message = ChatMessage(announced.nextId, announced.hour, companion.id, Arrival.report(announced, companion, mentorship != null), causeId = assignment.id)
        val chat = Chat(Chats.direct(companion.id), ChatKind.DIRECT, companion.name, setOf(companion.id), listOf(message))
        return announced.copy(
            nextId = announced.nextId + 1,
            chats = if (announced.chats.any { it.id == chat.id }) announced.chats else announced.chats + chat,
            servicePlan = announced.servicePlan.copy(firstDay = FirstDay(companion.id)),
        )
    }
}
