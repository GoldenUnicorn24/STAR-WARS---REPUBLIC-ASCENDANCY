package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * One task the staff carries out with one fleet, from the briefing to the debriefing. It fights no battle and flies no route of its own:
 * supply, voyage and mission are the ordinary orders of whoever leads it, and every figure of the report is read from the ships and the account.
 */
@Serializable
enum class StaffTaskKind(val label: String, val brief: String, val mission: MissionKind, val hours: Int, val security: Int, val goods: Resources = Resources(0, 0, 0)) {
    PATROL("Patrouille", "Einen Tag lang Präsenz zeigen und melden, was im System geschieht.", MissionKind.PATROL, 24, 2),
    ESCORT("Geleitschutz", "Zivile Transporte durch ein unsicheres System bringen.", MissionKind.ESCORT, 12, 1),
    GUARD("Stellung decken", "Drei Tage lang ein bedrohtes System halten.", MissionKind.DEFEND, 72, 4),
    /** Goods are taken from the service account when the fleet leaves, and stay in the system where they are needed. */
    SUPPLY("Versorgungsflug", "Güter vom Dienstkonto in ein eigenes System bringen, dem etwas fehlt.", MissionKind.RESUPPLY, 8, 1, Resources(2_400, 60, 30)),
    /** Only for troops the leader and the player may both command. */
    SUPPORT("Truppen unterstützen", "Einen Tag bei Bodentruppen: Nachschub ausgeben, Verwundete versorgen, gemeinsam üben.", MissionKind.TRANSPORT, 24, 0, Resources(900, 20, 0)),
}

@Serializable
enum class StaffApproach(val label: String, val text: String) {
    SWIFT("Sofort aufbrechen", "Der Verband fliegt mit dem, was an Bord ist."),
    SUPPLIED("Erst Vorräte sichern", "Kostet zwölf Stunden und Nachschub vom Dienstkonto."),
}

@Serializable
enum class StaffPhase(val label: String) {
    PREPARING("Vorbereitung"), EN_ROUTE("Anflug"), ON_STATION("Im Einsatzraum"), RETURNING("Rückkehr"), DEBRIEF("Nachbesprechung"), CLOSED("Abgeschlossen"),
}

/** What the leader cannot decide alone. */
@Serializable
enum class StaffQuestion(val text: String, val answers: List<StaffAnswer>) {
    LOW_STOCK("Die Vorräte reichen nur knapp. Trotzdem aufbrechen?", listOf(StaffAnswer.RESUPPLY, StaffAnswer.GO_ON, StaffAnswer.WITHDRAW)),
    ENEMY("Gegnerische Kriegsschiffe stehen im Einsatzraum. Bleiben oder abziehen?", listOf(StaffAnswer.GO_ON, StaffAnswer.WITHDRAW)),
    PACE("Der Verband steht im Einsatzraum. Wie gründlich gehst du vor?", listOf(StaffAnswer.SHORT, StaffAnswer.THOROUGH)),
}

@Serializable
enum class StaffAnswer(val label: String) {
    GO_ON("Weitermachen"), RESUPPLY("Erst Vorräte ergänzen"), WITHDRAW("Abziehen"), SHORT("Zügig nach Plan"), THOROUGH("Gründlich, halbe Zeit länger"),
}

@Serializable
enum class StaffOutcome(val label: String) { SUCCESS("Gelungen"), PARTIAL("Teilweise gelungen"), FAILED("Gescheitert"), ABORTED("Abgebrochen") }

/** What the player makes of the result. Remembered by the leader. */
@Serializable
enum class StaffFollowUp(val label: String, val text: String) {
    PRAISE("Leistung anerkennen", "Stärkt Vertrauen und Moral."),
    CRITIQUE("Fehler offen besprechen", "Kostet etwas Moral, bringt Erfahrung und Respekt."),
    REST("Zwei Tage Ruhe geben", "Senkt die Belastung. So lange übernimmt die Person keinen Auftrag."),
}

@Serializable
data class StaffNote(val hour: Long, val text: String)

/** The state of the fleet when the order was given. */
@Serializable
data class StaffBaseline(val ships: Set<EntityId>, val hull: Int, val stock: Int)

@Serializable
data class StaffReport(
    val outcome: StaffOutcome, val cause: String, val hours: Int,
    val shipsBefore: Int, val shipsLost: Int, val hullBefore: Int, val hullAfter: Int, val stockBefore: Int, val stockAfter: Int,
    val spent: Resources = Resources(0, 0, 0), val security: Int = 0, val comment: String = "",
)

@Serializable
data class StaffTask(
    val id: EntityId,
    val kind: StaffTaskKind,
    val fleetId: EntityId,
    val leaderId: EntityId,
    val targetId: EntityId,
    val homeId: EntityId,
    val approach: StaffApproach,
    val startHour: Long,
    val before: StaffBaseline,
    val phase: StaffPhase = StaffPhase.PREPARING,
    val phaseHour: Long = startHour,
    /** End of the preparation or of the time on station. Voyages have their own arrival. */
    val untilHour: Long? = null,
    val question: StaffQuestion? = null,
    /** Doubts the player has already settled. They are not raised again. */
    val settled: Set<StaffQuestion> = emptySet(),
    val thorough: Boolean = false,
    /** Set when the task ends early or has failed. The fleet still has to come home. */
    val outcome: StaffOutcome? = null,
    val cause: String = "",
    val security: Int = 0,
    val spent: Resources = Resources(0, 0, 0),
    val log: List<StaffNote> = emptyList(),
    val report: StaffReport? = null,
    val followUp: StaffFollowUp? = null,
    val endHour: Long? = null,
) {
    val open get() = phase != StaffPhase.CLOSED
    /** Ships and leader are bound. After the return only the talk about it is left. */
    val running get() = phase < StaffPhase.DEBRIEF

    companion object {
        const val RUNNING = 3
        const val KEPT = 24
        const val LOG = 16
        const val PREPARATION = 12
        const val REST = 48L
        /** A debriefing nobody holds is filed by the staff. */
        const val FILED = 7 * 24L
    }
}

fun WorldState.staffTaskOf(fleet: EntityId): StaffTask? = staffTasks.firstOrNull { it.running && it.fleetId == fleet }
fun WorldState.staffTaskLed(person: EntityId): StaffTask? = staffTasks.firstOrNull { it.running && it.leaderId == person }
