package ascendancy.simulation

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

/** The narrow gate for a language model: which questions it may see at all, and which of its sentences may be read. */
class OpenTalkV130Test {
    private val base = CouncilDesk.convene(OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private val friend = base.relationshipsByPerson[base.playerId]!!.first { it.to !in base.unmet }.to
    private fun chat(asked: String, answer: String) = Chat(Chats.direct(friend), ChatKind.DIRECT, "x", setOf(friend), listOf(ChatMessage(1, 5, base.playerId, asked), ChatMessage(2, 5, friend, answer)))
    private fun question(asked: String, answer: String = "Da bin ich überfragt. Sagen Sie es mir noch einmal mit anderen Worten?") = chat(asked, answer).let { OpenTalk.of(base, it, it.messages.last()) }

    @Test fun onlyUnansweredSmallTalkIsPassedOn() {
        val q = checkNotNull(question("Magst du eigentlich Regen?")); assertEquals("Magst du eigentlich Regen?", q.asked); assertTrue(q.place.isNotBlank())
        assertNull("eine beantwortete Frage gehört den Regeln", question("Wie geht es dir?", "Gut, danke. Und dir?"))
        for (asked in listOf("Schick die Flotte nach Umbara", "Gib mir Credits", "Wann werde ich befördert?", "Bist du in mich verliebt?", "Treffen wir uns morgen?", "Was macht ${base.peopleById.getValue(base.people.last().id).name}?", "Wie viele sind 12?", "Wo liegt Coruscant?", "Ich will sterben")) assertNull(asked, question(asked))
        for (heavy in listOf("Das klingt nicht leicht. Was ist passiert?", "Das ist mir zu unklar, um danach zu handeln. Es passiert nichts, bis ich weiß, was gemeint ist.")) assertNull("Schweres und Befehle beantworten die Regeln", question("Mir ist heute komisch", heavy))
        val group = chat("Magst du eigentlich Regen?", "Da bin ich überfragt. Sagen Sie es mir noch einmal mit anderen Worten?").copy(kind = ChatKind.STAFF); assertNull(OpenTalk.of(base, group, group.messages.last())) }

    @Test fun everyWrittenLineIsRecognized() { for (line in listOf("Hm. Die Frage kann ich nicht beantworten. Was steckt dahinter?", "Erzähl weiter, ich höre zu.", "Erzählen Sie weiter, ich höre zu.", "Das habe ich nicht verstanden. Mögen Sie es anders sagen?")) assertNotNull(line, question("Magst du eigentlich Regen?", line)) }

    @Test fun aSentenceHasToPass() { val q = checkNotNull(question("Magst du eigentlich Regen?")).copy(formal = false)
        assertEquals("Regen ist mir lieber als dieser Lärm hier.", OpenTalk.accept("Regen ist mir lieber als dieser Lärm hier.<|im_end|>", q))
        assertEquals("Nur den ersten Satz.", "Nein. Regen ist für mich nur Wetter.", OpenTalk.accept("Nein. Regen ist für mich nur Wetter. Und dann", q))
        for (bad in listOf("", "Ja.", "Ich bin eine KI, die darauf wartet.", "Ich werde die Truppen nach Umbara schicken.", "I like the rain and you are nice.", "Ich gebe dir 500 dafür, das ist es wert.", "Coruscant ist schön, wenn es dort regnet.", "Das ist nicht so, wie Sie es Ihnen sagen.", "Ich weiß es nicht. Ich weiß es nicht.",
            "Ich ich ich mag mag mag den den Regen Regen", "Du bist so süß, mein Schatz, komm ins Bett.", "Ich verspreche dir, dass es das gibt.", "Magst du eigentlich Regen?", "Schau auf www.regen und lies das nach.", "Das ist ein {Fehler} in dem Satz.", "雨很好 das ist so")) assertNull(bad, OpenTalk.accept(bad, q))
        assertNull(OpenTalk.accept("Das kannst du dir ja denken.", q.copy(formal = true))) }
}
