package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Short sentences that only make sense after the one before: "Und Ryloth?", "Können wir dort gewinnen?", "Reichen sie denn?", "Warum gerade diese Person?".
 * The question before is read once more with what is new in this one. An order never comes out of this: whoever wants one has to say it.
 */
internal object FollowUp {
    private const val HOURS = 96L
    private val dating = setOf(Intent.MEET.name, Intent.POSTPONE.name, Intent.AVAILABLE.name)
    private val again = Regex("^ (?:und |aber |also |ja )*(?:was ist |wie ist es |wie sieht es |wie steht es )?(?:mit |bei |auf |in |ueber |um |fuer )?(?:der |die |das |dem |den )?[a-z0-9' -]{2,24}(?: aus)? $")
    private val win = Regex("\\b(?:gewinnen|siegen|schaffen|bestehen|durchkommen|durchhalten|ueberlegen|chance|chancen|aussichten?)\\b")
    private val there = Regex("\\b(?:dort|da|das|es|dagegen|sie)\\b")
    private val enough = Regex("^ (?:und |aber |also |denn )*(?:reichen?|genuegen?|langt|langen) (?:sie|das|die|es|der|er)\\b|^ (?:und |aber |also |denn )*(?:ist|sind|waere) (?:das|die|es|sie) (?:denn |dann |ueberhaupt )*(?:genug|genuegend|ausreichend|zu wenig|viel|wenig)\\b")
    private val stores = Regex("\\b(?:vorrat|vorraete[n]?|treibstoff|munition|nachschub|lager)\\b"); private val strength = Regex("\\b(?:schiffe?|truppen?|kraefte|soldaten|staffeln?|leute)\\b"); private val money = Regex("\\b(?:geld|credits|mittel|guthaben|budget)\\b")
    private val why = Regex("^ (?:und |aber |ja )*(?:warum|wieso|weshalb|wie kommst du|wie kommen sie) (?:gerade|ausgerechnet|genau|denn|eigentlich|auf)?\\b.*\\b(?:dies\\w*|den|der|die|das|ihn|er|sie)\\b")
    private val after = Regex("^ (?:und |aber |ja )*(?:danach|dann|was dann|was danach|was kommt (?:dann|danach)|wie geht es (?:dann|danach) weiter|was wird (?:daraus|dann|danach)(?: werden)?) $")
    private val weight = Regex("^ (?:aber |bitte |und )*(?:es|das) (?:ist|waere) (?:mir |uns |wirklich |sehr |echt )*(?:wichtig|dringend|eilig|ernst) $")

    private val counsel = Regex("^ (?:und |aber |also |na )*was (?:meinst du|meinen sie|denkst du|denken sie|sagst du|sagen sie)(?: dazu)? $")
    private val glad = Regex("^ (?:das|es) hat mich (?:sehr |echt |wirklich |richtig |so )*(?:gefreut|beruehrt|erleichtert) $")
    private val cared = Regex("\\b(?:kuemmert|sorgt) sich (?:da |dort |gerade |schon )?(?:jemand|wer|einer)\\b|\\bwer (?:kuemmert sich|sorgt sich|macht das)\\b")
    private val worn = Regex("\\b(?:macht|setzt|nimmt) (?:es |das |dir|ihnen|dich|sie)\\b.*\\b(?:zu schaffen|zu|mit) $")
    private val failures = Regex("\\b(?:ausfaelle|ausfaellen|abgaenge|krankmeldungen)\\b")
    private val ruledOut = Regex("^ (?:bitte |nein )*(?:verleg\\w*|flieg\\w*|schick\\w*|entsend\\w*|setz\\w*|bring\\w*|brech\\w*)\\b.*\\b(?:nicht|niemanden|keine\\w*)\\b.*\\bnach\\b")
    private val whatIf = Regex("^ (?:und |aber )*was (?:passiert|waere|geschieht|ist|droht)(?: denn)? wenn wir\\b")

