package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** What ASCENDANCY AI is told about a person, and that the gate counts the same on the desk of the training as in the game. */
class OwnModelV131Test {
    private val base = CouncilDesk.convene(OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private val friend = base.relationshipsByPerson[base.playerId]!!.first { it.to !in base.unmet }.to
    private fun chat(vararg lines: String) = Chat(Chats.direct(friend), ChatKind.DIRECT, "x", setOf(friend), lines.mapIndexed { i, t -> ChatMessage(i + 1L, 5, if (i % 2 == 0) base.playerId else friend, t) })
    private fun rows(name: String) = javaClass.getResource("/ascendancy-ai/$name")!!.readText().lines().filter { it.isNotBlank() }.map { it.split('\t') }

    /** The words of the line are the words of the training. A model that reads another form than it learned gets worse without anybody noticing. */
    @Test fun thePortraitIsWordForWordTheOneOfTheTraining() { val all = rows("kontext.tsv"); assertTrue(all.size >= 20)
        for (r in all) { val q = OpenTalk.Question("x", r[0], r[1], r[2], r[3], r[4], r[9] == "Sie", emptyList(), "Hallo", "", emptySet(), mood = r[5], likes = r[6], aim = r[7], memory = r[8]); assertEquals(r[10], OpenTalk.portrait(q)) } }

    @Test fun theGateCountsTheSame() { val all = rows("schleuse.tsv"); assertTrue(all.size >= 60)
        for (r in all) { val q = OpenTalk.Question("x", r[0], "", "", "", "", r[1] == "Sie", emptyList(), r[2], "", emptySet()); assertEquals(r[3], r[4].takeIf { it != "-" }, OpenTalk.accept(r[3], q)) } }

    @Test fun onlyWhatThisPersonKnows() { val w = base.copy(home = base.home.copy(moments = listOf(SharedMoment(-30, friend, base.player.locationId, Leisure.WALK, MomentMood.GOOD, "Schön war es."), SharedMoment(-20, base.people.last { it.id != friend && it.id != base.playerId }.id, base.player.locationId, Leisure.CONCERT, MomentMood.GOOD, "Mit jemand anderem."))))
        val c = chat("Magst du eigentlich Regen?", "Da bin ich überfragt. Sagen Sie es mir noch einmal mit anderen Worten?"); val q = checkNotNull(OpenTalk.of(w, c, c.messages.last())); val line = OpenTalk.portrait(q)
        assertEquals("zuletzt gemeinsam: ein Spaziergang", q.memory); assertFalse("das Wissen anderer", "Konzert" in line); assertTrue(line, line.length < 700); assertEquals(3, q.likes.split(", ").size); assertTrue(q.mood.isNotBlank())
        assertFalse("keine Zahl, die das Modell weitersagen könnte", line.any { it.isDigit() }); assertFalse("<|" in line) }

    /** Asks the rules the questions of a file and writes down what they say. Nothing but a measurement, runs only when a file is named. */
    @Test fun rulesOnTheSameQuestions() { val file = System.getProperty("examFile")?.takeIf { it.isNotBlank() } ?: return; val out = StringBuilder(); var open = 0; val all = File(file).readLines().filter { it.isNotBlank() }
        for (line in all) { val (id, asked) = line.split('\t'); val room = Chats.direct(friend); var w = base
            for (text in asked.split(">>").filterIndexed { i, _ -> i % 2 == 0 }) { w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, room, text)) as OrderResult.Applied).world; repeat(30) { if (w.chats.first { it.id == room }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world } }
            val c = w.chats.first { it.id == room }; val last = c.messages.last(); val q = OpenTalk.of(w, c, last); if (q != null) open++; out.append("$id\t${last.text.takeIf { last.author != w.playerId }.orEmpty().replace("\n", " ")}\t${q != null}\t${q?.let(OpenTalk::portrait).orEmpty()}\n") }
        File("$file.regeln").writeText(out.toString()); println("MESSWERT | REGELN | ${all.size} Fragen, davon $open ohne Antwort der Regeln") }
}
