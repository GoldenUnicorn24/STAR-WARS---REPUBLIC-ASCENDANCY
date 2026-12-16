package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.CommandDesk.Area
import org.junit.Assert.*
import org.junit.Test

class CommandDeskTest {
    private fun world(path: LifePath) = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander())
    private fun WorldState.area(area: Area) = CommandDesk.entries(this).find { it.area == area }

    @Test fun jediGeneralHasOrderAndMilitaryAreas() {
        val w = world(LifePath.JEDI_GENERAL)
        assertNotNull(w.area(Area.ORDER))
        for (area in listOf(Area.FLEETS, Area.GROUND, Area.YARDS, Area.TRAINING, Area.PERSONNEL, Area.SUPPLY, Area.BUDGET, Area.OPERATIONS))
            assertNull("$area", w.area(area)!!.missing)
        assertEquals("bis 20 Tsd. je Auftrag", w.area(Area.BUDGET)!!.summary)
    }

    @Test fun citizenAndPadawanGetReasonsInsteadOfControls() {
        for (path in listOf(LifePath.CITIZEN, LifePath.PADAWAN)) {
            val w = world(path)
            assertEquals(path == LifePath.PADAWAN, w.area(Area.ORDER) != null)
            for (area in listOf(Area.FLEETS, Area.GROUND, Area.YARDS, Area.BUDGET, Area.OPERATIONS)) assertFalse("$path $area", w.area(area)!!.missing.isNullOrBlank())
        }
    }

    /** An area is open exactly when the simulation would accept orders there. */
    @Test fun everyAreaMatchesTheRealAuthority() {
        for (path in LifePath.entries) {
            val w = world(path)
            val me = w.playerId
            assertEquals(path.key, w.fleets.any { w.canCommand(me, it) && w.responsibilities(me).any { d -> it in d.fleets } }, w.area(Area.FLEETS)!!.missing == null)
            assertEquals(path.key, w.shipyards.any { w.canCommission(me, it) }, w.area(Area.YARDS)!!.missing == null)
            assertEquals(path.key, w.groundFormations.any { w.canCommandGround(me, it) }, w.area(Area.GROUND)!!.missing == null)
        }
    }

    @Test fun agendaAlwaysNamesOneLeadingMatter() {
        for (path in LifePath.entries) {
            val matters = Agenda.of(world(path))
            assertEquals(matters.distinct(), matters)
            assertEquals(path.key, Agenda.Matter.SITUATION, matters.last())
        }
        assertEquals(Agenda.Matter.OFFER, Agenda.of(world(LifePath.JEDI_GENERAL)).first())
    }
}
