package ascendancy.model.assignment

import ascendancy.model.EntityId
import ascendancy.model.MentorStatus
import ascendancy.model.WorldState
import kotlinx.serialization.Serializable

/**
 * Official Day-1 (or later) assignment of a companion / subordinate.
 * Persistent entity with assigning institution, role, date, status and authorities.
 * Visible in profile, personnel overview, command structure, relationships, missions, chronicle, daily briefing and holocomm.
 */
@Serializable
data class OfficialAssignment(
    val id: EntityId,
    val playerId: EntityId,
    val companionId: EntityId,
    val role: String,                    // e.g. "Padawan", "Commander", "Geschäftspartner"
    val assigningInstitution: String,    // e.g. "Jedi-Rat", "Oberkommando der Republik", "GAR"
    val assignedDay: Int,                // game day (0 = Day 1)
    val status: AssignmentStatus = AssignmentStatus.ACTIVE,
    val authorities: List<String> = emptyList(), // e.g. "Ausbildung", "Einheitenführung", "Beratung"
    val notes: String? = null,
    val appointmentId: EntityId? = null,
    val mentorshipId: EntityId? = null,
    /** Whom the person answers to in the service. Null for colleagues without subordination and for records of older versions. */
    val superiorId: EntityId? = null,
)

@Serializable
enum class AssignmentStatus {
    ACTIVE,
    COMPLETED,
    TRANSFERRED,
    TERMINATED
}

fun OfficialAssignment.statusIn(world: WorldState): AssignmentStatus {
    if (mentorshipId != null) return when (world.mentorRelationships.find { it.id == mentorshipId }?.status) {
        MentorStatus.ACTIVE, MentorStatus.PAUSED -> AssignmentStatus.ACTIVE
        MentorStatus.COMPLETED -> AssignmentStatus.COMPLETED
        MentorStatus.ENDED, null -> AssignmentStatus.TERMINATED
    }
    return if (appointmentId == null || world.appointmentsByPerson[companionId].orEmpty().any { it.id == appointmentId && it.active(world.hour) }) status
        else AssignmentStatus.TRANSFERRED
}
