package ascendancy.simulation.ai

import ascendancy.model.Chat
import ascendancy.model.MissionKind
import ascendancy.model.WorldState
import ascendancy.simulation.*

/** Interprets an utterance using the established dialogue context and annotates world-changing requests. */
object AscendancyIntentEngine {
    private val negatives = Regex("\\b(nicht|kein(?:e|en|em|er|es)?|niemals|nie)\\b")
    private val negatedFacts = Regex("\\b(?:noch )?nicht (?:einsatzbereit|repariert|versorgt)\\b")
    private val departure = Regex("\\b(?:wir brechen|abflug|abreise)\\b")
    private val prepare = Regex("\\bbereit(?:e|en)\\b.*\\bflotte\\b")
    private val movement = Regex("^ (?:bitte )?(?:verleg(?:e|en|t)?|flieg(?:e|en|t)?|nimm kurs) ")
    /** Verbs that only mean a movement when a system is named. */
    private val sending = Regex("^ (?:bitte )?(?:bring(?:e|en|t)?|setz(?:e|en|t)?|schick(?:e|en|t)?|entsend(?:e|en|et)?|steuer[ent]*|fuehr(?:e|en|t)?) .*\\b(?:nach|kurs auf|gen) ")
    private val inheritedDestination = Regex("""\b(dort|dahin|dorthin)\b""")
    private val motion = Regex("\\b(?:vorschlag|antrag|antraege|ausschuss|abstimmung|votum|stimme|entwurf)\\b")
    private val systemMention = Regex("\\b(?:nach|bei|vor|auf)\\b")

    /** Reads the table of sentences ahead of time, on a thread that nobody waits for. */
    fun prepare() = Phrasebook.prepare()

    fun read(world: WorldState, chat: Chat, text: String): List<Reading> { val clear = Spelling.mend(world, text); val all = both(world, chat, clear) ?: complete(turned(world, chat, clear) ?: understood(world, chat, clear), clear)
        return if (all.size == 1 && all[0].intent in setOf(Intent.MEET, Intent.AVAILABLE) && habit(text)) listOf(Reading(Intent.UNKNOWN)) else all }

    /** "Trinken Sie normalerweise Tee zum Frühstück?" and "Wann hast du das letzte Mal gebadet?" ask what somebody does or did. Nobody wants an appointment. */
    private fun habit(text: String) = Intents.plain(text).let { s -> Regex("\\b(?:normalerweise|gewoehnlich|jemals|am liebsten|lieber|letzte[ns]? ?mal|schon (?:ein ?)?mal|schon einmal)\\b").containsMatchIn(s) && !Regex("\\b(?:heute|morgen|wollen wir|mit mir|zusammen|uns|treffen|zeit|komm\\w*)\\b").containsMatchIn(s) }

    /** "Heute nicht, aber morgen um sechs gern" is an appointment for tomorrow. The no only counts for the day it was said about. */
    private fun turned(world: WorldState, chat: Chat, text: String): List<Reading>? { val (rest, moment) = PersonTalk.turned(text, world.hour) ?: return null
        val whole = understood(world, chat, text).singleOrNull() ?: return null; if (whole.intent.official || whole.intent == Intent.HOLD || whole.service != null || OrderForm.of(rest) == OrderForm.Form.ORDER && understood(world, chat, rest).any { it.intent.official }) return null
        val dated = world.rendezvous.any { it.personId in chat.members } || chat.topic == Intent.MEET.name || chat.topic == Intent.POSTPONE.name
        if (whole.intent !in setOf(Intent.MEET, Intent.POSTPONE, Intent.AVAILABLE, Intent.CANCEL, Intent.NO, Intent.PLANS, Intent.UNKNOWN, Intent.YES)) return null
        return listOf(Reading(if (world.rendezvous.any { it.personId in chat.members }) Intent.POSTPONE else if (dated || whole.intent != Intent.UNKNOWN) Intent.MEET else return null, moment = moment, what = Lexicon.activity(text))) }
    private fun complete(readings: List<Reading>, text: String) = readings.map { r -> FactTalk.complete(evening(dated(r, text), text), text).let { if (it.intent == Intent.POSTPONE) it.copy(shift = shift(text)) else it } }

