package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emulator check of the Einsatzverband file with real pointer taps only (performClick injects touch events).
 * No semantics actions. Creates a task force with its own name and emblem, then renames it.
 */
@RunWith(AndroidJUnit4::class)
class TaskForceDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            instrumentation.targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking { ascendancy.data.CampaignRepository(instrumentation.targetContext).apply { writePreference("intro", "done"); close() } }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private val world get() = checkNotNull(vm.world.value)
    private fun active() = world.taskForces.filter { it.status != TaskForceStatus.DISSOLVED && it.factionId == world.player.factionId }

    @Test fun createWithOwnNameAndRenameWithRealTaps() {
        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tap("new_campaign")
        waitTag("templates")
        tap("templates")
        waitTag("v1.COMMANDER")
        tap("v1.COMMANDER")
        compose.onNode(hasSetTextAction() and hasText("Name")).performScrollTo().performTextInput("Ari Sol")
        Espresso.closeSoftKeyboard()
        tap("origins_begin")
        Thread.sleep(400)
        waitTag("origins_launch_campaign")
        tap("origins_launch_campaign")
        compose.waitUntil(45_000) { vm.world.value != null }
        settle()

        val fleet = world.fleets.first { world.canCommand(world.playerId, it) }
        tap("nav_MANAGE")
        settle()
        // The unit and the fleet share their name in the chain of command. The row of the fleet has its own mark.
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("fleet_card_${fleet.id.value}")); compose.onAllNodesWithTag("fleet_card_${fleet.id.value}").onFirst().performClick()
        settle()
        compose.filePage("Verwaltung")
        scrollToTag("military_command_section")
        compose.fleetOffice("FORCE")

        tap("create_taskforce")
        scrollToTag("taskforce_create_form")
        type("tf_create_name", "Speerspitze Kuat")
        type("tf_create_designation", "TF-7")
        clickText("Sternenlanze")
        Espresso.closeSoftKeyboard()
        // Real tap on the primary button, also while the notice of an earlier order may still lie over it.
        tap("tf_create_submit")
        settle { active().any { it.name == "Speerspitze Kuat" } }
        val created = active().single { it.name == "Speerspitze Kuat" }
        assertEquals("TF-7", created.designation)
        assertEquals(TaskForceEmblem.STAR_LANCE, created.emblem)
        val key = created.id.value

        tap("tf_rename_open_$key")
        scrollToTag("tf_rename_editor_$key")
        field("tf_rename_${key}_name").performTextReplacement("Wölfe von Christophsis")
        Espresso.closeSoftKeyboard()
        clickText("Wolfsrudel")
        tap("tf_rename_submit_$key")
        settle { active().singleOrNull { it.id == created.id }?.name == "Wölfe von Christophsis" }
        val renamed = active().single { it.id == created.id }
        assertEquals(TaskForceEmblem.WOLF_PACK, renamed.emblem)
        assertTrue(created.id == renamed.id)
    }

    private fun field(tag: String) = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)

    private fun type(tag: String, text: String) {
        scrollToTag(tag)
        field(tag).performTextReplacement(text)
        compose.waitForIdle()
    }

    private fun clickText(text: String) {
        compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        waitTag(tag)
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun waitTag(tag: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun scrollToTag(tag: String) {
        waitTag(tag)
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.waitForIdle()
    }

    private fun settle(until: () -> Boolean = { !vm.busy }) {
        compose.waitUntil(30_000) { until() }
        compose.waitForIdle()
    }
}
