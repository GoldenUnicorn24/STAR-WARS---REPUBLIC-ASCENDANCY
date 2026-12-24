package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.TaleDesk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun WorldState.rebuilding(): WorldState { val place = EntityId("system.naboo"); val who = Commons.engineer(this)
    return copy(nextId = nextId + 1, visited = systems.associate { it.id to hour }, systems = systems.map { if (it.id == place) it.copy(economy = it.economy!!.copy(infrastructure = 48, security = 58)) else it },
        tales = listOf(Tale(EntityId("tale.run.$nextId"), TaleKind.REBUILD, who, place, hour, "Infrastruktur in Naboo: 48 %.", "plan", hour, hour + 96, true))) }
private object Commons { fun engineer(w: WorldState) = w.people.first { it.factionId == w.player.factionId && it.id != w.playerId && it.age >= 21 && !it.isClone && CanonRegister.forPerson(it.id) == null && it.id !in w.unmet && it.portrait != null }.id }

/** A story from the page Today over three decisions and the time between them to its end, by touch. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TaleUiTest : UiFlow(LifePath.CITIZEN, { it.rebuilding() }) {
    private fun tale() = world.tales.first { it.kind == TaleKind.REBUILD }
    @Test fun theRebuildingFromTheFirstCardToTheEnd() {
        enter(); listed("tale_card"); shot("geschichte-01-heute"); tap("tale_open"); tag("tale_file")
        for (c in TaleDesk.page(world, tale()).choices) compose.onAllNodesWithText(c.text).assertCountEquals(1)
        shot("geschichte-02-entscheidung"); tap("tale_hafen"); settle { tale().chapter == "geld" }
        reads("tale_konto", "Dazu fehlt dir ein Dienstkonto."); shot("geschichte-03-geld"); tap("tale_spenden"); settle { tale().chapter == "spenden" }
        shot("geschichte-04-unterwegs"); wait("tale_skip") { tale().let { !it.open || it.asks } }
        if (tale().open) { assertEquals("stoerung", tale().chapter); shot("geschichte-05-stockt"); tap("tale_mitreden"); settle { !tale().open } }
        tag("tale_result").performScrollTo().assert(hasText(tale().result, substring = true)); shot("geschichte-06-ende")
        back(); overview(); tap("tales_closed"); compose.onAllNodesWithTag("tale_row").onFirst().assertExists()
        // What happened stands in the chronicle as well, under the same words.
        assertTrue(world.chronicle.searchable().any { tale().result == it.effect })
    }
}
