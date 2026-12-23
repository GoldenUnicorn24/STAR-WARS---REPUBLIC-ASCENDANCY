package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The three decisions that are new in 1.1.0. Each one approved and refused, with what it really changes, through reload and the same clock the app uses. */
class CouncilV110Test {
    private var serial = 0
    private fun id() = EntityId("cmd.council11-${serial++}")
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { SaveCodec.validate(it); assertEquals(council, it.council) }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.until(days: Int, done: (WorldState) -> Boolean): WorldState { var w = this; val end = hour + days * 24L
        while (!done(w) && w.hour < end) w = Simulation.advance(w, 6, false).world
        assertTrue("nicht erreicht nach $days Tagen: ${w.council.motions.lastOrNull()}", done(w)); return w.also(SaveCodec::validate) }
    private fun start(): WorldState = CouncilDesk.convene(OpeningScenario.create(LifePath.DELEGATE.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())).let { w ->
        w.copy(council = w.council.copy(seat = CouncilSeat.MEMBER, influence = 45, passed = 3), people = w.people.map { if (it.id == w.playerId) it.copy(skills = CharacterSkills(it.skills.scores + mapOf(Skill.DIPLOMACY to 70, Skill.POLITICS to 70, Skill.ADMINISTRATION to 70))) else it }) }
    private fun WorldState.change(pick: (StarSystem) -> Boolean, f: (LocalEconomy) -> LocalEconomy) = copy(systems = systems.map { if (it.economy != null && pick(it)) it.copy(economy = f(it.economy!!)) else it })
    private var mine: EntityId? = null
    private fun WorldState.motion() = council.motions.first { it.id == mine }

    /** From the first word to the result. Talks to as many members as the rules allow, then the day of the vote. */
    private fun carried(from: WorldState, kind: MotionKind, place: EntityId): WorldState { var w = from.run(CouncilOrder.Propose(id(), from.playerId, kind, place, MotionScale.FULL)).reload(); mine = w.council.motions.last().id; val m = w.motion(); assertEquals(kind, m.kind)
        for (member in w.council.members.filter { it.personId != m.sponsorId }.sortedBy { CouncilDesk.stance(w, m, it).score }) for (a in Appeal.entries) { val r = Simulation.dispatch(w, CouncilOrder.Persuade(id(), w.playerId, m.id, member.personId, a)); if (r is OrderResult.Applied) { w = r.world; break } }
        w = w.until(14) { it.motion().step != MotionStep.PREPARING }.reload()
        println("RAT | ${kind.label} | ${w.motion().step} ${w.motion().end} | ${w.motion().votes.map { it.ballot.label + ": " + it.reason }}"); return w }

    @Test fun aProgrammeForARegionLetsAnotherOneWait() {
        val base = start(); val place = base.systems.filter { it.controllerId == base.player.factionId && it.economy != null }.groupBy { it.region }.values.filter { it.size >= 2 }.minBy { it.first().region }.first()
        var w = base.change({ it.region == place.region && it.controllerId == base.player.factionId }) { it.copy(infrastructure = 42) }; val rest = CouncilDesk.waiting(w, w.system(place.id)); assertNotNull(rest); assertNotEquals(place.region, rest)
        val before = w; w = carried(w, MotionKind.REGION, place.id); assertEquals(MotionStep.RUNNING, w.motion().step)
        w = w.until(40) { it.motion().step == MotionStep.LATER }.reload(); println("RAT | Region | ${w.motion().result}")
        val mean = { x: WorldState -> CouncilDesk.region(x, x.system(place.id)).map { it.economy!!.infrastructure }.average() }
        assertTrue("${mean(before)} -> ${mean(w)}", mean(w) > mean(before) + 2); assertTrue("die Region und nicht nur ein Ort", CouncilDesk.region(before, before.system(place.id)).count { s -> w.system(s.id).economy!!.infrastructure > s.economy!!.infrastructure } >= 2)
        // Refused: everything is in order already, and those who would have to wait say so.
        val calm = base.change({ true }) { it.copy(infrastructure = 74) }; val m = CouncilDesk.draft(calm, MotionKind.REGION, place.id, MotionScale.FULL)
        val stances = calm.council.members.map { CouncilDesk.stance(calm, m, it).score }; assertTrue("$stances", CouncilDesk.check(calm, m) != null || stances.average() < before.council.members.map { CouncilDesk.stance(before, CouncilDesk.draft(before, MotionKind.REGION, place.id, MotionScale.FULL), it).score }.average() - 8)
    }

