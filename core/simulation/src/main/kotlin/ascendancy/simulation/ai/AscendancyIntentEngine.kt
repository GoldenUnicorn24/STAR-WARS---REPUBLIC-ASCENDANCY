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
    private val inheritedDestination = Regex("""\b(dort|dahin|dorthin)\b""")
    private val systemMention = Regex("\\b(?:nach|bei|vor|auf)\\b")

    fun read(world: WorldState, chat: Chat, text: String): List<Reading> {
        ServiceIntent.find(world, chat, text)?.let { wish ->
            return listOf(Reading(Intent.MEET, moment = Lexicon.moment(text, world.hour), service = wish.kind, focus = wish.focus,
                actionBlock = "Verstanden. Ich trage nichts ein.".takeIf { wish.refused }))
        }
        DutyTalk.find(world, chat, text)?.let { return listOf(it) }
        val readings = Dialogue.understand(world, chat, text)
        val words = Intents.plain(text)
        val fleetDeparture = prepare.containsMatchIn(words) && departure.containsMatchIn(words)
        val leading = if (!readings.first().intent.official && (fleetDeparture ||
                readings.first().intent == Intent.UNKNOWN && movement.containsMatchIn(words) && !text.trimEnd().endsWith('?'))) {
            val entities = Intents.read(world, text, chat.topic)
            val remembered = chat.context.system?.takeIf {
                world.hour - chat.context.hour <= 96 && it in world.systemsById && inheritedDestination.containsMatchIn(words)
            }
            listOf(entities.copy(intent = Intent.MISSION, mission = MissionKind.DEFEND, system = entities.system ?: remembered))
        } else readings

        return leading.map { reading ->
            if (reading.intent == Intent.MEET && (" jedi rat " in words || " jedirat " in words)) reading.copy(what = "Jedi-Rat")
            else if (!reading.intent.official) reading
            else annotate(world, text, words, reading)
        }
    }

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
        return reading.copy(system = target, actionBlock = block, executeHour = hour?.takeIf { it > world.hour })
    }
}