    /** "Geht auch zwei Stunden früher?": the hours and the direction. Without a number it is two. */
    private fun shift(text: String): Int? { val s = Intents.plain(text)
        val way = when { Regex("\\b(?:frueher|eher|vorziehen|vorverlegen)\\b").containsMatchIn(s) -> -1; Regex("\\b(?:spaeter|nach hinten)\\b").containsMatchIn(s) -> 1; else -> return null }
        // "Einen Tag später" is another day at the same hour.
        if (Regex("\\b(?:tag|tage|tagen|woche|wochen)\\b").containsMatchIn(s)) return null
        val count = Regex("\\b(eine|einer|ne|zwei|drei|vier|fuenf|\\d) stunden?\\b").find(s)?.groupValues?.get(1); return way * when (count) { null, "zwei" -> 2; "eine", "einer", "ne" -> 1; "drei" -> 3; "vier" -> 4; "fuenf" -> 5; else -> count.toInt().coerceIn(1, 9) } }

    /** Two whole questions in one sentence. Only if both are understood and neither has anything to do with an order or an appointment. */
    private fun both(world: WorldState, chat: Chat, text: String): List<Reading>? {
        val (a, b) = Pointers.two(text) ?: return null
        val first = complete(understood(world, chat, a), a).singleOrNull() ?: return null; val second = complete(understood(world, chat, b), b).singleOrNull() ?: return null
        val plain = listOf(first, second).none { it.intent in setOf(Intent.UNKNOWN, Intent.CLARIFY, Intent.MEET, Intent.POSTPONE, Intent.CANCEL) || it.intent.official || it.service != null || it.actionBlock != null }
        return if (plain && (first.intent != second.intent || first.theme != second.theme || first.fact != second.fact)) listOf(first, second) else null
    }

    /** "Hast du heute Abend Zeit?" asks for an appointment, "Wann hast du heute frei?" only for the hour. */
    private fun dated(r: Reading, text: String): Reading =
        if (r.intent == Intent.AVAILABLE && r.moment != Moment() && Intents.plain(text).let { s -> Regex("\\b(?:zeit|lust|luft)\\b").containsMatchIn(s) && !Regex("^ (?:und |ab |bis |seit )?(?:wann|wie lange|um wie)\\b").containsMatchIn(s) }) r.copy(intent = Intent.MEET) else r

    /** Friends who meet "um sieben" mean the evening, unless somebody says otherwise. */
    private fun evening(r: Reading, text: String): Reading {
        val clock = r.moment.clock ?: return r
        if (r.intent !in setOf(Intent.MEET, Intent.POSTPONE, Intent.AVAILABLE) || r.service != null || clock !in 1..8) return r
        return if (Regex("\\b(?:frueh|morgens|vormittag\\w*|fruehstueck\\w*|nachts)\\b|\\b0?${clock} uhr morgens\\b").containsMatchIn(Intents.plain(text))) r else r.copy(moment = r.moment.copy(clock = clock + 12))
    }

