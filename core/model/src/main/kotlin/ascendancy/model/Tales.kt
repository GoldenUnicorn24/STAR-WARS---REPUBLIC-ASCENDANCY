package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class TaleGroup(val label: String) { ARC("Entwicklung"), PERSONAL("Persönlich"), JOURNEY("Unterwegs") }

/**
 * Stories with several chapters. Each begins because of something that is really so in this campaign, asks more than once, and has more than one end.
 * [pause]: days until the same story may begin again, with other people or somewhere else.
 */
@Serializable
enum class TaleKind(val label: String, val group: TaleGroup, val pause: Int) {
    DEPOTS("Leere Depots", TaleGroup.ARC, 150), UNREST("Unruhe vor Ort", TaleGroup.ARC, 150), RIFT("Zwei Handschriften", TaleGroup.ARC, 180), REBUILD("Wieder aufbauen", TaleGroup.ARC, 150),
    CONFLICT("Zwei Zusagen", TaleGroup.PERSONAL, 40), OFFER("Ein Angebot anderswo", TaleGroup.PERSONAL, 120), SECRET("Unter vier Augen", TaleGroup.PERSONAL, 120), SPARRING("Gemeinsames Training", TaleGroup.PERSONAL, 45),
    REUNION("Wiedersehen", TaleGroup.PERSONAL, 40), INVITATION("Eine Einladung", TaleGroup.PERSONAL, 35), HOME("Nachricht von zu Hause", TaleGroup.PERSONAL, 90), UNSPOKEN("Unausgesprochen", TaleGroup.PERSONAL, 60),
    AMBITION("Mehr Verantwortung", TaleGroup.PERSONAL, 90), BIRTHDAY("Ein besonderer Tag", TaleGroup.PERSONAL, 60), LOAN("Ein alter Gefallen", TaleGroup.PERSONAL, 150),
    SIGNAL("Signal im Leerraum", TaleGroup.JOURNEY, 25), HARBOUR("Fremder Hafen", TaleGroup.JOURNEY, 20), ARCHIVE("Verlassene Station", TaleGroup.JOURNEY, 45),
    // 1.1.0
    SPONTANEOUS("Heute noch?", TaleGroup.PERSONAL, 35), ABSENCE("Eine lange Fahrt", TaleGroup.PERSONAL, 120), COMEBACK("Nicht ganz zurück", TaleGroup.PERSONAL, 60), ENDEAVOUR("Ein eigenes Ziel", TaleGroup.PERSONAL, 70),
    DUTYCALL("Der Dienst ruft", TaleGroup.PERSONAL, 45), VENTURE("Das alte Shuttle", TaleGroup.PERSONAL, 150), QUARREL("Nach dem Streit", TaleGroup.PERSONAL, 60), DOORS("Zwei Schlüssel", TaleGroup.PERSONAL, 90),
    CORRIDOR("Der offene Weg", TaleGroup.ARC, 160), YARDS("Volle Werften", TaleGroup.ARC, 160), RETURNEES("Die Heimkehrer", TaleGroup.ARC, 160), INQUIRY("Die Untersuchung", TaleGroup.ARC, 140),
    WRECKS("Das Wrackfeld", TaleGroup.JOURNEY, 40), PASSENGERS("Mitreisende", TaleGroup.JOURNEY, 30), BEACON("Eine stumme Boje", TaleGroup.JOURNEY, 60),
}

@Serializable
data class Tale(
    val id: EntityId, val kind: TaleKind, val personId: EntityId, val placeId: EntityId, val startHour: Long, val reason: String,
    val chapter: String, val sinceHour: Long,
    /** Until then an answer is possible, or until then something is under way. */
    val untilHour: Long,
    /** False while something is under way and nobody has to decide. */
    val asks: Boolean,
    val otherId: EntityId? = null,
    /** The motion, task, date or journey that carries it on. */
    val linkId: EntityId? = null,
    /** What was chosen, chapter by chapter. */
    val path: List<String> = emptyList(),
    val outcome: StaffOutcome? = null, val ending: String = "", val result: String = "", val endHour: Long? = null, val log: List<StaffNote> = emptyList(),
) {
    val open get() = outcome == null

    companion object {
        const val KEPT = 30
        const val LOG = 12
        /** Days between the beginning of two stories. */
        const val PAUSE = 4
    }
}
