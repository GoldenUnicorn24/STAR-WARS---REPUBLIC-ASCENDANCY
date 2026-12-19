package ascendancy.model.assignment

import ascendancy.model.EntityId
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
    val visibleIn: Set<String> = setOf("profile", "personnel", "command", "relationships", "missions", "chronicle", "briefing", "holocomm")
)

@Serializable
enum class AssignmentStatus {
    ACTIVE,
    COMPLETED,
    TRANSFERRED,
    TERMINATED
}

/**
 * Factory for Day-1 assignments depending on career path.
 * Prevents invalid assignments for unqualified paths.
 */
object AssignmentFactory {
    fun forJediGeneral(playerId: EntityId, padawanId: EntityId, day: Int = 0): OfficialAssignment =
        OfficialAssignment(
            id = EntityId("assign-jedi-${padawanId.value}"),
            playerId = playerId,
            companionId = padawanId,
            role = "Padawan",
            assigningInstitution = "Jedi-Rat",
            assignedDay = day,
            authorities = listOf("Ausbildung", "Gemeinsame Missionen", "Holokommunikation"),
            notes = "Offizielle Zuteilung durch den Jedi-Rat an Tag 1."
        )

    fun forRepublicGeneral(playerId: EntityId, commanderId: EntityId, day: Int = 0): OfficialAssignment =
        OfficialAssignment(
            id = EntityId("assign-rep-${commanderId.value}"),
            playerId = playerId,
            companionId = commanderId,
            role = "Commander",
            assigningInstitution = "Oberkommando der Republik / GAR",
            assignedDay = day,
            authorities = listOf("Einheitenführung", "Flottenbefehle", "Versetzungen"),
            notes = "Versetzungsbefehl und Vorstellung in der Befehlskette an Tag 1."
        )
}