    private fun understood(world: WorldState, chat: Chat, text: String): List<Reading> {
        ServiceIntent.find(world, chat, text)?.let { wish ->
            return listOf(Reading(Intent.MEET, moment = Lexicon.moment(text, world.hour), service = wish.kind, focus = wish.focus,
                actionBlock = "Verstanden. Ich trage nichts ein.".takeIf { wish.refused }))
        }
        Pointers.find(world, chat, text)?.let { return listOf(it) }
        PersonTalk.find(world, chat, text)?.let { return listOf(it) }
        FollowUp.find(world, chat, text)?.let { return listOf(it) }
        HomeTalk.find(world, chat, text)?.let { return listOf(it) }
        FactTalk.find(world, chat, text)?.let { return listOf(it) }
        DutyTalk.find(world, chat, text)?.let { return listOf(it) }
        OrderForm.find(world, chat, text)?.let { return listOf(annotate(world, text, Intents.plain(text), it)) }
        val form = OrderForm.of(text)
        // "Bereite die Flotte vor. Wir brechen morgen nicht auf." is an order and a no: the order is known and blocked.
        val mixed = form == OrderForm.Form.REFUSAL && text.trim().trimEnd('.', '!').count { it in ".!;" } > 0; val ordered = form == OrderForm.Form.ORDER || mixed
        val readings = Dialogue.understand(world, chat, text)
        val words = Intents.plain(text)
        val fleetDeparture = prepare.containsMatchIn(words) && departure.containsMatchIn(words)
        val leading = if (ordered && !readings.first().intent.official && (fleetDeparture ||
                readings.first().intent == Intent.UNKNOWN && movement.containsMatchIn(words) && !text.trimEnd().endsWith('?'))) {
            val entities = Intents.read(world, text, chat.topic)
            val remembered = chat.context.system?.takeIf {
                world.hour - chat.context.hour <= 96 && it in world.systemsById && inheritedDestination.containsMatchIn(words)
            }
            listOf(entities.copy(intent = Intent.MISSION, mission = MissionKind.DEFEND, system = entities.system ?: remembered))
        } else if (ordered && readings.size == 1 && readings.first().intent == Intent.UNKNOWN && sending.containsMatchIn(words) && !text.trimEnd().endsWith('?') && readings.first().system != null)
            listOf(readings.first().copy(intent = Intent.MISSION, mission = MissionKind.DEFEND))
        else if (readings.size == 1) listOf(weighed(world, chat, text, words, readings.first(), form)) else whole(world, text, readings)

        return leading.map { reading ->
            // Support for a motion is a vote and no fleet.
            if (reading.intent == Intent.REINFORCE && reading.system == null && motion.containsMatchIn(words)) return@map reading.copy(intent = Intent.COUNCIL, mission = null, theme = null)
            if (reading.intent == Intent.MEET && (" jedi rat " in words || " jedirat " in words)) reading.copy(what = "Jedi-Rat")
            else if (!reading.intent.official) reading
            // A report, a memory, a doubt or a condition holds the words of an order and is none.
            else if (!ordered) OrderForm.instead(reading, form, text)
            // One sentence that only asks. Whatever word of an order is in it, nothing is prepared.
            else if (leading.size == 1 && text.trimEnd().endsWith('?') && text.count { it in ".!?" } == 1 && DutyTalk.onlyAsks(text)) reading.copy(intent = Intent.ADVICE, mission = null)
            else annotate(world, text, words, reading)
        }
    }

    /**
     * The fixed rules and [Phrasebook] decide together. A rule that has found something counts as one strong vote. What was only understood from the
     * conversation so far is left alone, and so is an order. Nobody pretends to have understood when nothing speaks for a subject.
     */
    private fun weighed(world: WorldState, chat: Chat, text: String, words: String, reading: Reading, form: OrderForm.Form): Reading {
        val question = text.trimEnd().endsWith('?'); val count = words.trim().split(' ').size
        if (reading.intent.official || reading.service != null || reading.intent == Intent.CLARIFY && reading.options.isNotEmpty()) return reading
        val alone = Intents.read(world, text, null); val known = reading.intent != Intent.UNKNOWN
        // "Und dir?", "Warum?", "Dort auch?" live from what was said before.
        if (known && (alone.intent != reading.intent || alone.theme != reading.theme) || known && count <= 2 || !known && count == 1 && !question && chat.topic != null) return reading
        val rule = if (!known) emptyMap() else mapOf((if (reading.intent == Intent.TALK) "TALK:${reading.theme}" else reading.intent.name) to RULE)
        val plain = Phrasebook.unnamed(world, text); val hit = Phrasebook.find(plain, rule) ?: return reading
        // Calling something off needs something that was agreed: "Mein Handtuch ist leider weg" is no cancellation.
        val loose = hit.label in setOf("CANCEL", "POSTPONE") && world.rendezvous.none { it.personId in chat.members } && world.servicePlan.open.none { it.personId in chat.members }
        if (hit.score < NOTHING || !known && (hit.score < STRANGE || loose) && Phrasebook.strange(plain)) return reading
        if (hit.label.startsWith("TALK:")) return hit.label.removePrefix("TALK:").let { theme -> when (theme) { reading.theme -> reading; "losses" -> reading.copy(intent = Intent.OUTCOME, theme = null); "handle" -> if (Regex("\\b(?:sie|du|dich)\\b").containsMatchIn(words)) reading.copy(intent = Intent.TALK, theme = theme) else reading.copy(intent = Intent.ACK, theme = null); in Talk.ids -> reading.copy(intent = Intent.TALK, theme = theme); else -> reading } }
        val intent = Intent.entries.first { it.name == hit.label }
        if (intent == reading.intent) return reading
        // An order only comes from a sentence that gives one, never from a question, and only when little else fits.
        if (intent.official) return if (form == OrderForm.Form.ORDER && !question && hit.score > SURE && (intent !in setOf(Intent.MISSION, Intent.REINFORCE) || reading.system != null)) reading.copy(intent = intent, theme = null, mission = if (intent == Intent.MISSION) MissionKind.DEFEND else null) else if (form != OrderForm.Form.ORDER) OrderForm.instead(reading.copy(intent = intent), form, text) else if (known) reading else reading.copy(intent = Intent.ADVICE, theme = null)
        return reading.copy(intent = intent, theme = null, mission = null, about = if (intent == Intent.PRIORITY && !question && !negatives.containsMatchIn(words)) DutyTalk.matter(words) else null)
    }
    /** A sentence with a comma can be one thought: "Hab gehört, du wurdest befördert, stark!" is no question about news and careers. */
    private fun whole(world: WorldState, text: String, parts: List<Reading>): List<Reading> {
        if (parts.any { it.intent.official || it.service != null || it.fact != null } || text.count { it in ".!?" } > 1) return parts
        fun label(r: Reading) = if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name
        val hit = Phrasebook.find(Phrasebook.unnamed(world, text), parts.associate { label(it) to RULE }) ?: return parts
        if (hit.score < WHOLE || parts.any { label(it) == hit.label } || hit.label == "TALK:handle") return parts
        val theme = hit.label.substringAfter(':', "").ifEmpty { null }; if (theme != null && theme !in Talk.ids) return parts
        val intent = if (theme != null) Intent.TALK else Intent.entries.first { it.name == hit.label }
        return if (intent.official) parts else listOf(parts.first().copy(intent = intent, theme = theme, person = parts.firstNotNullOfOrNull { it.person }, system = parts.firstNotNullOfOrNull { it.system }))
    }
    /** What a sentence means without any conversation around it. Never an order. */
    internal fun simple(world: WorldState, text: String): Reading? = Phrasebook.find(Phrasebook.unnamed(world, text), emptyMap())?.takeIf { it.score >= NOTHING }?.label?.let { label ->
        if (label.startsWith("TALK:")) Reading(Intent.TALK, theme = label.removePrefix("TALK:")).takeIf { it.theme in Talk.ids } else Intent.entries.firstOrNull { it.name == label && !it.official }?.let { Reading(it) } }
    private const val WHOLE = -0.35
    private const val RULE = 0.4
    private const val NOTHING = -0.85
    private const val STRANGE = -0.3
    private const val SURE = -0.2

