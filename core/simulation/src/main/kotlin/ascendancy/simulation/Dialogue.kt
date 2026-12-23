package ascendancy.simulation

import ascendancy.model.*

/** When somebody wants to meet, as far as it was said. [day] counts from today. */
data class Moment(val day: Int? = null, val clock: Int? = null)

/**
 * Brings everyday German into the form the rules know: contractions, filler words, common synonyms and small typing errors. It changes how
 * something is said, never what is meant.
 */
internal object Lexicon {
    private val phrases = listOf(" gehts " to " geht es ", " gehst dir " to " geht es dir ", " gehst ihnen " to " geht es ihnen ", " geht dir " to " geht es dir ", " wie lang " to " wie lange ", " um halb " to " halb ", " nen " to " einen ", " nem " to " einem ", " wars " to " war es ", " stehts " to " steht es ", " laufts " to " laeuft es ", " laeufts " to " laeuft es ", " sehn " to " sehen ", " heut " to " heute ", " wuerd " to " wuerde ", " ham " to " haben ", " hab " to " habe ", " nich " to " nicht ", " net " to " nicht ", " ned " to " nicht ", " iwann " to " irgendwann ", " vllt " to " vielleicht ", " grad " to " gerade ", " kein bock " to " keine lust ", " gibts " to " gibt es ", " haste " to " hast du ", " biste " to " bist du ", " kannste " to " kannst du ", " willste " to " willst du ", " machste " to " machst du ", " wollnwa " to " wollen wir ",
        " weisste " to " weisst du ", " was geht ab " to " was gibt es neues ", " was ist los " to " was gibt es neues ", " was laeuft " to " was gibt es neues ", " alles klar bei dir " to " wie geht es dir ", " alles klar bei ihnen " to " wie geht es ihnen ",
        " wie laeufts " to " wie laeuft es ", " bock auf " to " lust auf ", " hast du bock " to " hast du lust ", " auf n " to " auf einen ", " ne runde " to " eine runde ", " n bisschen " to " ein bisschen ", " fuer n " to " fuer einen ")
    private val fillers = setOf("mal", "denn", "eigentlich", "halt", "eben", "doch", "nur", "bitte", "einfach", "gerade", "grad", "wohl", "schon", "eh", "ueberhaupt", "vielleicht", "kurz", "echt", "so", "noch", "auch", "jetzt", "nun", "aehm", "oh", "ach")
    private val words = mapOf("kaputt" to "beschaedigt", "demoliert" to "beschaedigt", "ramponiert" to "beschaedigt", "angeschlagen" to "beschaedigt", "flicken" to "reparieren", "flickt" to "repariert", "ausbessern" to "reparieren", "kohle" to "credits", "sprit" to "treibstoff",
        "aufgabe" to "auftrag", "mission" to "einsatz", "gefechtslage" to "lage", "situation" to "lage", "erschoepft" to "muede", "kaputtgearbeitet" to "muede", "fertig" to "muede", "freund" to "freund", "boss" to "vorgesetzter", "verabredung" to "treffen", "date" to "treffen", "verabschieden" to "bis bald",
        "quatschen" to "reden", "plaudern" to "reden", "schwatzen" to "reden", "futtern" to "essen", "speisen" to "essen", "dinner" to "abendessen", "drink" to "trinken", "joggen" to "laufen", "workout" to "training", "trainieren" to "training", "entspannen" to "freizeit", "feierabend" to "freizeit",
        "sauer" to "verstimmt", "boese" to "verstimmt", "wuetend" to "verstimmt", "klappts" to "passt", "klappt" to "passt", "absagen" to "absagen", "canceln" to "absagen", "stornieren" to "absagen", "aufschieben" to "verschieben", "verlegen" to "verlegen", "schlacht" to "schlacht")
    /** Words the rules depend on. One wrong letter in a long word is forgiven. */
    private val vocabulary = listOf("verstaerkung", "unterstuetzung", "reparieren", "reparatur", "versorgen", "versorgung", "treffen", "abendessen", "spazieren", "verschieben", "absagen", "neuigkeiten", "nachrichten", "status", "lagebericht", "bereitschaft", "befoerderung", "karriere", "erinnerst", "entschuldigung", "sorgen", "gefangene",
        "operation", "einsatz", "freizeit", "dienstplan", "vertrauen", "beziehung", "zurueck", "patrouille", "verteidigen", "angreifen", "blockade", "gewonnen", "verloren", "training", "torpedos", "munition", "entschuldige", "entschuldigen", "schlafen", "einsatzbereit", "ausbildung", "vorraete", "besatzung", "mannschaft", "geburtstag", "uebermorgen", "wochenende", "gemeinsam", "vermisse", "vermisst")
    /** Short words with two letters swapped, the commonest slip on a phone. A swap never makes another common word out of these. */
    private val short = listOf("abend", "danke", "status", "dauert", "heute", "morgen", "hallo", "wetter", "flotte", "termin", "schiff", "schiffe", "hilfe", "angriff", "front", "fertig", "kommst", "kannst", "machst", "bereit", "sorgen", "freitag", "montag")
    private fun swapped(a: String, b: String): Boolean { if (a.length != b.length || a == b) return false; val i = a.indices.first { a[it] != b[it] }; return i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2) }

    fun tokens(text: String): List<String> {
        var s = Intents.plain(text)
        for ((a, b) in phrases) s = s.replace(a, b)
        return s.trim().split(' ').filter { it.isNotEmpty() }.map { w -> words[w] ?: if (w.length >= 7 && w !in vocabulary) (vocabulary.firstOrNull { near(w, it) } ?: short.firstOrNull { swapped(w, it) } ?: w) else if (w.length >= 5) short.firstOrNull { swapped(w, it) } ?: w else w }
    }
    /** For the rules: without words that only season a sentence. */
    fun core(text: String): String = " " + tokens(text).filter { it !in fillers }.joinToString(" ") + " "

    /** At most one letter added, left out, changed or swapped with its neighbour. */
    fun near(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
        return when {
            a.length == b.length -> a.substring(i + 1) == b.substring(i + 1) || i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2)
            a.length > b.length -> a.substring(i + 1) == b.substring(i)
            else -> a.substring(i) == b.substring(i + 1)
        }
    }

    private val days = listOf("montag", "dienstag", "mittwoch", "donnerstag", "freitag", "samstag", "sonntag")
    private val numbers = mapOf("einem" to 1, "einer" to 1, "zwei" to 2, "drei" to 3, "vier" to 4, "fuenf" to 5, "sechs" to 6, "sieben" to 7, "acht" to 8, "neun" to 9, "zehn" to 10, "zwoelf" to 12)
    /** The campaign counts its days in weeks of seven, the first day is a Monday. The answer always names the date, so nobody has to count. */
    private fun weekday(wanted: Int, hour: Long): Int = ((wanted - (hour / 24) % 7 + 7) % 7).toInt().let { if (it == 0) 7 else it }
    fun moment(text: String, hour: Long = 0): Moment {
        val t = tokens(text); val s = " " + t.joinToString(" ") + " "
        fun number(word: String?) = word?.toIntOrNull() ?: numbers[word]
        val day = when {
            " uebermorgen " in s -> 2
            " morgen " in s && " guten morgen " !in s && " heute morgen " !in s -> 1
            " heute " in s || " nachher " in s -> 0
            " naechste woche " in s -> 7
            " wochenende " in s -> weekday(5, hour)
            days.indexOfFirst { " $it " in s || " ${it}s " in s || " ${it}abend " in s } >= 0 -> weekday(days.indexOfFirst { " $it " in s || " ${it}s " in s || " ${it}abend " in s }, hour)
            else -> t.indexOf("tagen").takeIf { it > 0 }?.let { number(t[it - 1]) } ?: if (" in einer woche " in s) 7 else null
        }
        // "um 10", "gegen acht", "halb acht": the hour without the word for it. Half past counts as the hour that has begun.
        val spoken = t.indices.firstNotNullOfOrNull { i -> when (t[i]) {
            "halb" -> number(t.getOrNull(i + 1))?.takeIf { it in 1..12 }?.let { val h = it - 1; if (h < 8) h + 12 else h }
            "um", "gegen", "ab" -> number(t.getOrNull(i + 1))?.takeIf { it in 0..23 && t.getOrNull(i + 2) !in setOf("tage", "tagen", "schiffe", "prozent", "mann", "credits") }
            else -> null } }
        val clock = t.indexOf("uhr").takeIf { it > 0 }?.let { number(t[it - 1]) }?.takeIf { it in 0..23 } ?: spoken ?: when { " abend" in s && " guten abend " !in s || " abendessen " in s -> 19; " mittag" in s -> 12; " nachmittag" in s -> 16; " frueh " in s || " fruehstueck" in s -> 8; else -> null }
        // "Morgen Abend um acht" is eight in the evening.
        val evening = listOf(" abend ", " abends ", "abend ").any { it in s } && " guten abend " !in s
        val late = clock != null && clock in 1..11 && evening
        return Moment(day?.coerceIn(0, 14), if (late) clock!! + 12 else clock)
    }
    private val activities = listOf(listOf("essen", "abendessen", "koch") to "ein Abendessen", listOf("spazier", "spaziergang") to "ein Spaziergang", listOf("training", "laufen") to "eine Trainingsstunde", listOf("trinken", "glas", "kantine", "messe") to "ein Glas in der Offiziersmesse", listOf("fruehstueck") to "ein Frühstück",
        listOf("reden", "sprechen", "unterhalten") to "ein ruhiges Gespräch", listOf("musik", "konzert", "tanzen") to "ein Abend mit Musik")
    fun activity(text: String): String? = tokens(text).let { t -> activities.firstOrNull { (marks, _) -> t.any { w -> marks.any { w.startsWith(it) } } }?.second }

    /** "hast|habt * zeit|lust": words in this order, with up to six others between them. A star allows the gap. Words match by their beginning. */
    class Rule(pattern: String, val weight: Int) {
        private val parts = pattern.split(' ').filter { it != "*" }.map { it.split('|') }
        private val gaps = pattern.split(' ').let { raw -> raw.indices.filter { raw[it] != "*" }.map { it > 0 && raw[it - 1] == "*" } }
        fun matches(words: List<String>): Boolean = words.indices.any { hit(words, it, 0) }
        private fun fits(word: String, options: List<String>) = options.any { o -> if (o.endsWith("!")) word == o.dropLast(1) else word.startsWith(o) }
        private fun hit(words: List<String>, at: Int, part: Int): Boolean {
            if (at >= words.size || !fits(words[at], parts[part])) return false
            if (part == parts.lastIndex) return true
            return if (gaps[part + 1]) (at + 1..minOf(at + 7, words.lastIndex)).any { hit(words, it, part + 1) } else hit(words, at + 1, part + 1)
        }
    }
    private fun rules(vararg list: Pair<String, Int>) = list.map { Rule(it.first, it.second) }

    /** Added to the word stems of [Intents]. The heavier rule wins. */
    val rules: Map<Intent, List<Rule>> = mapOf(
        Intent.CANCEL to rules("wird * nichts!" to 8, "schaffe|schaffen|klappt * heute|morgen|abend * nicht!" to 9, "schaffe|schaffen * nicht! * heute|morgen|abend" to 9, "absag|abgesagt|abblas" to 9, "treffen|termin|abend * ausfallen|platzen|nicht" to 7, "schaffe|kann|komme|koennen|schaffen * nicht! * treffen|kommen|abend|termin|heute|morgen" to 8, "kann|komme|koennen * leider nicht!" to 8, "muss * abend|termin|treffen * streichen" to 9),
        Intent.POSTPONE to rules("geht|passt|ginge|klappt * auch * spaeter|frueher|anders" to 9, "lieber * spaeter|frueher" to 8, "verschieb|verschoben|vertag" to 9, "treffen|termin * verleg" to 10, "lieber|koennen|koennten|passt * spaeter|anderen|uebermorgen|naechste" to 7, "ein anderes mal|andermal" to 6),
        Intent.PLANS to rules("was * vor!" to 7, "was * heute|morgen|abend|wochenende * mach|vor|geplant|ansteht" to 8, "plaene|tagesplan|dienstplan|terminkalender" to 8, "wie * sieht * tag|woche|abend * aus" to 8, "was steht * an!" to 8, "wie * verbringst|verbringen * tag|abend|zeit" to 8),
        Intent.AVAILABLE to rules("wann * zeit|frei|erreichbar|zurueck|wieder" to 8, "bist|sind * erreichbar|beschaeftigt|frei!" to 7, "hast|haben * stress|viel" to 6, "stoere|stoer * dich|sie|ich" to 7),
        Intent.MEET to rules("hast|haben|haettest|haetten * moment|minute|minuten|augenblick * mich!|uns!" to 9, "wo * treffen|sehen * wir|uns" to 9, "koch|koche|kochen * fuer|dich|dir|uns" to 13, "wer * hat|haette * zeit|lust" to 10, "sollten|muessen|wollten * wiederholen|nachholen" to 11, "hast|haben|haettest|haetten * zeit|lust|luft" to 7, "wollen|sollen|koennen|lass * wir|uns * essen|reden|treffen|sehen|trinken|ausgehen|spazieren|training|unternehmen" to 8, "lust * auf|zu * essen|abendessen|spaziergang|training|trinken|treffen|kino|runde" to 9, "darf|wuerde|moechte * einladen|ausfuehren|sehen" to 8, "komm|kommst|kommen * vorbei|mit" to 7, "sehen wir uns" to 8, "wann * sehen|treffen * wir|uns" to 9),
        Intent.OPERATION to rules("wie * laeuft|steht|geht * operation|einsatz|offensive|landung|angriff|evakuierung" to 9, "operation|einsatz * fortschritt|stand|status|lage" to 9, "fortschritt|stand|status|lage * operation|einsatz|landung" to 9, "was * macht|machen * operation|einsatz|landung" to 8, "kommt|kommen * voran" to 7, "sind|ist * truppen|regiment * gelandet|angekommen" to 8),
        Intent.OUTCOME to rules("wie * lief|verlief|war * einsatz|gefecht|schlacht|landung|operation" to 11, "haben wir * gewonnen|verloren|geschafft" to 9, "wie * ausgegangen|gelaufen" to 8, "wie war * schlacht|gefecht|einsatz|kampf" to 9, "war|ist * erfolg|niederlage|sieg" to 8, "verluste|gefallen|opfer" to 7, "wie viele * verloren" to 8),
        Intent.RELATION to rules("was bin ich * fuer dich" to 10, "was|wie * stehen|sind * wir * zueinander|fuereinander" to 9, "magst|moegen * mich" to 9, "vertraust|vertrauen * mir" to 9, "sind wir * freunde|befreundet|zusammen|paar" to 9, "wie * denkst|denken * ueber * mich|uns" to 9, "ueber uns * reden|sprechen" to 10, "unsere beziehung|freundschaft" to 8, "bist|sind * verstimmt" to 9, "was bedeute ich" to 10),
        Intent.PROPOSE to rules("willst|moechtest * mit mir * zusammen|gehen" to 11, "meine * partnerin|partner|freundin * sein" to 11, "heirat" to 10, "in dich * verliebt" to 11, "fuer mich mehr als" to 10),
        Intent.ABOUT to rules("erzaehl|erzaehlen * dir|sich|dich" to 9, "woher * kommst|kommen|stammst|stammen" to 9, "wo * aufgewachsen|geboren|heimat|zuhause" to 9, "wie alt" to 9, "wer bist|sind * du|sie" to 8, "deine|ihre * herkunft|familie|vergangenheit|geschichte" to 8, "was hast|haben * frueher * gemacht" to 9),
        Intent.HOBBY to rules("was * gern|gerne|liebsten" to 8, "hobby|hobbys|hobbies" to 9, "deiner|ihrer|deine|ihre * freizeit" to 10, "wenn * dienstfrei|frei * hast|haben" to 9, "wofuer * begeistert|interessier" to 9, "magst|moegen * musik|essen|buecher|sport|natur" to 8),
        Intent.OPINION to rules("was * meinst|meinen|sagst|sagen * dazu|davon" to 8, "was * haeltst|halten * von" to 10, "wie * findest|finden" to 8, "magst|moegen * den!|die!|sie|ihn" to 6, "was denkst|denken * ueber|von" to 9, "kann|koennen * man|ich|wir * trauen|vertrauen" to 8, "meinung * zu|ueber" to 8),
        Intent.WHO to rules("wer * ist!|war!|fuehrt|leitet|kommandiert" to 8, "kennst|kennen * du|sie|jemanden" to 7, "was weisst|wissen * ueber" to 9),
        Intent.WHERE to rules("wo * ist!|liegt|steckt|befindet|steht|bleibt" to 7, "was * mit! * passiert|los!" to 7, "etwas|was * von! * gehoert|neues" to 7, "wann * kommt * zurueck|wieder|an!" to 8),
        Intent.WHY to rules("warum" to 6, "wieso" to 6, "weshalb" to 6, "woran * liegt|lag" to 7, "wie kommt" to 6, "was ist * passiert" to 6, "aus welchem grund" to 8),
        Intent.MORE to rules("erzaehl|erzaehlen|sag|sagen * mehr|weiter|davon|genauer" to 9, "und dann" to 7, "was sonst" to 7, "genauer|details|einzelheiten|ausfuehrlich" to 6, "weiter!" to 4, "mehr dazu|darueber" to 8),
        Intent.WHEN to rules("wann" to 5, "wie lange" to 7, "um wie viel uhr" to 8, "bis wann" to 7),
        Intent.ADVICE to rules("ihre|deine * einschaetzung|empfehlung|sicht" to 9, "lohnt|lohnen|macht|bringt * sich|sinn|etwas * angriff|vorstoss|landung" to 9, "etwas|was * ich * wissen * sollte|muss|muesste" to 11, "worauf * achten" to 9, "was * schlaegst|schlagen * vor" to 11, "was * vorschlag|empfehlung" to 8, "was * jetzt|nun * tun|machen" to 7),
        Intent.ACK to rules("hat|haben * mich * gefreut" to 8, "freu|freue * mich|drauf|darauf" to 6, "super!|top!|klasse!|perfekt!|passt!|prima!|cool!|okay!|ok!|gut!|schoen!|verstanden!|jawohl!" to 4, "verstehe" to 4, "aha" to 3, "ach so" to 3, "interessant" to 4, "klingt|hoert sich * gut|schoen|toll" to 5, "freut mich" to 5, "schade" to 4, "gut zu wissen" to 5, "alles klar" to 4, "wirklich" to 3, "haha|lustig" to 4, "wow" to 4),
        Intent.RETURN to rules("bin * zurueck|angekommen|gelandet" to 9, "bin * wieder da!|hier" to 9, "endlich * wieder * da!|hier|sehen" to 7, "wieder zu hause|daheim" to 9, "lange nicht * gesehen|gesprochen|gehoert" to 9),
        Intent.COMFORT to rules("bin * total|voellig|ganz * beschaedigt|erledigt|am ende|muede" to 9, "konnte|konnten * nicht! * schlafen|einschlafen" to 9, "brauche * dich|rat|hilfe|jemanden" to 7, "kannst|koennen * mir * helfen|zuhoeren" to 7, "bin * traurig|einsam|verzweifelt|muede" to 8, "bin * am ende" to 8, "fuehle * allein|einsam|leer" to 8, "schwerer|schlimmer|harter|furchtbarer * tag|woche" to 8, "kann|koennen * nicht! * schlafen" to 8, "vermisse * heimat|zuhause|familie" to 9, "schaff|schaffe|kann * das! * nicht" to 5, "angst" to 5),
        Intent.WELLBEING to rules("macht|setzt|nimmt * dir|ihnen|dich|sie * zu schaffen|zu!|mit!" to 9, "bist|sind * gut|heil|sicher * angekommen|gelandet" to 9, "erzaehl|erzaehlen|bericht * von|ueber * deinem|ihrem|deinen|ihren * tag!" to 10, "wie * war * heute|gestern|wochenende" to 9, "wie * war * bei dir|ihnen" to 9, "wie * war es" to 8, "wie * geht|ging|laeuft * dir|ihnen|es" to 6, "alles * gut|ordnung|okay|klar * bei|mit * dir|ihnen" to 7, "bist|sind * muede|verletzt|okay|wohlauf" to 7, "hast|haben * gut * geschlafen" to 7, "wieder * gesund|fit|beinen" to 8, "wie war * tag|woche|schicht|dienst" to 8),
        Intent.ACTIVITY to rules("was * hast|haben * heute|gestern|tag * gemacht|getan|getrieben" to 9, "was * machst|machen|treibst|tust * gerade|du!|sie!" to 6, "womit|woran * beschaeftigt|arbeitest|arbeiten" to 8, "was ist * dein|ihr * auftrag|dienst" to 8, "wofuer * zustaendig" to 8),
        Intent.CAREER to rules("wann * befoerder" to 8, "willst|wollen * kommando|aufsteigen|karriere" to 8, "wie * laeuft * dienst|beruf" to 8, "bereit * fuer * kommando|posten" to 8, "offene|freie * posten|stelle" to 7),
        Intent.MEMORY to rules("denkst|denken * an * frueher|damals|zurueck" to 9, "erinner" to 6, "weisst|wissen * als! * wir" to 8, "gemeinsam * erlebt" to 8, "was haben wir * erlebt" to 9, "unser * erstes|letztes * treffen" to 9),
        Intent.APOLOGY to rules("war * nicht! * fair|richtig|nett" to 7, "meine schuld|mein fehler" to 7, "vergib|verzeihst|verzeihung" to 8, "haette * nicht! * sagen|tun" to 7, "frieden schliessen|vertragen|versoehn" to 8),
        Intent.COMPLIMENT to rules("hast|haben|habt * gut|tapfer|wacker|hervorragend|grossartig * geschlagen|geloest|gehalten" to 9, "du|sie * bist|sind|warst * toll|klasse|grossartig|unglaublich|beste" to 8, "ohne dich|sie * nicht! * geschafft" to 9, "gut * gemacht" to 6, "respekt!" to 4, "starker|starke|super * einsatz|leistung|arbeit" to 8),
        Intent.NEWS to rules("was * neues" to 6, "hoert|gehoert * man|du|sie * neues|etwas" to 7, "was * erzaehlt|reden * man|leute" to 7, "gibt es * neuigkeit|meldungen|geruechte" to 8),
        Intent.FRONT to rules("was * ist|geschieht|passiert * dort!|da! * los!" to 9, "wie * sieht * dort!|da! * aus!" to 9, "wie * steht|laeuft * krieg|front|kampf" to 8, "wer gewinnt" to 8, "wo * kaempfen|gekaempft|angegriffen" to 7, "wie schlimm" to 5),
        Intent.STATUS to rules("sind * alle * an bord|vollzaehlig|da!" to 9, "halten|haelt * ihre|eure|deine|die * linien|stellungen|front" to 9, "wie viele|viel * schiffe|truppen|soldaten|staffeln" to 9, "sind|ist * schiffe|flotte|verband|bereit * bereit|beschaedigt|versorgt" to 6, "wie geht es * schiff|flotte|besatzung|mannschaft" to 9, "was * fehlt|braucht * schiff|flotte|uns" to 7),
        Intent.FAREWELL to rules("schlaf|schlafen * schoen|gut!" to 9, "muss * los|weg!|schluss|weiter!" to 7, "bis * spaeter|morgen|bald|dann" to 5, "schlaf gut" to 7, "pass auf dich auf" to 7, "wir hoeren uns" to 7),
        Intent.SMALLTALK to rules("wie * wetter" to 8, "schoener|schoenen * tag|abend" to 5, "langweilig" to 6, "witz|lachen" to 6),
    )
}

