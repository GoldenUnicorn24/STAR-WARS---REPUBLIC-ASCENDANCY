package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * What 1.5 adds to a campaign, in one optional place: the player's staff, templates, sequences of operations, exercises, works at own bases, regional chains of
 * events, the civil portfolio and the careers of other people. A campaign from before starts with an empty one and loses nothing.
 */
@Serializable
data class Legacy(
    val office: List<OfficeSeat> = emptyList(),
    val templates: List<FleetTemplate> = emptyList(),
    val sequences: List<OperationSequence> = emptyList(),
    val drills: List<DrillRecord> = emptyList(),
    val works: List<BaseWork> = emptyList(),
    val chains: List<RegionalChain> = emptyList(),
    val portfolio: Portfolio? = null,
    val careers: List<CareerNote> = emptyList(),
    /** Seats, works and chains look once a day. This is the last day they have done so. */
    val lastDay: Long = 0,
)

// ---- staff ----------------------------------------------------------------------------------------------------------

/** The offices around a commander. Each one reads its own part of the situation and proposes ordinary orders. */
@Serializable
enum class OfficePost(val label: String, val task: String, val skill: Skill) {
    XO("Stellvertretung", "Hält Besatzungen und Truppen einsatzfähig und achtet auf überlastete Leute.", Skill.LEADERSHIP),
    OPERATIONS("Operationen", "Schlägt Einsätze für freie Verbände vor und bereitet sie vor.", Skill.STRATEGY),
    LOGISTICS("Logistik", "Behält Vorräte, Schäden und fehlende Maschinen im Blick.", Skill.ADMINISTRATION),
    RECON("Aufklärung", "Sammelt, was über den Gegner in der Nähe bekannt ist.", Skill.INTELLIGENCE),
    TRAINING("Ausbildung", "Plant Übungen für Verbände, die lange keine hatten.", Skill.DISCIPLINE),
}

@Serializable
data class OfficeSeat(
    val post: OfficePost, val personId: EntityId, val sinceHour: Long,
    /** Carries out its first proposal every day without asking, as long as the week's budget lasts. */
    val delegated: Boolean = false,
    val weekStart: Long = sinceHour, val spent: Long = 0,
    val done: Int = 0, val log: List<StaffNote> = emptyList(),
) {
    companion object { const val LOG = 8; const val WEEK = 7 * 24L; const val BUDGET = 6_000L }
}

// ---- templates and sequences ---------------------------------------------------------------------------------------

/** What a fleet should look like. Building and transferring ships stays with the yards and the ordinary orders. */
@Serializable
data class FleetTemplate(val id: EntityId, val name: String, val ships: Map<EntityId, Int>, val squadrons: Map<EntityId, Int> = emptyMap(), val hour: Long = 0) {
    companion object { const val KEPT = 12; const val NAME = 32 }
}

@Serializable
data class SequenceStage(val kind: StaffTaskKind, val target: EntityId, val approach: StaffApproach = StaffApproach.SUPPLIED, val outcome: StaffOutcome? = null, val task: EntityId? = null)

@Serializable
enum class SequenceState(val label: String) { WAITING("Geplant"), RUNNING("Läuft"), HALTED("Wartet auf dich"), DONE("Abgeschlossen"), STOPPED("Beendet") }

/** Several tasks for one fleet, one after the other, without giving every single order. Stops and asks when a stage fails. */
@Serializable
data class OperationSequence(
    val id: EntityId, val name: String, val fleetId: EntityId, val leaderId: EntityId, val stages: List<SequenceStage>,
    val startHour: Long, val index: Int = 0, val state: SequenceState = SequenceState.WAITING, val reason: String = "", val endHour: Long? = null,
) {
    val open get() = state == SequenceState.WAITING || state == SequenceState.RUNNING || state == SequenceState.HALTED
    val stage get() = stages.getOrNull(index)
    companion object { const val STAGES = 5; const val OPEN = 3; const val KEPT = 12 }
}

// ---- exercises -----------------------------------------------------------------------------------------------------

@Serializable
enum class DrillKind(val label: String, val brief: String) {
    DUEL("Gefechtsübung", "Zwei gleich starke Verbände üben das Gefecht auf freiem Raum."),
    ESCORT("Trägerschutz", "Der Übungsgegner kommt mit vielen Staffeln. Der eigene Verband schirmt ab."),
    BREAKTHROUGH("Durchbruch", "Der Übungsgegner ist stärker aufgestellt und hält die Linie."),
}

@Serializable
enum class DrillLevel(val label: String, val strength: Int, val gain: Int) { BASIC("Leicht", 70, 2), REGULAR("Normal", 100, 3), HARD("Schwer", 130, 5) }

