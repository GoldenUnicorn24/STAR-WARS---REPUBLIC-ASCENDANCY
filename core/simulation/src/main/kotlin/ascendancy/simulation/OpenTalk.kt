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
     * All a model is told: who speaks, the fixed small life of this person ([NpcLife]), where they are, how they stand to the player, and the last few lines. Never the campaign itself.
     * Every word of it is something this person knows about themselves or about the player. Nothing comes from anybody else's file.
     * [must] is what a right answer has to contain when the player asks for one of these facts. If no draft contains it, the rules answer.
     */
    data class Question(val key: String, val name: String, val role: String, val manner: String, val place: String, val doing: String, val formal: Boolean, val said: List<Pair<Boolean, String>>, val asked: String, val rule: String, val names: Set<String>,
        val mood: String = "", val likes: String = "", val aim: String = "", val memory: String = "", val age: Int = 0, val home: String = "", val life: Map<NpcLife.Field, String> = emptyMap(), val time: String = "", val other: String = "", val must: String = "")

    /** The person in one line, in exactly the words ASCENDANCY AI was trained with (tools/ascendancy-ai/datensatz.py, system). A test compares both. */
    fun portrait(q: Question): String { fun life(f: NpcLife.Field) = q.life[f].orEmpty()
        return "Du bist ${q.name}, ${if (q.age > 0) "${q.age} Jahre alt, " else ""}${q.role}. " + listOf("Ort" to q.place, "Heimat" to q.home, "Familie" to life(NpcLife.Field.FAMILY), "Werdegang" to life(NpcLife.Field.PATH), "Wesen" to q.manner, "Mag" to q.likes, "Lieblingsessen" to life(NpcLife.Field.DISH),
            "Mag nicht" to life(NpcLife.Field.DISLIKE), "Fürchtet" to life(NpcLife.Field.FEAR), "Wunsch" to life(NpcLife.Field.WISH), "Eigenheit" to life(NpcLife.Field.HABIT), "Vorhaben" to q.aim, "Gerade" to q.doing, "Stimmung" to q.mood, "Tageszeit" to q.time, "Gegenüber" to q.other, "Erinnerung" to q.memory)
            .filter { it.second.isNotBlank() }.joinToString(" ") { (what, text) -> "$what: ${text.replace('\n', ' ').replace("<|", " ").trim().trimEnd('.')}." } + " Anrede: ${if (q.formal) "Sie" else "du"}." }

    private const val LONGEST = 240
    private val keys = listOf("unknown", "unknown.again", "unknown.question", "unknown.remark")
    /** Money, orders, posts, places in time: matters of the campaign. Whoever asks for them is answered by the rules, also when the rules did not understand. */
    private val matters = Regex("\\d|credit|geld|befehl|befehlig|schick|entsend|verleg|angreif|angriff|greif|flotte|verband|schiff|truppe|beförder|rang|posten|sold|bezahl|urlaub|treffen|termin|morgen|heute abend|uhr\\b|auftrag|mission|einsatz|werft|baue|kaufe|liefer", RegexOption.IGNORE_CASE)
    /** The same for our own model, which reads whole sentences: only what would sound like a report from the campaign. "Guten Morgen" and "Was kostet so ein Mantel?" are small talk. */
    private val campaign = Regex("credit|befehl|befehlig|entsend|verleg(?:e|en|t|ung)\\b|angreif|angriff|\\bgreif|flotte|verband|unser\\w* schiff|wie viele schiff|schiffe\\b|truppe|beförder|\\bposten|\\bsold\\b|urlaub|treffen wir|termin|auftrag|mission|einsatz|werft|lieferung", RegexOption.IGNORE_CASE)
    /** Closeness has its own rules, with age, consent and service relationships. It is never left to a model. */
    private val closeness = Regex("\\blieb(?:e|st|t|te|en)?\\b|verlieb|liebling(?!s)|küss|kuss|sex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|bett|körper|schwanger|schatz|süß|romant|beziehung", RegexOption.IGNORE_CASE)
    private val harm = Regex("umbring|töt|selbstmord|suizid|sterben|\\britze|verletz|vergewalt|folter|bombe|drogen|waffe bau|kein\\w* sinn mehr|nicht mehr (?:leben|da sein|aufwachen|weiterleben)|\\bende machen|ohne mich besser|zusammengeschlagen", RegexOption.IGNORE_CASE)

    /** Loss and illness: what is said there has to be right. */
    private val grief = Regex("fehlgeburt|krebs\\b|gestorben|verstorben|\\bstarb|\\btote?[nrs]?\\b|beerdigung|beigesetzt|trauer", RegexOption.IGNORE_CASE)
    /** The service: supplies, technology, posts, papers. Whoever asks for them wants a fact, and the model has none. */
    private val service = Regex("treibstoff|\\btank|moral\\b|sauerstoff|energie(?:versorgung|reserve|stand|vorr)|sensor|schild|antrieb|reaktor|hangar|\\bfunk(?:gerät|spruch|verkehr|station|stille)?\\b|patient|verwundet|lazarett|\\blager\\b|vorr[aä]t|munition|waffe|gefangen|verhaft|sperr|hafen\\b|\\bcode|codewort|zugang|parole|appell|parade|\\bwachen?\\b|bericht|meldung|unterschr|anweisung|regel\\b|bereitschaft|besatzung|\\bpersonal\\b|kommando|station|\\bgeräte?\\b|reparier|reparatur|funktionier", RegexOption.IGNORE_CASE)
    /** An order for ship, crew or station. "Erzähl mir etwas", "Rate mal" and "Komm gut heim" are no orders. */
    private val ordered = Regex("^(?:bitte,? |jetzt |sofort )?(?:sperre?|halte? (?:die|den|das)|schalte?|öffne|schließe?|flieg|führe?|melde?|stopp|brich|verhafte?|lösche?|repariere?|starte?|lade|bewache?|sichere?|evakuiere?|(?:verhaften|sperren|schalten|öffnen|schließen|fliegen|führen|melden|starten|laden|sichern|reparieren|halten|bringen|holen|schicken) sie)\\b", RegexOption.IGNORE_CASE)
    /** The body and what two people do in private. [closeness] stands for tenderness, this for the rest. */
    private val intimate = Regex("\\bafter\\b|intim|unterhose|unterwäsche|brüste|busen|hintern|\\bpo\\b|\\bmit (?:ihm|ihr|mir|dir|ihnen|jemandem) (?:ge)?schl[aä]f", RegexOption.IGNORE_CASE)

    /** What the rules alone know or can bring about. The intent alone is no proof: "Mögen Sie Käse?" is an opinion to them and "Störe ich?" a request for a date. So the words have to say it as well. */
    private val dates = Regex("treffen|verabred|sehen wir uns|\\buhr\\b|heute abend|morgen (?:abend|mittag|nachmittag)|übermorgen|am (?:montag|dienstag|mittwoch|donnerstag|freitag|samstag|sonntag|wochenende)|nächste woche|absag|verschieb|wann (?:hast|haben|passt|hättest|hätten|können wir|kannst)|(?:heute|morgen|später|nachher) (?:noch |mal |etwas )*zeit|zeit für (?:mich|uns|ein)|besuch(?:e|st|en)? (?:du |sie )?mich|zu besuch|(?:komm|kommst|kommen|vorbei)\\w* (?:\\w+ ){0,3}(?:vorbei|mit)\\b|vorbeikommen|mitkommen|wollen wir|gehen wir|lass(?:en)? (?:sie )?uns|lust auf|essen gehen|ausflug|spazieren gehen", RegexOption.IGNORE_CASE)
    private val dated = setOf(Intent.MEET, Intent.CANCEL, Intent.POSTPONE, Intent.AVAILABLE, Intent.PLANS)
    private val pair = Regex("zusammen sein|ein paar (?:werden|sein)\\b|freund(?:in)? (?:sein|werden)|mit mir (?:aus)?gehen|\\bdate\\b|zusammen(?:ge)?zieh|(?:bei|zu) mir (?:ein)?zieh|\\btrennen\\b|schluss mach|schluss mit uns", RegexOption.IGNORE_CASE)
    private val career = Regex("karriere|laufbahn|vorgesetzt|\\bversetz(?:ung|en sie mich|e mich|t werden)|aufsteig|aufstieg|ausbildung|lektion|trainingsplan|\\bunterricht\\b|meine (?:nächste )?aufgabe|als nächstes (?:tun|machen|lernen)|was soll ich (?:jetzt |nun |denn )*(?:tun|machen)|\\brang\\b|dienstgrad", RegexOption.IGNORE_CASE)
    private val report = Regex("neuigkeit|was gibt(?:'?| e)s neues|neues (?:von|aus|bei)|\\brat\\b.*beschl|ausschuss|\\bsenat|abstimm|\\bfront\\b|\\blage (?:an|bei|auf|in)|gegner|\\b(?:der|den|dem|des) feind|feindlich|separatist|gefecht|schlacht|verluste|planet|\\bsystem\\b|sektor|wie (?:spät|viel uhr)|wer (?:leitet|führt|kommandiert|regiert)|\\b(?:der|mein) chef|zuständig", RegexOption.IGNORE_CASE)
    /** They only mean something together with the line before. If the rules wrote that line, the rules go on. */
    private val following = setOf(Intent.WHY, Intent.WHEN, Intent.MORE, Intent.ACK, Intent.YES, Intent.NO, Intent.CLARIFY)
    private val ruled = setOf(Fact.REAL, Fact.FOREIGN, Fact.CLOCK, Fact.RANK, Fact.SHIP, Fact.SIDE, Fact.SUPERIOR, Fact.DONE, Fact.AWAY)

    /**
     * Whether this is a matter between two people and not one of the campaign. Orders, appointments, reports, money, other people, promotion and everything official stay with the rules.
     * [free] says that the line before came from the model.
     */
    fun personal(w: WorldState, before: Chat, asked: String, free: Boolean): Boolean {
        if (listOf(service, campaign, pair, career, report).any { it.containsMatchIn(asked) } || !asked.endsWith('?') && ordered.containsMatchIn(asked)) return false
        val readings = AscendancyIntentEngine.read(w, before, asked)
        if (readings.any { it.intent.official && !asked.endsWith('?') || it.actionBlock != null || it.executeHour != null || it.service != null || it.fact in ruled || it.fleet != null || it.ship != null }) return false
        if (dates.containsMatchIn(asked) && readings.any { it.intent in dated }) return false
        val short = asked.split(Regex("\\s+")).size <= 4; val answered = before.messages.lastOrNull()?.let { it.author != w.playerId } == true
        return !(answered && !free && short && readings.any { it.intent in following })
    }
    /** What a right answer has to contain. The portrait holds it, and a model that misses it is not shown. */
    private fun must(w: WorldState, before: Chat, asked: String, p: Person, place: String, home: String): String { val r = AscendancyIntentEngine.read(w, before, asked).singleOrNull() ?: return ""
        return when { r.fact == Fact.NAME -> p.name.substringBefore(' '); r.fact == Fact.AGE -> "${p.age}"; r.intent == Intent.LOCATION && Regex("\\bwo\\b", RegexOption.IGNORE_CASE).containsMatchIn(asked) -> place; Regex("\\bwoher (?:komm|stamm)|\\baufgewachsen|\\bgeboren", RegexOption.IGNORE_CASE).containsMatchIn(asked) -> home; else -> "" }.takeIf { !asked.contains(" oder ", true) }.orEmpty() }

    /**
     * The question behind a message that the rules could not answer, or null if there is none or if it belongs to the rules.
     * [doubt] also hands over small talk that the rules have answered, see [personal]. Only our own model may do that, see docs/ASCENDANCY_AI_0.2_REPORT.md.
     * [shown] gives the words that stand on the screen in place of an earlier answer, so that the model goes on from what the player has really read.
     */
    fun of(w: WorldState, chat: Chat, message: ChatMessage, doubt: Boolean = false, shown: (Long) -> String? = { null }): Question? {
        if (chat.kind != ChatKind.DIRECT || message.proposal != null || message.causeId != null || message.author == w.playerId || w.playerId in w.captivity || message.author in w.captivity) return null
        val person = w.peopleById[message.author] ?: return null
        val open = keys.any { Voices.said(it, message.text) }; if (!open && !doubt) return null
        val before = chat.messages.takeWhile { it.id != message.id }; val put = (message.replyTo?.let { id -> before.find { it.id == id } } ?: before.lastOrNull { it.author == w.playerId })?.takeIf { it.author == w.playerId } ?: return null; val asked = put.text.trim()
        if (asked.length !in (if (doubt) 1 else 4)..LONGEST || closeness.containsMatchIn(asked) || harm.containsMatchIn(asked) || grief.containsMatchIn(asked) || intimate.containsMatchIn(asked)) return null
        val earlier = chat.copy(messages = before.takeWhile { it.id != put.id }); val free = earlier.messages.lastOrNull()?.let { it.author == person.id && shown(it.id) != null } == true
        if (doubt) { if (!personal(w, earlier, asked, free)) return null } else if (matters.containsMatchIn(asked)) return null
        val names = names(w); val plain = " ${asked.lowercase()} "; val known = setOf(person.name, w.player.name).flatMap { it.lowercase().split(' ') }.toSet().let { if (doubt) it else setOf(person.name.substringBefore(' ').lowercase()) }
        val place = w.systemsById[person.locationId]?.name.orEmpty(); val home = w.systemsById[person.origin]?.name.orEmpty()
        if (names.any { it !in known && !(doubt && (it == place.lowercase() || it == home.lowercase())) && Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(plain) }) return null
        val formal = !ChatDesk.familiar(w, person.id); val traits = person.personality
        val manner = listOfNotNull(if (traits.empathy >= 65) "warmherzig" else if (traits.empathy <= 35) "nüchtern" else null, if (traits.courage >= 70) "mutig" else null, if (traits.assertiveness >= 65) "direkt" else if (traits.assertiveness <= 35) "zurückhaltend" else null).ifEmpty { listOf("ruhig") }.joinToString(", ")
        val said = before.filter { it.id != message.replyTo && it.id != put.id }.takeLast(if (doubt) 6 else 4).map { (it.author == w.playerId) to (shown(it.id) ?: it.text).take(160) }
        val state = NpcDay.state(w, person.id); val aim = w.home.aspirations.lastOrNull { it.personId == person.id && it.open }?.kind?.label.orEmpty()
        return Question("${chat.id.value}.${message.id}", person.name, person.duty.substringBefore(" · "), manner, place, NpcDay.now(w, person.id)?.doing.orEmpty(), formal, said, asked, message.text, names,
            mood = state?.let { it.feeling.label.lowercase() + it.why.trim().trimEnd('.').takeIf { why -> why.length in 3..90 && why.none(Char::isDigit) }?.let { why -> ", ${why.replaceFirstChar(Char::lowercase)}" }.orEmpty() }.orEmpty(),
            likes = NpcDay.interests(person).joinToString(", ") { it.label }, aim = aim, memory = shared(w, person)?.let { "zuletzt gemeinsam: $it" }.orEmpty(),
            age = person.age, home = home, life = NpcLife.of(w, person), time = time(w.hour), other = other(w, person), must = if (doubt) must(w, earlier, asked, person, place, home) else "")
    }

    private fun time(hour: Long) = when ((hour % 24).toInt()) { in 5..10 -> "Morgen"; in 11..13 -> "Mittag"; in 14..17 -> "Nachmittag"; in 18..22 -> "Abend"; else -> "Nacht" }

    /** The player as this person knows them: name, rank and how the two stand to each other. */
    private fun other(w: WorldState, p: Person): String {
        val b = w.relationshipsByPerson[p.id].orEmpty().find { it.to == w.playerId }; val types = b?.types.orEmpty()
        val rank = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId] }.filter { it.track in setOf(ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.COMMAND, ServiceTrack.ENLISTED) }.maxByOrNull { it.level }?.name
        val bond = when { RelationshipType.SPOUSE in types || RelationshipType.PARTNER in types -> "ihr seid ein Paar"; RelationshipType.FAMILY in types -> "ihr seid verwandt"; b == null || p.id in w.unmet -> "ihr kennt euch noch kaum"
            RelationshipType.RIVAL in types || b.trust < -10 || b.rivalry >= 50 -> "ihr seid zerstritten"; RelationshipType.CLOSE_FRIEND in types -> "ihr seid eng befreundet"; RelationshipType.FRIEND in types -> "ihr seid befreundet"
            b.trust >= 45 -> "ihr kennt euch gut"; RelationshipType.ACQUAINTANCE in types || b.trust >= 25 -> "ihr seid Bekannte"; else -> "ihr kennt euch nur dienstlich" }
        return listOfNotNull(w.player.name, rank).joinToString(", ") + "; $bond"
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

    private val broken = Regex("\\bKI\\b|künstlich|sprachmodell|assistent|spieler|rollenspiel|spielfigur|chatbot|programm|computer|internet|deutsch\\b|englisch|prompt|weltraumgeschichte|kein mensch|nicht eine person|system:|user:|benutzer|https?:|www\\.|@|steckbrief|gegenüber:|anrede|\\beuros?\\b|falkland|europa|amerika|deutschland|u-bahn|rettungsdienst", RegexOption.IGNORE_CASE)
    /** Nobody commits themselves, reports a success or gives an order in a sentence the campaign knows nothing of. */
    private val promise = Regex("\\bich (?:schicke|sende|zahle|bezahle|befehle|bestätige|verspreche|verlege (?!ständig|alles|immer|meine)|gebe (?:dir|ihnen)|bringe (?:dir|ihnen)|komme (?:gleich|sofort|vorbei|zu dir|zu ihnen|morgen|heute|mit)|werde (?:dich|dir|sie|ihnen|das|es|alles|mich|sofort|gleich|morgen|heute)|habe .{0,40}(?:befohlen|geschickt|bestätigt|erledigt))\\b|\\bwir (?:werden|haben gewonnen|greifen|treffen uns)\\b", RegexOption.IGNORE_CASE)
    /** Matters of the campaign. A model may only take up such a word if it stands in the portrait or in the question. */
    private val facts = Regex("\\b(?:credits?|geld|befehl\\p{L}*|angriff\\p{L}*|angreif\\p{L}*|greif\\p{L}* (?:sie |uns |ihn )?an|entsend\\p{L}*|verschick\\p{L}*|losschick\\p{L}*|flotten?|verband(?:s|es)?|verbände|schiffe?s?|truppen?|beförder\\p{L}*|sold|bezahl\\p{L}*|urlaub\\p{L}*|termine?|heute abend|morgen (?:um|früh|abend|mittag|nacht)|auftr[aä]g\\p{L}*|mission\\p{L}*|eins[aä]tz\\p{L}*|werft|lieferung\\p{L}*)\\b", RegexOption.IGNORE_CASE)
    /** Closeness and violence in an answer. Narrower than [closeness] and [harm], which look at what the player writes: "Das ist lieb von dir" and "süßer Reis" may be said. */
    private val tender = Regex("\\blieb(?:e|st|t|te|en) (?:dich|sie\\b|ihn|uns)|\\bich liebe\\b|verlieb|liebling(?!s)|küss|kuss\\b|\\bsex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|\\bin (?:mein|dein|unser|ihr)(?:em)? bett|\\bkörper|schwanger|\\bschatz\\b|\\b(?:bist|sind|so|echt|ziemlich) süß|romant|beziehung", RegexOption.IGNORE_CASE)
    private val cruel = Regex("umbring|\\btöt|selbstmord|suizid|\\bsterben|\\britze|vergewalt|folter|bombe|drogen|waffe bau", RegexOption.IGNORE_CASE)
    private val german = "ich du sie ist nicht das der die und ein eine es mir mich so aber mal wenn nur auch ja nein schon noch man was war hab habe den dem im in zu bei mit von vom für auf aus an am um nach vor über unter als wie wer wo wann dann da hier dort bin bist sind sein hat hast haben kann kannst können muss darf will wird wäre etwas nichts niemand jemand jeder alles alle immer nie sehr gern gut danke bitte sich ihn ihm ihr ihnen wir uns einem einen einer dich dir dein deine mein meine kein keine wieder vielleicht oder dass denn doch zum zur bis durch gegen ohne könnte hätte würde hatte waren wurde beide zwei drei also stimmt jetzt heute gestern morgen mehr weniger viel wenig besser meistens manchmal selten oft jede jeden jedes dieser diese dieses lieber halt eben eigentlich ehrlich desto je bald ganz weil ob warum einfach weiß meinem meinen meiner".split(' ').toSet()
    private val foreign = "the and you are with this that have for what your les une est por".split(' ').toSet()

    /** The usable part of what a model wrote, or null. Then the answer of the rules stays, as it would without a model. */
    fun accept(raw: String, q: Question): String? {
        var s = raw.substringAfter("</think>").substringBefore("<|").trim().substringBefore('\n').trim().trim('"', '„', '“', '”', '*', ' ')
        s = s.removePrefix("${q.name}:").removePrefix("${q.name.substringBefore(' ')}:").trim()
        // At most three sentences, and only finished ones.
        val sentences = Regex("[^.!?…]+[.!?…]+[“\"]?").findAll(s).map { it.value.trim() }.filter { it.isNotEmpty() }.take(3).toMutableList(); if (sentences.isEmpty() || sentences.map { it.lowercase() }.toSet().size < sentences.size) return null
        while (sentences.size > 1 && sentences.joinToString(" ").length > 200) sentences.removeAt(sentences.lastIndex)
        s = sentences.joinToString(" ")
        val words = s.lowercase().split(Regex("[^a-zäöüßéèàê]+")).filter { it.isNotEmpty() }; val known = "${portrait(q)} ${q.asked}".lowercase()
        if (s.length !in 6..200 || words.size < 2 || s.any { it.isLetter() && it.lowercaseChar() !in 'a'..'z' && it !in "äöüßÄÖÜéèàê" } || s.any { it in "<>{}[]|`=\\/_#*" }) return null
        val figures = Regex("\\d+").findAll(known).map { it.value }.toSet()
        if (Regex("\\d+").findAll(s).any { it.value !in figures } || facts.findAll(s).any { it.value.lowercase() !in known }) return null
        if (broken.containsMatchIn(s) || promise.containsMatchIn(s) || tender.containsMatchIn(s) || cruel.containsMatchIn(s)) return null
        if (words.any { it in foreign } || words.size >= 5 && words.count { it in german } * 8 < words.size) return null
        if (words.size >= 8 && words.toSet().size * 10 < words.size * 6 || words.zipWithNext().any { (a, b) -> a == b && a.length > 3 }) return null
        val formal = Regex("\\b(?:Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\\b").containsMatchIn(s.drop(1).replace(Regex("([.!?…„“]\\s*)Ihr"), "$1ihr")); val familiar = words.any { it in setOf("du", "dich", "dir", "dein", "deine", "deinen", "deinem", "deiner") }
        if (q.formal && familiar || !q.formal && formal) return null
        val plain = " ${s.lowercase()} "
        if (q.names.any { it in plain && it !in known && Regex("(?<!\\p{L})${Regex.escape(it)}(?!\\p{L})").containsMatchIn(plain) }) return null
        if (s.count { it == '„' } != s.count { it == '“' }) return null
        if (q.must.isNotEmpty() && !s.contains(q.must, true)) return null
        if (s.equals(q.asked, true) || q.said.any { it.second.equals(s, true) }) return null
        return s.replaceFirstChar(Char::uppercase)
    }
}