/**
 * Follows a conversation over several messages. It splits what was said, fills in who or what "er", "dort" or "und die andere?" refers to,
 * asks back when two things could be meant, and answers a question to that question. Everything comes from fixed rules.
 */
object Dialogue {
    private val personal = setOf(Intent.WELLBEING, Intent.PLANS, Intent.HOBBY, Intent.GOALS, Intent.ACTIVITY, Intent.ABOUT, Intent.AVAILABLE, Intent.CAREER, Intent.LOCATION)
    private val BACK = Regex("(Und|und bei) (dir|Ihnen|du|Sie)(, [^.?!]*)?\\?$")
    private val about = setOf(Intent.WHERE, Intent.OPINION, Intent.WHO)

    fun understand(w: WorldState, chat: Chat, text: String): List<Reading> {
        val context = if (w.hour - chat.context.hour <= 96) chat.context else ChatContext()
        // The answer to the question which one was meant.
        if (context.asked != null && context.options.isNotEmpty()) pick(w, context.options, text)?.let { return listOf(with(Reading(Intent.valueOf(context.asked!!)), it, w)) }
        // "Und dir?" was the last word of the other side. A short sentence is the answer to that, unless it clearly opens something else.
        if (chat.messages.lastOrNull { it.author != w.playerId }?.let { w.hour - it.hour <= 96 && BACK.containsMatchIn(it.text) } == true) Talk.self(text)?.let { mood -> if (score(w, text, chat.topic).intent in setOf(Intent.UNKNOWN, Intent.ACK, Intent.YES, Intent.COMFORT, Intent.WORRY, Intent.WELLBEING, Intent.TALK) && !Regex("wie geht|und (dir|ihnen|selbst)", RegexOption.IGNORE_CASE).containsMatchIn(text)) return listOf(Reading(Intent.TALK, theme = mood)) }
        val parts = text.split(Regex("(?<!\\d)[.]+|[!?;\\n]+|, (?=(?:und |aber |wie |was |wo |wann |wer |warum |hast |bist |kannst |wollen ))")).flatMap { p -> halves(w, chat, p) }.map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return listOf(Reading(Intent.UNKNOWN))
        val whole = Moment().let { Lexicon.moment(text, w.hour) }
        val found = parts.map { clause(w, chat, context, it) }.map { r -> if (r.intent in setOf(Intent.MEET, Intent.POSTPONE) && r.moment == Moment()) r.copy(moment = whole, what = r.what ?: Lexicon.activity(text)) else r }
        val meant = found.filter { it.intent != Intent.UNKNOWN }
        if (meant.isEmpty()) return listOf(found.maxBy { listOfNotNull(it.system, it.person, it.ship, it.fleet).size })
        // A greeting or a short "aha" is no subject of its own when something else was said as well.
        val light = setOf(Intent.GREETING, Intent.ACK, Intent.YES)
        val heavy = meant.filter { it.intent !in light }.ifEmpty { meant.take(1) }
        // Orders are never mixed with small talk: what will be confirmed stands alone.
        heavy.firstOrNull { it.intent.official }?.let { return listOf(it) }
        // An insult is not made good by a question behind it.
        heavy.firstOrNull { it.intent == Intent.INSULT }?.let { return listOf(it) }
        // "Passt, freu mich" under an open proposal is a yes to it.
        if (chat.messages.lastOrNull { it.author != w.playerId }?.proposal?.state == ProposalState.OPEN && heavy.all { it.intent in setOf(Intent.ACK, Intent.YES) && it.moment == Moment() }) return listOf(Reading(Intent.YES))
        return heavy.distinctBy { it.intent to it.theme }.take(2)
    }