/** The result of an exercise. Nothing in it was ever lost: it was fought on a copy. */
@Serializable
data class DrillRecord(
    val id: EntityId, val hour: Long, val fleetId: EntityId, val fleetName: String, val kind: DrillKind, val level: DrillLevel,
    val won: Boolean, val led: Boolean, val ownHull: Int, val enemyHull: Int, val seconds: Int, val gain: Int, val lesson: String,
) { companion object { const val KEPT = 24; const val PAUSE = 72L; const val HOURS = 8L; const val COST = 350L } }

// ---- works at own bases --------------------------------------------------------------------------------------------

@Serializable
enum class WorkKind(val label: String, val effect: String, val cost: Resources, val days: Int, val upkeep: Long, val skill: Skill = Skill.ADMINISTRATION) {
    DOCK("Zusätzliches Dock", "Die Werft arbeitet an einem Auftrag mehr zugleich.", Resources(9_000, 220, 0), 21, 260),
    SCHOOL("Ausbildungshalle", "Die Ausbildungsstätte nimmt einen Lehrgang mehr auf.", Resources(5_200, 90, 0), 14, 180),
    DEPOT("Versorgungslager", "Legt einen Vorrat an und hält ihn. Schwankungen treffen den Ort weniger.", Resources(4_600, 160, 120), 12, 140),
    SICKBAY("Lazarett", "Verwundete Truppen und Menschen am Ort erholen sich schneller.", Resources(4_200, 60, 0), 10, 160),
    WATCH("Sicherheitsposten", "Die Sicherheit steigt langsam bis auf 85 Prozent.", Resources(3_600, 70, 20), 9, 150),
    HOUSING("Wohn- und Versorgungsviertel", "Wasser, Strom und Wege für die Bevölkerung. Der Ausbauzustand steigt langsam bis auf 85 Prozent.", Resources(5_800, 120, 0), 18, 120),
}

@Serializable
enum class WorkState(val label: String) { BUILDING("Im Bau"), RUNNING("In Betrieb"), RESTING("Ruht"), }

@Serializable
data class BaseWork(val id: EntityId, val kind: WorkKind, val systemId: EntityId, val siteId: EntityId? = null, val startHour: Long, val readyHour: Long, val state: WorkState = WorkState.BUILDING, val paidUntil: Long = readyHour) {
    companion object { const val BUILDING = 2; const val PER_SYSTEM = 3 }
}

// ---- regional chains ----------------------------------------------------------------------------------------------

@Serializable
enum class ChainKind(val label: String) {
    RESCUE("Notruf"), CONVOY("Geleit"), SUPPLY("Versorgungskrise"), PARLEY("Vermittlung"), REBUILD("Wiederaufbau"), SCHOOL("Ausbildung"), SALVAGE("Bergung"), DEFENCE("Verteidigung"), EVACUATION("Evakuierung"), OUTPOST("Neue Dienststelle"),
}

@Serializable
enum class ChainResult(val label: String) { SUCCESS("Gelungen"), PARTIAL("Teilweise gelungen"), FAILED("Gescheitert"), EXPIRED("Verstrichen"), DECLINED("Abgelehnt") }

/** One step that lies behind: what was chosen and what came of it. */
@Serializable
data class ChainStep(val hour: Long, val stage: String, val choice: String, val good: Boolean, val text: String)

/** A chain of events in one region. Its text and choices are in the rules, the save only knows where it stands. */
@Serializable
data class RegionalChain(
    val id: EntityId, val kind: ChainKind, val placeId: EntityId, val contactId: EntityId, val startHour: Long,
    val stage: String, val untilHour: Long,
    /** Set while a choice is being carried out. */
    val choice: String? = null, val dueHour: Long? = null, val fleetId: EntityId? = null,
    val steps: List<ChainStep> = emptyList(), val result: ChainResult? = null, val endHour: Long? = null,
    val accepted: Boolean = false,
    /** What the choices have changed so far, for the last page: infrastructure and security of the place in points. */
    val infrastructure: Int = 0, val security: Int = 0, val spent: Long = 0,
) {
    val open get() = result == null
    val asks get() = open && choice == null
    companion object { const val KEPT = 40; const val REST = 45 * 24L; const val PLACE = 25 * 24L }
}

// ---- civil portfolio ----------------------------------------------------------------------------------------------

@Serializable
enum class Ressort(val label: String, val text: String, val skill: Skill) {
    CARE("Hilfe und Gesundheit", "Hilfslieferungen, Lazarette, Versorgung nach Kämpfen.", Skill.DIPLOMACY),
    TRADE("Handel und Verkehr", "Lieferverträge zwischen Welten, Häfen, sichere Wege.", Skill.ECONOMICS),
    BUILDING("Aufbau und Technik", "Leitungen, Straßen, Wohnraum, Werkstätten.", Skill.ADMINISTRATION),
    ACCORD("Verständigung", "Streit schlichten, Gespräche mit Nachbarn, Absprachen vor Ort.", Skill.POLITICS),
}

