package ascendancy.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CampaignFlowTest {
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking { ascendancy.data.CampaignRepository(InstrumentationRegistry.getInstrumentation().targetContext).apply { writePreference("intro", "done"); close() } }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    @Test
    fun campaignActionsSaveAndAdaptiveNavigation() {
        portrait()
        first = System.identityHashCode(compose.activity)
        compose.waitUntil(45_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        capture("01-hauptmenue")
        tag("new_campaign").performClick()
        waitFor("Vordefinierte Geschichte")
        tag("templates").performScrollTo().performClick()
        waitFor("Flottenkapitän · 1. Einsatzverband")
        capture("02-neues-spiel")
        tag("v1.COMMANDER").performScrollTo().performClick()
        waitFor("Identität")
        tag("origins_name_input").performScrollTo().performTextInput("Ari Sol")
        Espresso.closeSoftKeyboard()
        tag("origins_begin").performClick()
        waitFor("Geprägte Fähigkeiten")
        // Faster than a third of a second counts as the second half of a double tap.
        Thread.sleep(400)
        tag("origins_launch_campaign").performClick()
        // The arrival: who, where and what is waiting. Then the centre with the first assignment.
        waitFor("Ankunft auf")
        compose.onNodeWithTag("monogram.person.commander", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Porträt von Ari Sol").assertDoesNotExist()
        capture("03-heute")
        tag("now_go").performScrollTo().performClick()
        compose.waitUntil(30_000) { compose.onAllNodesWithTag("duty_accept").fetchSemanticsNodes().isNotEmpty() }
        capture("03b-zentrale")

        nav("GALAXY")
        tag("open_full_map")
        capture("04-galaxis")
        nav("TODAY")
        tag("campaign_list").performScrollToNode(hasTestTag("way_unit"))
        tag("way_unit").performScrollTo().performClick()
        waitFor("Stationiert")
        capture("05-flotte")
        tap("RS Vigilanz")
        waitFor("Schiff verlegen")
        capture("06-schiff")
        back()
        tag("course").performScrollTo().performClick()
        tag("pick_destination").performScrollTo().performClick()
        tag("destination_system.vulpter").performScrollTo().performClick()
        tag("confirm_flight").performScrollTo().performClick()
        waitFor("Im Transit")
        back()

        nav("MANAGE")
        tapInList("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        capture("07-werft")
        tap("Arquitens")
        tap("Bauauftrag verbindlich erteilen")
        waitFor("Fertigung läuft")
        back()

        nav("HOLONET")
        waitInList("Bauauftrag angenommen")
        capture("08-holonet")
        tag("clock").performClick()
        tag("speed_100").performClick()
        waitInList("Schiff in Dienst gestellt", timeout = 45_000)
        waitInList("Korridor wieder offen", timeout = 45_000)
        tag("clock").performClick()
        tag("speed_0").performClick()
        nav("PROFILE")
        waitFor("Nächster Schritt")
        capture("09-profil")
        nav("MORE")
        capture("09b-mehr")
        tapInList("Speicherstände")
        tag("save_name").performScrollTo().performTextInput("Vulpter gesichert")
        Espresso.closeSoftKeyboard()
        tag("save_confirm").performScrollTo().performClick()
        waitFor("Vulpter gesichert")
        back()

        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(30_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        nav("GALAXY")
        tag("open_full_map")
        capture("10-galaxis-querformat")
        nav("MANAGE")
        tag("campaign_list").performScrollToIndex(0)
        waitInList("Befehlskette")
        tag("campaign_list").performScrollToNode(hasTestTag("fleet_card_fleet.first"))
        noticeGone()
        tag("fleet_card_fleet.first").performScrollTo()
        // The name, not the middle of the card, where its own order button may lie.
        compose.onAllNodesWithText("1. Einsatzverband", useUnmergedTree = true).filter(hasAnyAncestor(hasTestTag("fleet_card_fleet.first"))).onFirst().performTouchInput { click() }
        waitFor("Verbandsakte")
        waitFor("Stationiert")
        capture("11-flotte-querformat")
        compose.activityRule.scenario.recreate()
        waitFor("Verbandsakte")
        waitFor("Stationiert")
        back()
        nav("HOLONET")
        waitInList("Korridor wieder offen")
    }

    private var first = 0

    private fun portrait() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(30_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
    }

    private fun waitFor(text: String, timeout: Long = 30_000) {
        named(text) { compose.waitUntil(timeout) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() } }
    }

    /** Says what was missing, not only that something was. */
    private fun named(what: String, wait: () -> Unit) = try { wait() } catch (error: ComposeTimeoutException) {
        val seen = compose.onAllNodes(SemanticsMatcher("text") { node -> node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text) != null })
            .fetchSemanticsNodes().flatMap { it.config[androidx.compose.ui.semantics.SemanticsProperties.Text] }.joinToString(" | ").take(700)
        throw AssertionError("Missing '$what'. ${if (System.identityHashCode(compose.activity) == first) "Same activity" else "Android restarted the activity"}. On screen: $seen", error)
    }

    /** The reports follow the contacts and are composed only when they come near the screen. */
    private fun waitInList(text: String, timeout: Long = 30_000) = named(text) { compose.waitUntil(timeout) {
        runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(text, substring = true)) }.isSuccess
    } }

    private fun nav(destination: String) {
        tag("nav_$destination").performClick()
        compose.waitForIdle()
        if (destination == "HOLONET") { tag("contacts_Meldungen").performClick(); compose.waitForIdle() }
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun tapInList(text: String) {
        val listNodes = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes()
        if (listNodes.isNotEmpty()) {
            compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(text, substring = true))
        }
        noticeGone()
        tap(text)
    }

    /** A notice can lie over the last row for a few seconds. */
    private fun noticeGone() {
        runCatching { compose.waitUntil(10_000) {
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.Dismiss)).fetchSemanticsNodes().isEmpty() } }
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        named(value) { compose.waitUntil(30_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() } }
        return compose.onNodeWithTag(value)
    }

    private fun back() {
        Espresso.pressBack()
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (InstrumentationRegistry.getArguments().getString("captureQa") != "true") return
        compose.waitForIdle()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val folder = checkNotNull(instrumentation.targetContext.getExternalFilesDir("qa"))
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }
}
