package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/** Thirty conversations of several messages: a change of subject and back, a no, a doubt, a save in the middle. Never does an order start without a confirmation. */
class TalksV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.talks-${serial++}")
    private val mira = Encounters.companion
    /** [then] is what the last message has to mean, [offers] whether a proposal has to be open or must not be. */
    private class Talk(val who: String, val lines: List<String>, val then: Set<String>, val offers: Boolean? = null, val answer: String? = null)
    private fun talk(who: String, vararg lines: String, then: Set<String>, offers: Boolean? = null, answer: String? = null) = Talk(who, lines.toList(), then, offers, answer)
    private val O = "Offizier"; private val F = "Freundin"
    private val talks = listOf(
        // ---- a no, a doubt or a delay after an order was prepared
        talk(O, "Verlegen Sie den Verband nach Naboo", "Nein, doch nicht", then = setOf("NO", "TALK:abort", "CANCEL"), offers = false),
        talk(O, "Verlegen Sie den Verband nach Naboo", "Warten Sie noch damit", then = setOf("HOLD", "NO", "TALK:abort")),
        talk(O, "Bereiten Sie die Verlegung nach Anaxes vor", "Wie geht es Ihnen?", "Brechen Sie die Verlegung ab", then = setOf("NO", "TALK:abort", "CANCEL"), offers = false),
        talk(O, "Verlegen Sie den Verband nach Naboo", "Der Befehl ist aufgehoben", then = setOf("NO", "TALK:abort", "CANCEL", "HOLD"), offers = false),
        talk(O, "Füllen Sie die Vorräte auf", "Nein, lassen Sie das", then = setOf("NO", "TALK:abort", "CANCEL"), offers = false),
        talk(O, "Sollten wir nach Ryloth verlegen?", "Und wie weit ist es dorthin?", then = setOf("TALK:travel", "WHEN", "WHERE"), offers = false),
        talk(O, "Wäre ein Angriff auf Umbara klug?", "Was spricht dagegen?", then = setOf("TALK:against", "ADVICE"), offers = false),
        talk(O, "Greifen Sie Umbara nicht an", "Wie ist der Zustand der Schiffe?", then = setOf("STATUS", "REPAIR_STATE"), offers = false),
        // ---- another subject and back
        talk(O, "Wie ist die Lage bei Umbara?", "Wie ist die Stimmung an Bord?", "Und was ist dort los?", then = setOf("FRONT", "OPERATION", "DIPLOMACY", "ECONOMY", "NEWS", "OUTCOME", "TALK:morale", "TALK:crewtrouble"), offers = false),
        talk(O, "Kennen Sie Ilyra Vey?", "Ist sie zuverlässig?", then = setOf("OPINION"), offers = false),
        talk(O, "Wer ist gerade frei?", "Wen empfehlen Sie?", then = setOf("WHO_CAN", "ADVICE"), offers = false),
        talk(O, "Welche Aufträge laufen?", "Danke. Und wie steht es um den Treibstoff?", then = setOf("TALK:fuel", "THANKS"), offers = false),
        talk(O, "Wie lange dauert die Reparatur noch?", "Gut. Haben wir genug Vorräte?", then = setOf("TALK:stores", "SUPPLY", "STATUS"), offers = false),
        talk(O, "Was raten Sie mir?", "Warum?", then = setOf("WHY"), offers = false),
        talk(O, "Geben Sie mir einen Lagebericht", "Mehr dazu bitte", then = setOf("MORE", "STATUS", "FRONT"), offers = false),
        talk(O, "Was macht der Ausschuss?", "Und wie ist die Lage an der Front?", then = setOf("FRONT"), offers = false),
        // ---- private
        talk(F, "Hast du morgen Abend Zeit?", "Geht es auch eine Stunde später?", then = setOf("POSTPONE", "MEET", "AVAILABLE"), offers = true),
        talk(F, "Hast du morgen Abend Zeit?", "Wie war dein Tag?", "Ich muss für morgen leider absagen", then = setOf("CANCEL", "NO"), offers = false),
        talk(F, "Wollen wir uns heute Abend treffen?", "Ach nein, lieber nicht", then = setOf("NO", "CANCEL"), offers = false),
        talk(F, "Wie geht es dir?", "Mir geht es nicht so gut", "Ich bin einfach müde", then = setOf("WORRY", "COMFORT", "WELLBEING", "TALK:vent", "TALK:rest", "ACK", "SMALLTALK", "TALK:self.bad"), offers = false),
        talk(F, "Du nervst", "Entschuldige, so war das nicht gemeint", then = setOf("APOLOGY"), offers = false),
        talk(F, "Was machst du in deiner Freizeit?", "Das klingt schön. Und was isst du am liebsten?", then = setOf("TALK:dish", "HOBBY"), offers = false),
        talk(F, "Ich vermisse dich", "Wann sehen wir uns?", then = setOf("MEET", "WHEN", "AVAILABLE")),
        talk(F, "Hast du Angst?", "Ich auch manchmal", then = setOf("WORRY", "ACK", "TALK:fear", "COMFORT", "UNKNOWN", "AFFECTION", "TALK:maybe"), offers = false),
        talk(F, "Was hältst du von der Liebe?", "Liebst du mich?", then = setOf("TALK:loveme", "AFFECTION", "RELATION"), offers = false),
        talk(F, "Wie war deine Kindheit?", "Hast du Geschwister?", then = setOf("TALK:siblings"), offers = false),
        talk(F, "Erzähl mir einen Witz", "Noch einen!", then = setOf("MORE", "TALK:joke"), offers = false),
        talk(F, "Kannst du mir helfen?", "Ich weiß nicht, was ich tun soll", then = setOf("TALK:lost", "ADVICE", "HELP", "WORRY"), offers = false),
        talk(F, "Gute Nacht", "Schlaf gut", then = setOf("FAREWELL", "TALK:sleep", "TALK:rest"), offers = false),
        talk(F, "Danke für alles", "Pass auf dich auf", then = setOf("TALK:careful", "TALK:rest", "FAREWELL"), offers = false),
    )

    @Test fun thirtyConversations() {
        assertEquals(30, talks.size)
        val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander())
        base = base.copy(people = base.people.map { if (it.id == mira) it.copy(locationId = base.player.locationId, aboard = null) else it })
        val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        var good = 0; val wrong = mutableListOf<String>()
        for ((n, t) in talks.withIndex()) {
            val person = if (t.who == F) mira else officer; val chat = Chats.direct(person); var w = base; var meant = emptyList<String>()
            for ((i, line) in t.lines.withIndex()) {
                // The game is closed and opened again before the last message.
                if (i == t.lines.lastIndex) w = SaveCodec.decode(SaveCodec.encode(w)).world
                val known = w.chats.find { it.id == chat } ?: Chat(chat, ChatKind.DIRECT, "", setOf(person))
                meant = AscendancyIntentEngine.read(w, known, line).map { r -> if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }
                w = (Simulation.dispatch(w, SocietyOrder.Say(id(), w.playerId, chat, line)) as OrderResult.Applied).world
                repeat(30) { if (w.chats.first { it.id == chat }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world }
            }
            assertEquals("nichts ist aufgebrochen", base.fleets.map { it.id to it.voyage?.id }, w.fleets.map { it.id to it.voyage?.id }.let { now -> now.map { (f, v) -> f to if (v != null && base.fleets.first { it.id == f }.voyage == null && !w.attended(w.fleet(f))) null else v } })
            assertTrue("kein Einsatz ohne Bestätigung", w.missions.none { it.issuedBy == w.playerId && it.id !in base.missions.map { m -> m.id } } && w.scheduledHoloMissions.isEmpty())
            val open = w.chats.first { it.id == chat }.messages.any { it.proposal?.state == ProposalState.OPEN }; val offer = w.chats.first { it.id == chat }.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN }?.let { it.text + " | " + it.proposal!!.label }; val last = w.chats.first { it.id == chat }.messages.last().text
            val fine = meant.any { it in t.then } && (t.offers == null || t.offers == open)
            if (fine) good++ else wrong += "${n + 1}: ${t.lines} -> $meant, Vorschlag offen: $offer"
            println("GESPRÄCH30 | ${if (fine) "gut " else "FALSCH"} | ${t.who} | ${t.lines.joinToString(" / ")} | $meant | $last")
        }
        println("GESPRÄCH30 | ERGEBNIS $good von ${talks.size}: $wrong")
        assertTrue("$good $wrong", good >= 29)
    }

    /** Found while reading the measured replies: a question without a name in it, a polite form that is none, a date with two full stops. */
    @Test fun repliesAreWholeSentences() {
        val w = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol").commander()); val p = w.people.first { it.id.value == "person.vey" }; val doubled = Regex("(?<!\\.)\\.\\.(?!\\.)")
        for (key in Voices.keys) for (familiar in listOf(false, true)) repeat(4) { n -> val text = Voices.say(key, p, familiar, n * 7_919L, mapOf("what" to "Ilyra Vey", "date" to "3.10.", "note" to "29", "name" to "Ari"))
            assertFalse("$key: $text", doubled.containsMatchIn(text)); assertFalse("$key: $text", "Erzähl Sie" in text) }
    }
}