    @Test fun sharingWhatThereIsMovesGoodsAndMakesNone() {
        val base = start(); val own = base.systems.filter { it.controllerId == base.player.factionId && it.economy != null }; val poor = own.sortedBy { it.id.value }.take(3).map { it.id }.toSet()
        var w = base.change({ it.id in poor }) { it.copy(stock = it.stock.copy(alloy = 12, fuel = 12), shortage = true) }.change({ it.controllerId == base.player.factionId && it.id !in poor }) { it.copy(stock = it.stock.copy(alloy = 380, fuel = 380), shortage = false) }
        val place = CouncilDesk.places(w, MotionKind.CONVOYS).first(); val given = CouncilDesk.donors(w, CouncilDesk.short(w, place)).map { it.id }; assertTrue(given.isNotEmpty())
        w = carried(w, MotionKind.CONVOYS, place.id); assertEquals(MotionStep.RUNNING, w.motion().step); val running = w
        w = w.until(30) { it.motion().step == MotionStep.LATER }.reload(); println("RAT | Konvois | ${w.motion().result}")
        assertTrue(CouncilDesk.short(running, running.system(place.id)).any { s -> w.system(s.id).economy!!.stock.alloy > s.economy!!.stock.alloy + 10 })
        // Nobody has anything to spare: it is not even brought in, and the reason is said.
        val empty = base.change({ true }) { it.copy(stock = it.stock.copy(alloy = 20, fuel = 20), shortage = true) }
        assertTrue(CouncilDesk.check(empty, CouncilDesk.draft(empty, MotionKind.CONVOYS, place.id, MotionScale.FULL))!!.contains("übrig"))
    }

    @Test fun aYardGrowsByOneDockAndTheTownPaysForIt() {
        var w = start(); val place = CouncilDesk.places(w, MotionKind.YARD).maxBy { it.economy?.infrastructure ?: 0 }; val yard = CouncilDesk.yard(w, place)!!
        w = w.change({ it.id == place.id }) { it.copy(infrastructure = 86, security = 70) }.copy(shipyards = w.shipyards.map { if (it.id == yard.id) it.copy(slots = 1) else it }); w = carried(w, MotionKind.YARD, place.id)
        assertEquals(MotionStep.RUNNING, w.motion().step); assertEquals("erst wenn es fertig ist", 1, w.yardsById.getValue(yard.id).slots); w = w.until(60) { it.motion().step == MotionStep.LATER }.reload()
        println("RAT | Werft | ${w.motion().result}"); assertEquals(2, w.yardsById.getValue(yard.id).slots); assertTrue(w.yardsById.getValue(yard.id).maxQueue > yard.maxQueue)
    }

    /** A refusal is not the end. It leaves a second way, it is remembered, and the second way can be taken. */
    @Test fun aRefusalOpensASecondWayAndIsRemembered() {
        var found = 0
        for (kind in listOf(MotionKind.REGION, MotionKind.CONVOYS, MotionKind.YARD, MotionKind.SUPPLY, MotionKind.INFRASTRUCTURE)) for (scale in MotionScale.entries) {
            val w0 = start().let { it.copy(council = it.council.copy(influence = 0, passed = 0)) }; val place = CouncilDesk.places(w0, kind).lastOrNull() ?: continue
            val r = Simulation.dispatch(w0, CouncilOrder.Propose(id(), w0.playerId, kind, place.id, scale)) as? OrderResult.Applied ?: continue
            mine = r.world.council.motions.last().id; val w = r.world.until(14) { it.motion().step != MotionStep.PREPARING }.reload(); if (w.motion().end != MotionEnd.REJECTED) continue
            val next = CouncilDesk.second(w, w.motion()); println("RAT | abgelehnt | ${kind.label} ${scale} -> ${next?.kind?.label} ${next?.scale}"); if (next == null) { assertEquals("nur nach einem vollen Programm sofort", MotionScale.SMALL, scale); continue }
            found++; assertTrue("nicht dasselbe noch einmal", next.kind != kind || next.scale != scale || next.place != place.id); assertNull(CouncilDesk.check(w, CouncilDesk.draft(w, next.kind, next.place, next.scale)))
        }
        assertTrue("$found Ablehnungen mit einem zweiten Weg", found >= 2)
    }
}
