package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/** "Was meinte er?", "Und morgen?", "Ich meine den anderen Commander" and two questions in one sentence. The right person or subject is found, or it is asked for. */
class PointersV110Test {
    private var serial = 0
    private val mira = Encounters.companion
    private val base by lazy {
        val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander())
        w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null) else it })
        repeat(12) { w = Simulation.advance(w, 24, false).world }; w
    }
    private val officer by lazy { ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } } }
    private val others by lazy { ChatDesk.staff(base).filter { it.id != officer.id } }

    /** Every line is said and answered, the game is saved and opened before the last one. The last answer comes back with how it was read. */
    private fun talk(person: EntityId, vararg lines: String): Triple<List<Reading>, String, WorldState> {
        val chat = Chats.direct(person); var w = base; var read = emptyList<Reading>()
        for ((i, line) in lines.withIndex()) {
            if (i == lines.lastIndex) w = SaveCodec.decode(SaveCodec.encode(w)).world
            read = AscendancyIntentEngine.read(w, w.chats.find { it.id == chat } ?: Chat(chat, ChatKind.DIRECT, "", setOf(person)), line)
            w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.point-${serial++}"), w.playerId, chat, line)) as OrderResult.Applied).world
            repeat(30) { if (w.chats.first { it.id == chat }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world }
        }
        val last = w.chats.first { it.id == chat }.messages.last(); assertEquals("answered: ${lines.last()}", person, last.author); assertNull("no order from: ${lines.last()}", last.proposal?.takeIf { it.kind != ProposalKind.MEETING })
        println("MESSWERT | VERWEIS | ${lines.joinToString(" / ")} | ${last.text}"); return Triple(read, last.text, w)
    }

    @Test fun whatSomebodyElseMeantIsNotInvented() {
        val a = others.first()
        for (line in listOf("Was meinte er?", "Und was meinte sie damit?", "Was hat er gemeint?")) talk(officer.id, "Was halten Sie von ${a.name}?", line).let { (read, said, _) ->
            assertEquals(a.id, read.single().person); assertTrue(said, a.name in said) }
        talk(mira, "Oren Dar hat gesagt, wir verlieren", "Was meinte er?").let { (_, said, _) -> assertTrue(said, "Oren Dar" in said) }
        // Nobody has been named: the question comes back.
        talk(ChatDesk.supervisors(base).first().id, "Was erwarten Sie von mir?", "Was meinte er damit?").let { (_, said, _) -> assertTrue(said, "wen" in said.lowercase() || "wem" in said.lowercase()) }
    }

    @Test fun theOtherOneIsFoundOrAskedFor() {
        assertEquals("the scene has two others", 2, others.size); val (a, b) = others
        for (line in listOf("Ich meine den anderen Commander", "Nein, den anderen", "Und der andere?", "Nicht der, der andere")) talk(officer.id, "Was halten Sie von ${a.name}?", line).let { (read, said, _) ->
            assertEquals(line, b.id, read.single().person); assertTrue(said, b.name in said) }
        // Two fit. The other side asks, and the answer to that is understood.
        talk(officer.id, "Wo ist der Kommandant?").let { (read, said, _) -> assertEquals(Intent.CLARIFY, read.single().intent); assertTrue(said, a.name in said && b.name in said) }
        // Who is meant counts. One of the voices leaves the name out and names only the place.
        talk(officer.id, "Wo ist der Kommandant?", b.name.substringAfterLast(' ')).let { (read, said, _) -> assertEquals(b.id, read.single().person); assertTrue(said, b.name in said || said.startsWith("Zuletzt hieß es")) }
        // Three senators are known from the news, and generals by the dozen. Neither is guessed.
        talk(officer.id, "Was halten Sie von ${a.name}?", "Ich meine den anderen Senator").let { (read, said, _) -> assertEquals(Intent.CLARIFY, read.single().intent); assertTrue(said, "Senator" in said) }
        talk(officer.id, "Was halten Sie von ${a.name}?", "Ich meine den anderen General").let { (_, said, _) -> assertTrue(said, "Name" in said || said.startsWith("Wen ") || "mehrere" in said) }
    }

    @Test fun tomorrowBelongsToWhatWasAskedBefore() {
        talk(mira, "Hast du heute Abend Zeit?", "Und morgen?").let { (read, said, _) -> assertEquals(Intent.MEET, read.single().intent); assertTrue(said, "orgen" in said) }
        talk(mira, "Was machst du heute?", "Und morgen?").let { (read, _, _) -> assertEquals(Intent.PLANS, read.single().intent) }
    }

    @Test fun twoQuestionsGetTwoAnswers() {
        for ((line, wanted) in listOf("Wie ist die Lage, und wann ist die Reparatur fertig?" to setOf(Intent.FRONT, Intent.REPAIR_STATE), "Wo steht der Verband und wie ist die Moral?" to setOf(Intent.WHERE, Intent.TALK), "Wer hält Ryloth und wie viele Schiffe haben wir?" to setOf(Intent.FRONT, Intent.STATUS)))
            talk(officer.id, line).let { (read, said, _) -> assertEquals(line, wanted, read.map { it.intent }.toSet()); assertTrue(said, said.count { it == '.' } >= 2) }
        talk(mira, "Wie geht es dir und was machst du morgen?").let { (read, said, _) -> assertEquals(setOf(Intent.WELLBEING, Intent.PLANS), read.map { it.intent }.toSet()); assertEquals(said, 0, Regex("Und (?:bei )?dir\\? ").findAll(said).count()) }
        // An order never slips in behind a question.
        val before = base.missions.size; val (read, _, after) = talk(officer.id, "Wie ist die Lage und wann greifen wir Umbara an?"); assertTrue("$read", read.none { it.intent.official }); assertEquals(before, after.missions.size)
    }
}
