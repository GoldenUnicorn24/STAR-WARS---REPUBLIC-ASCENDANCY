package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * The committee that decides about supply, infrastructure and civil help on the player's side, and what it has agreed with others.
 * Its members are people who live in the campaign anyway. It has a budget of its own: a vote never touches the service account,
 * a seat never gives command over a ship, and a military rank never gives a vote.
 */
@Serializable
enum class CouncilFocus(val label: String, val skill: Skill) {
    BUDGET("Haushalt", Skill.ECONOMICS), SECURITY("Sicherheit", Skill.STRATEGY), TRAFFIC("Industrie und Verkehr", Skill.ADMINISTRATION),
    WELFARE("Versorgung der Bevölkerung", Skill.POLITICS), FOREIGN("Auswärtiges", Skill.DIPLOMACY),
}

@Serializable
data class CouncilMember(val personId: EntityId, val focus: CouncilFocus, val sinceHour: Long)

@Serializable
enum class CouncilSeat(val label: String, val text: String, val talks: Int) {
    NONE("Ohne Amt", "Du kannst ein Mitglied bitten, deine Petition einzubringen, und mit zwei weiteren sprechen.", 2),
    ADVISER("Beratung", "Du wirst gehört und bereitest Anträge vor. Eine Stimme hast du nicht.", 4),
    MEMBER("Mitglied", "Du bringst Anträge selbst ein, stimmst ab und darfst verhandeln.", 6),
    CHAIR("Vorsitz", "Du setzt die Abstimmungen an und entscheidest bei Gleichstand.", 8),
}

@Serializable
enum class MotionKind(val label: String, val text: String, val credits: Long, val days: Int) {
    SUPPLY("Versorgungsbudget", "Legierung und Treibstoff für die Lager eines Systems.", 2_500, 10),
    INFRASTRUCTURE("Infrastrukturhilfe", "Häfen, Leitungen und Straßen. Hebt Infrastruktur und Förderung dauerhaft.", 4_000, 20),
    RELIEF("Zivile Unterstützung", "Ordnungskräfte, Unterkünfte und Hilfe für die Bevölkerung. Hebt die Sicherheit.", 3_000, 14),
    REGION("Regionale Aufbaupriorität", "Eine ganze Region bekommt Vorrang beim Bau. Die stärkste eigene Region wartet dafür.", 5_000, 30),
    CONVOYS("Koordinierte zivile Versorgung", "Überschüsse aus vollen Lagern gehen in bis zu drei Systeme, in denen es fehlt. Es entsteht nichts Neues.", 3_200, 12),
    YARD("Ausbau der Werftkapazität", "Ein weiterer Werftplatz auf Dauer. Der Zuzug kostet Ruhe im System.", 6_000, 24),
    TREATY("Bestätigung eines Abkommens", "Ein ausgehandeltes Abkommen tritt erst mit der Zustimmung des Ausschusses in Kraft.", 0, 0),
}

@Serializable
enum class MotionScale(val label: String, val factor: Int) { SMALL("Kleines Programm", 1), FULL("Volles Programm", 2) }

@Serializable
enum class MotionStep(val label: String) { PREPARING("Vorbereitung"), RUNNING("Umsetzung"), LATER("Nachwirkung"), CLOSED("Abgeschlossen") }

@Serializable
enum class MotionEnd(val label: String) {
    DONE("Umgesetzt"), PARTIAL("Teilweise umgesetzt"), FAILED("Gescheitert"), REJECTED("Abgelehnt"), QUORUM("Nicht beschlussfähig"), WITHDRAWN("Zurückgezogen"), ADOPTED("Bestätigt"),
}

@Serializable
enum class Ballot(val label: String) { YES("Dafür"), NO("Dagegen"), ABSTAIN("Enthaltung") }

/** How a member is approached before the vote. Each of them listens once per motion. */
@Serializable
enum class Appeal(val label: String, val text: String) {
    FACTS("Mit Zahlen überzeugen", "Zählt, wenn der Bedarf echt ist. Verwaltung und Politik helfen."),
    PERSONAL("Persönlich werben", "Zählt nur, wenn ihr euch vertraut."),
    CONCESSION("Ein Zugeständnis anbieten", "Wirkt fast immer, kostet aber vier Punkte deines Einflusses."),
}

@Serializable
data class CouncilTalk(val personId: EntityId, val appeal: Appeal, val effect: Int, val hour: Long)

