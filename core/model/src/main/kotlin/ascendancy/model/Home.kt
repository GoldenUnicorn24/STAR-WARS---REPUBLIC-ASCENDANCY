package ascendancy.model

import kotlinx.serialization.Serializable

/** What somebody likes to do when nobody asks anything of them. Three of these belong to every person and never change. */
@Serializable
enum class Interest(val label: String, val alone: String) {
    COOKING("Kochen", "steht in der Küche und probiert ein altes Rezept"), MUSIC("Musik", "hört alte Aufnahmen und summt mit"),
    STARS("Sternkarten", "zeichnet an einer Sternkarte"), GAMES("Brettspiele", "spielt eine Partie gegen sich selbst"),
    CRAFT("Basteln und Schrauben", "zerlegt ein Gerät und setzt es wieder zusammen"), SPORT("Sport", "läuft, bis der Kopf leer ist"),
    READING("Lesen", "liest, das Buch schon zum dritten Mal"), GARDEN("Pflanzen", "kümmert sich um ein paar Pflanzen am Fenster"),
    WALKS("Spaziergänge", "ist zu Fuß unterwegs, ohne Ziel"), PEOPLE("Gesellschaft", "sitzt mit Bekannten zusammen"),
}

/** Something two people do together in their own time. [cost] comes out of the player's own pocket. */
@Serializable
enum class Leisure(val label: String, val noun: String, val text: String, val interests: Set<Interest>, val cost: Long, val calm: Int, val home: Boolean = false) {
    MEAL("Essen gehen", "ein gemeinsames Essen", "Ein Tisch, zwei Teller, kein Dienstgespräch.", setOf(Interest.COOKING, Interest.PEOPLE), 15, 8),
    WALK("Spazieren gehen", "ein Spaziergang", "Eine Stunde ohne Ziel.", setOf(Interest.WALKS, Interest.STARS), 0, 8),
    CONCERT("Musik hören", "ein Konzertabend", "Eine kleine Bühne, keine Uniformen.", setOf(Interest.MUSIC, Interest.PEOPLE), 20, 9),
    GAME("Eine Partie spielen", "eine Partie am Spielbrett", "Wer verliert, räumt auf.", setOf(Interest.GAMES), 0, 7),
    SPORT("Zusammen trainieren", "eine Trainingsstunde", "Danach redet es sich leichter.", setOf(Interest.SPORT), 0, 5),
    OUTING("Ausflug", "ein Ausflug", "Ein halber Tag draußen vor der Stadt.", setOf(Interest.WALKS, Interest.GARDEN, Interest.STARS), 30, 11),
    WORKBENCH("Zusammen etwas bauen", "ein Abend an der Werkbank", "Altes Gerät, vier Hände.", setOf(Interest.CRAFT), 10, 8),
    READ("Still nebeneinander lesen", "ein stiller Leseabend", "Nicht reden müssen ist auch etwas.", setOf(Interest.READING, Interest.MUSIC), 0, 10),
    COOK("Zu Hause kochen", "ein Abendessen bei dir", "Bei dir. Es wird vermutlich anbrennen.", setOf(Interest.COOKING), 8, 10, home = true),
    EVENING("Abend zu Hause", "ein Abend zu Hause", "Bei dir, Tür zu, Welt draußen.", setOf(Interest.READING, Interest.GAMES, Interest.PEOPLE), 0, 12, home = true),
}

@Serializable
enum class HomeKind(val label: String, val text: String, val rent: Long, val recovery: Int, val guests: Boolean, val shared: Boolean) {
    SERVICE("Dienstunterkunft", "Vom Dienst gestellt. Kostet nichts und gehört dir nicht.", 0, 0, false, false),
    ROOM("Zimmer zur Untermiete", "Ein Bett, ein Fenster und eine Tür, die man abschließen kann.", 30, 16, true, false),
    APARTMENT("Eigene Wohnung", "Platz für Gäste und für zwei.", 60, 19, true, true),
    HOUSE("Haus mit Garten", "Weit draußen. Ruhe, Gäste und Platz für ein Vorhaben.", 110, 22, true, true),
}

/** The player's own four walls. Paid from the private account, every thirty days. */
@Serializable
data class Residence(val kind: HomeKind, val systemId: EntityId, val sinceHour: Long, val paidUntil: Long, val owing: Boolean = false)