@Serializable
enum class ProjectKind(val label: String, val text: String, val cost: Long, val days: Int) {
    RELIEF("Hilfslieferung", "Bringt Material und Treibstoff in eine Welt, der etwas fehlt.", 1_800, 5),
    CLINIC("Wanderklinik", "Zwei Wochen ärztliche Hilfe. Ausbau und Sicherheit steigen.", 1_500, 14),
    ACCESS("Liefervertrag", "Zwei Welten tauschen Überschüsse, solange der Vertrag läuft.", 900, 4),
    HARBOUR("Hafen ausbauen", "Der Ausbauzustand steigt deutlich.", 2_600, 16),
    REPAIR("Leitungen erneuern", "Der Ausbauzustand steigt.", 1_600, 9),
    HEARING("Bürgeranhörung", "Du hörst zu und nimmst etwas mit. Sicherheit und dein Ansehen steigen.", 300, 3),
    ARBITRATION("Schlichtung", "Zwei Seiten an einen Tisch. Die Sicherheit steigt, wenn es gelingt.", 700, 6),
    PATROLS("Hafenwache", "Zivile Wachen für die Wege. Die Sicherheit steigt.", 1_100, 8),
}

@Serializable
data class Project(val id: EntityId, val kind: ProjectKind, val placeId: EntityId, val otherId: EntityId? = null, val startHour: Long, val readyHour: Long, val cost: Long, val good: Boolean? = null, val text: String = "")

/** An agreement between two worlds that moves goods every week until it ends. */
@Serializable
data class SupplyAccord(val id: EntityId, val from: EntityId, val to: EntityId, val alloy: Long, val fuel: Long, val untilHour: Long)

@Serializable
data class PortfolioReview(val hour: Long, val grade: Int, val text: String, val infrastructure: Int, val security: Int, val shortages: Int)

/** The player's civil office: a field, a region, a budget and a review every four weeks. It never commands ships or troops. */
@Serializable
data class Portfolio(
    val ressort: Ressort, val region: String, val sinceHour: Long, val budget: Long, val standing: Int = 40,
    val projects: List<Project> = emptyList(), val accords: List<SupplyAccord> = emptyList(),
    val reviews: List<PortfolioReview> = emptyList(), val nextReview: Long = sinceHour + REVIEW, val nextGrant: Long = sinceHour + 7 * 24,
    /** Figures of the region at the last review. */
    val infrastructure: Int = 0, val security: Int = 0,
) {
    companion object { const val REVIEW = 28 * 24L; const val RUNNING = 2; const val KEPT = 24 }
}

// ---- careers of others --------------------------------------------------------------------------------------------

@Serializable
enum class CareerTurn(val label: String) { FRIENDSHIP("Freundschaft"), RIVALRY("Rivalität"), RECONCILED("Aussöhnung"), RETIRED("Ruhestand"), SWITCHED("Neuer Dienst"), COURSE("Lehrgang bestanden"), CONTACT("Gesprächskanal") }

@Serializable
data class CareerNote(val hour: Long, val turn: CareerTurn, val personId: EntityId, val otherId: EntityId? = null, val text: String) { companion object { const val KEPT = 80 } }

// ---- difficulty and own starts ------------------------------------------------------------------------------------

/** Changes what the enemy commands may spend, how fast they strike again and how exact reports are. Never the player's rights and never the speed of the game. */
@Serializable
enum class Difficulty(val label: String, val text: String, val enemyIncome: Int, val ownIncome: Int, val rest: Int, val spread: Int) {
    CALM("Ruhig", "Gegnerische Kommandos erhalten 25 % weniger Mittel und warten länger bis zum nächsten Vorstoß. Dein Dienstkonto erhält 15 % mehr. Prognosen sind genauer.", 75, 115, 150, 6),
    STANDARD("Ausgewogen", "Beide Seiten wirtschaften nach denselben Regeln wie bisher.", 100, 100, 100, 9),
    HARD("Fordernd", "Gegnerische Kommandos erhalten 25 % mehr Mittel und stoßen früher nach. Dein Dienstkonto erhält 10 % weniger. Prognosen sind ungenauer.", 125, 90, 70, 14),
}

/** What an own scenario changes at the start. Only in sandbox and creative mode; the rules of the career stay as they are. */
@Serializable
data class StartSetup(
    /** Extra ships of the own side for the first fleet the player leads, by class. */
    val ships: Map<EntityId, Int> = emptyMap(),
    /** Percent of the usual starting grant. */
    val funds: Int = 100,
    /** Infrastructure and security of all inhabited worlds, in points. */
    val prosperity: Int = 0,
    val order: Int = 0,
    val goal: String = "",
) {
    val plain get() = this == StartSetup()
    val valid get() = ships.values.all { it in 1..6 } && ships.values.sum() <= MOST && funds in 25..300 && prosperity in -30..30 && order in -30..30 && goal.length <= GOAL && ships.keys.all { it in NavalCatalog.profiles }
    companion object { const val MOST = 12; const val GOAL = 160 }
}
