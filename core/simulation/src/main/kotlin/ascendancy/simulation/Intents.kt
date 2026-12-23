package ascendancy.simulation

import ascendancy.model.*

/** What a typed message can mean. Everything else stays [UNKNOWN] and leads to a question, never to an action. */
enum class Intent(val official: Boolean = false) {
    UNKNOWN, GREETING, FAREWELL, WELLBEING, THANKS, APOLOGY, COMPLIMENT, AFFECTION, INSULT, WORRY, CONGRATULATE,
    MEET, LOCATION, ACTIVITY, STATUS, FRONT, NEWS, ADVICE, MEMORY, CAREER, GOALS, HELP, YES, NO,
    /** Appointments, private life and what people are to each other. */
    CANCEL, POSTPONE, PLANS, AVAILABLE, RELATION, PROPOSE, ABOUT, HOBBY, COMFORT, RETURN, SMALLTALK,
    /** Other people, undertakings and results. */
    OPINION, WHO, WHERE, OPERATION, OUTCOME,
    /** They only mean something together with what was said before. */
    WHY, WHEN, MORE, ACK, CLARIFY,
    SUPPLY(true), REPAIR(true), CREW(true), MISSION(true), REINFORCE(true),
    /** One of the many small subjects of [Talk], named in [Reading.theme]. */
    TALK, ECONOMY, DIPLOMACY,
    /** Questions about the service itself, see [ascendancy.simulation.ai.DutyTalk]. */
    TRAINING, WHO_CAN, PRIORITY, HOLD, REPAIR_STATE, TASKS, JUDGE, EXPECT,
    /** The committee, its votes and agreements, see [CouncilDesk]. */
    COUNCIL,
    /** Where somebody lives and who lives together, see [ascendancy.simulation.ai.HomeTalk]. */
    HOUSEHOLD,
}

/** A thing that can be looked up, see [ascendancy.simulation.ai.FactTalk]. The [Intent] says what the question is about, this says which figure answers it. */
enum class Fact { CLOCK, SHIPS, TROOPS, WINGS, PLACE, OWNER, WORLD, FIGHTS, LOST, ACCOUNT, AFFORD, YARD, STAFF, CHIEF, AIM, ENEMY, CHANCE, MEANT,
    /** Who somebody is, see [ascendancy.simulation.ai.PersonTalk]. The last four are no figures but answers of their own. */
    NAME, RANK, SHIP, DUTY, AGE, SIDE, SUPERIOR, SELF, DONE, REAL, FOREIGN, ALONE, AWAY, RELIEF, DISLIKE }

/** The meaning of one message together with everything in the world it names. */
data class Reading(val intent: Intent, val system: EntityId? = null, val fleet: EntityId? = null, val ship: EntityId? = null, val person: EntityId? = null, val mission: MissionKind? = null,
    val moment: Moment = Moment(), val what: String? = null,
    /** For [Intent.CLARIFY]: who or what may be meant, and what was asked about it. */
    val options: List<EntityId> = emptyList(), val about: Intent? = null, val theme: String? = null, val actionBlock: String? = null, val executeHour: Long? = null,
    /** Shared duty that was asked for, together with [moment]. */
    val service: ServiceDateKind? = null, val focus: MentoringFocus? = null, val fact: Fact? = null,
    /** Hours by which an appointment is to move, less than nothing for earlier. */
    val shift: Int? = null)

/**
 * Reads German sentences with fixed rules: word stems with weights, and the names of systems, fleets, ships and people of this campaign.
 * The same text always means the same. There is no model and no network behind it.
 */
