package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Garrisons: who has one, why, how many, and who pays. */
class DefenceTest {
    private val start = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
    private fun WorldState.days(n: Int): WorldState { var w = this; repeat(n) { w = Simulation.advance(w, 24, false).world }; return w }

    @Test fun everyWorldOfTheWarIsDefendedAsItDeserves() {
        val w = start; SaveCodec.validate(w)
        for (s in w.systems) {
            val c = SystemControl.of(w, s.id)
            val neutral = w.factions.first { it.id == s.controllerId }.allegiance == Allegiance.NEUTRAL
            if (neutral) assertEquals(0, c.wanted) else assertTrue("${s.name}: ${c.squads}/${c.wanted}", c.squads >= c.wanted)
        }
        val war = w.systems.map { SystemControl.of(w, it.id) }.filter { it.wanted > 0 }
        for ((kind, list) in war.groupBy { it.kind }.toSortedMap()) println("MESSWERT | GARNISONEN | ${kind.label} | ${list.size} Welten | Soll ${list.minOf { it.wanted }}–${list.maxOf { it.wanted }} | Ist ${list.minOf { it.squads }}–${list.maxOf { it.squads }}")
        fun squads(id: String) = SystemControl.of(w, EntityId("system.$id")).squads
        assertEquals(DefenceClass.CAPITAL, Defence.classOf(w, w.system(EntityId("system.coruscant"))))
        assertTrue("not every world is a fortress", squads("coruscant") > squads("ryloth") && squads("sarrish") in 1..3)
        assertTrue(w.groundFormations.filter { it.garrison }.all { it.embarkedFleetId == null && it.organizationId in w.organizationsById })
        // The same campaign begins the same way, and nobody gets a second garrison.
        assertEquals(w.groundFormations, Defence.install(w).groundFormations)
    }

    @Test fun aGarrisonStaysWhereItIs() {
        val g = start.groundFormations.first { it.garrison }
        for (f in start.fleets) assertNotNull(MilitaryRules.embarkFormation(start.copy(groundFormations = start.groundFormations.map { if (it.id == g.id) it.copy(systemId = f.systemId, organizationId = f.organizationId!!) else it }), start.playerId, g.id, f.id))
    }

    @Test fun lossesAreReplacedFromTrainingAndBudget() {
        val g = start.groundFormations.first { it.garrison && it.systemId.value == "system.mon-cala" || it.garrison && it.systemId.value == "system.kashyyyk" }
        val worn = start.copy(groundFormations = start.groundFormations.map { if (it.id == g.id) it.copy(units = emptyMap()) else it })
        assertEquals(0, worn.days(1).formationsById.getValue(g.id).totalElements)
        var ordered = false; var later = worn
        repeat(60) { later = later.days(1); ordered = ordered || later.trainingOrders.any { it.targetFormationId == g.id } }
        SaveCodec.validate(later)
        val now = later.formationsById[g.id]
        assertTrue("${now?.totalElements}", (now?.totalElements ?: 0) > 0 || later.system(g.systemId).controllerId != g.factionId)
        assertTrue("trained, not conjured up", ordered)
    }

    @Test fun aConqueredWorldGetsItsOwnGarrison() {
        val place = start.groundFormations.first { it.garrison && start.system(it.systemId).strategicValue < 80 && start.factions.first { f -> f.id == it.factionId }.allegiance == Allegiance.REPUBLIC }.systemId
        val enemy = start.factions.first { it.allegiance == Allegiance.SEPARATIST }.id
        val taken = start.copy(systems = start.systems.map { if (it.id == place) it.copy(controllerId = enemy) else it }, groundFormations = start.groundFormations.filterNot { it.garrison && it.systemId == place })
        val next = taken.days(12); SaveCodec.validate(next)
        assertTrue(next.system(place).controllerId != enemy || Defence.of(next, place, enemy) != null || next.blockades.isNotEmpty() && place in next.blockades)
    }
}