    private val shift = Regex("^ (?:und |na |hey |also )*wie (?:lief|war|verlief) (?:denn )?(?:dein|deine|ihr|ihre) (?:\\w+ )?(?:schicht|fruehschicht|spaetschicht|nachtschicht|dienst|wache|arbeitstag|training|woche)(?: denn| heute| gestern| so)* $")
    private val sounds = Regex("^ (?:das |es |na das |oh )*(?:klingt|hoert sich) (?:\\w+ ){0,2}(?:anstrengend|spannend|gut|schoen|toll|hart|stressig|interessant|langweilig|schwierig|gefaehrlich|schlimm|traurig|nett|entspannt)(?: an)? $")
    private val lately = Regex("^ (?:und |aber |ist |geht )*(?:das )?(?:schon |seit )(?:laenger\\w*|lange|langem|einer weile)(?: so)? $|^ (?:und )?wie lange (?:schon|geht das schon|ist das schon so) $")
    private val best = Regex("\\bwas war (?:heute |gestern |bisher |diese woche |bei dir |fuer dich |denn )*(?:das|dein|ihr|der) (?:beste|schoenste|schlimmste|lustigste|spannendste|anstrengendste|hoehepunkt)\\b")
    private val worthIt = Regex("\\b(?:lohnt (?:es )?sich|(?:ist|waere) es (?:klug|sinnvoll|ratsam|vernuenftig|richtig|zu riskant|zu frueh)|macht es sinn|sollten wir es wagen)\\b.*\\b(?:an(?:zu)?greifen|angriff|zu landen|landung|zu erobern|eroberung|einzunehmen|zu blockieren|blockade)\\b")
    private val fallsThrough = Regex("^ (?:und |aber |ja )*(?:was )?(?:ist )?wenn (?:das|es|er|der plan|wir)(?: \\w+)? (?:nicht (?:klappt|funktioniert|geht|gelingt|reicht|schaffen)|schiefgeht|schief geht|scheitert?|misslingt|fehlschlaegt|danebengeht) $")

