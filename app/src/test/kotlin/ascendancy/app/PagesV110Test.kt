package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The main pages of 1.1.0 as a whole on one very long screen, so that nothing below the edge stays unseen. The pictures are for looking at, the assertions keep the order of a page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PagesV110Test : UiFlow(LifePath.JEDI_GENERAL, { w -> CouncilDesk.convene(w).let { it.copy(home = it.home.copy(moments = listOf(SharedMoment(0, it.relationshipsByPerson[it.playerId]!!.first().to, it.player.locationId, Leisure.WALK, MomentMood.SPECIAL, "Ihr seid bis zu den alten Docks gelaufen und habt den Rückweg vergessen.")))) } }) {
    @Test @Config(sdk = [34], qualifiers = "w360dp-h2300dp-xhdpi") fun long() {
        compose.waitUntil(60_000) { idle(); seen("continue_campaign") }; shot("lang-start"); enter(); shot("lang-heute")
        tab("nav_PROFILE"); shot("lang-person"); tap("open_quarters"); shot("lang-privat"); tap("home_invite"); shot("lang-privat-einladen"); tap("home_place"); shot("lang-privat-wohnen"); back()
        tab("nav_HOLONET"); shot("lang-chats"); tag("contacts_Menschen").performClick(); compose.waitForIdle(); shot("lang-menschen"); tag("contacts_Chats").performClick(); compose.waitForIdle()
        val near = world.let { w -> w.relationshipsByPerson[w.playerId]!!.maxBy { it.trust + it.sympathy }.to }; tap("near_${near.value}"); shot("lang-gespraech"); tap("chat_head"); shot("lang-akte"); back(); back()
        tab("nav_MANAGE"); shot("lang-kommando")
    }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h2300dp-xhdpi") fun creation() {
        compose.waitUntil(60_000) { idle(); seen("continue_campaign") }; tap("new_campaign"); tap("templates"); shot("lang-karriere"); tap("v1.JEDI_GENERAL"); shot("lang-figur")
        tap("setup_CIRCLE"); shot("lang-begleitung-wahl"); tap("role_PADAWAN"); field("Vorname").performTextInput("Lina"); field("Nachname").performTextInput("Vale"); compose.waitForIdle()
        compose.waitUntil(30_000) { idle(); seen("day_one_0") }; shot("lang-begleitung-padawan"); tap("role_PADAWAN"); tap("role_FRIEND"); compose.waitUntil(30_000) { idle(); seen("day_one_0") }; Thread.sleep(800); idle(); shot("lang-begleitung-freund"); tap("setup_DOSSIER"); shot("lang-startakte")
    }
    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasContentDescription(label))
}
