package ascendancy.simulation.ai

import ascendancy.model.MissionKind
import ascendancy.model.WorldState
import ascendancy.simulation.*

/**
 * Whether a sentence gives an order at all. "Der Feind greift Ryloth an", "Gestern haben wir verlegt" and "Ich überlege, ob wir fliegen" contain
 * every word of an order and are none. Only a sentence that tells the listener to do something may lead to a prepared order, which still waits for a yes.
 */
internal object OrderForm {
    enum class Form { ORDER, ENEMY, HEARSAY, PAST, BLAME, DOUBT, DREAM, CONDITION, REFUSAL }

    private const val DONE = "(?:verlegt|geflogen|angegriffen|gegriffen|repariert|versorgt|gestartet|zurueckgezogen|befohlen|angeordnet|ergaenzt|aufgefuellt|blockiert|verteidigt|gesichert|geschickt|entsandt|gelandet|instandgesetzt|aufgetankt|veranlasst|gegeben|genehmigt)"
    private val enemy = Regex("^ (?:und |aber |achtung |alarm |meldung )*(?:der |die |unser |unsere |ein |eine |mehrere |feindliche |gegnerische )*(?:feind|gegner|feinde|separatisten|konfoederation|droiden|droidenflotte|feindliche[nrs]?|gegnerische[nrs]?|cis)\\b")
    private val attacked = Regex("\\b(?:wird|werden|wurde|wurden) (?:gerade |von |vom |schon |wieder |[a-z]+ )*(?:angegriffen|belagert|blockiert|ueberrannt)\\b")
    private val hearsay = Regex("^ (?:und |aber |ja )*(?:es gab|es gibt|gab es|gibt es|es hat|man sagt|man hoert|man munkelt|es heisst|angeblich|geruechteweise|ich habe gehoert|ich hab gehoert|hab gehoert|habe gehoert|die leute sagen|im holonet)\\b")
    private val past = Regex("\\b(?:gestern|vorgestern|neulich|damals|vorhin|letzte woche|letzten monat|letztes mal)\\b|\\b(?:habe|haben|hat|hatte|hatten|ist|sind|war|waren|wurde|wurden|worden)\\b.*\\b$DONE\\b")
    private val blame = Regex("\\b(?:wer|jemand|irgendwer|wessen)\\b.*\\b$DONE\\b")
    private val dream = Regex("\\b(?:getraeumt|traum|traeumte|alptraum|albtraum)\\b")
    private val doubt = Regex("\\b(?:ueberleg\\w*|vielleicht|eventuell|womoeglich|moeglicherweise|haette|haetten|waere|waeren|wuerde|wuerden|wuerdest|koennte|koennten|koenntest|sollte|sollten|muesste|muessten|duerfte|angenommen|theoretisch|lohnt|grueble|unsicher|unschluessig|spiele mit|frage mich|weiss nicht|keine ahnung|glaube|denke|schaetze|vermute|befuerchte|fuerchte|hoffe|was passiert|was geschieht|was waere|waer|haett)\\b|\\bob\\b")
    private val condition = Regex("^ (?:und |aber |gut |ok |okay )*(?:wenn|falls|sobald|erst wenn|nur wenn|sofern|bevor|solange)\\b|\\b(?:falls|sofern|erst wenn|nur wenn|sobald)\\b|\\berst\\b.*\\bwenn\\b")
    private val never = Regex("\\b(?:nicht|kein(?:e|en|em|er|es)?|niemals|nie|niemand|bloss nicht|auf keinen fall|noch nicht|stopp|stop|halt)\\b")
    /** "Würden Sie bitte …" and "Können Sie …" ask politely for something to be done. */
    private val polite = Regex("^ (?:und |bitte |gut |ok |okay |hey |hallo )*(?:kannst|koennen|koenntest|koennten|wuerdest|wuerden) (?:du|sie) ")

