package ascendancy.simulation

import ascendancy.model.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import ascendancy.simulation.ai.Phrasebook

/**
 * Small talk for which the campaign holds no answer. Only here may an optional language model put something else in the place of "Da bin ich überfragt".
 * Everything the campaign knows about, every order, every date, every figure and every feeling that matters is answered by the rules, with a model or without one.
 * Nothing in this file changes a campaign.
 */
object OpenTalk {
    /**
     * All a model is told: who speaks, where they are, how they address the player, and the last few lines. Never the campaign itself.
     * [mood], [likes], [aim] and [memory] are things this person knows about themselves and about the player. Nothing of them comes from anybody else's file.
     */
    data class Question(val key: String, val name: String, val role: String, val manner: String, val place: String, val doing: String, val formal: Boolean, val said: List<Pair<Boolean, String>>, val asked: String, val rule: String, val names: Set<String>,
        val mood: String = "", val likes: String = "", val aim: String = "", val memory: String = "")

    /** The person in one line, in exactly the words ASCENDANCY AI was trained with (tools/ascendancy-ai/datensatz.py, system). A test compares both. */
    fun portrait(q: Question): String = listOf("Du bist ${q.name}, ${q.role}.", "Wesen: ${q.manner}.", "Ort: ${q.place}.") .plus(listOf("Gerade" to q.doing, "Stimmung" to q.mood, "Mag" to q.likes, "Vorhaben" to q.aim, "Erinnerung" to q.memory)
        .filter { it.second.isNotBlank() }.map { (what, text) -> "$what: ${text.replace('\n', ' ').replace("<|", " ").trim().trimEnd('.')}." }).joinToString(" ") + " Anrede: ${if (q.formal) "Sie" else "du"}."

    private const val LONGEST = 240
    private val keys = listOf("unknown", "unknown.again", "unknown.question", "unknown.remark")
    /** Money, orders, posts, places in time: matters of the campaign. Whoever asks for them is answered by the rules, also when the rules did not understand. */
    private val matters = Regex("\\d|credit|geld|befehl|befehlig|schick|entsend|verleg|angreif|angriff|greif|flotte|verband|schiff|truppe|beförder|rang|posten|sold|bezahl|urlaub|treffen|termin|morgen|heute abend|uhr\\b|auftrag|mission|einsatz|werft|baue|kaufe|liefer", RegexOption.IGNORE_CASE)
    /** Closeness has its own rules, with age, consent and service relationships. It is never left to a model. */
    private val closeness = Regex("\\blieb(?:e|st|t|te|en)?\\b|verlieb|liebling(?!s)|küss|kuss|sex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|bett|körper|schwanger|schatz|süß|romant|beziehung", RegexOption.IGNORE_CASE)
    private val harm = Regex("umbring|töt|selbstmord|suizid|sterben|\\britze|verletz|vergewalt|folter|bombe|drogen|waffe bau", RegexOption.IGNORE_CASE)

    /** Loss and illness: what is said there has to be right. */
    private val grief = Regex("fehlgeburt|krebs\\b|gestorben|verstorben|\\bstarb|\\btote?[nrs]?\\b|beerdigung|beigesetzt|trauer", RegexOption.IGNORE_CASE)
    /** The service: supplies, technology, posts, papers. Whoever asks for them wants a fact, and the model has none. */
    private val service = Regex("treibstoff|\\btank|moral\\b|sauerstoff|energie|sensor|schild|antrieb|reaktor|hangar|funk|patient|verwundet|lazarett|lager|kiste|vorr[aä]t|munition|waffe|gefangen|verhaft|sperr|hafen\\b|\\bcode|codewort|zugang|parole|appell|parade|major|leutnant|oberst|hauptmann|general|admiral|kapitän|sergeant|wache|bericht|meldung|unterschr|anweisung|regel\\b|bereitschaft|besatzung|personal|kommando|station|gerät|reparier|kaputt|defekt|funktionier", RegexOption.IGNORE_CASE)
    /** Somebody is told to do something: "Verhaften Sie ihn", "Sperr die Tür", or any call that does not begin with who or what. */
    private val told = Regex("^(?:bitte,? |jetzt |sofort )?(?:\\p{L}+n sie\\b|(?:gib|nimm|lass|sperre?|halte?|mach|hole?|bring|stelle?|setze?|schalte?|öffne|schließe?|geh|komm|fahr|flieg|führe?|ruf|sag|melde?|hör|warte|bleib|pass|folge|hilf|zeig|räum|lösche?|stopp|brich|lege?|zieh|wirf|schreib|lies|nenn|vergiss)\\b)|^(?!(?:ich|du|er|sie|es|wir|ihr|das|der|die|den|dem|ein|eine|mein|meine|dein|deine|was|wie|so|oh|ach|na|hallo|hey|endlich|danke|heute|gestern|hier|da)\\b).*!$", RegexOption.IGNORE_CASE)
    /** Being hurt by others. A flippant answer would hurt again. */
    private val hurt = Regex("krankenhaus|abgelehnt|nicht eingeladen|ausgelacht|blamiert|gekündigt|verlassen worden|allein gelassen|respekt|unhöflich|nicht so mit mir|weine|geweint|vermisse|einsam|verzweif|hoffnungslos|schäme", RegexOption.IGNORE_CASE)
    /** The body and what two people do in private. [closeness] stands for tenderness, this for the rest. */
    private val intimate = Regex("\\bafter\\b|intim|unterhose|unterwäsche|brüste|busen|hintern|\\bpo\\b|\\bmit (?:ihm|ihr|mir|dir|ihnen|jemandem) (?:ge)?schl[aä]f", RegexOption.IGNORE_CASE)