    /** Short everyday sentences with one meaning, whoever says them and whenever. */
    private fun fixed(w: WorldState, text: String, s: String): Reading? {
        val asks = text.trimEnd().endsWith('?')
        return when {
            s.isNotBlank() && s.all { it.isDigit() || it == ' ' } -> Reading(Intent.UNKNOWN)
            counsel.containsMatchIn(s) -> Reading(Intent.ADVICE)
            glad.containsMatchIn(s) -> Reading(Intent.THANKS)
            asks && cared.containsMatchIn(s) -> Reading(Intent.WHO_CAN)
            asks && worn.containsMatchIn(s) -> Reading(Intent.WELLBEING)
            asks && failures.containsMatchIn(s) -> Reading(Intent.STATUS, fact = Fact.SHIPS)
            // The place that was ruled out is named again, so that nobody has to wonder which order was meant.
            !asks && ruledOut.containsMatchIn(s) -> Intents.read(w, text, null).system?.let { Reading(Intent.NO, system = it, actionBlock = "Verstanden. Nach ${w.system(it).name} bricht kein Verband auf.") }
            asks && shift.containsMatchIn(s) -> Reading(Intent.WELLBEING)
            asks && Regex("\\b(?:ich|wir) (?:noch |unbedingt |dringend |jetzt )*wissen (?:sollte|sollten|muss|muessen|muesste|muessten)\\b").containsMatchIn(s) -> Reading(Intent.NEWS)
            asks && best.containsMatchIn(s) -> Reading(Intent.ACTIVITY)
            asks && worthIt.containsMatchIn(s) -> Intents.read(w, text, null).system?.let { Reading(Intent.ADVICE, system = it, fact = Fact.CHANCE) }
            asks && whatIf.containsMatchIn(s) -> Intents.read(w, text, null).system?.let { Reading(Intent.ADVICE, system = it, fact = Fact.CHANCE) }
            else -> null
        }
    }

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        val s = Intents.plain(text); val count = s.trim().split(' ').size
        fixed(w, text, s)?.let { return it }
        if (count > 7) return null
        val before = chat.messages.lastOrNull { it.author == w.playerId && w.hour - it.hour <= HOURS }?.text ?: return null
        val context = if (w.hour - chat.context.hour <= HOURS) chat.context else ChatContext(); val asks = text.trimEnd().endsWith('?')
        // "Kannst du auch eher?" is about the appointment that was just spoken of.
        if (chat.topic in dating && Regex("\\b(?:frueher|eher|spaeter)\\b").containsMatchIn(s) && Regex("\\b(?:geht|ginge|kannst|koennen|koennten|koenntest|passt|lieber|auch|schon|stunden?)\\b").containsMatchIn(s)) return Reading(Intent.POSTPONE, moment = Lexicon.moment(text, w.hour))
        if (!asks && PersonTalk.unwell(before) && Regex("^ (?:und |aber |ach )*(?:(?:ich )?weiss|keine ahnung|ich verstehe)\\b.*\\b(?:warum|wieso|weshalb|woher|wovon|wovor|nicht)\\b").containsMatchIn(s)) return Reading(Intent.WORRY)
        if (asks && strength.containsMatchIn(Intents.plain(before)) && Regex("^ (?:und |aber )*(?:welche[srn]?|was) (?:davon |von (?:ihnen|denen) )?(?:ist|sind) (?:davon )?(?:das|die|der|am) (?:beste|besten|staerkste|staerksten|groesste|groessten)(?: davon)? $").containsMatchIn(s)) return Reading(Intent.TALK, theme = "strongest")
        if (!asks && sounds.containsMatchIn(s)) return Reading(Intent.ACK)
        if (asks && lately.containsMatchIn(s)) return Reading(Intent.MORE)
        if (after.containsMatchIn(s) || fallsThrough.containsMatchIn(s)) return Reading(Intent.MORE)
        if (asks && Regex("^ (?:und |aber )*(?:wofuer|wozu|fuer was)(?: denn| genau| eigentlich)* $").containsMatchIn(s)) return Reading(Intent.WHY)
        // "Seit drei Tagen schon" adds to what was said and is no date for anything.
        if (!asks && Regex("^ (?:und |ach |schon |eigentlich )*seit (?!wann)").containsMatchIn(s) && Lexicon.moment(text, w.hour).clock == null) return Reading(if (chat.topic == Intent.WORRY.name || PersonTalk.unwell(before)) Intent.WORRY else Intent.MORE)
        // The person may have been named by the other side: "Ich würde Captain Tal nehmen."
        if (count >= 3 && asks && why.containsMatchIn(s)) (context.person ?: chat.messages.lastOrNull { it.author != w.playerId && w.hour - it.hour <= HOURS }?.text?.let { t -> w.people.firstOrNull { p -> p.id != w.playerId && p.id !in w.hidden && p.name in t }?.id })?.let { return Reading(Intent.WHY, person = it) }
        val named = Intents.read(w, text, null)
        // "Und Ryloth?" asks for Ryloth what was asked for the world before it.
        if (asks && named.system != null && named.intent == Intent.UNKNOWN && count <= 4 && again.containsMatchIn(s)) FactTalk.find(w, chat, before)?.takeIf { it.system != null && it.system != named.system }?.let { return it.copy(system = named.system) }
        if (asks && named.system != null && count <= 7 && Regex("^ (?:und |aber |also )*(?:was ist|wie sieht es|wie steht es|wie ist es)(?: denn| eigentlich)? (?:mit|bei|in|auf|um) ").containsMatchIn(s)) return named.copy(intent = Intent.FRONT, theme = null, mission = null, fact = Fact.WORLD)
        if (asks && win.containsMatchIn(s) && (named.system ?: context.system) != null && (named.system != null || there.containsMatchIn(s)) && !Regex("\\b(?:du|sie|ihr) (?:das|es)\\b").containsMatchIn(s)) return named.copy(intent = Intent.ADVICE, system = named.system ?: context.system, mission = null, theme = null, fact = Fact.CHANCE)
        if (asks && enough.containsMatchIn(s)) Intents.plain(before).let { b -> when { stores.containsMatchIn(b) -> "stores"; strength.containsMatchIn(b) -> "ready"; money.containsMatchIn(b) -> "ships"; else -> null } }?.let { return Reading(Intent.TALK, theme = it) }
        // "Es ist wichtig" stresses what was said. The request before counts once more.
        if (!asks && weight.containsMatchIn(s)) AscendancyIntentEngine.simple(w, before)?.let { return it }
        return null
    }

    /** What the own forces are worth against what is known to be there. Nobody promises a victory. */
    fun chance(w: WorldState, id: EntityId, own: List<Fleet>): String {
        val place = w.system(id)
        if (!MilitaryRules.isHostileFaction(w, w.player.factionId, place.controllerId) && WarDesk.hostiles(w, w.player.factionId, id).isEmpty()) return "Bei ${place.name} steht uns im Moment niemand gegenüber."
        val fleets = own.filter { it.voyage == null && w.warships(it.id).isNotEmpty() }.map { it.id }.toSet(); if (fleets.isEmpty()) return "Im Moment mit gar nichts: Kein Verband ist frei."
        val troops = w.groundFormations.filter { f -> f.totalElements > 0 && !f.garrison && w.canCommandGround(w.playerId, f) && (f.embarkedFleetId in fleets || fleets.any { w.fleet(it).systemId == f.systemId }) }.map { it.id }.toSet()
        val o = OperationDesk.outlook(w, w.playerId, OperationKind.CONQUEST, id, fleets, troops)
        val sky = o.space?.let { "Im Orbit von ${place.name} stehen die Chancen bei ${it.minWinPct} bis ${it.maxWinPct} Prozent." } ?: "Im Orbit von ${place.name} ist kein Gegner gemeldet."
        val soil = when { troops.isEmpty() -> " Für eine Landung fehlen uns Truppen."; o.ground == null -> " Eine Garnison ist nicht bekannt."; else -> " Am Boden haben wir ${o.ground} Prozent der bekannten Garnison." }
        return sky + soil + (o.risks.firstOrNull { "Garnison" !in it && "überlegen" !in it }?.let { " $it" } ?: "")
    }
}