    /** "wie geht es dir und hast du morgen Zeit" are two questions, "Schiffe und Truppen" is one. */
    private fun halves(w: WorldState, chat: Chat, part: String): List<String> {
        val mark = listOf(" und ", ", ").firstOrNull { part.indexOf(it, ignoreCase = true) > 0 } ?: return listOf(part)
        val at = part.indexOf(mark, ignoreCase = true)
        val a = part.substring(0, at); val b = part.substring(at + mark.length)
        if (b.trim().split(' ').size < 2) return listOf(part)
        val first = score(w, a, chat.topic).intent; val second = score(w, b, chat.topic).intent
        return if (first != Intent.UNKNOWN && second != Intent.UNKNOWN && (first != second || first == Intent.TALK && score(w, a, chat.topic).theme != score(w, b, chat.topic).theme) && !first.official && !second.official) listOf(a, b) else listOf(part)
    }

    private fun score(w: WorldState, text: String, topic: String?): Reading = Intents.read(w, text, topic)

    private fun clause(w: WorldState, chat: Chat, context: ChatContext, text: String): Reading {
        val words = Lexicon.tokens(text); val s = " " + words.joinToString(" ") + " "
        val topic = chat.topic?.let { t -> Intent.entries.find { it.name == t } }
        var r = score(w, text, chat.topic).copy(moment = Lexicon.moment(text, w.hour), what = Lexicon.activity(text))
        val names = candidates(w, text).let { all -> all.filter { it in chat.members }.ifEmpty { all } }
        if (names.size > 1 && r.intent in about + Intent.LOCATION + Intent.UNKNOWN + Intent.STATUS) return Reading(Intent.CLARIFY, options = names, about = if (r.intent == Intent.UNKNOWN || r.intent == Intent.LOCATION) Intent.WHERE else r.intent)
        if (names.size == 1 && r.person == null && r.ship == null) r = with(r, names.single(), w)
        // "Wo ist Tal?" asks about somebody else, "wo bist du" about the one who reads it.
        if (r.person != null && r.person !in chat.members && r.intent in setOf(Intent.LOCATION, Intent.ACTIVITY, Intent.WELLBEING, Intent.NEWS)) r = r.copy(intent = Intent.WHERE)
        if (r.ship != null && r.intent in setOf(Intent.LOCATION, Intent.WHERE)) r = r.copy(intent = Intent.WHERE)
        // A day or an hour answers the question when to meet, however short the sentence is.
        val dating = setOf(Intent.MEET, Intent.POSTPONE, Intent.AVAILABLE)
        if (r.moment != Moment() && topic in dating && (r.intent in setOf(Intent.UNKNOWN, Intent.ACK, Intent.YES) || r.theme == "maybe")) return r.copy(intent = if (w.rendezvous.any { it.personId in chat.members }) Intent.POSTPONE else Intent.MEET, theme = null, what = r.what ?: chat.messages.lastOrNull { it.author == w.playerId && w.hour - it.hour <= 48 }?.let { Lexicon.activity(it.text) })
        // In a group somebody is asked by name: the same question again, for this person.
        if (chat.kind != ChatKind.DIRECT && r.person != null && r.person in chat.members && r.intent in setOf(Intent.UNKNOWN, Intent.WHO, Intent.OPINION, Intent.ACK) && words.size <= 5 && topic != null && topic !in about) return r.copy(intent = topic)
        // A day or an hour together with something to do is an invitation, whatever verb is used or left out.
        if (r.moment != Moment() && r.intent in setOf(Intent.UNKNOWN, Intent.ACK, Intent.YES) && names.isEmpty() && (r.what != null || Regex(" (kannst|koennen|passt|geht|ginge|haettest|haetten|lust|zeit) ").containsMatchIn(s) && '?' in text || r.what == null && chat.kind == ChatKind.DIRECT && Regex("^ (kannst|koennen|passt|geht|ginge) (du|sie|es|dir|ihnen|das) ").containsMatchIn(s)))
            return r.copy(intent = Intent.MEET, theme = null)
        // Short continuations live from what was said before.
        if (r.intent == Intent.UNKNOWN || words.size <= 4 && r.intent in setOf(Intent.ACK, Intent.WHEN, Intent.WHY, Intent.MORE, Intent.YES)) {
            if (Regex("^ und (du|dir|dich|sie|ihnen|selbst|bei dir|bei ihnen|wie ist es bei dir) ").containsMatchIn(s) && topic in personal) return r.copy(intent = topic!!)
            val named = r.system != null || r.person != null || r.ship != null || r.fleet != null
            if (r.intent == Intent.UNKNOWN && named && topic != null && topic in about + setOf(Intent.STATUS, Intent.OPERATION, Intent.FRONT, Intent.REINFORCE) && (words.size <= 5 || words.first() == "und"))
                return r.copy(intent = if (r.person != null) (if (topic in about) topic else Intent.WHERE) else if (r.ship != null) Intent.STATUS else if (topic == Intent.REINFORCE) topic else if (topic == Intent.FRONT || topic == Intent.OPERATION) Intent.OPERATION else Intent.FRONT)
            // A day or an hour alone answers the question when to meet.
            if (r.intent == Intent.UNKNOWN && r.moment != Moment() && topic in setOf(Intent.MEET, Intent.POSTPONE, Intent.AVAILABLE)) return r.copy(intent = if (w.rendezvous.any { it.personId in chat.members }) Intent.POSTPONE else Intent.MEET)
            if (r.intent == Intent.UNKNOWN && r.what != null && topic in setOf(Intent.MEET, Intent.AVAILABLE, Intent.HOBBY)) return r.copy(intent = Intent.MEET)
        }
        // "Was war denn los?" after "Ich bin müde", "Und sonst?" after the news.
        if (r.intent in setOf(Intent.NEWS, Intent.UNKNOWN) && Regex("^ (oh |je |oje |ach |ok )*(was war|was ist|wieso|warum) ").containsMatchIn(s) && topic in setOf(Intent.GREETING, Intent.WELLBEING, Intent.COMFORT, Intent.WORRY, Intent.RELATION)) return r.copy(intent = Intent.WHY, theme = null)
        if (r.intent == Intent.UNKNOWN && Regex("^ (und )?(sonst|weiter|ausserdem|was noch|was war da|was genau|genau) ").containsMatchIn(s)) return r.copy(intent = Intent.MORE)
        if (r.intent == Intent.UNKNOWN && listOf(" wiederholen ", " nochmal ", " wieder machen ", " nachholen ").any { it in s } && topic in setOf(Intent.MEMORY, Intent.MORE, Intent.MEET, Intent.HOBBY)) return r.copy(intent = Intent.MEET)
        if (words.size <= 4 && r.moment == Moment() && Regex("^ (und |bitte |ja )*(noch ein|noch eine|noch einen|noch mehr) ").containsMatchIn(s) && topic !in dating) return r.copy(intent = Intent.MORE, theme = null)
        // Somebody may be meant although only "die" or "der" is said.
        if (r.intent == Intent.UNKNOWN && context.person != null && listOf(" vertrauenswuerdig ", " zuverlaessig ", " nett ", " gut ", " faehig ").any { it in s }) return r.copy(intent = Intent.OPINION, person = context.person)
        // "dort", "er" and "sie" point back.
        if (r.system == null && listOf(" dort ", " da ", " dorthin ", " dahin ", " daher ").any { it in s } && r.intent in setOf(Intent.REINFORCE, Intent.MISSION, Intent.OPERATION, Intent.FRONT, Intent.WHO)) r = r.copy(system = context.system)
        if (r.person == null && r.ship == null && r.intent in about && (listOf(" er ", " ihn ", " ihm ").any { it in s } || listOf(" sie ", " ihr ").any { it in s } && context.person != null)) r = r.copy(person = context.person, ship = if (context.person == null) context.ship else null)
        // "Was meinst du dazu?" after somebody was named is a question about this person.
        if (r.intent == Intent.OPINION && r.person == null && context.person != null && listOf(" dazu ", " davon ").any { it in s }) r = r.copy(person = context.person)
        if (r.intent == Intent.OPINION && r.person == null && " dazu " in s) return r.copy(intent = Intent.ADVICE)
        // Asked of somebody with an own command: can you hold this place?
        if (r.intent == Intent.UNKNOWN && r.system != null && Regex("^ (kannst|koennen|koennten|wuerdest|wuerden) (du|sie) ").containsMatchIn(s) && listOf(" sichern ", " halten ", " schuetzen ", " decken ", " verteidigen ").any { it in s } && chat.members.singleOrNull()?.let { w.peopleById[it] }?.let { ChatDesk.leads(w, it) } != null) return r.copy(intent = Intent.REINFORCE)
        if (r.intent == Intent.UNKNOWN && listOf(r.system, r.person, r.ship, r.fleet).any { it != null }) return r
        return r
    }