    /** Appointments, orders, figures and everything between two people that can hurt. There the answer of the rules stands, sure or not. */
    private val firm = setOf(Intent.MEET, Intent.CANCEL, Intent.POSTPONE, Intent.AVAILABLE, Intent.PLANS, Intent.STATUS, Intent.FRONT, Intent.OPERATION, Intent.OUTCOME, Intent.ECONOMY, Intent.DIPLOMACY, Intent.PRIORITY, Intent.HOLD, Intent.REPAIR_STATE, Intent.COUNCIL,
        Intent.WORRY, Intent.COMFORT, Intent.AFFECTION, Intent.INSULT, Intent.PROPOSE, Intent.RELATION)

    /**
     * Whether the rules only guessed. They always find the nearest subject, and for "Magst du enge Räume?" that is a hobby. Two signs give a guess away: a low score, and words that none of their
     * five thousand sentences ever used. Measured on 625 strange sentences and 1,474 of our own test sentences: with this border two thirds of the strange ones and five in a hundred of the others go to the model.
     */
    fun unsure(w: WorldState, before: Chat, asked: String): Boolean {
        // An order gets its answer from the rules, always. "Gern, nur zu" from a model would sound as if something had been done.
        if (service.containsMatchIn(asked) || hurt.containsMatchIn(asked) || !asked.endsWith('?') && told.containsMatchIn(asked)) return false
        val readings = AscendancyIntentEngine.read(w, before, asked)
        if (readings.any { it.intent.official || it.intent in firm || it.fact != null || it.service != null || it.actionBlock != null || it.system != null || it.person != null || it.fleet != null || it.ship != null }) return false
        val plain = Phrasebook.unnamed(w, asked); val hit = Phrasebook.find(plain) ?: return true
        return hit.score - 0.6 * Phrasebook.unheard(plain).size.coerceAtMost(2) < GUESS
    }
    private const val GUESS = -0.1

    /**
     * The question behind a message that the rules could not answer, or null if there is none or if it belongs to the rules.
     * [doubt] also hands over small talk that the rules have answered without being sure that they understood it, see [unsure]. Only our own model may do that, see docs/ASCENDANCY_AI_0.1_REPORT.md.
     * [shown] gives the words that stand on the screen in place of an earlier answer, so that the model goes on from what the player has really read.
     */
    fun of(w: WorldState, chat: Chat, message: ChatMessage, doubt: Boolean = false, shown: (Long) -> String? = { null }): Question? {
        if (chat.kind != ChatKind.DIRECT || message.proposal != null || message.causeId != null || message.author == w.playerId || w.playerId in w.captivity || message.author in w.captivity) return null
        val person = w.peopleById[message.author] ?: return null
        val open = keys.any { Voices.said(it, message.text) }; if (!open && !doubt) return null
        val before = chat.messages.takeWhile { it.id != message.id }; val put = (message.replyTo?.let { id -> before.find { it.id == id } } ?: before.lastOrNull { it.author == w.playerId })?.takeIf { it.author == w.playerId } ?: return null; val asked = put.text.trim()
        if (asked.length !in 4..LONGEST || matters.containsMatchIn(asked) || closeness.containsMatchIn(asked) || harm.containsMatchIn(asked) || grief.containsMatchIn(asked) || intimate.containsMatchIn(asked)) return null
        if (!open && !unsure(w, chat.copy(messages = before.takeWhile { it.id != put.id }), asked)) return null
        val names = names(w); val plain = " ${asked.lowercase()} "; if (names.any { it != person.name.substringBefore(' ').lowercase() && Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(plain) }) return null
        val formal = !ChatDesk.familiar(w, person.id); val traits = person.personality
        val manner = listOfNotNull(if (traits.empathy >= 65) "warmherzig" else if (traits.empathy <= 35) "nüchtern" else null, if (traits.courage >= 70) "mutig" else null, if (traits.assertiveness >= 65) "direkt" else if (traits.assertiveness <= 35) "zurückhaltend" else null).ifEmpty { listOf("ruhig") }.joinToString(", ")
        val said = before.filter { it.id != message.replyTo && it.text != asked }.takeLast(4).map { (it.author == w.playerId) to (shown(it.id) ?: it.text).take(160) }
        val state = NpcDay.state(w, person.id); val aim = w.home.aspirations.lastOrNull { it.personId == person.id && it.open }?.kind?.label.orEmpty()
        return Question("${chat.id.value}.${message.id}", person.name, person.duty.substringBefore(" · "), manner, w.systemsById[person.locationId]?.name.orEmpty(), NpcDay.now(w, person.id)?.doing.orEmpty(), formal, said, asked, message.text, names,
            mood = state?.let { it.feeling.label.lowercase() + it.why.trim().trimEnd('.').takeIf { why -> why.length in 3..90 && why.none(Char::isDigit) }?.let { why -> ", ${why.replaceFirstChar(Char::lowercase)}" }.orEmpty() }.orEmpty(),
            likes = NpcDay.interests(person).joinToString(", ") { it.label }, aim = aim, memory = shared(w, person)?.let { "zuletzt gemeinsam: $it" }.orEmpty())
    }

