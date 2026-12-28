package ascendancy.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Captures genuine Android Emulator portrait screenshots of the core RepublicOS 7 screens
 * for before/after visual verification. Pulled into build/emulator-qa/design-qa/ by Gradle.
 */
@RunWith(AndroidJUnit4::class)
class DesignSystemQaDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            instrumentation.targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking {
                ascendancy.data.CampaignRepository(instrumentation.targetContext).apply {
                    writePreference("intro", "done")
                    close()
                }
            }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private val world get() = checkNotNull(vm.world.value)

    @Test
    fun capturePortraitDesignSystemScreens() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(30_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }

        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        // The menu artwork loads asynchronously; the first baseline caught it before it was drawn.
        Thread.sleep(2_500)
        capture("01-main-menu")

        tapTag("new_campaign")
        tapTag("templates")
        tapTag("v1.COMMANDER")
        compose.onNode(hasSetTextAction() and hasText("Name")).performScrollTo().performTextInput("Ari Sol")
        Espresso.closeSoftKeyboard()
        tapTag("origins_begin")
        Thread.sleep(400)
        tapTag("origins_launch_campaign")
        compose.waitUntil(45_000) { vm.world.value != null }
        settle()
        capture("02-today")

        tapTag("nav_PROFILE")
        settle()
        capture("03-profile")

        tapTag("nav_MANAGE")
        settle()
        capture("04-command")

        val fleet = world.fleets.first { world.canCommand(world.playerId, it) }
        // The unit and the fleet share their name in the chain of command. The row of the fleet has its own mark.
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("fleet_card_${fleet.id.value}")); compose.onAllNodesWithTag("fleet_card_${fleet.id.value}").onFirst().performClick()
        settle()
        compose.filePage("Verwaltung")
        compose.fleetOffice("LEAD")
        scrollUntilShown(hasTestTag("designate_flagship"))
        capture("05-fleet-command")

        Espresso.pressBack()
        settle()

        tapTag("nav_HOLONET")
        settle()
        runCatching { tapTag("contacts_Nachrichten") }
        settle()
        capture("06-holonet-news")

        runCatching { tapTag("contacts_Menschen") }
        settle()
        val companion = world.people.firstOrNull { it.id != world.playerId && it.locationId == world.player.locationId && it.id !in world.unmet }
            ?: world.people.first { it.id != world.playerId }
        val listNodes = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes()
        if (listNodes.isNotEmpty()) {
            runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(companion.name, substring = true)) }
        }
        compose.onAllNodesWithText(companion.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Personalakte").fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(600)
        capture("07-companion-dossier")

        // Bring the vitals themselves into view, not only the heading at the bottom edge.
        // Since 1.1 the figures of the condition are folded behind one word.
        scrollUntilShown(hasText("Befinden") and hasClickAction()); compose.onAllNodes(hasText("Befinden") and hasClickAction()).onFirst().performClick(); compose.waitForIdle()
        scrollUntilShown(hasText("Zufriedenheit"))
        capture("07b-companion-vitals")

        scrollUntilShown(hasTestTag("run_mentoring"))
        capture("08-companion-mentoring")

        // Back to the fleet file: stations and task forces.
        Espresso.pressBack()
        settle()
        tapTag("nav_MANAGE")
        settle()
        // The unit and the fleet share their name in the chain of command. The row of the fleet has its own mark.
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("fleet_card_${fleet.id.value}")); compose.onAllNodesWithTag("fleet_card_${fleet.id.value}").onFirst().performClick()
        settle()
        compose.filePage("Verwaltung")
        compose.fleetOffice("STATIONS")
        scrollUntilShown(hasTestTag("toggle_build_station"))
        // Show an actual station row, not only the empty station section.
        if (world.stations.isEmpty()) {
            tapTag("toggle_build_station")
            scrollUntilShown(hasTestTag("confirm_build_station"))
            tapTag("confirm_build_station")
            tapTag("military_confirm_ok")
            settle { world.stations.isNotEmpty() }
        }
        scrollUntilShown(hasText("IM BAU", substring = true) or hasText("Schild aktiv") or hasText("Schild inaktiv"))
        capture("09-stations")

        compose.fleetOffice("FORCE")
        if (activeTaskForces().isEmpty()) {
            scrollUntilShown(hasTestTag("create_taskforce"))
            tapTag("create_taskforce")
            scrollUntilShown(hasTestTag("tf_create_submit"))
            typeField("tf_create_name", "Speerspitze Kuat")
            Espresso.closeSoftKeyboard()
            scrollUntilShown(hasTestTag("tf_create_submit"))
            tapTag("tf_create_submit")
            settle { activeTaskForces().isNotEmpty() }
        }
        val tfKey = activeTaskForces().first().id.value
        scrollUntilShown(hasTestTag("dissolve_tf_$tfKey"))
        capture("10-taskforce-actions")

        Espresso.pressBack()
        settle()
        tapTag("nav_GALAXY")
        settle()
        Thread.sleep(1_500)
        capture("11-galaxy")
    }

    /** Space battle of the Jedi general template, to show the unit labels on the battlefield. */
    @Test
    fun capturePortraitBattleLabels() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(30_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }
        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tapTag("new_campaign")
        tapTag("templates")
        tapTag("v1.JEDI_GENERAL")
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("origins_name_input").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        Espresso.closeSoftKeyboard()
        tapTag("origins_begin")
        Thread.sleep(400)
        tapTag("origins_launch_campaign")
        compose.waitUntil(45_000) { vm.world.value != null }
        settle()
        for (key in listOf("now_go", "duty_accept", "duty_board", "duty_step")) { tapTag(key); settle() }
        var guard = 0
        // The button may stand below the fold, and a career with another opening may lead to a page of its own first.
        fun listed(key: String) = runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(key)) }.isSuccess
        while (world.battles.isEmpty()) { check(guard++ < 12) { "no battle started" }; compose.waitForIdle(); val key = listOf("journey_time", "duty_time", "time_jump").firstOrNull { listed(it) }; if (key != null) tapTag(key) else { tapTag("nav_TODAY"); settle(); tapTag(listOf("time_jump", "now_go").first { listed(it) }) }; settle() }
        tapTag("nav_TODAY"); compose.onNodeWithTag("campaign_list").performScrollToIndex(0); compose.waitForIdle()
        tapTag("now_go")
        settle()
        tapTag("battle_lead")
        compose.waitUntil(45_000) { vm.battle.value != null }
        Thread.sleep(2_500)
        // The battle starts paused. Tapping the key while it reads "Start" would start the frame loop, and Compose
        // never becomes idle while the battle animates. Only pause when it is running; screenshots avoid waitForIdle.
        val pause = compose.onAllNodesWithTag("battle_pause")
        if (pause.fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodes(hasText("Pause") and hasAnyAncestor(hasTestTag("battle_pause")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            pause.onFirst().performClick()
            Thread.sleep(800)
        }
        // Close the briefing and select own ships so the 12 sp unit labels on the battlefield are actually drawn.
        if (compose.onAllNodesWithTag("briefing_close").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("briefing_close").performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithTag("battle_briefing").fetchSemanticsNodes().isEmpty() }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("battle_all").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("battle_all").performClick()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("battle_none").fetchSemanticsNodes().isNotEmpty() }
        Thread.sleep(600)
        capture("12-space-battle", idle = false)
    }

    private fun activeTaskForces() = world.taskForces.filter { it.status != TaskForceStatus.DISSOLVED && it.factionId == world.player.factionId }

    private fun typeField(tag: String, text: String) {
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).performTextReplacement(text)
        compose.waitForIdle()
    }

    private fun tapTag(tag: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun scrollToTag(tag: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.waitForIdle()
    }

    /**
     * Scrolls the detail page with real swipe gestures until [matcher] is on screen. Semantics scroll actions did not
     * move the detail column on the emulator, so the earlier screenshots stayed at the top of the page.
     */
    private fun scrollUntilShown(matcher: SemanticsMatcher) {
        fun visible() = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() &&
            runCatching { compose.onAllNodes(matcher).onFirst().assertIsDisplayed() }.isSuccess
        // Real touch swipe on the page (pointer injection), no semantics scroll action.
        // Swipe up first to reveal content further down, then swipe down to reveal content above.
        for (down in listOf(false, true)) {
            repeat(14) {
                if (visible()) { compose.waitForIdle(); return }
                compose.onRoot().performTouchInput {
                    if (down) swipe(start = Offset(width * 0.5f, height * 0.32f), end = Offset(width * 0.5f, height * 0.72f), durationMillis = 400)
                    else swipe(start = Offset(width * 0.5f, height * 0.72f), end = Offset(width * 0.5f, height * 0.32f), durationMillis = 400)
                }
                compose.waitForIdle()
                Thread.sleep(300)
            }
        }
        compose.onAllNodes(matcher).onFirst().assertIsDisplayed()
    }

    private fun settle(until: () -> Boolean = { !vm.busy }) {
        compose.waitUntil(45_000) { until() }
        compose.waitUntil(30_000) { !vm.busy }
        compose.waitForIdle()
        Thread.sleep(250)
        compose.waitForIdle()
    }

    private fun capture(name: String, idle: Boolean = true) {
        if (idle) compose.waitForIdle()
        captureQaScreenshot(instrumentation, name)
    }
}
