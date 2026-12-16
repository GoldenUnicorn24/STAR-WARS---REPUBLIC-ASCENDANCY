package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class DutyPhase(val label: String) {
    OFFER("Angeboten"), ASSIGNED("Zugewiesen"), WORK("In Arbeit"), WAIT("Unterwegs"),
    SUCCESS("Erfolg"), PARTIAL("Teilerfolg"), FAILURE("Gescheitert"), CANCELLED("Abgebrochen"), INVALID("Lage geändert");
    val terminal get() = ordinal >= SUCCESS.ordinal
}

@Serializable
enum class DutyKind { TRAINING, MEDIATION, AUDIT, REUNION, PATROL, STRIKE, ESCORT, LANDING, INQUIRY, SHIFT }

/** A step is finished by what happened in the world, not by pressing a button. */
@Serializable
enum class StepKind { BRIEF, READY, EMBARK, DEPLOY, HOLD, LAND, TRAVEL, DECIDE, SHIFT, RETURN }

@Serializable
data class DutyStep(val kind: StepKind, val title: String, val system: EntityId, val hours: Int = 0)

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
    val steps: List<DutyStep> = emptyList(),
    val done: Int = 0,
    val startHour: Long = 0,
    val approach: String? = null,
    /** Fixed at the decisive step. Only the way back can still lower it. */
    val outcome: DutyPhase? = null,
    val log: List<String> = emptyList(),
) {
    val step: DutyStep? get() = steps.getOrNull(done)
}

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
    /** A declined commission is not offered again before this hour. */
    val commissionAfter: Long = 0,
) {
    val qualified get() = successes >= 3 && passed.size >= 3
    val instructor get() = qualified && successes >= 8 && DutyKind.REUNION in passed
}