    /** People and ships a name may stand for. Full names win over last names, exact ones over near misses. */
    private fun candidates(w: WorldState, text: String): List<EntityId> {
        val plain = Intents.plain(text); val words = plain.trim().split(' ').filter { it.length >= 3 }
        val people = w.people.filter { it.id != w.playerId && it.id !in w.hidden && it.id !in w.unmet }
        people.filter { Intents.plain(it.name) in plain }.let { if (it.isNotEmpty()) return it.map { p -> p.id } }
        val known = setOf("guten", "morgen", "danke", "treffen", "heute", "abend", "hallo", "stark", "lange", "ernst")
        fun last(p: Person) = Intents.plain(p.name.substringAfterLast(' ')).trim()
        fun first(p: Person) = Intents.plain(p.name.substringBefore(' ')).trim()
        people.filter { p -> words.any { it !in known && (it == last(p) || it == first(p) && first(p).length >= 3) } }.let { if (it.isNotEmpty()) return it.map { p -> p.id }.take(4) }
        return people.filter { p -> last(p).length >= 5 && words.any { it.length >= 5 && it !in known && Lexicon.near(it, last(p)) } }.map { it.id }.take(1)
    }

    private fun pick(w: WorldState, options: List<EntityId>, text: String): EntityId? {
        val words = Intents.plain(text).trim().split(' ')
        fun any(vararg marks: String) = words.any { it in marks }
        if (any("erste", "ersten", "erster", "ersteren", "1")) return options.first()
        if (any("zweite", "zweiten", "zweiter", "letzteren", "letztere", "2")) return options.getOrNull(1)
        if (any("dritte", "dritten", "dritter", "3")) return options.getOrNull(2)
        fun name(id: EntityId) = Intents.plain(w.peopleById[id]?.name ?: w.ships.find { it.id == id }?.name.orEmpty()).trim().split(' ')
        val score = options.associateWith { id -> name(id).count { part -> part.length >= 2 && words.any { it == part || it.length >= 5 && Lexicon.near(it, part) } } }
        val best = score.values.max()
        return if (best == 0) null else score.filterValues { it == best }.keys.singleOrNull()
    }

    private fun with(r: Reading, id: EntityId, w: WorldState) = when { id in w.peopleById -> r.copy(person = id); w.ships.any { it.id == id } -> r.copy(ship = id); else -> r }
}
