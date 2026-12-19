package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.ChatDesk
import ascendancy.simulation.Intent
import org.junit.Assert.*
import org.junit.Test

class AscendancyIntentEngineTest {
    private val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
    private val officer = ChatDesk.staff(world).first()
    private val chat = Chat(Chats.direct(officer.id), ChatKind.DIRECT, officer.name, setOf(officer.id))

    @Test fun recognizesTargetAndTimeAcrossClauses() {
        val result = AscendancyIntentEngine.read(world, chat,
            "Bereite bitte die Flotte vor. Wir brechen übermorgen nach Kamino auf.").single()
        assertEquals(Intent.MISSION, result.intent)
        assertEquals(EntityId("system.kamino"), result.system)
        assertEquals(56L, result.executeHour)
        assertNull(result.actionBlock)
    }

    @Test fun aNegatedOrAmbiguousRequestCannotPrepareAnOrder() {
        val denied = AscendancyIntentEngine.read(world, chat, "Bereite bitte die Flotte vor. Wir brechen morgen nicht nach Kamino auf.").single()
        assertEquals(Intent.MISSION, denied.intent)
        assertNotNull(denied.actionBlock)

        val ambiguous = AscendancyIntentEngine.read(world, chat, "Verlege die Flotte nach Naboo oder Anaxes.").single()
        assertEquals(Intent.MISSION, ambiguous.intent)
        assertTrue(ambiguous.actionBlock.orEmpty().contains("oder"))
    }

    @Test fun aContextualDestinationStillWorks() {
        val previous = chat.copy(context = ChatContext(system = EntityId("system.naboo")))
        val result = AscendancyIntentEngine.read(world, previous, "Verleg die Flotte dorthin.").single()
        assertEquals(Intent.MISSION, result.intent)
        assertEquals(EntityId("system.naboo"), result.system)
    }
}
