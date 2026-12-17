package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * One undertaking of ships and troops together, from the briefing to the final report. It owns nothing and decides no battle: every step
 * is an ordinary order, and every result comes from the battles that have really been fought. Commands of other officers use the same record.
 */
@Serializable
enum class OperationKind(val label: String, val brief: String, val goal: GroundGoal?) {
    CONQUEST("Landung und Einnahme", "Orbit sichern, Truppen landen, zwei von drei Stellungen nehmen und zwei Tage halten.", GroundGoal.SEIZE),
    RELIEF("Entsatz und Verteidigung", "Den Orbit einer eigenen Welt freikämpfen und zwei Tage sichern. Mitgebrachte Truppen verstärken die Garnison.", null),
    EVACUATION("Evakuierung", "Abgeschnittene Truppen aus feindlichem Gebiet holen. Der Orbit muss frei sein und Platz an Bord.", GroundGoal.EVACUATE),
    RESCUE("Befreiung Gefangener", "Ein bestätigtes Lager erreichen und die Gefangenen zurückbringen. Die Welt wird nicht besetzt.", GroundGoal.RESCUE),
    RAID("Relais ausschalten", "Kurzer Einsatz am Boden. Schwächt die Garnison für einen späteren Angriff.", GroundGoal.SUPPORT),
}

@Serializable
enum class OperationPhase(val label: String) {
    BRIEFING("Vorbereitung"), MARCH("Anmarsch"), ORBIT("Kampf um den Orbit"), LANDING("Landung"), GROUND("Bodengefecht"), SECURE("Stabilisierung"), RETURN("Rückkehr"), CLOSED("Abgeschlossen"),
}

@Serializable
enum class OperationOutcome(val label: String) { SUCCESS("Erfolg"), PARTIAL("Teilerfolg"), FAILED("Gescheitert"), ABORTED("Abgebrochen") }

@Serializable
data class OperationReport(
    val outcome: OperationOutcome, val cause: String, val hours: Int,
    val shipsLost: Int = 0, val elementsLost: Int = 0, val wounded: Int = 0, val missing: Int = 0, val freed: Int = 0,
    val spent: Resources = Resources(0, 0, 0),
    val controlChanged: Boolean = false, val ownerKeepsTitle: Boolean = false,
    /** Paid once, when the operation closes. */
    val reward: Resources = Resources(0, 0, 0), val reputation: Int = 0,
)

@Serializable
data class JointOperation(
    val id: EntityId,
    val name: String,
    val kind: OperationKind,
    val factionId: EntityId,
    val commanderId: EntityId,
    val target: EntityId,
    val home: EntityId,
    val fleets: Set<EntityId>,
    val formations: Set<EntityId>,
    val startHour: Long,
    /** The force has to be at the target by then. */
    val deadline: Long,
    val phase: OperationPhase = OperationPhase.BRIEFING,
    val phaseHour: Long = startHour,
    /** The staff carries out the steps that have been approved. False: every step waits for the commander. */
    val delegated: Boolean = false,
    /** Set while the staff wants a decision before it goes on. */
    val question: String? = null,
    /** The commander has answered: go on although the risk is high. */
    val accepted: Boolean = false,
    /** Campaign of an officer this record belongs to. */
    val campaignId: EntityId? = null,
    val shipsBefore: Set<EntityId> = emptySet(),
    val elementsBefore: Map<EntityId, Int> = emptyMap(),
    val controllerBefore: EntityId? = null,
    val battles: Set<EntityId> = emptySet(),
    val landings: Set<EntityId> = emptySet(),
    val goalHour: Long? = null,
    val partly: Boolean = false,
    val spent: Resources = Resources(0, 0, 0),
    val log: List<String> = emptyList(),
    val report: OperationReport? = null,
    val endHour: Long? = null,
) {
    val open get() = phase != OperationPhase.CLOSED

    companion object {
        const val OPEN = 24
        const val KEPT = 60
        const val LOG = 24
        const val HOLD = 48L
        const val WINDOW = 30 * 24L
    }
}

/** The running operation that has reserved this fleet or these troops. */
fun WorldState.operationOf(unit: EntityId): JointOperation? = jointOperations.firstOrNull { it.open && (unit in it.fleets || unit in it.formations) }
