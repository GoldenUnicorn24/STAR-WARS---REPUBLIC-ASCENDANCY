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
        val text = if (mentorship != null) {
            "$institution teilt ${companion.name} als Padawan zu. ${world.player.name} übernimmt die Ausbildung."
        } else {
            "$institution versetzt ${companion.name} auf den Posten „$duty“."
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
        return withRecord.copy(chronicle = world.chronicle.append(event))
    }
}