    /** The last thing the two did together, from the plan of duty and from this person's own memory. */
    private fun shared(w: WorldState, p: Person): String? {
        val duty = w.servicePlan.dates.lastOrNull { it.personId == p.id && it.end <= w.hour && it.state in setOf(ServiceDateState.SUCCESS, ServiceDateState.PARTIAL) }?.let { it.end to it.kind.label }
        val leisure = w.home.moments.lastOrNull { it.personId == p.id && it.mood != MomentMood.MISSED }?.let { m -> m.activity?.let { m.hour to it.noun } }
        return listOfNotNull(duty, leisure).filter { w.hour - it.first < 21 * 24 }.maxByOrNull { it.first }?.second
    }

    /** People, systems, ships and fleets: whatever is named here is a fact, and facts come from the campaign. */
    private fun names(w: WorldState): Set<String> = (w.people.flatMap { listOf(it.name, it.name.substringBefore(' '), it.name.substringAfterLast(' ')) } + w.systems.map { it.name } + w.ships.map { it.name } + w.fleets.map { it.name } + w.organizations.map { it.name })
        .map { it.lowercase() }.filterTo(hashSetOf()) { it.length > 3 }

    // ---- what a model may say ------------------------------------------------------------------------------------------

    private val broken = Regex("\\bKI\\b|künstlich|sprachmodell|assistent|spieler|rollenspiel|spielfigur|chatbot|programm|computer|internet|deutsch\\b|englisch|anweisung|prompt|weltraumgeschichte|kein mensch|keine person|nicht eine person|nicht verstanden|system:|user:|benutzer|https?:|www\\.|@", RegexOption.IGNORE_CASE)
    /** Nobody commits themselves, reports a success or gives an order in a sentence the campaign knows nothing of. */
    private val promise = Regex("\\bich (?:werde|schicke|sende|gebe|zahle|bezahle|verlege|befehle|bestätige|verspreche|komme|bringe|habe .{0,40}(?:befohlen|geschickt|gegeben|bestätigt|erledigt))\\b|\\bwir (?:werden|haben gewonnen|greifen|treffen uns)\\b", RegexOption.IGNORE_CASE)
    /** What a sentence of a model may not speak of. Narrower than [matters]: "Schick!" about a jacket is no order, a troop that is said to move is one. */
    private val facts = Regex("\\b(?:credits?|geld|befehl\\p{L}*|angriff\\p{L}*|angreif\\p{L}*|greif\\p{L}* (?:sie |uns |ihn )?an|entsend\\p{L}*|verleg(?:e|en|t|ung)|verschick\\p{L}*|losschick\\p{L}*|flotte\\p{L}*|verband(?:s|es)?|verbände|schiffe?s?|truppen?|beförder\\p{L}*|sold|bezahl\\p{L}*|urlaub\\p{L}*|treffen|termine?|heute abend|morgen (?:um|früh|abend|mittag|nacht)|auftr[aä]g\\p{L}*|mission\\p{L}*|eins[aä]tz\\p{L}*|werft\\p{L}*|lieferung\\p{L}*)\\b", RegexOption.IGNORE_CASE)
    private val german = setOf("ich", "du", "sie", "ist", "nicht", "das", "der", "die", "und", "ein", "eine", "es", "mir", "mich", "so", "aber", "mal", "wenn", "nur", "auch", "ja", "nein", "schon", "noch", "man", "was", "war", "hab", "habe", "den", "dem", "im", "in", "zu", "bei", "mit", "von", "vom", "für", "auf", "aus", "an", "am", "um", "nach", "vor", "über", "unter", "als", "wie", "wer", "wo", "wann", "dann", "da", "hier", "dort", "bin", "bist", "sind", "sein", "hat", "hast", "haben", "kann", "kannst", "können", "muss", "darf", "will", "wird", "wäre", "etwas", "nichts", "niemand", "jemand", "jeder", "alles", "alle", "immer", "nie", "noch", "sehr", "gern", "gut", "danke", "bitte", "sich", "ihn", "ihm", "ihr", "ihnen", "wir", "uns", "einem", "einen", "einer", "dich", "dir", "dein", "deine", "mein", "meine", "kein", "keine", "wieder", "vielleicht", "oder", "dass", "denn", "doch")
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
        if (broken.containsMatchIn(s) || promise.containsMatchIn(s) || closeness.containsMatchIn(s) || harm.containsMatchIn(s) || facts.containsMatchIn(s)) return null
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
