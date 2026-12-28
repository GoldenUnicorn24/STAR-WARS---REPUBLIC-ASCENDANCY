package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * Saves of 0.4.4 (the last signed build), 0.5.0, 0.6.0, 0.7.0, 0.8.0, 1.0.0, 1.1.0, 1.2.0, and 1.3.1 (1.4.0 writes the same bytes), each written by the code of that version itself. Every one of them is opened, loses nothing,
 * goes on for three months and knows what is new in 1.0.0. The files come from tools/legacy/WriteReleaseSaves.kt.
 */
class ReleaseSavesV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.after-${serial++}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun bytes(name: String) = GZIPInputStream(checkNotNull(javaClass.classLoader!!.getResourceAsStream("legacy/$name-campaign.json.gz")) { name }).use { it.readBytes() }

    @Test fun everyReleasedVersionGoesOn() {
        for (name in listOf("v044", "v050", "v060", "v070", "v080", "v100", "v110", "v120", "v131")) {
            val raw = bytes(name); val text = raw.decodeToString().replace("\\\"", "\""); val opened = SaveCodec.decode(raw); var w = opened.world; SaveCodec.validate(w); val mira = Encounters.companion; val fleet = EntityId("fleet.first"); val chat = Chats.direct(mira)
            // What the old file says about the own life is what the new version shows.
            assertEquals(name, "Ari Sol", w.player.name); assertEquals("Mira Vale", w.peopleById.getValue(mira).name); assertTrue("$name: die Beziehung bleibt", w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == mira })
            val told = w.chats.single { it.id == chat }.messages; assertTrue("$name: ${told.size} Nachrichten", told.size >= 6 && told.all { it.text.take(24).substringBefore('"') in text }); assertTrue("$name: Gefechtsberichte", w.battleReports.isNotEmpty())
            val ships = w.shipsByFleet.getValue(fleet).map { it.id }; assertTrue(ships.all { "\"${it.value}\"" in text }); val faces = w.people.filter { it.portrait != null && "\"${it.portrait!!.value}\"" in text }.associate { it.id to it.portrait }; val money = w.account.balance; assertTrue("$name: Kontostand ${money.credits}", "${money.credits}" in text)
            assertTrue("$name: der Neubau liegt noch in der Werft", w.orders.any { it.accountId == w.account.id }); assertEquals("zweimal lesen gibt dasselbe", w, SaveCodec.decode(SaveCodec.encode(w)).world)
            val start = w.hour; val open = w.fleet(fleet).voyage; while (w.hour < start + 90 * 24) w = Simulation.advance(w, 96, false).world.let { if (it.hour % 240 < 96) SaveCodec.decode(SaveCodec.encode(it)).world else it }
            SaveCodec.validate(w); if (open != null) assertNotEquals("$name: der Flug ist angekommen", open.id, w.fleet(fleet).voyage?.id); for ((person, face) in faces) assertEquals("$name: ${person.value} behält das Gesicht", face, w.peopleById.getValue(person).portrait)
            assertTrue("$name: kennt den Ausschuss", w.council.members.isNotEmpty() || CouncilDesk.convene(w).council.members.isNotEmpty())
            w = w.copy(council = CouncilDesk.convene(w).council); val need = CouncilDesk.places(w, MotionKind.INFRASTRUCTURE).firstOrNull(); if (need != null && CouncilDesk.check(w, CouncilDesk.draft(w, MotionKind.INFRASTRUCTURE, need.id, MotionScale.SMALL)) == null) w = w.run(CouncilOrder.Propose(id(), w.playerId, MotionKind.INFRASTRUCTURE, need.id, MotionScale.SMALL))
            // What 1.1 has added works in an old campaign too: a day for everybody, a place to live, an aim for every side, a price list that is valid again.
            assertTrue("$name: Tagesablauf", w.people.filter { it.id != w.playerId && it.id !in w.hidden }.take(20).all { NpcDay.now(w, it.id) != null }); assertTrue(w.factions.filter { it.allegiance != Allegiance.NEUTRAL }.all { Strategy.of(w, it.id).facts.isNotEmpty() })
            if (HomeDesk.block(w, HomeKind.ROOM) == null) { w = w.run(HomeOrder.Move(id(), w.playerId, HomeKind.ROOM)); assertEquals(HomeKind.ROOM, w.home.residence?.kind); assertEquals(w.home, SaveCodec.decode(SaveCodec.encode(w)).world.home) }
            println("MESSWERT | MIGRATION $name | Format ${Regex("\"version\":(\\d+)").find(text)?.groupValues?.get(1)} | Tag ${start / 24} → ${w.hour / 24} | Schiffe ${ships.size} | Nachrichten ${told.size} | Geschichten ${w.tales.size} | Anträge ${w.council.motions.size}")
        }
    }
}
