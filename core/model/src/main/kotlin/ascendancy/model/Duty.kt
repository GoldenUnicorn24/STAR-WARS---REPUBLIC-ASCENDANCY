package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class DutyPhase(val label: String) {
    OFFER("Angeboten"), ASSIGNED("Zugewiesen"), WORK("In Arbeit"), WAIT("Unterwegs"),
    SUCCESS("Erfolg"), PARTIAL("Teilerfolg"), FAILURE("Gescheitert"), CANCELLED("Abgebrochen"), INVALID("Lage geändert");
    val terminal get() = ordinal >= SUCCESS.ordinal
}

@Serializable
enum class DutyKind { TRAINING, MEDIATION, AUDIT, REUNION, PATROL }

@Serializable
data class Duty(
    val serial: Long,
    val organization: EntityId,
    val issuer: EntityId,
    val system: EntityId,
    val control: EntityId,
    val kind: DutyKind,
    val title: String,
    val skill: Skill,
    val fleet: EntityId? = null,
    val unit: EntityId? = null,
    val required: Boolean = false,
    val phase: DutyPhase = DutyPhase.OFFER,
    val deadline: Long? = null,
    val ready: Long? = null,
    val thorough: Boolean = false,
    val mission: EntityId? = null,
)

@Serializable
data class ServiceRecord(
    val serial: Long = 1,
    val successes: Int = 0,
    val passed: Set<DutyKind> = emptySet(),
    val active: Duty? = null,
    val last: String = "",
    val available: Long = 0,
    val story: String? = null,
    val readReports: Set<String> = emptySet(),
    val originChoices: Map<String, String> = emptyMap(),
    val catalog: Int = 1,
    val promise: String? = null,
) {
    val qualified get() = successes >= 3 && passed.size >= 3
    val instructor get() = qualified && successes >= 8 && DutyKind.REUNION in passed
}
