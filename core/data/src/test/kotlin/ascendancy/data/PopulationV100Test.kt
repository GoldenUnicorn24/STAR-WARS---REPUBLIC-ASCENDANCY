package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Twenty new careers with fixed seeds: who lives in them, what differs from one to the next, and what never may. */
class PopulationV100Test {
    private fun world(seed: Long, path: LifePath = LifePath.entries[(seed % LifePath.entries.size).toInt()]) = OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander(), seed * 7_919)
    private fun Person.invented() = CanonRegister.forPerson(id) == null

    @Test fun twentyCareersHaveTheirOwnPeople() {
        val worlds = (1L..20L).associateWith { world(it, LifePath.COMMANDER) }; val first = worlds.getValue(1L)
        for ((seed, w) in worlds) {
            SaveCodec.validate(w); assertEquals("gleicher Startwert, gleiche Menschen", w, world(seed, LifePath.COMMANDER)); assertEquals(w.people.size, w.people.map { it.id }.distinct().size)
            assertEquals("Lauf $seed: Namen ohne Dopplung", w.people.size, w.people.map { it.name }.distinct().size)
            assertTrue("Startwert steht im Spielstand", SaveCodec.decode(SaveCodec.encode(w)).world.let { it.seed == w.seed && it.people == w.people })
            for (p in w.people) { val face = p.portrait?.value.orEmpty()
                if (!p.invented()) { assertFalse("${p.name} bekommt kein erfundenes Gesicht", face.startsWith("portrait.pool")); continue }
                if (p.id == w.playerId) continue
                assertTrue("${p.name} ist ${p.age}", p.age in 16..90); val known = PortraitAssignments.faces.find { it.id.value == face } ?: continue
                val ranks = w.membershipsByPerson[p.id].orEmpty().mapNotNull { w.ranksById[it.rankId] }; val side = w.factions.first { it.id == p.factionId }.allegiance
                assertTrue("${p.name}: $face passt nicht zu ${ranks.map { it.name }}", when (known.group) { "jedi" -> ranks.any { it.track == ServiceTrack.JEDI }; "cis" -> side == Allegiance.SEPARATIST; "navy" -> ranks.any { it.track == ServiceTrack.NAVY }; "army" -> ranks.any { it.track == ServiceTrack.ARMY }; else -> true })
                assertTrue("${p.name} (${p.gender}) mit $face", CharacterGrammar.fromGender(p.gender).label.startsWith(if (known.gender == "female") "Weib" else "Männ", true)) }
            for (m in w.memberships) { val rank = w.ranksById[m.rankId]; val holder = w.peopleById.getValue(m.personId); assertTrue("${holder.name}: ${rank?.name} mit ${holder.age}", !holder.invented() || holder.id == w.playerId || rank == null || rank.level < 60 || holder.age >= 25) }
        }
        // From one career to the next almost everybody without a written part is somebody else. Known figures and the written cast stay who they are.
        val pool = first.people.filter { it.id.value.startsWith("person.roster-") }; assertTrue(pool.size >= 100)
        val shares = worlds.values.drop(1).map { w -> pool.count { w.peopleById.getValue(it.id).name != it.name } * 100 / pool.size }
        val faces = worlds.values.flatMap { w -> w.people.filter { it.invented() }.mapNotNull { it.portrait?.value } }.filter { it.startsWith("portrait.pool") }.toSet()
        val most = worlds.values.map { w -> w.people.filter { it.portrait?.value?.startsWith("portrait.pool") == true }.groupingBy { it.portrait }.eachCount().values.max() }
        println("BEVÖLKERUNG | ${first.people.size} Menschen, ${pool.size} frei besetzt | andere Namen als im ersten Lauf: ${shares.min()} bis ${shares.max()} % | Poolgesichter in Gebrauch ${faces.size} von ${PortraitAssignments.faces.size} | ein Gesicht höchstens ${most.min()} bis ${most.max()} mal je Lauf")
        assertTrue("$shares", shares.min() >= 85); assertTrue("${PortraitAssignments.faces.map { it.id.value } - faces}", faces.size >= PortraitAssignments.faces.size - 2)
        for (p in first.people.filter { !it.invented() }) assertTrue(p.name, worlds.values.all { it.peopleById[p.id]?.name == p.name })
    }

    /** People get older, are promoted and fall out, but nobody vanishes from the record, and a loaded career keeps its faces. */
    @Test fun aYearKeepsEverybodyOnRecord() {
        for (seed in listOf(3L, 11L, 14L)) { val start = world(seed); var w = start; while (w.hour < 365 * 24) w = Simulation.advance(w, 96, false).world.let { if (it.hour % (30 * 24) < 96) SaveCodec.decode(SaveCodec.encode(it)).world else it }
            SaveCodec.validate(w); assertTrue(w.people.map { it.id }.containsAll(start.people.map { it.id }))
            for (p in start.people) { val now = w.peopleById.getValue(p.id); assertEquals(p.portrait, now.portrait); assertEquals(p.name, now.name) }
            println("BEVÖLKERUNG | Jahr, Lauf $seed | Ränge geändert ${start.memberships.count { m -> w.memberships.any { it.personId == m.personId && it.organizationId == m.organizationId && it.rankId != m.rankId } }}, Ämter neu besetzt ${w.appointments.count { a -> start.appointments.none { it.id == a.id } }}") }
    }
}
