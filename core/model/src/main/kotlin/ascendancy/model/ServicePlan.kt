package ascendancy.model

import kotlinx.serialization.Serializable

/** What two people can do together on duty. [hours] is the time it really takes. */
@Serializable
enum class ServiceDateKind(val label: String, val hours: Int, val text: String) {
    LESSON("Ausbildungsstunde", 2, "Eine Lektion aus dem Ausbildungsplan mit einer praktischen Aufgabe."),
    MEDITATION("Gemeinsame Meditation", 2, "Ruhe und Sammlung für beide. Senkt den Stress."),
    BRIEFING("Lagebesprechung", 1, "Lage, Erwartungen und offene Fragen. Stärkt Vertrauen und Respekt."),
    INSPECTION("Verband inspizieren", 4, "Ausrüstung und Bereitschaft eines Verbands prüfen."),
    PERSONNEL("Personalgespräche", 3, "Mit der Truppe sprechen und Sorgen aufnehmen. Hebt die Moral.");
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

@Serializable
data class ServicePlan(val dates: List<ServiceDate> = emptyList(), val firstDay: FirstDay? = null) {
    val open get() = dates.filter { it.state.open }

    companion object {
        const val OPEN = 8
        /** Finished entries that stay readable. */
        const val KEEP = 24
        const val MOVES = 2
    }
}
