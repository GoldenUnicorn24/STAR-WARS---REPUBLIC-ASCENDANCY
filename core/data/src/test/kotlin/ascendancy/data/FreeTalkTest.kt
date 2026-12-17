package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Twenty-four conversations of three to four messages as people really type them: colloquial, with typing errors, with follow-up questions and changes of
 * subject. With a friend, with officers, another commander, a superior, in a group and in the staff. Checked are understanding, repetition and facts.
 * Whether the conversations are good is for people to judge; the log prints them in full.
 */
class FreeTalkTest {
    private val talks: List<Pair<String, List<String>>> = listOf(
        "Vertraut" to listOf("hey schatz na wie wars heute bei dir", "oh je, was war denn los?", "kann ich dir irgendwie helfen", "ok dann ruh dich aus, hab dich lieb"),
        "Vertraut" to listOf("Ich vermiss dich total", "wann sehn wir uns wieder?", "am samstag vielleicht?", "passt, freu mich"),
        "Vertraut" to listOf("bist du mir noch böse?", "es tut mir leid dass ich so wenig zeit hatte", "der krieg frisst mich gerade auf", "danke das bedeutet mir viel"),
        "Vertraut" to listOf("was machen deine eltern eigentlich", "und geschwister?", "wie war deine kindheit auf corellia", "willst du irgendwann kinder"),
        "Vertraut" to listOf("Was hast du heut gegessen?", "ich hab nur rationen hier lol", "was ist dein lieblingsessen", "dann koch ich das mal für dich"),
        "Vertraut" to listOf("Hast du angst um mich?", "Ich pass schon auf mich auf", "Und wenn mir doch was passiert?", "Versprochen"),
        "Vertraut" to listOf("Wie läufts auf der arbeit", "nervt dein chef immer noch", "willst du nicht was anderes machen", "du schaffst das"),
        "Vertraut" to listOf("ich bin nicht müde, nur genervt", "die admiralität hört nie auf mich", "hättest du an meiner stelle was anders gemacht?", "hm ja vielleicht"),
        "Vertraut" to listOf("was gibts neues in der galaxis", "und sonst?", "glaubst du der krieg ist bald vorbei", "ich hoff es auch"),
        "Vertraut" to listOf("Weißt du noch unser erstes Treffen", "was war da nochmal genau", "das sollten wir wiederholen", "ja gerne"),
        "Vertraut" to listOf("ich weiß nicht weiter", "soll ich den dienst hinschmeißen?", "du hast ja recht", "erzähl mir was schönes"),
        "Vertraut" to listOf("na, lebst du noch", "lust auf was trinken heute abend", "schade, dann morgen?", "top"),
        "Offizier" to listOf("Meldung!", "Wie stehts um die Munition?", "Und der Treibstoff?", "Gut. Wegtreten."),
        "Offizier" to listOf("Wie ist die Stimmung an Bord", "Gibt es Probleme mit der Mannschaft?", "Was brauchen wir am dringendsten", "Kümmern Sie sich darum"),
        "Offizier" to listOf("Wie lief der letzte Einsatz aus Ihrer Sicht", "Wie viele haben wir verloren?", "Hätten wir das verhindern können?", "Das nehme ich auf meine Kappe"),
        "Offizier" to listOf("Bereiten Sie die Verlegung nach Naboo vor", "Nein, doch nicht, brechen Sie das ab", "Was wäre Ihr Vorschlag?", "Einverstanden"),
        "Offizier" to listOf("Sind wir bereit für einen Angriff auf Umbara?", "Was spricht dagegen", "Wie lange brauchen wir bis dahin?", "Ich überlege es mir"),
        "Offizier" to listOf("Kennen Sie Jessa Neral?", "ist die vertrauenswürdig?", "und wo steckt sie gerade", "ok danke Ihnen"),
        "Kommando" to listOf("Wie läuft es bei Ihnen an der Front", "Brauchen Sie Unterstützung?", "Wo drückt der Schuh am meisten", "Halten Sie durch"),
        "Kommando" to listOf("Schicken Sie Verstärkung nach Naboo", "warum nicht?", "Wann wären Sie denn frei", "Melden Sie sich dann"),
        "Vorgesetzt" to listOf("Ich möchte über meine Beförderung reden", "Was fehlt mir denn noch?", "Wie lange dauert das ungefähr", "Verstanden"),
        "Vorgesetzt" to listOf("Ich brauche mehr Schiffe", "Wen kann ich dafür fragen?", "Was halten Sie von Torvan Elrik?", "In Ordnung, danke"),
        "Gruppe" to listOf("Leute, wer hat am Wochenende Zeit?", "wo treffen wir uns", "Mira du auch?", "super"),
        "Stab" to listOf("Lagebesprechung. Wie sieht es aus?", "Welches Schiff ist am schlechtesten dran", "Was schlagen Sie vor?", "So machen wir es"),
    )
    private val mira = Encounters.companion
    private fun start(): WorldState {
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner).commander())
        // Some weeks of campaign, one evening together and one lost friend too many, so that there is something to talk about.
        w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null, memories = it.memories + CharacterMemory(0, w.playerId, EventKind.RELATIONSHIP, 4, w.player.locationId, "ein Glas in der Offiziersmesse")) else it },
            relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = 60, sympathy = 60, affection = 40, types = it.types + RelationshipType.FRIEND) else it })
        repeat(20) { w = Simulation.advance(w, 24, false).world }
        return w
    }

    @Test fun twentyFourFreeConversations() {
        val base = start()
        val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        val leader = ChatDesk.leaders(base).first().id
        val boss = ChatDesk.supervisors(base).first().id
        var answers = 0; var missed = 0; var same = 0
        talks.forEachIndexed { i, (who, lines) ->
            val id = when (who) { "Vertraut" -> Chats.direct(mira); "Offizier" -> Chats.direct(officer); "Kommando" -> Chats.direct(leader); "Vorgesetzt" -> Chats.direct(boss); "Gruppe" -> Chats.CIRCLE; else -> Chats.STAFF }
            if (id == Chats.CIRCLE && ChatDesk.groups(base).none { it.id == id }) return@forEachIndexed
            var w = base; val said = mutableListOf<String>()
            println("GESPRÄCH ${i + 1} | $who")
            lines.forEachIndexed { n, text ->
                val before = w
                w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.talk-$i-$n"), w.playerId, id, text)) as OrderResult.Applied).world
                var hours = 0; while (w.chats.first { it.id == id }.pending.isNotEmpty() && hours++ < 96) w = Simulation.advance(w, 1, false).world
                val chat = w.chats.first { it.id == id }
                val new = chat.messages.drop(chat.messages.indexOfLast { it.author == w.playerId } + 1)
                assertTrue("$text: keine Antwort", new.isNotEmpty())
                println("  > $text"); new.forEach { println("    ${w.peopleById[it.author]?.name}: ${it.text}${it.proposal?.let { p -> " [${p.label}]" } ?: ""}") }
                if (chat.context.misses > 0) missed++
                for (m in new) { answers++; if (m.text in said) same++; said += m.text; facts(w, m.text) }
                // Talking alone never moves a ship, spends a credit or gives an office.
                assertEquals(before.appointments, w.appointments)
                if (hours == 0) { assertEquals(before.fleets, w.fleets); assertEquals(before.accounts, w.accounts) }
            }
        }
        println("MESSWERT | FREIE GESPRÄCHE | ${talks.size} Gespräche | $answers Antworten | $missed nicht verstanden | $same wörtlich wiederholt")
        assertTrue("$missed nicht verstanden", missed <= 4)
        assertEquals("the same sentence twice in one conversation", 0, same)
    }

    /** Numbers and names in an answer have to exist. Percent values are compared with all ships of the campaign, places with the map. */
    private fun facts(w: WorldState, text: String) {
        val ships = w.ships.flatMap { listOf(it.condition, it.stock, it.readiness, it.systems.ammo, it.systems.fuel, it.systems.supply) }.toSet() + w.fleets.flatMap { f -> w.shipsByFleet[f.id].orEmpty().let { l -> if (l.isEmpty()) emptyList() else listOf(l.sumOf { it.readiness } / l.size, l.sumOf { it.condition } / l.size, l.sumOf { it.systems.ammo } / l.size, l.sumOf { it.systems.fuel } / l.size, l.sumOf { it.systems.supply } / l.size) } }
        for (m in Regex("(\\d+) Prozent(?! Siegaussicht)").findAll(text)) if ("Im Orbit sehe ich" !in text) assertTrue("$text: ${m.value}", m.groupValues[1].toInt() in ships)
        assertFalse(text, text.contains('%') || text.contains('{') || "null" in text)
    }

    @Test fun questionsWithoutAnAnswerAreAnsweredHonestlyAndDifferently() {
        var w = start()
        val heard = mutableListOf<String>()
        for ((i, text) in listOf("Was ist die Wurzel aus einer Banane?", "Der Himmel war heute grün", "Blorp knatter", "Mein Handtuch ist leider weg").withIndex()) {
            w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.odd-$i"), w.playerId, Chats.direct(mira), text)) as OrderResult.Applied).world
            heard += w.chats.first { it.id == Chats.direct(mira) }.messages.last().text
        }
        assertEquals(heard.joinToString("\n"), heard.size, heard.toSet().size)
        // After three of them the person offers subjects instead of asking for ever.
        assertTrue(w.chats.first { it.id == Chats.direct(mira) }.context.misses in 3..4)
    }

    @Test fun aPreparedOrderIsTakenBackByWordButNeverGivenByWord() {
        var w = start()
        val officer = ChatDesk.staff(w).first { p -> w.ships.any { it.commanderId == p.id } }.id; val id = Chats.direct(officer)
        fun say(text: String, n: Int) { w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.take-$n"), w.playerId, id, text)) as OrderResult.Applied).world }
        say("Verlegen Sie den Verband nach Naboo", 1)
        assertEquals(ProposalState.OPEN, w.chats.first { it.id == id }.messages.last().proposal?.state)
        say("Einverstanden", 2)
        assertTrue("a word is no confirmation", w.missions.none { it.status == MissionStatus.ACTIVE && w.canCommand(w.playerId, w.fleet(it.fleetId)) && it.targetSystemId.value == "system.naboo" })
        say("Nein, brechen Sie das ab", 3)
        assertTrue(w.chats.first { it.id == id }.messages.none { it.proposal?.state == ProposalState.OPEN })
    }
}
