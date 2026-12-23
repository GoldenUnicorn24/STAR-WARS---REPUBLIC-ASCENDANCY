package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The people around the player over twenty campaigns: other characters, other days, other words, and always the same ones when a campaign is opened again. */
class PeopleV110Test {
    private fun world(seed: Int): WorldState {
        val path = LifePath.entries[seed % LifePath.entries.size]
        return OpeningScenario.create(path.draft().copy(id = "draft.v110-$seed", name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)).commander(), (seed + 1) * 7_919L)
    }
    private fun around(w: WorldState) = ChatDesk.contacts(w).filter { it.id !in CanonicalNpcCatalog.PUBLIC_IDS }.take(12)

    @Test fun twentyCampaignsHaveTheirOwnDays() {
        val days = HashSet<String>(); val doing = HashSet<String>(); val likes = HashSet<List<Interest>>(); val moods = HashSet<NpcDay.Feeling>(); var written = 0; var campaignsWithWord = 0; val opening = HashSet<String>()
        val sameQuestion = HashSet<String>(); var asked = 0
        for (seed in 0 until 20) {
            var w = world(seed); assertEquals("dieselbe Kampagne gibt dieselben Leute", w.people, world(seed).people)
            val start = around(w); assertTrue("Kampagne $seed: ${start.map { it.name }}", start.size >= 2)
            likes += start.map { NpcDay.interests(it) }
            // One whole day, hour by hour: everybody sleeps, works and has time of their own.
            for (p in start.take(6)) {
                val line = (24 until 48).map { h -> NpcDay.now(w.copy(hour = h.toLong()), p.id)!!.also { doing += it.doing } }.map { it.part }
                assertTrue("${p.name} schläft", NpcDay.Part.SLEEP in line); assertTrue("${p.name} tut etwas", line.any { it == NpcDay.Part.DUTY || it == NpcDay.Part.FREE || it == NpcDay.Part.TRAVEL })
                days += line.joinToString("") { it.name.take(2) } + p.personality.hashCode()
            }
            val first = w.chats.associate { it.id to it.messages.size }
            repeat(30) { w = Simulation.advance(w, 24, false).world }
            val news = w.chats.flatMap { c -> c.messages.drop(first[c.id] ?: 0).filter { it.author != w.playerId } }; written += news.size; if (news.isNotEmpty()) campaignsWithWord++
            news.firstOrNull()?.let { opening += it.text }
            // Nobody writes the same thing over and over.
            news.groupBy { it.author to it.text }.forEach { (who, same) -> assertTrue("Kampagne $seed: ${who.second} (${same.size})", same.size <= 3) }
            assertTrue("Kampagne $seed: ${news.size} Nachrichten in 30 Tagen", news.size <= 60)
            around(w).forEach { p -> NpcDay.state(w, p.id)?.let { moods += it.feeling } }
            // The same question to different people.
            val noon = Simulation.advance(w, 14, false).world
            for ((i, p) in around(noon).take(4).withIndex()) {
                val chat = Chats.direct(p.id); val before = noon.chats.find { it.id == chat }?.messages?.size ?: 0
                val said = Simulation.dispatch(noon, SocietyOrder.Say(EntityId("cmd.same-$seed-$i"), noon.playerId, chat, "Wie geht es dir?"))
                assertTrue("$said", said is OrderResult.Applied)
                val answer = Simulation.advance((said as OrderResult.Applied).world, 12, false).world.chats.first { it.id == chat }.messages.drop(before).firstOrNull { it.author == p.id }
                if (answer != null) { asked++; sameQuestion += answer.text }
            }
            val again = SaveCodec.decode(SaveCodec.encode(w)).world
            assertEquals("Name, Bild, Rang und Beziehungen bleiben", w.people.map { listOf(it.id, it.name, it.portrait, it.personality, it.memories) } to w.relationships, again.people.map { listOf(it.id, it.name, it.portrait, it.personality, it.memories) } to again.relationships)
            assertEquals(w.memberships, again.memberships)
        }
        println("MESSWERT | FIGUREN110 | 20 Kampagnen: ${days.size} verschiedene Tagesläufe, ${doing.size} verschiedene Tätigkeiten, ${likes.size} Vorlieben, $written Nachrichten von sich aus in $campaignsWithWord Kampagnen, ${opening.size} verschiedene erste Worte, ${sameQuestion.size} Antworten auf dieselbe Frage bei $asked Befragten, Stimmungen $moods")
        assertTrue("${days.size}", days.size >= 60); assertTrue("${doing.size}", doing.size >= 25); assertTrue("${likes.size}", likes.size >= 40)
        assertTrue("$campaignsWithWord", campaignsWithWord >= 15); assertTrue("${sameQuestion.size} von $asked", sameQuestion.size * 10 >= asked * 3); assertTrue("$moods", moods.size >= 4)
    }
}
