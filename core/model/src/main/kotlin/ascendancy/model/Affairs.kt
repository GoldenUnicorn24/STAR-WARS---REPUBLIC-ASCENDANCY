package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * Something that has come up in the campaign and asks for a decision, from the first word to what became of it. It is never drawn by lot:
 * a system is unsafe, a delivery stalls, a friend is worn out. Tasks, dates, journeys and accounts it leads to are the ordinary ones.
 */
@Serializable
enum class AffairKind(val label: String, val personal: Boolean, val hours: Int, val pause: Int) {
    GAP("Lücke in der Sicherung", false, 72, 10), GOAL("Aufgabe für die Ausbildung", false, 96, 12),
    DEAL("Stockende Lieferungen", false, 72, 10), AID("Bitte um Hilfe", false, 96, 12),
    WORRY("Jemand ist erschöpft", true, 72, 14), DISTANCE("Lange nichts gehört", true, 120, 21),
}

@Serializable
enum class AffairStep(val label: String) { ASKED("Deine Entscheidung"), RUNNING("Läuft"), REVIEW("Gespräch danach"), CLOSED("Abgeschlossen") }

@Serializable
enum class AffairChoice(val label: String, val text: String) {
    LEAD("Selbst führen", "Du triffst vor Ort alle Entscheidungen und trägst das Ergebnis."),
    DELEGATE("Führung übertragen", "Der Verband bricht sofort auf. Das Ergebnis hängt an Können und Belastung der Person."),
    PREPARE("Erst die Vorräte", "Zwölf Stunden später und auf Kosten des Dienstkontos, dafür mit vollen Laderäumen."),
    TOGETHER("Gemeinsam üben", "Ein fester Termin mit dir. Deine Erfahrung hilft."),
    ALONE("Allein versuchen lassen", "Zwei Tage ohne Anleitung. Mehr Erfahrung, aber auch das Risiko zu scheitern."),
    RECOVER("Erst zur Ruhe kommen", "Zwei freie Tage. Senkt die Belastung, bringt keinen Fortschritt."),
    BUY("Neu verhandeln und kaufen", "3.200 Credits vom Dienstkonto. In drei Tagen treffen 80 Legierung ein."),
    SEIZE("Bestände beschlagnahmen", "Material sofort, bezahlt wird nichts. Kostet Sicherheit im System und Ansehen vor Ort."),
    GUARD("Transporte schützen lassen", "Ein Verband deckt das System. Dauert länger, löst aber die Ursache."),
    TRAVEL("Selbst hinreisen", "Eine echte Reise und zwölf Stunden Arbeit vor Ort."),
    ORGANISE("Von hier aus organisieren", "Drei Tage Gespräche. Verwaltung und Diplomatie entscheiden."),
    GIVE("Aus eigener Tasche helfen", "200 Credits von deinem Privatkonto, sofort."),
    MEET("Ein Treffen anbieten", "Ein Termin in deinem Kalender. Wer nicht kommt, enttäuscht."),
    WRITE("Aufmunternd schreiben", "Hilft ein wenig, sofort."),
    HONEST("Offen sagen, warum du dich nicht gemeldet hast", "Ehrlich und ohne Termin."),
    LATER("Gerade geht es nicht", "Wird verstanden, tut aber weh."),
    REFUSE("Ablehnen", "Du sagst klar ab. Die Lage vor Ort bleibt, wie sie ist, oder wird schlechter."),
}

/** What is said afterwards. */
@Serializable
enum class AffairReview(val label: String, val text: String) {
    PRAISE("Fortschritt anerkennen", "Stärkt Vertrauen und Moral."),
    CRITIQUE("Fehler offen besprechen", "Bringt Erfahrung und Respekt, kostet etwas Moral."),
    RECOMMEND("Empfehlung schreiben", "Hebt die Beurteilung. Nur nach einem gelungenen Ergebnis, und keine Beförderung."),
    COMPENSATE("Entschädigung zahlen", "1.500 Credits vom Dienstkonto beruhigen das System."),
    STAND("Bei der Entscheidung bleiben", "Kostet nichts, die Stimmung im System sinkt weiter."),
    KEEP("In Verbindung bleiben", "Vertieft die Bekanntschaft."),
    LEAVE("Es dabei belassen", "Dein Einsatz spricht sich herum."),
}

@Serializable
data class Affair(
    val id: EntityId, val kind: AffairKind, val personId: EntityId, val placeId: EntityId, val startHour: Long,
    /** Without an answer until then the matter goes its own way. */
    val untilHour: Long,
    /** The facts it began with, in figures. */
    val reason: String,
    val step: AffairStep = AffairStep.ASKED,
    val fleetId: EntityId? = null, val task: StaffTaskKind? = null, val focus: MentoringFocus? = null,
    val choice: AffairChoice? = null,
    /** The staff task, date or meeting that carries it on. */
    val linkId: EntityId? = null,
    val dueHour: Long? = null, val outcome: StaffOutcome? = null, val result: String = "", val review: AffairReview? = null,
    val endHour: Long? = null, val log: List<StaffNote> = emptyList(),
) {
    val open get() = step != AffairStep.CLOSED

    companion object {
        /** One matter of duty and one personal one at the same time. More would be noise. */
        const val OPEN = 2
        const val KEPT = 24
        const val LOG = 8
        /** Days between the beginning of two matters, whatever they are about. */
        const val PAUSE = 3
        const val REVIEW = 7 * 24L
    }
}
