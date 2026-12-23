package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Who somebody is: name, rank, ship, duty, age, side and superior, of the person who is asked or of one who is named. Every answer is read from the campaign.
 * What this galaxy does not know is said instead of guessed, and a sentence that says no is a no even when it is full of the words of a yes.
 */
internal object PersonTalk {
    private const val BEFORE = "(?:und |also |aber |sag mal |sagen sie |sag |mal |darf ich fragen |darf ich wissen |ich wuesste gern |verrat mir |verraten sie mir |weisst du |wissen sie |koennen sie mir sagen |kannst du mir sagen |bitte |ach |hey |hallo |eigentlich |nochmal |noch mal )*"
    private const val YOU = "(?:du|sie|er|es|[a-z]+(?: [a-z]+){0,2})"
    private val facts: List<Triple<Fact, Intent, Regex>> = listOf(
        Triple(Fact.NAME, Intent.ABOUT, Regex("^ ${BEFORE}wie (?:heisst|heissen|nennt man|nennen sie|lautet (?:dein|ihr) (?:voller )?name|ist (?:dein|ihr) (?:voller )?name|war (?:dein|ihr) name(?: noch(?: mal)?)?)\\b|\\bwelche[nrms]? (?:nach|vor)?namen?\\b|\\bwie (?:darf|soll|kann) ich (?:dich|sie) (?:nennen|ansprechen|anreden)\\b|\\bdein (?:voller )?name\\b|\\b(?:dein|ihr) nachname\\b")),
        Triple(Fact.RANK, Intent.ABOUT, Regex("\\bwelche[nrms]? (?:dienst)?(?:rang|grad|dienstgrad|stellung)\\b.*\\b(?:du|sie|er|hast|haben|hat|bekleid\\w*|bist|ist|traegt|tragen|traegst)\\b|\\bwas (?:ist|war) (?:dein|ihr|sein) (?:aktueller |jetziger )?(?:dienst)?(?:rang|grad|dienstgrad)\\b|\\bwelchen (?:rang|dienstgrad) $|\\b(?:dein|ihr) (?:rang|dienstgrad) $")),
        Triple(Fact.SHIP, Intent.ABOUT, Regex("\\bwelche[snm]? (?:schiff|kreuzer|bruecke) (?:kommandier\\w*|fuehr\\w*|fliegst|fliegen|befehlig\\w*|hast|haben|ist (?:dein|ihr)|gehoert (?:dir|ihnen)|untersteht (?:dir|ihnen))\\b|\\b(?:auf|an bord) welche[snm]? schiff (?:dien\\w*|bist|sind sie|fahr\\w*|fliegst|fliegen)\\b|\\bwie heisst (?:dein|ihr) schiff\\b")),
        Triple(Fact.DUTY, Intent.TASKS, Regex("\\b(?:wofuer|fuer was) (?:bist du|sind sie|ist er|ist sie) .*\\b(?:zustaendig|verantwortlich|da|eingeteilt)\\b|\\b(?:worin besteht|was ist|was genau ist|wie lautet) (?:eigentlich |genau )?(?:dein|deine|ihr|ihre) (?:genaue |eigentliche |derzeitige )?(?:aufgabe|auftrag|job|funktion|posten|dienst|rolle)\\b|\\bwelche (?:aufgabe|aufgaben|funktion|rolle) (?:hast|haben|erfuell\\w*|uebernimmst|uebernehmen)\\b|\\bwas (?:machst du|machen sie|bist du|sind sie) (?:hier |eigentlich |hier eigentlich )?(?:beruflich|von beruf)\\b")),
        Triple(Fact.AGE, Intent.ABOUT, Regex("\\bwie alt (?:bist|sind|ist|genau|du|sie)\\b|\\bwie alt .*\\b(?:bist|sind|ist|wirst|werden)\\b|\\b(?:dein|ihr) alter $|\\bwie viele jahre (?:bist|hast|zaehlst|sind sie)\\b|\\bwann (?:bist du|sind sie) geboren\\b")),
        Triple(Fact.SIDE, Intent.ABOUT, Regex("\\b(?:auf wessen|auf welcher) seite\\b.*\\b(?:du|sie|er|stehst|steht|stehen|kaempf\\w*|bist)\\b|\\bzu (?:wem|welcher (?:seite|fraktion|partei)) gehoer\\w* (?:du|sie|er)\\b|\\bwelcher (?:fraktion|seite|partei) (?:gehoer\\w*|dien\\w*|bist)\\b|\\b(?:fuer wen|wem) (?:arbeite\\w*|kaempf\\w*|dien\\w*) (?:du|sie|er)\\b|\\bbist du (?:fuer die republik|separatist\\w*|ein separatist|eine separatistin)\\b")),
        Triple(Fact.SUPERIOR, Intent.WHO, Regex("\\b(?:wem) (?:bist|sind|ist) (?:du|sie|er) .*\\b(?:unterstellt|zugeteilt|zugeordnet)\\b|\\bwem (?:untersteh\\w*|berichte\\w*|melde\\w*|gehorch\\w*) (?:du|sie|er)\\b|\\bwer (?:ist|war) .*\\b(?:dein|deine|ihr|ihre) (?:vorgesetzt\\w*|chef\\w*|kommandeur\\w*|befehlshaber\\w*|boss)\\b|\\bwer (?:gibt|erteilt) (?:dir|ihnen) (?:die |deine |ihre )?befehle\\b|\\bvon wem (?:bekommst|bekommen|erhaeltst|erhalten) (?:du|sie) .*\\bbefehle\\b|\\bwer (?:hat|steht) .*\\bueber (?:dir|ihnen)\\b")),
    )