    /** "Sobald möglich" asks for haste and is no condition. */
    /** "Der Angriff auf Umbara wird abgeblasen": what is taken back is never prepared. */
    private val calledOff = Regex("\\b(?:abgeblasen|abgesagt|gestrichen|eingestellt|abgebrochen|zurueckgestellt|zurueckgenommen|zurueckgezogen(?= $)|aufgehoben|aufgeschoben|verschoben|vertagt|ausgesetzt|verworfen|entfaellt|hinfaellig|vom tisch|erledigt|abgelehnt|verboten|untersagt)\\b|\\bfaellt (?:\\w+ ){0,3}(?:aus|flach|weg)\\b")
    /** A sentence about an attack, not a word to those who would fly it: "Der Angriff auf Umbara war ein Fehler". */
    private val about = Regex("^ (?:und |aber |also |ja |nein )*(?:der|die|das|dein|ihr|unser|unsere|jeder|ein|eine) (?:\\w+ )?(?:angriff|angriffe|einsatz|blockade|landung|verlegung|patrouille|operation|offensive|verteidigung|versorgung|reparatur)\\b(?!.*\\b(?:soll|sollen|beginnt|startet|muss|hat vorrang)\\b)")
    /** The words of a cancelled operation. Nothing is prepared, and whoever said it hears that it was understood. */
    fun takenBack(words: String) = about.containsMatchIn(words) && calledOff.containsMatchIn(words)
    private val haste = Regex(" sobald (?:wie )?(?:moeglich|es geht|sie koennen|du kannst|ihr koennt)\\b")

    fun of(text: String): Form {
        val s = haste.replace(Intents.plain(text), " sofort")
        return when {
            dream.containsMatchIn(s) -> Form.DREAM
            enemy.containsMatchIn(s) || attacked.containsMatchIn(s) -> Form.ENEMY
            hearsay.containsMatchIn(s) -> Form.HEARSAY
            blame.containsMatchIn(s) -> Form.BLAME
            past.containsMatchIn(s) -> Form.PAST
            condition.containsMatchIn(s) -> Form.CONDITION
            doubt.containsMatchIn(s) && !polite.containsMatchIn(s) -> Form.DOUBT
            never.containsMatchIn(s) || calledOff.containsMatchIn(s) -> Form.REFUSAL
            about.containsMatchIn(s) && s.trim().count { it == ' ' } > 2 -> Form.DOUBT
            else -> Form.ORDER
        }
    }

    /** What such a sentence means instead. The place that was named is kept, so that the answer can speak about it. */
    fun instead(r: Reading, form: Form, text: String): Reading {
        val base = r.copy(mission = null, actionBlock = null, executeHour = null, theme = null)
        return when (form) {
            Form.ENEMY -> base.copy(intent = Intent.FRONT, fact = if (r.system != null) Fact.WORLD else Fact.FIGHTS)
            Form.HEARSAY -> if (r.system != null) base.copy(intent = Intent.FRONT, fact = Fact.WORLD) else base.copy(intent = Intent.NEWS)
            Form.BLAME -> base.copy(intent = Intent.WHO, fact = Fact.CHIEF)
            Form.PAST -> base.copy(intent = Intent.OUTCOME)
            Form.DREAM -> base.copy(intent = Intent.TALK, theme = "dream")
            Form.CONDITION -> base.copy(intent = Intent.HOLD)
            Form.REFUSAL -> base.copy(intent = if (text.trimEnd().endsWith('?')) Intent.ADVICE else Intent.HOLD)
            Form.DOUBT -> if (r.intent in setOf(Intent.MISSION, Intent.REINFORCE) && r.system != null) base.copy(intent = Intent.TALK, theme = "ready") else base.copy(intent = Intent.ADVICE)
            Form.ORDER -> r
        }
    }

    // ---- orders the general rules overlook ---------------------------------------------------------------------------

