package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Words that point at somebody without a name: "Was meinte er?", "Ich meine den anderen Commander", "Wo ist der Captain?".
 * One person fits: they are meant. Several fit: the other side asks which one. Nobody fits: it is said. Nothing is guessed.
 */
internal object Pointers {
    private const val HOURS = 96L
    private const val TITLES = "commander|captain|kommandant(?:in)?|kommandeur(?:in)?|offizier(?:in)?|general(?:in)?|admiral(?:in)?|senator(?:in)?|padawan|jedi"
    private val meant = Regex("^ (?:und |aber |ja |ach )*was (?:meinte|meint|hat|wollte)(?: denn)? (?:er|sie)(?: denn| eigentlich)?(?: damit| dazu)?(?: gemeint| gesagt| sagen)? $")
    private val other = Regex("^ (?:nein |ach |doch |und |ich |meine |meinte |eher |sondern |lieber |nicht (?:der|die|den|dem) )*(?:der|die|den|dem) ander(?:e|en|er)(?: ($TITLES))? $")
    private val titled = Regex("^ (?:und |sag mal |sagen sie )*(was macht|wo ist|wo steckt|wie geht es|was haeltst du von|was halten sie von|kennst du|kennen sie) (?:der|die|den|dem) ($TITLES)(?: gerade| jetzt)? $")
    private val hearsay = Regex(" (?:hat gesagt|hat erzaehlt|sagt|sagte|meint|meinte|behauptet|glaubt) (?:dass )?wir (?:\\w+ ){0,3}(?:verlieren|verloren|gewinnen|siegen|unterliegen)\\b")
    private val about = setOf(Intent.WHERE, Intent.OPINION, Intent.WHO)

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        val s = Intents.plain(text); val context = if (w.hour - chat.context.hour <= HOURS) chat.context else ChatContext()
        if (meant.containsMatchIn(s)) return Reading(Intent.OPINION, person = speaker(w, chat) ?: context.person, fact = Fact.MEANT)
        other.find(s)?.let { found ->
            // Of the two that were offered, and one was taken.
            val before = context.person ?: return null; val topic = Intent.entries.find { it.name == chat.topic }?.takeIf { it in about } ?: Intent.OPINION
            val title = found.groupValues[1].ifEmpty { null } ?: titleOf(w, before)
            return choose(w, chat, title, topic, setOf(before)) ?: Reading(Intent.NO, person = before, actionBlock = "Da fällt mir sonst niemand ein. Mit einem Namen kann ich mehr anfangen.")
        }
        titled.find(s)?.let { found ->
            val topic = when (found.groupValues[1]) { "was haeltst du von", "was halten sie von" -> Intent.OPINION; "kennst du", "kennen sie" -> Intent.WHO; else -> Intent.WHERE }
            return choose(w, chat, found.groupValues[2], topic, emptySet())
        }
        // What somebody else has said about the war is measured against the war.
        if (!text.trimEnd().endsWith('?') && hearsay.containsMatchIn(s)) Intents.read(w, text, null).person?.let { return Reading(Intent.FRONT, person = it) }
        return null
    }

    private fun choose(w: WorldState, chat: Chat, title: String?, topic: Intent, without: Set<EntityId>): Reading? {
        val circle = (ChatDesk.staff(w) + StaffDesk.officers(w) + ChatDesk.supervisors(w)).map { it.id }.toSet() + w.chats.filter { it.kind == ChatKind.DIRECT }.flatMap { it.members }
        val fits = w.people.filter { it.id != w.playerId && it.id !in chat.members && it.id !in without && it.id !in w.hidden && it.id !in w.unmet && (title == null || bears(w, it, title)) }
        // Whoever the player works or writes with comes first.
        val near = fits.filter { it.id in circle }.ifEmpty { if (title == null) emptyList() else fits }
        return when (near.size) { 0 -> null; 1 -> Reading(topic, person = near.first().id); in 2..4 -> Reading(Intent.CLARIFY, options = near.map { it.id }, about = topic)
            else -> Reading(Intent.NO, actionBlock = "Davon kenne ich einige. Wie ist der Name?") }
    }

    private fun stem(title: String) = when { title.startsWith("command") || title.startsWith("kommand") -> listOf("commander", "kommandant", "kommandeur"); title.startsWith("offizier") -> listOf("offizier"); else -> listOf(title.removeSuffix("in")) }
    private fun bears(w: WorldState, p: Person, title: String): Boolean { val s = Intents.plain("${w.membershipsByPerson[p.id].orEmpty().mapNotNull { w.ranksById[it.rankId]?.name }.joinToString(" ")} ${p.duty} ${p.name}"); return stem(title).any { it in s } }
    private fun titleOf(w: WorldState, id: EntityId): String? = w.peopleById[id]?.let { p -> listOf("commander", "captain", "general", "admiral", "senator", "padawan").firstOrNull { bears(w, p, it) } }

    /** In a group "er" is whoever wrote last. */
    private fun speaker(w: WorldState, chat: Chat): EntityId? = if (chat.kind == ChatKind.DIRECT) null else chat.messages.lastOrNull { it.author != w.playerId && w.hour - it.hour <= HOURS && w.peopleById[it.author] != null }?.author

    /** Nobody knows what is in another head. What was written can be repeated, everything else has to be asked. */
    fun answer(w: WorldState, chat: Chat, p: Person, r: Reading): String? {
        val who = r.person?.let { w.peopleById[it] } ?: return null; val near = ChatDesk.familiar(w, p.id); val she = who.pronouns.startsWith("sie"); val him = if (she) "sie" else "ihn"; val he = if (she) "sie" else "er"
        if (who.id == p.id) return "Genau das, was ich geschrieben habe. Was ist unklar?"
        val said = chat.messages.lastOrNull { it.author == who.id && w.hour - it.hour <= HOURS }?.text
        if (said != null) return "Geschrieben hat $he: „${said.take(120)}${if (said.length > 120) "…" else ""}“ Mehr lese ich da nicht hinein. ${if (near) "Frag" else "Fragen Sie"} $him am besten selbst."
        return listOf("Das müsste ${who.name} selbst erklären. Ich war nicht dabei und will nichts hineindeuten.", "Was genau gemeint war, weiß ich nicht. ${if (near) "Frag" else "Fragen Sie"} ${who.name} am besten direkt.",
            "Dazu müsste ich raten, und das hilft ${if (near) "dir" else "Ihnen"} nicht. ${who.name} kann es ${if (near) "dir" else "Ihnen"} sagen.")[((w.hour / 24 + p.id.value.hashCode()) and 0x7fffffff).toInt() % 3]
    }

    private const val ASKING = "wie|was|wo|wann|wer|wen|wem|warum|wieso|welche|welcher|welches|wohin"
    private val pair = Regex("(?i)^\\s*((?:$ASKING|ist|sind|bist|hat|haben|hast|gibt|geht)\\b[^.?!;]*?),? und ((?:$ASKING)\\b[^.?!;]*)\\?\\s*$")

    /** "Wie ist die Lage, und wann ist die Reparatur fertig?" are two questions and get two answers. */
    fun two(text: String): Pair<String, String>? = pair.find(text)?.let { m -> val a = m.groupValues[1].trim(); val b = m.groupValues[2].trim(); if (a.split(' ').size < 3 || b.split(' ').size < 3) null else "$a?" to "$b?" }
}