    /** Things of our own world. The people of this one have never heard of them, and say so. */
    private val foreign = Regex("\\b(?:excel|powerpoint|word dokument|windows|linux|macbook|iphone|android|smartphone|handy|handys|whatsapp|instagram|tiktok|youtube|facebook|twitter|google|googeln|wikipedia|internet|wlan|netflix|spotify|email|e mail|python|java|javascript|html|quellcode|chatgpt|computerspiel\\w*|playstation|xbox|" +
        "deutschland|frankreich|spanien|italien|england|amerika|usa|china|japan|russland|oesterreich|schweiz|europa|berlin|hamburg|muenchen|paris|london|rom|new york|bundeskanzler\\w*|bundestag|bundesliga|weltmeisterschaft|olympia\\w*|fussball\\w*|tennis|formel eins|aktie|aktien|aktienkurs\\w*|bitcoin|krypto\\w*|euro|dollar|steuererklaerung|finanzamt|" +
        "mathehausaufgabe\\w*|hausaufgabe\\w*|deutschaufsatz|referat|abitur|pizza|pfannkuchen|spaghetti|lasagne|bratwurst|weihnachten|ostern|halloween|bibel|goethe|shakespeare|napoleon|dinosaurier\\w*|auto kaufen|autobahn|mercedes|volkswagen|star wars|kinofilm|darth vader)\\b|\\bhauptstadt von\\b|\\b(?:schreib|programmier\\w*|erstell\\w*) .*\\b(?:programm|skript|code|webseite|app|gedicht)\\b|\\buebersetz\\w* .*\\b(?:ins|auf|nach)\\b.*\\b(?:englisch\\w*|deutsch\\w*|spanisch\\w*|franzoesisch\\w*)\\b|\\bwie viel ist \\d+")
    private val machine = Regex("\\b(?:bist du|sind sie) (?:ein |eine |nur |wirklich |eigentlich |ueberhaupt |echt )*(?:echter? mensch|mensch|ki|kuenstliche intelligenz|bot|chatbot|computer|computerprogramm|programm|maschine|sprachmodell)\\b|\\b(?:rede|schreibe|spreche) ich (?:gerade |hier )?mit (?:einem |einer )(?:echten |richtigen )?(?:menschen|ki|bot|maschine|computer|programm)\\b|\\bbist du echt $")
    private val alone = Regex("\\bniemand(?:en|em)? (?:mehr )?(?:sehen|treffen|sprechen|um mich)\\b|\\b(?:will|moechte|brauche|kann) .*\\b(?:keine gesellschaft|niemand(?:en|em)? )\\b|\\blass mich (?:bitte |einfach )?(?:allein|in ruhe)\\b|\\bwill (?:heute |jetzt |gerade |lieber )*(?:allein|meine ruhe)\\b")
    private val unkind = Regex("\\b(?:nicht|gar nicht|ueberhaupt nicht) (?:nett|fair|schoen|gut|okay|ok|in ordnung|freundlich|richtig|sehr nett|besonders nett) von (?:dir|ihnen)\\b|\\bwar (?:unfair|gemein|verletzend|unverschaemt) von (?:dir|ihnen)\\b")
    private val unwell = Regex("\\bmir geht (?:es|s) .*\\bnicht (?:besonders|so gut|gut|toll|so toll|gerade gut|berauschend|so besonders)\\b|\\bich fuehle? mich (?:heute |gerade |nicht |gar nicht |ueberhaupt nicht )*(?:nicht wohl|nicht gut|elend|mies|schlecht|leer)\\b|\\bich habe? (?:heute |letzte nacht |wieder )*(?:schlecht|kaum|gar nicht|nicht) geschlafen\\b")
    private val held = Regex("^ (?:nein |bitte |halt |stopp |stop |auf keinen fall |ich will )*(?:noch |jetzt |vorerst |heute )*(?:nicht|auf keinen fall|keinesfalls) (?:\\w+ ){0,2}(?:reparieren|versorgen|verlegen|verstaerken|aufklaeren|patrouillieren|auslaufen|landen|bombardieren|instandsetzen|abfliegen|losfliegen|angreifen)\\b")
    private val done = Regex("^ $BEFORE(?:haben|habt|hast|ist|sind|wurde|wurden|war|waren) (?:sie |ihr |du |wir )?.*\\b(aufgeklaert|erkundet|ausgekundschaftet|patrouilliert|verteidigt|gesichert|blockiert|abgeriegelt|angegriffen|versorgt|verlegt|angelaufen|eskortiert)\\b")
    /** "Heute nicht, aber morgen gern": what counts is what is said after the no. */
    private val instead = Regex("^(.*\\b(?:nicht|kein\\w*|schlecht|gar nicht|unmöglich|ungünstig)\\b[^.!?]*?)(?:,|\\.|;| –| -)?\\s*(?:aber|sondern|dafür|lieber|wie wäre es|wie wär's|wie wäre|geht|dann)\\s+(.+)$", RegexOption.IGNORE_CASE)

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        val s = Intents.plain(text); val asks = text.trimEnd().endsWith('?')
        if (machine.containsMatchIn(s)) return Reading(Intent.ABOUT, fact = Fact.REAL)
        if (foreign.containsMatchIn(s) && w.people.none { it.id != w.playerId && Intents.plain(it.name) in s } && w.systems.none { it.name.length > 3 && Intents.plain(it.name) in s }) return Reading(Intent.UNKNOWN, fact = Fact.FOREIGN)
        if (unkind.containsMatchIn(s)) return Reading(Intent.TALK, theme = "angry")
        if (alone.containsMatchIn(s) && !asks) return Reading(Intent.NO, fact = Fact.ALONE)
        if (unwell.containsMatchIn(s) && !asks) return Reading(Intent.WORRY)
        if (!asks && held.containsMatchIn(s)) return Intents.read(w, text, chat.topic).copy(intent = Intent.HOLD, theme = null, mission = null)
        if (asks || Regex("^ $BEFORE(?:wie|was|wer|wem|wofuer|welche\\w*|auf|fuer|zu|darf|sagen|sag|dein|ihr)\\b").containsMatchIn(s)) for ((fact, intent, rule) in facts) if (rule.containsMatchIn(s)) {
            val about = Intents.read(w, text, null)
            // "Welches Schiff ist das schnellste?" and "Wie heißt die Hauptwelt?" are other questions.
            if (fact == Fact.NAME && (about.system != null || about.ship != null || about.fleet != null || about.person != null)) continue
            val known = Regex("\\b(?:er|ihn|ihm|sein|seine)\\b").containsMatchIn(s) && about.person == null
            return Reading(intent, person = about.person ?: if (known) chat.context.person?.takeIf { w.hour - chat.context.hour <= 96 } else null, fact = fact)
        }
        if (asks) done.find(s)?.let { hit -> val named = Intents.read(w, text, chat.topic)
            if (named.system != null) return named.copy(intent = Intent.OPERATION, theme = null, mission = null, fact = Fact.DONE, what = hit.groupValues[1]) }
        return null
    }

    /** The part after "aber" and the day it means. The day that was turned down only helps to understand "am Tag danach". */
    fun turned(text: String, hour: Long): Pair<String, Moment>? {
        val m = instead.find(text.trim()) ?: return null; val no = Lexicon.moment(m.groupValues[1], hour); val yes = Lexicon.moment(m.groupValues[2], hour); val rest = Intents.plain(m.groupValues[2])
        val next = Regex("\\b(?:tag|abend) (?:danach|darauf|drauf|spaeter)\\b").containsMatchIn(rest)
        val day = when { next -> (no.day ?: 0) + 1; else -> yes.day ?: if (yes.clock != null) no.day else null } ?: return null
        return m.groupValues[2] to Moment(day.coerceIn(0, 14), yes.clock)
    }

    private fun name(w: WorldState, id: EntityId) = w.peopleById[id]?.name ?: "niemandem"
    private fun rank(w: WorldState, id: EntityId) = w.membershipsByPerson[id].orEmpty().mapNotNull { w.ranksById[it.rankId] }.maxByOrNull { it.level }?.name

    fun answer(w: WorldState, chat: Chat, asked: Person, r: Reading): String? {
        val near = ChatDesk.familiar(w, asked.id); fun you(a: String, b: String) = if (near) a else b
        val p = r.person?.let { w.peopleById[it] } ?: asked; val self = p.id == asked.id; val she = p.pronouns.startsWith("sie"); val he = if (she) "Sie" else "Er"
        val salt = ((w.hour / 24 + asked.id.value.hashCode()) and 0x7fffffff).toInt(); fun one(vararg lines: String) = lines[salt % lines.size]
        val rank = rank(w, p.id); val ship = w.ships.firstOrNull { it.commanderId == p.id }; val age = GalacticCalendar.age(p, w.hour)
        return when (r.fact) {
            Fact.NAME -> if (near) one("${p.name}. Hast du das wirklich vergessen, oder ist das ein Test?", "${p.name}, wie gestern. Alles in Ordnung bei dir?") else "${listOfNotNull(rank, p.name).joinToString(" ")}. ${one("So steht es auch in der Liste.", "Der Nachname genügt im Dienst.")}"
            Fact.RANK -> if (rank == null) (if (self) one("Keinen. Ich diene in keiner Rangordnung.", "Einen Rang habe ich nicht, nur eine Aufgabe: ${p.duty}.") else "$he hat keinen Rang.") else if (self) one("$rank. Zurzeit ${p.duty}.", "Ich bin $rank, eingesetzt als ${p.duty}.") else "${p.name} ist $rank, eingesetzt als ${p.duty}."
            Fact.SHIP -> if (ship == null) (if (self) p.aboard?.let { w.fleetsById[it] }?.let { "Ein eigenes Kommando habe ich nicht. Ich bin an Bord, ${it.name}." } ?: "Keines. Ich habe zurzeit kein Schiff unter mir." else "${p.name} führt zurzeit kein Schiff.")
                else w.fleetsById[ship.fleetId].let { fleet -> "${if (self) "Die" else "${p.name} führt die"} ${ship.name}, ${w.hullsById[ship.hullId]?.name ?: "Kriegsschiff"}${fleet?.let { " im Verband ${it.name}" } ?: ""}. Hülle ${ship.condition} Prozent, Besatzung ${ship.systems.crew}." }
            Fact.DUTY -> (if (self) "${p.duty}." else "${p.name}: ${p.duty}.") + (ship?.let { if (self) " Mir untersteht die ${it.name}." else " $he führt die ${it.name}." } ?: "") + (if (!self) "" else w.servicePlan.open.filter { it.personId == p.id }.minByOrNull { it.hour }?.let { " Als Nächstes: ${it.kind.label}, ${ChatDesk.moment(w, it.hour)}." }.orEmpty())
            Fact.AGE -> if (self) (if (near) one("$age. Und ich fühle mich an manchen Tagen doppelt so alt.", "$age Jahre. Warum, planst du etwas?") else one("$age Jahre. Alt genug für diesen Dienst.", "$age, falls das für Ihre Unterlagen ist.")) else "$age Jahre."
            Fact.SIDE -> w.factions.firstOrNull { it.id == p.factionId }.let { f -> val same = p.factionId == w.player.factionId; if (f == null) "Auf keiner. Ich gehöre niemandem." else if (!self) "${p.name} steht auf der Seite: ${f.name}." else if (same) one("Auf ${you("deiner", "Ihrer")}. ${f.name}, ohne Wenn und Aber.", "${f.name}. ${you("Wie du", "Wie Sie")}.") else "${f.name}. Das wissen ${you("wir beide", "Sie so gut wie ich")}." }
            Fact.SUPERIOR -> above(w, p).let { up -> when { up == null -> if (self) "Über mir steht zurzeit niemand mit Namen. Meine Weisungen kommen aus der Dienststelle." else "Das weiß ich nicht."; up == w.playerId && self -> you("Dir. Oder hat sich da etwas geändert?", "Ihnen, so steht es im Dienstplan."); up == w.playerId -> "${p.name} untersteht ${you("dir", "Ihnen")}."
                else -> "${if (self) "" else "${p.name}: "}${listOfNotNull(rank(w, up), name(w, up)).joinToString(" ")}${w.peopleById[up]?.duty?.let { ", $it" } ?: ""}." } }
            Fact.REAL -> "Am anderen Ende sitzt kein Mensch. Ich bin ${asked.name}, eine Figur dieser Welt, und antworte aus dem, was hier geschieht."
            Fact.FOREIGN -> one("Davon habe ich noch nie gehört. Ist das ein Ort im Äußeren Rand?", "Das sagt mir nichts. Hier draußen gibt es so etwas nicht.", "Da muss ich passen. In dieser Galaxis kennt das niemand, den ich kenne.")
            Fact.ALONE -> if (near) one("Gut. Dann lasse ich dich. Schreib, wenn du es dir anders überlegst.", "Verstanden. Nimm dir den Abend. Ich bin da, wenn etwas ist.") else "Verstanden. Ich störe nicht weiter."
            Fact.DONE -> r.system?.let { done(w, it, you("du", "Sie") == "du") }
            else -> null
        }
    }

    private fun above(w: WorldState, p: Person): EntityId? = w.officialAssignments.lastOrNull { it.companionId == p.id && it.superiorId != null }?.superiorId ?: w.mentorRelationships.firstOrNull { it.studentId == p.id && it.status == MentorStatus.ACTIVE }?.mentorId ?: if (ChatDesk.staff(w).any { it.id == p.id }) w.playerId else
        w.membershipsByPerson[p.id].orEmpty().map { it.organizationId }.firstNotNullOfOrNull { org -> generateSequence(org) { w.organizationsById[it]?.parentId }.take(6).firstNotNullOfOrNull { o -> w.positions.filter { it.organizationId == o && it.kind == PositionKind.LEAD }.firstNotNullOfOrNull { w.appointmentsByPosition[it.id]?.personId }?.takeIf { it != p.id } } }

    private fun done(w: WorldState, id: EntityId, near: Boolean): String { val place = w.system(id).name; val own = w.missions.filter { it.targetSystemId == id && w.fleetsById[it.fleetId]?.let(w::attended) == true }
        val last = own.lastOrNull() ?: return "Nein. Für $place hatten wir bisher keinen Einsatz. ${if (near) "Wenn du es willst, sag" else "Wenn Sie es wünschen, geben Sie"} mir den Auftrag."
        return "Der letzte Einsatz bei $place: ${last.kind.label}, ${last.status.label.replaceFirstChar(Char::lowercase)}." }
}