@Serializable
data class CouncilVote(val personId: EntityId, val ballot: Ballot, val reason: String)

@Serializable
data class Motion(
    val id: EntityId, val kind: MotionKind, val sponsorId: EntityId, val placeId: EntityId, val scale: MotionScale, val credits: Long,
    val startHour: Long, val voteHour: Long, val reason: String,
    /** Brought in for the player, who has no right to do it alone. */
    val petition: Boolean = false,
    val step: MotionStep = MotionStep.PREPARING, val talks: List<CouncilTalk> = emptyList(), val ballot: Ballot? = null, val votes: List<CouncilVote> = emptyList(),
    val treatyId: EntityId? = null, val executorId: EntityId? = null, val dueHour: Long? = null, val end: MotionEnd? = null, val result: String = "",
    /** Infrastructure, security, alloy and fuel at the decision, for the comparison afterwards. */
    val before: List<Long> = emptyList(),
    val endHour: Long? = null, val log: List<StaffNote> = emptyList(),
) {
    val open get() = step != MotionStep.CLOSED
    fun yes() = votes.count { it.ballot == Ballot.YES }
    fun no() = votes.count { it.ballot == Ballot.NO }
}

@Serializable
enum class TreatyKind(val label: String, val text: String, val duty: String) {
    TRADE("Handelsabkommen", "Tauscht regelmäßig Legierung gegen Treibstoff und bringt dem Ausschuss Einnahmen.", "Alle fünf Tage sechs Legierung liefern"),
    SUPPLY("Versorgungsabkommen", "Der Partner füllt die Lager eines eigenen Systems.", "Alle fünf Tage 300 Credits aus dem Haushalt zahlen"),
    TRUCE("Örtliche Waffenruhe", "Beide Seiten greifen zwei benannte Systeme nicht an.", "Keine Angriffe auf die beiden Systeme"),
}

@Serializable
enum class TreatyStep(val label: String) { OFFERED("Angebot überbracht"), COUNTER("Gegenangebot"), RATIFYING("Beim Ausschuss"), ACTIVE("In Kraft"), CLOSED("Beendet") }

@Serializable
enum class TreatyEnd(val label: String) {
    REFUSED("Abgelehnt"), WITHDRAWN("Zurückgezogen"), DENIED("Vom Ausschuss abgelehnt"), EXPIRED("Ausgelaufen"), TERMINATED("Gekündigt"), BROKEN("Gebrochen"),
}

@Serializable
data class Treaty(
    val id: EntityId, val kind: TreatyKind, val partnerId: EntityId, val envoyId: EntityId,
    /** A world of the own side and one of the partner. */
    val placeId: EntityId, val otherId: EntityId,
    val days: Int, val gift: Long, val startHour: Long, val step: TreatyStep = TreatyStep.OFFERED, val answerHour: Long? = null,
    val counterDays: Int? = null, val counterGift: Long? = null, val insisted: Boolean = false, val motionId: EntityId? = null,
    val fromHour: Long? = null, val untilHour: Long? = null, val nextHour: Long? = null, val kept: Int = 0, val missed: Int = 0,
    val end: TreatyEnd? = null, val result: String = "", val endHour: Long? = null, val log: List<StaffNote> = emptyList(),
) {
    val open get() = step != TreatyStep.CLOSED
}

@Serializable
data class Council(
    val members: List<CouncilMember> = emptyList(), val fund: Long = START, val grantHour: Long = 0,
    val seat: CouncilSeat = CouncilSeat.NONE, val influence: Int = 0,
    /** A seat that is offered. Nobody is appointed without having agreed. */
    val offer: CouncilSeat? = null, val offerHour: Long? = null,
    val passed: Int = 0, val candidacyHour: Long? = null, val lastMotionHour: Long = 0,
    val motions: List<Motion> = emptyList(), val treaties: List<Treaty> = emptyList(),
) {
    companion object {
        const val SEATS = 7
        const val START = 16_000L
        const val CAP = 24_000L
        const val GRANT = 8_000L
        const val OPEN = 3
        const val KEPT = 20
        const val LOG = 10
        /** Days in which the same matter cannot be brought up again after a refusal. */
        const val REST = 30
        const val TREATIES = 2
        const val MISSED = 3
        const val PERIOD = 5 * 24L
        /** No yard is enlarged beyond this by decision. */
        const val YARD_SLOTS = 5
    }
}
