package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * People and troops who did not come back from a battle. One record per person or per kind of troops of one formation. Treatment is
 * never described: what counts is who is missing, what is known about them, who is responsible and how they return.
 */
@Serializable
enum class CustodyCause(val label: String) {
    GROUND_DEFEAT("Niederlage am Boden"), SURRENDER("Kapitulation der Garnison"), LEFT_BEHIND("Evakuierung gescheitert"), SHIP_LOST("Verlust des Schiffs"),
}

@Serializable
enum class CustodyStatus(val label: String, val open: Boolean = false) {
    HELD("In Gewahrsam", true), TRANSFER("Überstellung läuft", true),
    EXCHANGED("Ausgetauscht"), RELEASED("Freigelassen"), RESCUED("Befreit"), ESCAPED("Aus eigener Kraft zurück"),
}

@Serializable
enum class NegotiationKind(val label: String, val text: String) {
    EXCHANGE("Austausch vorschlagen", "Braucht jemanden von der Gegenseite im Gewahrsam der eigenen. Dauert sechs Tage."),
    MEDIATION("Neutrale Vermittlung", "Kostet Geld und zwölf Tage. Kann scheitern, dann ist nach zehn Tagen ein neuer Versuch möglich."),
}

@Serializable
data class Negotiation(val kind: NegotiationKind, val actor: EntityId, val hour: Long, val dueHour: Long, val counterpart: EntityId? = null)

/** What a captured player can do. Everything takes time, and nothing is free. */
@Serializable
enum class CaptiveAction(val label: String, val text: String) {
    ASK("Um Austausch bitten", "Deine Seite prüft die Bitte innerhalb von vier Tagen. Ruf und vorhandene Gegenleistung entscheiden."),
    SUPPORT("Mitgefangene unterstützen", "Stärkt die Moral der anderen und deinen Ruf. Einmal in drei Tagen."),
    PREPARE("Gelegenheit abwarten", "Du beobachtest und planst. Nach sieben Tagen ist ein Versuch möglich."),
    ATTEMPT("Fluchtversuch wagen", "Nur nach Vorbereitung. Wahrnehmung, Mut und Gesundheit entscheiden. Ein Fehlschlag kostet Zeit und Kraft."),
    ACCEPT("Angebot annehmen", "Freilassung gegen dein Wort, dreißig Tage kein Kommando zu führen."),
    DECLINE("Angebot ablehnen", "Du bleibst bei deinen Leuten. Das spricht sich herum."),
}

@Serializable
data class CustodyRecord(
    val id: EntityId,
    /** Set for a single person, null for troops. */
    val personId: EntityId? = null,
    val formationId: EntityId? = null,
    val unitType: EntityId? = null,
    val men: Int = 1,
    val name: String,
    val factionId: EntityId,
    val organizationId: EntityId? = null,
    val holderId: EntityId,
    val systemId: EntityId,
    val cause: CustodyCause,
    val causeId: EntityId,
    val hour: Long,
    /** Officer of the holding side who answers for them. */
    val keeperId: EntityId? = null,
    val status: CustodyStatus = CustodyStatus.HELD,
    /** From this hour the own side knows for certain. Before it they are only missing. */
    val knownHour: Long,
    val negotiation: Negotiation? = null,
    val retryHour: Long = 0,
    /** Hour at which a transfer ends, and how. */
    val dueHour: Long? = null,
    val dueStatus: CustodyStatus? = null,
    val endHour: Long? = null,
    /** Offices somebody else is looking after in the meantime. */
    val posts: List<Appointment> = emptyList(),
    /** After the return: no command before this hour. */
    val leaveUntil: Long? = null,
    val restored: Boolean = false,
    val preparedHour: Long? = null,
    val supportHour: Long? = null,
    val offerHour: Long? = null,
    /** Destination of a transfer inside the own area. */
    val transferTo: EntityId? = null,
    val talkHour: Long? = null,
    val log: List<String> = emptyList(),
) {
    val open get() = status.open
    fun known(hour: Long) = hour >= knownHour
}

object Custody {
    const val RECORDS = 64
    /** Nobody is held longer than this. Then the sides agree on a general exchange, whatever the player does. */
    const val LONGEST = 75 * 24L
    const val LONGEST_TROOPS = 110 * 24L

    fun of(w: WorldState, person: EntityId): CustodyRecord? = w.captivity[person]
    fun heldAt(w: WorldState, system: EntityId, faction: EntityId): List<CustodyRecord> = w.custody.filter { it.open && it.systemId == system && it.factionId == faction && it.status == CustodyStatus.HELD }

    /** Held, or back but not yet cleared for duty. */
    fun absent(w: WorldState, person: EntityId): Boolean = of(w, person) != null || w.custody.any { it.personId == person && !it.open && !it.restored }
}