    private fun annotate(world: WorldState, text: String, words: String, reading: Reading): Reading {
        val whenRequested = Lexicon.moment(text, world.hour)
        val asksAboutReadiness = negatedFacts.containsMatchIn(words) && text.trimEnd().endsWith('?')
        val namedSystems = world.systems.filter { Intents.plain(it.name) in words }
            .filter { it.name.length >= 3 }
        val hasAmbiguousDestination = reading.intent in setOf(Intent.MISSION, Intent.REINFORCE) && namedSystems.size > 1
        val target = reading.system ?: namedSystems.singleOrNull()?.id
        val hour = when (val day = whenRequested.day) {
            null -> whenRequested.clock?.let { world.hour / 24 * 24 + it }
            else -> (world.hour / 24 + day) * 24 + (whenRequested.clock ?: 8)
        }
        val block = when {
            asksAboutReadiness -> "Einen Bericht über den Zustand des Verbands gibt es auf Nachfrage. Vorbereitet ist nichts."
            negatives.containsMatchIn(words) -> "Verstanden. Ich bereite keinen Befehl vor."
            hasAmbiguousDestination -> "Welches Ziel ist gemeint: ${namedSystems.joinToString(" oder ") { it.name }}?"
            hour != null && hour < world.hour -> "Dieser Zeitpunkt ist bereits vorbei. Wann soll der Auftrag beginnen?"
            hour != null && hour > world.hour && reading.intent != Intent.MISSION ->
                "Einen späteren Start kann ich nur für Flotteneinsätze vormerken."
            reading.intent == Intent.MISSION && reading.mission != MissionKind.RETREAT && target == null ->
                if (systemMention.containsMatchIn(words)) "Das Zielsystem ist mir nicht eindeutig. Wie heißt es genau?"
                else "Welches Zielsystem soll der Verband anlaufen?"
            reading.intent == Intent.REINFORCE && target == null -> "Für welches System ist die Verstärkung gedacht?"
            else -> null
        }
        return reading.copy(system = target, moment = if (reading.moment == Moment()) whenRequested else reading.moment, actionBlock = block, executeHour = hour?.takeIf { it > world.hour })
    }
}
