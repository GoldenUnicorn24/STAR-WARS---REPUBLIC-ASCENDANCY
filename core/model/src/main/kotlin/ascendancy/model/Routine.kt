package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class RoutineKind(val label: String) { SUPPLY("Vorräte auffüllen"), REPAIR("Schäden beheben") }

@Serializable
enum class RoutineStatus(val label: String) {
    ACTIVE("Läuft"), DONE("Erledigt"), EXHAUSTED("Budgetrahmen erschöpft"), REVOKED("Widerrufen"), INVALID("Zuständigkeit entfallen"),
}

/** A routine job handed to a real officer. They use their own mandate, never the grantor's. */
@Serializable
data class StandingOrder(
    val id: EntityId,
    val grantorId: EntityId,
    val deputyId: EntityId,
    val fleetId: EntityId,
    val kind: RoutineKind,
    val limit: Resources,
    val spent: Resources = Resources(0, 0, 0),
    val startHour: Long,
    val endsHour: Long,
    val status: RoutineStatus = RoutineStatus.ACTIVE,
    val completed: Int = 0,
    val report: String = "",
)
