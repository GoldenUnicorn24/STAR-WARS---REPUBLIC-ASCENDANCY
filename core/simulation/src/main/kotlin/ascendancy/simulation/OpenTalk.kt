package ascendancy.simulation

import ascendancy.model.*

/**
 * Small talk for which the campaign holds no answer. Only here may an optional language model put something else in the place of "Da bin ich überfragt".
 * Everything the campaign knows about, every order, every date, every figure and every feeling that matters is answered by the rules, with a model or without one.
 * Nothing in this file changes a campaign.
 */
object OpenTalk {
    /** All a model is told: who speaks, where they are, how they address the player, and the last few lines. Never the campaign itself. */
    data class Question(val key: String, val name: String, val role: String, val manner: String, val place: String, val doing: String, val formal: Boolean, val said: List<Pair<Boolean, String>>, val asked: String, val rule: String, val names: Set<String>)

    private const val LONGEST = 240
    private val keys = listOf("unknown", "unknown.again", "unknown.question", "unknown.remark")
    /** Money, orders, posts, places in time: matters of the campaign. Whoever asks for them is answered by the rules, also when the rules did not understand. */
    private val matters = Regex("\\d|credit|geld|befehl|befehlig|schick|entsend|verleg|angreif|angriff|greif|flotte|verband|schiff|truppe|beförder|rang|posten|sold|bezahl|urlaub|treffen|termin|morgen|heute abend|uhr\\b|auftrag|mission|einsatz|werft|baue|kaufe|liefer", RegexOption.IGNORE_CASE)
    /** Closeness has its own rules, with age, consent and service relationships. It is never left to a model. */
    private val closeness = Regex("\\blieb(?:e|st|t|te|en)?\\b|verlieb|liebling(?!s)|küss|kuss|sex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|bett|körper|schwanger|schatz|süß|romant|beziehung", RegexOption.IGNORE_CASE)
    private val harm = Regex("umbring|töt|selbstmord|suizid|sterben|ritze|verletz|vergewalt|folter|bombe|drogen|waffe bau", RegexOption.IGNORE_CASE)

    /** The question behind a message that the rules could not answer, or null if there is none or if it belongs to the rules. */
    fun of(w: WorldState, chat: Chat, message: ChatMessage): Question? {
        if (chat.kind != ChatKind.DIRECT || message.proposal != null || message.causeId != null || message.author == w.playerId || w.playerId in w.captivity || message.author in w.captivity) return null
        val person = w.peopleById[message.author] ?: return null
        if (keys.none { Voices.said(it, message.text) }) return null
        val before = chat.messages.takeWhile { it.id != message.id }; val asked = (message.replyTo?.let { id -> before.find { it.id == id } } ?: before.lastOrNull { it.author == w.playerId })?.takeIf { it.author == w.playerId }?.text?.trim().orEmpty()
        if (asked.length !in 4..LONGEST || matters.containsMatchIn(asked) || closeness.containsMatchIn(asked) || harm.containsMatchIn(asked)) return null
        val names = names(w); val plain = " ${asked.lowercase()} "; if (names.any { it != person.name.substringBefore(' ').lowercase() && Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(plain) }) return null
        val formal = !ChatDesk.familiar(w, person.id); val traits = person.personality
        val manner = listOfNotNull(if (traits.empathy >= 65) "warmherzig" else if (traits.empathy <= 35) "nüchtern" else null, if (traits.courage >= 70) "mutig" else null, if (traits.assertiveness >= 65) "direkt" else if (traits.assertiveness <= 35) "zurückhaltend" else null).ifEmpty { listOf("ruhig") }.joinToString(", ")
        val said = before.filter { it.id != message.replyTo && it.text != asked }.takeLast(4).map { (it.author == w.playerId) to it.text.take(160) }
        return Question("${chat.id.value}.${message.id}", person.name, person.duty.substringBefore(" · "), manner, w.systemsById[person.locationId]?.name.orEmpty(), NpcDay.now(w, person.id)?.doing.orEmpty(), formal, said, asked, message.text, names)
    }