/** Long plans of a shared home. None of them is ever needed for the service. */
@Serializable
enum class HomePlan(val label: String, val text: String, val evenings: Int, val credits: Long, val done: String) {
    GARDEN("Garten anlegen", "Vier Abende Erde unter den Nägeln.", 4, 40, "Der Garten wächst. Etwas hat hier Wurzeln geschlagen"),
    WORKSHOP("Werkstatt einrichten", "Ein Raum nur zum Schrauben.", 4, 60, "Die Werkstatt ist fertig und schon wieder unaufgeräumt"),
    TABLE("Offener Tisch", "Einmal im Monat kommt, wer mag.", 5, 50, "Der Tisch ist einmal im Monat voll"),
    WARD("Ein Kind aufnehmen", "Ein Kind aus einem zerstörten Bezirk braucht ein Zuhause. Das ist für Jahre.", 6, 120, "Ein Kind hat bei euch ein Zuhause gefunden"),
}

@Serializable
data class PlanProgress(val plan: HomePlan, val startHour: Long, val evenings: Int = 0, val doneHour: Long? = null)

/** Two adults who live together of their own free will. It ends as soon as one of them wants it to. */
@Serializable
data class Household(val personId: EntityId, val sinceHour: Long, val plans: List<PlanProgress> = emptyList()) {
    val plan get() = plans.firstOrNull { it.doneHour == null }
    fun has(plan: HomePlan) = plans.any { it.plan == plan && it.doneHour != null }
}

@Serializable
enum class MomentMood(val label: String) { SPECIAL("Unvergesslich"), GOOD("Schön"), PLAIN("Etwas zäh"), MISSED("Versäumt") }

/** One evening of the player's own life, with the words that will be left of it. */
@Serializable
data class SharedMoment(val hour: Long, val personId: EntityId, val systemId: EntityId, val activity: Leisure?, val mood: MomentMood, val note: String)

@Serializable
enum class AspirationKind(val label: String, val interest: Interest, val skill: Skill, val done: String) {
    INSTRUMENT("ein Instrument lernen", Interest.MUSIC, Skill.DISCIPLINE, "das erste Stück ohne Fehler gespielt"),
    ATLAS("eine eigene Sternkarte zeichnen", Interest.STARS, Skill.STRATEGY, "die eigene Sternkarte vollendet"),
    TOURNAMENT("ein Spielturnier gewinnen", Interest.GAMES, Skill.TACTICS, "das Turnier gewonnen, das letzte Spiel sogar knapp"),
    ENGINE("einen alten Antrieb zum Laufen bringen", Interest.CRAFT, Skill.INTELLIGENCE, "den alten Antrieb zum Laufen gebracht"),
    RUN("den langen Lauf schaffen", Interest.SPORT, Skill.COMBAT, "den langen Lauf geschafft, weit hinten, aber geschafft"),
    STUDY("eine Prüfung nachholen", Interest.READING, Skill.ADMINISTRATION, "die nachgeholte Prüfung bestanden"),
    GREENHOUSE("eine seltene Pflanze zum Blühen bringen", Interest.GARDEN, Skill.DIPLOMACY, "die seltene Pflanze zum Blühen gebracht"),
    LETTERS("alte Freunde wiederfinden", Interest.PEOPLE, Skill.DIPLOMACY, "drei alte Freunde wiedergefunden"),
    RECIPES("ein Buch mit Rezepten schreiben", Interest.COOKING, Skill.ECONOMICS, "das Rezeptbuch fertig geschrieben"),
    TRAILS("alle Wege der Stadt zu Fuß gehen", Interest.WALKS, Skill.LEADERSHIP, "jeden Weg der Stadt einmal zu Fuß gegangen"),
}

/** Something a person wants for themselves. It moves on without the player, stalls under strain, and ends one way or the other. */
@Serializable
data class Aspiration(val personId: EntityId, val kind: AspirationKind, val startHour: Long, val progress: Int = 0, val stalled: Int = 0, val helpedHour: Long? = null, val endHour: Long? = null, val given: Boolean = false) {
    val open get() = endHour == null
}

@Serializable
data class HomeLife(
    val residence: Residence? = null,
    val household: Household? = null,
    /** Newest last. */
    val moments: List<SharedMoment> = emptyList(),
    /** What the player has found out about the taste of others. */
    val known: Map<EntityId, Set<Interest>> = emptyMap(),
    val aspirations: List<Aspiration> = emptyList(),
    /** People who have asked for distance or were asked for it, and until when. */
    val distance: Map<EntityId, Long> = emptyMap(),
    /** When a shared life has ended, by person. */
    val parted: Map<EntityId, Long> = emptyMap(),
) {
    companion object {
        const val MOMENTS = 60
        const val ASPIRATIONS = 24
        const val MONTH = 30 * 24L
    }
}
