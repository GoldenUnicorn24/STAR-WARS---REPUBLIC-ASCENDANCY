package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Every path that can be chosen has an early, a middle and a late step, and each of them is reached over the ordinary orders. */
class CareersV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.career-${serial++}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also(SaveCodec::validate)
    private fun start(path: LifePath) = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())).let { w -> if (w.servicePlan.firstDay != null) w.run(ServiceOrder.CloseDay(id(), w.playerId)) else w }
    private fun WorldState.posts() = appointmentsByPerson[playerId].orEmpty().filter { it.active(hour) }.mapNotNull { positionsById[it.positionId] }
    /** What years of good service leave behind, so that the step itself is tested and not the waiting. */
    private fun WorldState.proven(level: Int): WorldState { var w = this; while (w.hour < 4_350) w = Simulation.advance(w, 96, false).world; return w.tried(level) }
    private fun WorldState.tried(level: Int) = copy(people = people.map { if (it.id == playerId) it.copy(condition = it.condition.copy(experience = 70, reputation = 40, stress = 10, health = 100), skills = CharacterSkills(it.skills.scores + mapOf(Skill.LEADERSHIP to level, Skill.ADMINISTRATION to level))) else it },
        memberships = memberships.map { if (it.personId == playerId) it.copy(assessment = 84) else it }, relationships = relationships.map { if (it.id.value == "rel.origin.mentor-player") it.copy(trust = maxOf(it.trust, 40)) else it }, service = service.copy(active = null, serial = maxOf(service.serial, 20), successes = 12, passed = service.passed + DutyKind.entries))

    @Test fun everyPathHasThreeSteps() {
        val lines = mutableListOf<String>()
        for (path in LifePath.entries) {
            var w = start(path); val early = w.posts().first(); val steps = mutableListOf(early.name)
            if (early.kind == PositionKind.LEAD) {
                // Prepared leaders begin late. Their next steps are responsibility and, for the first command, the sector.
                assertTrue("$path führt", w.responsibilities(w.playerId).any { it.military }); lines += "$path: beginnt in Führung (${early.name})"; continue
            }
            w = w.proven(85)
            if (path == LifePath.DELEGATE) { lines += "$path: ${w.council.seat.label}, danach Mitglied und Vorsitz (eigener Test)"; assertEquals(CouncilSeat.ADVISER, w.council.seat); assertEquals("position.council-clerk", early.id.value); assertNotNull("ein erster Auftrag wartet", DutyDesk.current(start(path))); assertTrue("Kontakte vom ersten Tag an", start(path).relationshipsByPerson[w.playerId].orEmpty().size >= 2); assertTrue(w.responsibilities(w.playerId).none { it.military }); continue }
            ServiceReview.all(w).firstOrNull()?.let { r -> assertNull("$path: ${r.reason}", r.reason); w = w.run(SocietyOrder.Review(id(), w.playerId, r.position.id)).reload(); steps += r.position.name; w = w.tried(85) }
            val c = SuccessionDesk.chances(w).firstOrNull(); if (c == null || path == LifePath.JEDI_GENERAL) { if (path == LifePath.JEDI_GENERAL) { assertTrue("zwei Leitungen zugleich gibt es nicht: ${c?.needs}", c == null || !c.open); lines += "$path: ${steps.joinToString(" → ")} mit militärischem Mandat"; continue }; fail("$path: kein später Schritt nach $steps, ${w.posts().map { it.name }}") }
            assertTrue("$path: ${c!!.needs.filter { !it.met }}", c.open); val before = c.holder
            w = w.run(SuccessionOrder.Stand(id(), w.playerId, c.post.id, Pledge.CONTINUITY)).reload()
            while (w.succession!!.won == null) w = Simulation.advance(w, 48, false).world
            assertEquals("$path: ${w.succession}", true, w.succession!!.won); w.appointments.filter { w.positionsById[it.positionId]?.exclusive == true }.groupBy { it.personId }.filter { it.value.size > 1 }.let { assertTrue("$path zwei Führungsposten: $it", it.isEmpty()) }; w = w.reload(); steps += c.post.name
            assertTrue("$path hält die Stelle", w.posts().any { it.name == c.post.name && it.organizationId == c.post.organizationId }); assertTrue(w.posts().none { it.id == early.id })
            if (before != null) assertTrue("${before.name} bleibt, nur ohne Amt", w.peopleById.containsKey(before.id) && w.appointmentsByPerson[before.id].orEmpty().none { it.positionId == c.post.id })
            lines += "$path: ${steps.joinToString(" → ")}"; assertTrue("$path: $steps", steps.size >= 3)
            SaveCodec.validate(Simulation.advance(w, 96, false).world)
        }
        lines.forEach { println("LAUFBAHN | $it") }
    }

    @Test fun aBeginnerCannotTakeOverAndALossIsNotTheEnd() {
        val w = start(LifePath.MILITIA); val c = SuccessionDesk.chances(w).firstOrNull()
        if (c != null) { assertFalse(c.open); assertEquals(Rejection.QUALIFICATIONS, (Simulation.dispatch(w, SuccessionOrder.Stand(id(), w.playerId, c.post.id, Pledge.REFORM)) as OrderResult.Refused).reason) }
        var weak = w.proven(20); ServiceReview.all(weak).firstOrNull()?.let { weak = weak.run(SocietyOrder.Review(id(), weak.playerId, it.position.id)) }
        val chance = SuccessionDesk.chances(weak).first(); assertTrue("${chance.needs}", chance.open); val post = weak.posts().single()
        var lost = weak.run(SuccessionOrder.Stand(id(), weak.playerId, chance.post.id, Pledge.REFORM)); assertEquals(Rejection.ALREADY_EXISTS, (Simulation.dispatch(lost, SuccessionOrder.Stand(id(), lost.playerId, chance.post.id, Pledge.PEOPLE)) as OrderResult.Refused).reason)
        while (lost.succession!!.won == null) lost = Simulation.advance(lost, 48, false).world
        println("LAUFBAHN | verloren: ${lost.succession!!.result}"); assertEquals(false, lost.succession!!.won); assertEquals("der eigene Posten bleibt", post.id, lost.posts().single().id); assertFalse("erst nach einer Pause", SuccessionDesk.chances(lost).first().open)
        SaveCodec.validate(lost)
    }

    /** A knight of the order with a general's mandate: two offices, two ranks, each with its own rights. */
    @Test fun orderAndArmyTogether() {
        val w = start(LifePath.JEDI_GENERAL); val tracks = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId]?.track }
        assertTrue("$tracks", ServiceTrack.JEDI in tracks && ServiceTrack.COMMAND in tracks); assertEquals(2, w.posts().size); assertTrue(w.fleets.any { w.canCommand(w.playerId, it) })
        assertEquals("ein Mandat gibt keine Stimme", false, CouncilDesk.voice(w.copy(council = w.council.copy(seat = CouncilSeat.MEMBER))))
    }
}
