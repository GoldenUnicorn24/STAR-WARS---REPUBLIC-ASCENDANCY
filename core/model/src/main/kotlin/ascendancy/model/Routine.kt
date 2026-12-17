package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class RoutineKind(val label: String, val text: String = "") {
    SUPPLY("Vorräte auffüllen", "Schiffe unter 90 % Vorrat werden versorgt."), REPAIR("Schäden beheben", "Beschädigte Schiffe kommen in eine eigene Werft am Ort."),
    /** From here on only as part of a standing mandate. */
    PATROL("Routinepatrouillen", "Ausgeruhte Verbände fahren zu eigenen Systemen und kehren zurück."),
    ESCORT("Geleitschutz", "Verbände sichern den Weg zum nächsten unsicheren eigenen System."),
    TRAINING("Ausbildung planen", "Regimenter werden bis acht Trupps aufgefüllt."),
    PRODUCTION("Ersatz bauen", "Verlorene Schiffe und Staffeln werden ersetzt, nicht mehr."),
    GARRISON("Garnisonen versorgen", "Müde Truppen werden aufgefrischt, eingeschiffte auf ungeschützten eigenen Welten abgesetzt."),
    REINFORCE("Verstärkung anfordern", "Ist ein eigenes System bedroht, fragt die Vertretung andere Kommandos um Hilfe.");

    companion object { val SINGLE = listOf(SUPPLY, REPAIR) }
}

/** How much the deputy may dare without asking. */
@Serializable
enum class RoutineRisk(val label: String, val text: String) {
    LOW("Vorsichtig", "Nur Ziele ohne Gegner in der Nähe. Bei jeder Bedrohung eine Rückfrage."),
    MEDIUM("Besonnen", "Auch Ziele neben umkämpften Systemen. Rückfrage erst bei überlegenen Gegnern."),
}

/** A standing mandate: several tasks for chosen units inside fixed limits. Without it a [StandingOrder] is one job for one fleet. */
@Serializable
data class RoutineScope(
    val kinds: Set<RoutineKind>,
    val fleets: Set<EntityId> = emptySet(), val formations: Set<EntityId> = emptySet(), val yards: Set<EntityId> = emptySet(), val schools: Set<EntityId> = emptySet(),
    /** Empty: everywhere the own side rules. */
    val regions: Set<String> = emptySet(),
    /** The account never falls below this. */
    val reserve: Resources = Resources(0, 0, 0),
    val risk: RoutineRisk = RoutineRisk.LOW,
    val paused: Boolean = false,
    /** The deputy waits for an answer. */
    val question: String? = null,
    /** Systems whose danger the player has already been asked about. */
    val known: Set<EntityId> = emptySet(),
    val homes: Map<EntityId, EntityId> = emptyMap(),
    val trips: Map<EntityId, Long> = emptyMap(),
    val strength: Int = 0,
    val log: List<String> = emptyList(),
)

@Serializable
enum class RoutineStatus(val label: String) {
    ACTIVE("Läuft"), DONE("Erledigt"), EXHAUSTED("Budgetrahmen erschöpft"), REVOKED("Widerrufen"), INVALID("Zuständigkeit entfallen"),
}

/** A routine job handed to a real officer. They use their own mandate, never the grantor's. */
@Serializable
data class StandingOrder(
    val id: EntityId,
    val grantorId: EntityId,
    val deputyId: EntityId,
    val fleetId: EntityId,
    val kind: RoutineKind,
    val limit: Resources,
    val spent: Resources = Resources(0, 0, 0),
    val startHour: Long,
    val endsHour: Long,
    val status: RoutineStatus = RoutineStatus.ACTIVE,
    val completed: Int = 0,
    val report: String = "",
    val scope: RoutineScope? = null,
)
