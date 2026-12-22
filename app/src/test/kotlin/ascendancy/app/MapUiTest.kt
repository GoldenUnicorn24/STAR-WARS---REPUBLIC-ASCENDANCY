package ascendancy.app

import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The map from a layer to a flight that is taken back, own notes, a quick order at the yard and the contact filters. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-420dpi")
class MapUiTest : UiFlow(LifePath.COMMANDER) {
    @Test fun layersRouteNoteAndTurningBack() {
        enter(); tab("nav_GALAXY"); tag("map_filter_toggle").performClick(); compose.waitForIdle(); tap("layer_front"); assertTrue("front" in vm.hiddenLayers); tap("layer_front"); assertFalse("front" in vm.hiddenLayers); tap("map_legend"); shot("karte-02-ebenen")
        tag("map_filter_toggle").performClick(); compose.waitForIdle(); shot("karte-01-galaxis")
        val fleet = world.fleets.first { world.attended(it) && it.voyage == null }
        val goal = world.systems.filter { it.id != fleet.systemId }.mapNotNull { s -> (Rules.flight(world, world.playerId, fleet.id, s.id) as? Quote.Available)?.let { s to it.value.hours } }.filter { it.second > 20 }.minBy { it.second }.first
        tag("map_search_toggle").performClick(); compose.waitForIdle(); tag("system_query").performTextInput(goal.name); compose.waitForIdle(); tag("system_result.${goal.id.value}").performClick(); compose.waitForIdle(); tag("system_intel")
        tap("note_edit"); tag("note_text"); compose.onNode(hasSetTextAction() and (hasTestTag("note_text") or hasAnyAncestor(hasTestTag("note_text")))).performTextInput("Tankstopp für die Rückreise"); tap("note_save"); settle { world.systemNotes[goal.id] == "Tankstopp für die Rückreise" }; tag("system_note").performScrollTo(); shot("karte-03-notiz")
        compose.runOnIdle { vm.submit { id, actor -> Order.Move(id, actor, fleet.id, goal.id) } }; settle { world.fleet(fleet.id).voyage != null }; back()
        compose.runOnIdle { vm.skipTo(world.hour + 6) }; settle { world.hour >= 6 }; tag("map_search_toggle").performClick(); compose.waitForIdle(); shot("karte-05-unterwegs"); compose.onAllNodes(hasContentDescription(fleet.name)).onFirst().performClick(); compose.waitForIdle(); tap("fleet_turn"); settle { world.fleet(fleet.id).voyage?.legs?.let { it.first() == it.last() } == true }; shot("karte-04-umkehr")
    }

    @Test fun aShipInThreeTapsAndContactsByQuestion() {
        enter(); tab("nav_MANAGE"); compose.onNode(hasText("Produktion") and hasClickAction()).performClick(); compose.waitForIdle(); shot("werft-01-schnellauftrag")
        val before = world.orders.size; val row = compose.onAllNodes(SemanticsMatcher("Schnellauftrag") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("fast_") == true }); row.onFirst().performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("Bauauftrag verbindlich erteilen").performClick(); settle { world.orders.size > before }
        tab("nav_HOLONET"); tag("contacts_Menschen").performClick(); compose.waitForIdle(); tap("people_more"); tap("people_ready"); compose.onNodeWithTag("pick_Dienstlich").performScrollTo().performClick(); compose.waitForIdle(); shot("kontakte-01-filter")
        val shown = compose.onAllNodes(SemanticsMatcher("Person") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith("person_") == true }).fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag].removePrefix("person_") }
        assertTrue(shown.all { ChatDesk.reachable(world, EntityId(it)) }); tap("people_reset")
    }
}
