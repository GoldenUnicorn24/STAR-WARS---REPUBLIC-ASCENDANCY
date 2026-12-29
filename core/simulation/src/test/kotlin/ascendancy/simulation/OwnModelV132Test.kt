package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** What ASCENDANCY AI is told about a person, what it may answer, and that the gate counts the same on the desk of the training as in the game. */
class OwnModelV132Test {
    private val base = CouncilDesk.convene(OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private val friend = base.relationshipsByPerson[base.playerId]!!.first { it.to !in base.unmet }.to
    private fun chat(vararg lines: String) = Chat(Chats.direct(friend), ChatKind.DIRECT, "x", setOf(friend), lines.mapIndexed { i, t -> ChatMessage(i + 1L, 5, if (i % 2 == 0) base.playerId else friend, t) })
    private fun rows(name: String) = javaClass.getResource("/ascendancy-ai/$name")!!.readText().lines().filter { it.isNotBlank() }.map { it.split('\t') }
    private fun question(r: List<String>, asked: String = "Hallo") = OpenTalk.Question("x", r[0], r[1], r[2], r[3], r[4], r[20] == "Sie", emptyList(), asked, "", emptySet(), mood = r[5], likes = r[6], aim = r[7], memory = r[8], age = r[9].toInt(), home = r[10],
        life = NpcLife.Field.entries.associateWith { r[11 + it.ordinal] }, time = r[18], other = r[19])

    /** The words of the line are the words of the training. A model that reads another form than it learned gets worse without anybody noticing. */
    @Test fun thePortraitIsWordForWordTheOneOfTheTraining() { val all = rows("kontext.tsv"); assertTrue(all.size >= 20); for (r in all) assertEquals(r.last(), OpenTalk.portrait(question(r))) }

    @Test fun theGateCountsTheSame() { val all = rows("schleuse.tsv"); assertTrue(all.size >= 200); assertTrue("beides kommt vor", all.count { it.last() == "-" } in 20..all.size / 2)
        for (r in all) assertEquals(r[22], r[23].takeIf { it != "-" }, OpenTalk.accept(r[22], question(r, r[21]))) }

    @Test fun everybodyHasALifeOfTheirOwnAndItStays() { val lives = base.people.filter { it.id != base.playerId && !it.knownCharacter }.associate { it.id to NpcLife.of(base, it) }
        for ((id, life) in lives) { assertEquals(life, NpcLife.of(base.copy(hour = base.hour + 9_000), base.peopleById.getValue(id))); assertTrue(life.values.all { it.isNotBlank() && it.none(Char::isDigit) }); assertTrue("$id", NpcLife.Field.entries.all { it == NpcLife.Field.FAMILY || it in life }) }
        assertTrue("nicht alle gleich", lives.values.toSet().size > lives.size * 9 / 10); val known = base.people.filter { it.knownCharacter }; assertTrue("Bekannte Figuren bekommen nichts angedichtet", known.isNotEmpty() && known.all { NpcLife.of(base, it).isEmpty() })
        val kin = base.copy(relationships = base.relationships.map { if (it.from == friend && it.to == base.playerId) it.copy(types = it.types + RelationshipType.FAMILY) else it }); assertFalse("wer hier Verwandte hat, bekommt keine zweite Familie", NpcLife.Field.FAMILY in NpcLife.of(kin, kin.peopleById.getValue(friend)))
        assertEquals("unter vielen Brüdern aufgewachsen", NpcLife.of(base, base.peopleById.getValue(friend).copy(isClone = true))[NpcLife.Field.FAMILY]) }

    @Test fun onlyWhatThisPersonKnows() { val w = base.copy(home = base.home.copy(moments = listOf(SharedMoment(-30, friend, base.player.locationId, Leisure.WALK, MomentMood.GOOD, "Schön war es."), SharedMoment(-20, base.people.last { it.id != friend && it.id != base.playerId }.id, base.player.locationId, Leisure.CONCERT, MomentMood.GOOD, "Mit jemand anderem."))))
        val c = chat("Magst du eigentlich Regen?", "Da bin ich überfragt. Sagen Sie es mir noch einmal mit anderen Worten?"); val q = checkNotNull(OpenTalk.of(w, c, c.messages.last(), doubt = true)); val line = OpenTalk.portrait(q); val p = w.peopleById.getValue(friend)
        assertEquals("zuletzt gemeinsam: ein Spaziergang", q.memory); assertFalse("das Wissen anderer", "Konzert" in line); assertTrue(line, line.length < 1_100); assertEquals(3, q.likes.split(", ").size); assertTrue(q.mood.isNotBlank())
        for (own in listOf("${p.age} Jahre alt", "Heimat: ${w.system(p.origin).name}", "Lieblingsessen: ", "Wunsch: ", "Tageszeit: Nacht", "Gegenüber: Ari Sol")) assertTrue("$own | $line", own in line)
        assertEquals("die einzige Zahl ist das Alter", "${p.age}", line.filter { it.isDigit() }); assertFalse("<|" in line) }

    /** Between two people our own model speaks. Where something of the campaign is at stake the rules do, however simple the sentence looks. */
    @Test fun peopleTalkFreelyAndTheCampaignStaysWithTheRules() { fun handed(asked: String, doubt: Boolean = true): Boolean { val c = chat(asked, "Da gibt es eines, das mir immer hilft: einen kleinen Garten pflegen."); return OpenTalk.of(base, c, c.messages.last(), doubt) != null }
        for (s in listOf("Magst du enge Räume?", "Mögen Sie Käse?", "Mein Hut ist weggeflogen.", "Wie geht es dir?", "Guten Morgen!", "Hallo", "Was machst du gerade?", "Wo bist du gerade?", "Wie alt bist du?", "Woher kommst du?", "Hast du Geschwister?", "Erzähl mir etwas über dich.", "Was sind deine Hobbys?", "Ich habe solche Angst.", "Danke dir!", "Mir ist langweilig.", "Ich habe heute schlecht geschlafen.", "Weißt du, wie ich heiße?", "Wovon träumst du?", "Sind wir Freunde?", "Störe ich?", "Trinken Sie normalerweise Tee zum Frühstück?", "Wann hast du das letzte Mal gebadet?", "Bist du sehr vergesslich?", "Warum schaust du so ernst?", "Was hältst du von mir?")) { assertTrue(s, handed(s)); assertFalse("nur das eigene Modell: $s", handed(s, doubt = false)) }
        for (s in listOf("Wie steht es um den Treibstoff?", "Wollen wir uns heute Abend treffen?", "Greif Geonosis an!", "Meine Mutter ist gestorben.", "Ich liebe dich.", "Hast du mit ihm geschlafen?", "Funktioniert der Sensor?", "Sperr sofort den Hafen!", "Verhaften Sie diesen Mann.", "Wie lautet das Codewort?", "Wann werde ich befördert?", "Keine Reparaturen, wir müssen weiter", "Ich will nicht mehr leben.", "Es hat alles keinen Sinn mehr.", "Wie viele Schiffe haben wir?", "Bist du eine KI?", "Willst du mit mir zusammen sein?", "Was gibt es Neues?", "Wie spät ist es?", "Was soll ich jetzt tun?", "Hast du morgen Zeit?", "Gehen wir spazieren?")) assertFalse(s, handed(s)) }

    /** "Warum?" belongs to whoever spoke last. */
    @Test fun aFollowUpGoesOnWhereTheTalkWas() { val c = chat("Magst du enge Räume?", "Nein, gar nicht.", "Warum?", "Erzähl weiter, ich höre zu."); assertNull(OpenTalk.of(base, c, c.messages.last(), doubt = true))
        val q = checkNotNull(OpenTalk.of(base, c, c.messages.last(), doubt = true) { if (it == 2L) "Nein, da bekomme ich keine Luft." else null }); assertEquals(listOf(true to "Magst du enge Räume?", false to "Nein, da bekomme ich keine Luft."), q.said); assertEquals("Warum?", q.asked) }

    /** A right answer to a question of fact names the fact. Everything else is not shown. */
    @Test fun aFactAboutOneselfHasToBeRight() { val p = base.peopleById.getValue(friend); fun q(asked: String) = chat(asked, "Regel").let { checkNotNull(OpenTalk.of(base, it, it.messages.last(), doubt = true)) { asked } }
        val age = q("Wie alt bist du?"); assertEquals("${p.age}", age.must); assertNull(OpenTalk.accept("Alt genug, um es nicht zu sagen.", age)); assertNotNull(OpenTalk.accept("Ich bin ${p.age}, und man sieht es.", age)); assertNull(OpenTalk.accept("Ich bin ${p.age + 3}, und man sieht es.", age))
        assertEquals("keine Ortsfrage", "", q("Bist du sehr vergesslich?").must); assertEquals(base.system(p.locationId).name, q("Wo bist du gerade?").must)
        val home = q("Woher kommst du?"); assertNotNull(OpenTalk.accept("Von ${base.system(p.origin).name}, wie so viele hier.", home)); assertNull(OpenTalk.accept("Von weit her, wie so viele hier.", home)) }

    /** Asks the rules the questions of a file and writes down what they say. Nothing but a measurement, runs only when a file is named. */
    @Test fun rulesOnTheSameQuestions() { val file = System.getProperty("examFile")?.takeIf { it.isNotBlank() } ?: return; val out = StringBuilder(); var open = 0; val all = File(file).readLines().filter { it.isNotBlank() }
        for (line in all) { val (id, asked) = line.split('\t'); val room = Chats.direct(friend); var w = base
            for (text in asked.split(">>").filterIndexed { i, _ -> i % 2 == 0 }) { w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, room, text)) as OrderResult.Applied).world; repeat(30) { if (w.chats.first { it.id == room }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world } }
            val c = w.chats.first { it.id == room }; val last = c.messages.last(); val q = OpenTalk.of(w, c, last, doubt = true); if (q != null) open++; out.append("$id\t${last.text.takeIf { last.author != w.playerId }.orEmpty().replace("\n", " ")}\t${q != null}\t${q?.let(OpenTalk::portrait).orEmpty()}\t${q?.must.orEmpty()}\n") }
        File("$file.regeln").writeText(out.toString()); println("MESSWERT | REGELN | ${all.size} Fragen, davon $open für das Modell") }

    /** What the rules take a sentence for and who would answer it. A measurement for the border between rules and model, runs only when a file is named. */
    @Test fun whoAnswers() { val file = System.getProperty("whoFile")?.takeIf { it.isNotBlank() } ?: return; val out = StringBuilder(); var mine = 0; val all = File(file).readLines().filter { it.isNotBlank() }
        for (line in all) { val c = chat(line, "Regel"); val q = OpenTalk.of(base, c, c.messages.last(), doubt = true); if (q != null) mine++; val r = ascendancy.simulation.ai.AscendancyIntentEngine.read(base, c.copy(messages = emptyList()), line)
            out.append("${if (q != null) "+" else "-"}\t${r.joinToString("+") { it.intent.name + (it.theme?.let { t -> ":$t" } ?: "") + (it.fact?.let { f -> "/$f" } ?: "") + listOfNotNull(it.actionBlock?.let { "block" }, it.service?.name, it.system?.value, it.person?.value, it.fleet?.value, it.ship?.value).joinToString("") { x -> "!$x" } }}\t$line\n") }
        File("$file.wer").writeText(out.toString()); println("MESSWERT | WER | ${all.size} Sätze, davon $mine für das Modell") }
}