    private val told = Regex("^ (?:bitte |sofort |jetzt |los |gut |also |dann |ok |okay |kommandant |kommandantin |captain |kapitaen )*[a-z]+(?:en|n) sie\\b")
    private val closing = Regex("\\b(?:auffuellen|aufstocken|nachladen|zurueckziehen|abriegeln|sperren|schuetzen|besetzen|setzen|verlegen|aufbrechen|anlaufen|sichern|reparieren|instandsetzen|auftanken|betanken|abdrehen|abfangen|abschirmen|angreifen|einnehmen|erobern|blockieren|patrouillieren|anfliegen|errichten|verteidigen|bunkern) (?:bitte |sofort |jetzt )?$")
    private val shall = Regex("\\b(?:der|die|unser|unsere|alle) (?:verband|flotte|schiffe|geschwader|kampfgruppe)\\b.*\\b(?:soll|sollen|hat|haben|geht|gehen|nimmt|nehmen)\\b.*")
    private val kinds = listOf(
        MissionKind.RETREAT to Regex("\\b(?:zurueckziehen|rueckzug|zieht euch|ziehen sie sich|zieh dich|abdrehen|absetzen)\\b|\\bzieh\\w* .*\\bab $"),
        MissionKind.BLOCKADE to Regex("\\b(?:riegel\\w* .*\\bab|abriegeln|sperr\\w*|blockier\\w*|blockade|abschnuer\\w*|macht? .*\\bdicht)\\b"),
        MissionKind.ESCORT to Regex("\\b(?:eskortier\\w*|geleit\\w*|begleit\\w* .*\\bkonvoi)\\b"),
        MissionKind.INTERCEPT to Regex("\\b(?:fang\\w* .*\\bab|abfangen|abgefangen)\\b"),
        MissionKind.PATROL to Regex("\\b(?:patrouille|patrouillier\\w*|streife)\\b"),
        MissionKind.ATTACK to Regex("\\b(?:greif\\w*|angreifen|stuerm\\w*|erober\\w*|nehmen sie .*\\bein|einnehmen|schlag\\w* .*\\bzu)\\b"),
        MissionKind.DEFEND to Regex("\\b(?:schuetz\\w*|verteidig\\w*|sicher\\w*|deck\\w*|abschirm\\w*|beschuetz\\w*|verleg\\w*|aufbrechen|brich|brechen sie|flieg\\w*|kurs|anlaufen|bezieh\\w* stellung|begib|begeben sie|marsch\\w*|spring\\w*|sprung|nach)\\b"),
    )
    private val supply = Regex("\\b(?:lager|vorraete|munition|magazine|tanks?|treibstoff|proviant|bestaende)\\b.*\\b(?:auf|auffuellen|aufstocken|nachladen|ergaenzen|voll)\\b|\\b(?:fuell\\w*|stock\\w*|tank\\w*|lad\\w*)\\b.*\\b(?:lager|vorraete|munition|magazine|tanks?|bestaende|proviant)\\b")
    private val crew = Regex("\\b(?:neue|frische|mehr|zusaetzliche) (?:leute|besatzung|mannschaft|crew|matrosen|rekruten)\\b.*\\b(?:an bord|holen|anfordern|aufnehmen|besorgen|fordern)\\b|\\b(?:hol\\w*|forder\\w*|nehm\\w*|besorg\\w*)\\b.*\\b(?:leute|besatzung|mannschaft|crew|rekruten)\\b|\\b(?:dienstposten|posten|stellen|luecken)\\b.*\\b(?:besetzen|auffuellen|fuellen)\\b")
    private val repair = Regex("\\b(?:lass\\w*|bring\\w*|schick\\w*|ab)\\b.*\\b(?:reparieren|instandsetzen|in die werft|ins dock|ausbessern)\\b|\\b(?:schaeden|huelle|panzerung)\\b.*\\b(?:beheben|ausbessern|flicken|reparieren)\\b")

    /** An order in other words: "Riegeln Sie Geonosis ab", "Der Verband soll morgen nach Kuat aufbrechen", "Sofort zurückziehen!". */
    fun find(w: WorldState, chat: ascendancy.model.Chat, text: String): Reading? {
        if ('?' in text || of(text) != Form.ORDER) return null
        val s = Intents.plain(text)
        // Asking somebody else's command for ships is a request, see [Intent.REINFORCE].
        if (Regex("\\b(?:schick\\w*|entsend\\w*|verstaerk\\w*|unterstuetz\\w*)\\b").containsMatchIn(s) && ChatDesk.leaders(w).any { it.id in chat.members } && ChatDesk.staff(w).none { it.id in chat.members }) return null
        if (Regex("^ (?:ich|du|er|wir haben|man|es)\\b").containsMatchIn(s)) return null
        val ordered = told.containsMatchIn(s) || closing.containsMatchIn(s) || shall.containsMatchIn(s)
        if (!ordered) return null
        val named by lazy { Intents.read(w, text, chat.topic) }
        if (crew.containsMatchIn(s)) return named.copy(intent = Intent.CREW, theme = null, mission = null)
        if (supply.containsMatchIn(s)) return named.copy(intent = Intent.SUPPLY, theme = null, mission = null)
        if (repair.containsMatchIn(s)) return named.copy(intent = Intent.REPAIR, theme = null, mission = null)
        val kind = kinds.firstOrNull { it.second.containsMatchIn(s) }?.first ?: return null
        // Without a place only the way back is an order.
        if (kind != MissionKind.RETREAT && named.system == null) return null
        return named.copy(intent = Intent.MISSION, mission = kind, theme = null)
    }
}