object Intents {
    fun plain(text: String): String = " " + text.lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
        .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), " ") + " "

    /** True if a rule knows the word or its beginning. */
    internal fun covers(word: String): Boolean = beginnings.any { word.startsWith(it) }
    private val beginnings by lazy { stems.values.flatten().map { it.first.trim() }.filter { ' ' !in it && it.length >= 5 }.toSet() }

    private val stems: Map<Intent, List<Pair<String, Int>>> = mapOf(
        Intent.GREETING to listOf(" hallo " to 2, " hey " to 2, " hi " to 2, " guten morgen" to 3, " guten tag" to 3, " guten abend" to 3, " gruess" to 2, " moin" to 2, " servus" to 2, " na du" to 2),
        Intent.FAREWELL to listOf(" bis bald" to 4, " bis spaeter" to 4, " bis dann" to 4, " tschuess" to 4, " ciao" to 4, " gute nacht" to 5, " mach s gut" to 4, " machs gut" to 4, " auf wiedersehen" to 5, " moege die macht" to 5),
        Intent.WELLBEING to listOf(" wie geht" to 5, " wie gehts" to 5, " alles gut" to 4, " alles in ordnung" to 4, " alles okay" to 4, " wie fuehlst" to 5, " wie fuehlen sie" to 5, " geht es dir" to 5, " geht es ihnen" to 5, " wie war dein tag" to 5, " wie war ihr tag" to 5),
        Intent.THANKS to listOf(" danke" to 4, " vielen dank" to 5, " dankbar" to 4, " verdanke" to 4),
        Intent.APOLOGY to listOf(" tut mir leid" to 6, " entschuldig" to 6, " verzeih" to 6, " sorry" to 5, " das war falsch von mir" to 6, " nicht so gemeint" to 6),
        Intent.COMPLIMENT to listOf(" gute arbeit" to 6, " gut gemacht" to 6, " stolz auf" to 6, " grossartig" to 4, " hervorragend" to 4, " beeindruck" to 5, " verlass mich auf" to 5, " kann mich auf" to 4, " du bist toll" to 6, " klasse" to 3, " starke leistung" to 6),
        Intent.AFFECTION to listOf(" bist mir wichtig" to 8, " an dich gedacht" to 7, " an sie gedacht" to 6, " vermiss" to 7, " ich liebe" to 7, " hab dich lieb" to 7, " habe dich lieb" to 7, " denke an dich" to 7, " du fehlst" to 7, " freue mich auf dich" to 7),
        Intent.INSULT to listOf(" idiot" to 8, " dumm" to 6, " versager" to 8, " feigling" to 8, " halt den mund" to 8, " halt die klappe" to 8, " unfaehig" to 7, " nutzlos" to 7, " hasse dich" to 8, " enttaeuschst mich" to 6, " verschwinde" to 7),
        Intent.WORRY to listOf(" geht es echt mies" to 9, " geht es mies" to 9, " geht es schlecht" to 9, " bin total kaputt" to 9, " bin voellig fertig" to 9, " mache mir sorgen" to 6, " ich habe angst" to 6, " ich bin muede" to 6, " ich bin erschoepft" to 6, " mir geht es nicht gut" to 8, " mir gehts nicht gut" to 8, " ueberfordert" to 5, " ich zweifle" to 6, " schlecht geschlafen" to 5, " schwerer tag" to 5, " harter tag" to 5),
        Intent.CONGRATULATE to listOf(" glueckwunsch" to 6, " gratulier" to 6, " herzlichen glueck" to 7),
        Intent.MEET to listOf(" treffen" to 5, " verabred" to 6, " essen gehen" to 6, " zusammen essen" to 6, " abendessen" to 5, " spazier" to 5, " zeit zusammen" to 6, " zeit fuer mich" to 5, " freizeit" to 5, " etwas trinken" to 6, " was trinken" to 6, " sehen wir uns" to 6, " dich sehen" to 6, " sie sehen" to 4, " gemeinsam trainier" to 5, " hast du zeit" to 5, " haben sie zeit" to 5),
        Intent.LOCATION to listOf(" wo bist" to 6, " wo sind sie" to 6, " wo steckst" to 6, " wo befind" to 5, " dein standort" to 6, " ihr standort" to 6),
        Intent.ACTIVITY to listOf(" was machst" to 6, " was tust" to 6, " was machen sie" to 6, " woran arbeit" to 6, " beschaeftig" to 4, " deine aufgabe" to 5, " ihre aufgabe" to 5, " dein dienst" to 4),
        Intent.STATUS to listOf(" status" to 5, " lagebericht" to 6, " bericht" to 4, " zustand" to 4, " wie steht es um" to 6, " einsatzbereit" to 4, " bereitschaft" to 4, " melde" to 3, " meldung" to 3, " wie sieht es aus" to 5, " schaeden" to 3, " vorraete" to 3),
        Intent.FRONT to listOf(" front" to 5, " lage" to 4, " krieg" to 3, " blockade" to 4, " belager" to 4, " separatisten" to 3, " feind" to 3, " wo greifen" to 5, " wo braucht" to 4),
        Intent.NEWS to listOf(" neuigkeit" to 6, " was gibt es neues" to 7, " was gibts neues" to 7, " nachrichten" to 5, " gehoert" to 3, " was ist passiert" to 6, " gibt es etwas neues" to 7),
        Intent.ADVICE to listOf(" rat " to 5, " raetst" to 6, " raten sie" to 6, " empfiehl" to 6, " empfehl" to 6, " was soll ich" to 6, " soll ich" to 5, " sollte ich" to 5, " was wuerdest du" to 6, " was wuerden sie" to 6, " vorschlag" to 5, " deine meinung" to 6, " ihre meinung" to 6, " was meinst du" to 6, " was meinen sie" to 6),
        Intent.MEMORY to listOf(" weisst du noch" to 7, " wissen sie noch" to 7, " erinnerst" to 6, " erinnern sie" to 6, " damals" to 4, " letzte schlacht" to 6, " das gefecht" to 4, " die schlacht" to 4),
        Intent.CAREER to listOf(" befoerder" to 5, " karriere" to 6, " laufbahn" to 6, " dein rang" to 6, " ihr rang" to 6, " dein posten" to 6, " ihr posten" to 6, " versetz" to 4),
        Intent.GOALS to listOf(" ziele" to 6, " ziel im leben" to 7, " traum" to 5, " traeum" to 5, " wuensch" to 5, " was willst du" to 6, " was wollen sie" to 6, " zukunft" to 5, " nach dem krieg" to 7, " beduerfnis" to 5),
        Intent.HELP to listOf(" was kannst du" to 7, " was koennen sie" to 7, " hilfe" to 4, " worueber" to 5, " welche fragen" to 6),
        Intent.YES to listOf(" ja " to 3, " gern" to 3, " einverstanden" to 4, " klar " to 3, " okay" to 2, " in ordnung" to 2, " abgemacht" to 4, " bestaetig" to 4, " machen wir" to 4),
        Intent.NO to listOf(" nein" to 4, " lieber nicht" to 5, " nicht jetzt" to 5, " heute nicht" to 5, " ein andermal" to 5, " keine zeit" to 5, " lass es" to 4, " abgelehnt" to 4),
        Intent.SUPPLY to listOf(" versorg" to 6, " nachversorg" to 7, " vorraete auffuell" to 8, " vorraete ergaenz" to 10, " vorraete auff" to 10, " munition auff" to 10, " nachladen" to 7, " munitionier" to 7, " betank" to 7, " auftank" to 7, " nachschub" to 5),
        Intent.REPAIR to listOf(" reparier" to 7, " reparatur" to 6, " instand" to 6, " in die werft" to 7, " ins dock" to 7),
        Intent.CREW to listOf(" besatzung ergaenz" to 9, " besatzung auffuell" to 9, " mannschaft ergaenz" to 9, " mannschaft auffuell" to 9, " ersatz fuer die besatzung" to 9),
        Intent.MISSION to listOf(" verlege" to 7, " verlegung nach" to 8, " bereiten sie den angriff" to 9, " bereite den angriff" to 9, " verlegt" to 6, " flieg" to 6, " fliegt" to 6, " nimm kurs" to 8, " nehmen sie kurs" to 8, " kurs auf" to 7, " greif" to 6, " angriff auf" to 7, " verteidig" to 6, " sicher den orbit" to 8, " sichere " to 6, " sichert " to 6, " patrouill" to 7, " blockier" to 7, " rueckzug" to 7, " zieh dich zurueck" to 8, " ziehen sie sich zurueck" to 8),
        Intent.ECONOMY to listOf(" handelslage" to 9, " wirtschaftslage" to 9, " handelsbericht" to 9, " versorgungslage" to 8, " warenbestand" to 8),
        Intent.DIPLOMACY to listOf(" diplomatische lage" to 9, " diplomatie" to 8, " diplomatischer status" to 9, " gehort die welt" to 5),
        Intent.REINFORCE to listOf(" verstaerkung" to 8, " unterstuetz" to 6, " entsatz" to 8, " schick schiffe" to 8, " schicken sie schiffe" to 8, " hilf uns" to 6, " helfen sie uns" to 6),
    )

    private val missions = listOf(MissionKind.RETREAT to listOf(" rueckzug", " zieh dich", " ziehen sie sich"), MissionKind.BLOCKADE to listOf(" blockier", " sperre den orbit"), MissionKind.ATTACK to listOf(" greif", " angriff"),
        MissionKind.PATROL to listOf(" patrouill"), MissionKind.DEFEND to listOf(" verteidig", " sicher", " verlege", " verlegt", " flieg", " kurs"))

    private val numbered = Regex(" (?:[IVX]+|Prime|\\d+)$")

    fun read(w: WorldState, text: String, topic: String? = null): Reading {
        val words = plain(text)
        // "nach Kuat" must not match "Kuatal": names are compared as whole words.
        fun named(name: String) = plain(name).let { it.length > 4 && it in words }
        // "Brentaal" is enough for Brentaal IV.
        val system = w.systems.filter { named(it.name) || numbered.containsMatchIn(it.name) && named(it.name.replace(numbered, "")) }.maxByOrNull { it.name.length }?.id
        val fleet = w.fleets.filter { w.attended(it) && named(it.name) }.maxByOrNull { it.name.length }?.id
        val ship = w.ships.filter { named(it.name) || named(it.name.substringAfter(' ', "")) }.maxByOrNull { it.name.length }?.id
        val person = w.people.filter { it.id != w.playerId && it.id !in w.hidden && (named(it.name) || named(it.name.substringAfterLast(' '))) }.maxByOrNull { it.name.length }?.id
        val same = " " + Lexicon.tokens(text).joinToString(" ") + " "
        val scores = stems.mapValues { (_, list) -> list.filter { it.first in words || it.first in same }.let { hits -> if (hits.isEmpty()) 0 else hits.maxOf { it.second } + hits.size - 1 } }
        val core = Lexicon.core(text).trim().split(' ')
        val full = Lexicon.tokens(text)
        val deep = Lexicon.rules.mapValues { (_, list) -> list.filter { it.matches(core) || it.matches(full) }.maxOfOrNull { it.weight } ?: 0 }
        val talk = Talk.find(core, full)
        val total = (scores.keys + deep.keys).associateWith { maxOf(scores[it] ?: 0, deep[it] ?: 0) }
        var best = total.filterValues { it > 0 }.maxWithOrNull(compareBy<Map.Entry<Intent, Int>>({ it.value }, { -it.key.ordinal }))?.key ?: Intent.UNKNOWN
        if (talk != null && talk.second >= (total[best] ?: 0)) return Reading(if (talk.first == "angry") Intent.RELATION else Intent.TALK, system, fleet, ship, person, theme = talk.first)
        // A bare yes or no only counts when it stands alone. Longer sentences mean something else.
        if (best in setOf(Intent.YES, Intent.NO) && words.trim().split(' ').size > 5) best = Intent.UNKNOWN
        val asks = ascendancy.simulation.ai.DutyTalk.onlyAsks(text) || " soll" in words || " sollte" in words || " wuerde" in words && !ascendancy.simulation.ai.DutyTalk.asksFor(words)
        if (best.official) {
            // Doubt, negation or a question about an order is not an order.
            if (asks) best = Intent.ADVICE
            else if (" nicht " in words || " kein" in words || " niemals" in words) best = Intent.UNKNOWN
        }
        if (best == Intent.MISSION && system == null && missions.first { it.first == MissionKind.RETREAT }.second.none { it in words }) best = Intent.UNKNOWN
        val mission = if (best == Intent.MISSION) missions.firstOrNull { (_, marks) -> marks.any { it in words } }?.first else null
        if (best == Intent.UNKNOWN && system != null && topic == Intent.REINFORCE.name) best = Intent.REINFORCE
        return Reading(best, system, fleet, ship, person, mission)
    }
}
