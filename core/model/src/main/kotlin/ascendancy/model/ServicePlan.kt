package ascendancy.model

import kotlinx.serialization.Serializable

/** What two people can do together on duty. [hours] is the time it really takes. */
@Serializable
enum class ServiceDateKind(val label: String, val hours: Int, val text: String) {
    LESSON("Ausbildungsstunde", 2, "Eine Lektion aus dem Ausbildungsplan mit einer praktischen Aufgabe."),
    MEDITATION("Gemeinsame Meditation", 2, "Ruhe und Sammlung für beide. Senkt den Stress."),
    BRIEFING("Lagebesprechung", 1, "Lage, Erwartungen und offene Fragen. Stärkt Vertrauen und Respekt."),
    INSPECTION("Verband inspizieren", 4, "Ausrüstung und Bereitschaft eines Verbands prüfen."),
    PERSONNEL("Personalgespräche", 3, "Mit der Truppe sprechen und Sorgen aufnehmen. Hebt die Moral."),
    TRIAL("Praktische Prüfung", 4, "Eine Aufgabe ohne Anleitung. Du beobachtest und greifst nur ein, wenn es nötig ist."),
    COUNSEL("Dienstgespräch", 1, "Deine Arbeit, offen besprochen. Geht auch über das Holonet."),
    EXERCISE("Gemeinsame Übung", 2, "Zusammen üben, was im Dienst gebraucht wird."),
    STORES("Vorräte durchgehen", 3, "Listen, Lager, Laderaum. Füllt den Verband aus dem Lager vor Ort auf."),
    OUTREACH("Gespräch vor der Sitzung", 2, "Zuhören, bevor abgestimmt wird. Stärkt deinen Einfluss im Ausschuss."),
    SHIFT("Gemeinsame Schicht", 4, "Ein gewöhnlicher Dienst, nur zu zweit. Wer ihn gut macht, fällt auf.");
}

@Serializable
enum class ServiceDateState(val label: String) {
    PLANNED("Geplant"), DELEGATED("Übertragen"), SUCCESS("Gelungen"), PARTIAL("Teilweise gelungen"), FAILURE("Misslungen"), MISSED("Ausgefallen"), CANCELLED("Abgesagt");

    val open get() = this == PLANNED || this == DELEGATED
}

/** One agreed piece of duty. It begins at [hour] and lasts as long as its kind says. */
@Serializable
data class ServiceDate(
    val id: EntityId,
    val kind: ServiceDateKind,
    val personId: EntityId,
    val hour: Long,
    val systemId: EntityId,
    /** Subject of a lesson. */
    val focus: MentoringFocus? = null,
    /** Ground formation or fleet of an inspection. */
    val unitId: EntityId? = null,
    val state: ServiceDateState = ServiceDateState.PLANNED,
    val moves: Int = 0,
    val report: String? = null,
    /** What the other one says about it afterwards. Null while it is open, when it did not take place, and in older saves. */
    val reaction: String? = null,
) {
    val end get() = hour + kind.hours
}

@Serializable
enum class FirstDayStep { NOTICE, GREETING, PLANNING, SERVICE, REVIEW, CLOSED }

/** How the player receives the new companion. Remembered by the person, never a right or a duty. */
@Serializable
enum class Welcome(val label: String) { FORMAL("Dienstlich begrüßen"), WARM("Persönlich willkommen heißen"), CLEAR("Erwartungen klar benennen") }

/** The opening day with a companion who was officially assigned. Only new campaigns have one, older saves are never given one afterwards. */
@Serializable
data class FirstDay(val personId: EntityId, val step: FirstDayStep = FirstDayStep.NOTICE, val welcome: Welcome? = null, val dateId: EntityId? = null)

/** The steps of the first weeks together. Each one is reached by what really happens in the campaign. */
@Serializable
enum class PathStep(val label: String, val text: String) {
    LESSONS("Zwei Lektionen", "Haltet zwei Lektionen aus dem Ausbildungsplan. Zwischen ihnen liegt mindestens ein Tag."),
    TRIAL("Praktische Prüfung", "Setze eine Prüfung an. Eine misslungene kann am nächsten Tag wiederholt werden."),
    INSPECTION("Inspektion", "Seht euch gemeinsam einen Verband an oder sprecht mit der Truppe."),
    SHORTAGE("Engpass beheben", "Behebe, was bei der Inspektion aufgefallen ist."),
    TASK("Eigener Auftrag", "Gib einen Stabsauftrag ab und besprich ihn danach."),
    ASSESSMENT("Bewertung", "Sag offen, was du von der Leistung hältst."),
    DONE("Abgeschlossen", "Nach ein paar Tagen Abstand könnt ihr euch ein neues Ziel setzen."),
}

@Serializable
enum class PathKind(val label: String, val steps: List<PathStep>) {
    APPRENTICE("Ausbildungsziel", listOf(PathStep.LESSONS, PathStep.TRIAL, PathStep.ASSESSMENT, PathStep.DONE)),
    OFFICER("Führungsziel", listOf(PathStep.INSPECTION, PathStep.SHORTAGE, PathStep.TASK, PathStep.ASSESSMENT, PathStep.DONE)),
}

@Serializable
enum class PathVerdict(val label: String, val text: String) {
    RECOMMEND("Empfehlung aussprechen", "Hebt die Beurteilung deutlich. Nur nach einem gelungenen Nachweis."),
    PRAISE("Fortschritt anerkennen", "Stärkt Vertrauen und Moral, ohne eine Stufe zu empfehlen."),
    REPEAT("Noch nicht so weit", "Ehrlich und unbequem. Bringt Erfahrung und Respekt, kostet etwas Moral."),
}

@Serializable
data class ServicePath(
    val personId: EntityId, val kind: PathKind, val step: PathStep, val startHour: Long, val stepHour: Long,
    /** Lessons already held when the way began. */
    val base: Int = 0, val completed: Int = 0, val log: List<StaffNote> = emptyList(),
)

@Serializable
data class ServicePlan(val dates: List<ServiceDate> = emptyList(), val firstDay: FirstDay? = null, val paths: List<ServicePath> = emptyList()) {
    val open get() = dates.filter { it.state.open }

    companion object {
        const val OPEN = 8
        /** Finished entries that stay readable. */
        const val KEEP = 24
        const val MOVES = 2
        const val PATHS = 6
    }
}