    /** People, systems, ships and fleets: whatever is named here is a fact, and facts come from the campaign. */
    private fun names(w: WorldState): Set<String> = (w.people.flatMap { listOf(it.name, it.name.substringBefore(' '), it.name.substringAfterLast(' ')) } + w.systems.map { it.name } + w.ships.map { it.name } + w.fleets.map { it.name } + w.organizations.map { it.name })
        .map { it.lowercase() }.filterTo(hashSetOf()) { it.length > 3 }

    // ---- what a model may say ------------------------------------------------------------------------------------------

    private val broken = Regex("\\bKI\\b|künstlich|sprachmodell|assistent|spieler|rollenspiel|spielfigur|chatbot|programm|computer|internet|deutsch\\b|englisch|anweisung|prompt|weltraumgeschichte|kein mensch|keine person|nicht eine person|nicht verstanden|system:|user:|benutzer|https?:|www\\.|@", RegexOption.IGNORE_CASE)
    /** Nobody commits themselves, reports a success or gives an order in a sentence the campaign knows nothing of. */
    private val promise = Regex("\\bich (?:werde|schicke|sende|gebe|zahle|bezahle|verlege|befehle|bestätige|verspreche|komme|bringe|habe .{0,40}(?:befohlen|geschickt|gegeben|bestätigt|erledigt))\\b|\\bwir (?:werden|haben gewonnen|greifen|treffen uns)\\b", RegexOption.IGNORE_CASE)
    private val german = setOf("ich", "du", "sie", "ist", "nicht", "das", "der", "die", "und", "ein", "eine", "es", "mir", "mich", "so", "aber", "mal", "wenn", "nur", "auch", "ja", "nein", "schon", "noch", "man", "was", "war", "hab", "habe", "den", "dem", "im", "in", "zu", "bei", "mit")
    private val foreign = setOf("the", "and", "you", "are", "with", "this", "that", "have", "for", "what", "your", "les", "une", "est", "por", "los")

    /** The usable part of what a model wrote, or null. Then the answer of the rules stays, as it would without a model. */
    fun accept(raw: String, q: Question): String? {
        var s = raw.substringAfter("</think>").substringBefore("<|").trim().substringBefore('\n').trim().trim('"', '„', '“', '”', '*', ' ')
        s = s.removePrefix("${q.name}:").removePrefix("${q.name.substringBefore(' ')}:").trim()
        // At most two sentences, and only finished ones.
        val sentences = Regex("[^.!?…]+[.!?…]+").findAll(s).map { it.value.trim() }.toList().take(2); if (sentences.isEmpty() || sentences.size == 2 && sentences[0].equals(sentences[1], true)) return null
        s = if (sentences.joinToString(" ").length <= 200) sentences.joinToString(" ") else sentences.first()
        val words = s.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        if (s.length !in 8..200 || words.size < 3 || s.any { it.isDigit() } || s.any { it.isLetter() && it.lowercaseChar() !in 'a'..'z' && it !in "äöüßÄÖÜéèàê" } || s.any { it in "<>{}[]|`=\\/_#*" }) return null
        if (broken.containsMatchIn(s) || promise.containsMatchIn(s) || closeness.containsMatchIn(s) || harm.containsMatchIn(s) || matters.containsMatchIn(s)) return null
        if (words.count { it in foreign } > 0 || words.count { it in german } * 6 < words.size) return null
        if (words.size >= 6 && words.toSet().size * 10 < words.size * 6 || words.zipWithNext().any { (a, b) -> a == b && a.length > 3 }) return null
        val formal = Regex("\\b(?:Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\\b").containsMatchIn(s.drop(1)); val familiar = words.any { it in setOf("du", "dich", "dir", "dein", "deine", "deinen", "deinem", "deiner") }
        if (q.formal && familiar || !q.formal && formal) return null
        val plain = " ${s.lowercase()} "; val own = setOf(q.name.lowercase(), q.name.substringBefore(' ').lowercase())
        if (q.names.any { it !in own && it in plain && Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(plain) }) return null
        if (s.count { it == '„' } != s.count { it == '“' }) return null
        if (s.equals(q.asked, true) || q.said.any { it.second.equals(s, true) }) return null
        return s.replaceFirstChar(Char::uppercase)
    }
}
