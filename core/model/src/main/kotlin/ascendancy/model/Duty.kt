package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class DutyPhase(val label: String) {
    OFFER("Angeboten"), ASSIGNED("Zugewiesen"), WORK("In Arbeit"), WAIT("Unterwegs"),
    SUCCESS("Erfolg"), PARTIAL("Teilerfolg"), FAILURE("Gescheitert"), CANCELLED("Abgebrochen"), INVALID("Lage geändert");
    val terminal get() = ordinal >= SUCCESS.ordinal
}

@Serializable
enum class DutyKind { TRAINING, MEDIATION, AUDIT, REUNION, PATROL, STRIKE, ESCORT, LANDING, INQUIRY, SHIFT, BUILDUP }

/** A step is finished by what happened in the world, not by pressing a button. */
@Serializable
enum class StepKind { BRIEF, READY, EMBARK, DEPLOY, HOLD, LAND, TRAVEL, DECIDE, SHIFT, RETURN, PRODUCE }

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
    /** Number of the next new object when the assignment was accepted. Ships and squadrons from this number on count for it. */
    val mark: Long = 0,
) {
    val step: DutyStep? get() = steps.getOrNull(done)
}

@Serializable
enum class GuideMode { OFF, OFFERED, ON }

/** The voluntary help of one campaign. [done] holds steps the world has really shown once. */
@Serializable
data class GuideRecord(val mode: GuideMode = GuideMode.OFF, val done: Set<String> = emptySet(),
    /** Goals of the first days that were met, pages that were opened, hints that were put away. */
    val seen: Set<String> = emptySet())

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
    /** Last assignment whose grant was paid. Serials only grow, so nothing is paid twice. */
    val paid: Long = 0,
    val guide: GuideRecord = GuideRecord(),
) {
    val qualified get() = successes >= 3 && passed.size >= 3
    val instructor get() = qualified && successes >= 8 && DutyKind.REUNION in passed
}
