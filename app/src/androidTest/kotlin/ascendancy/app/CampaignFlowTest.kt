package ascendancy.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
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
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun campaignActionsSaveAndAdaptiveNavigation() {
        portrait()
        compose.waitUntil(45_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        capture("01-hauptmenue")
        tag("new_campaign").performClick()
        waitFor("Wähle deinen Spielmodus")
        capture("02-neues-spiel")
        tag("step_next").performClick()
        waitFor("Wähle deine Startrolle")
        tag("step_next").performClick()
        waitFor("Persönliche Stammdaten")
        compose.onNodeWithTag("commander_name").performScrollTo().performTextInput("Ari Sol")
        Espresso.closeSoftKeyboard()
        tag("step_next").performClick()
        waitFor("Optionales Dienstporträt")
        tag("step_next").performClick()
        waitFor("Kommandoakte prüfen")
        tag("start_campaign").performClick()
        waitFor("Bereit für den Einsatz")
        compose.onNodeWithTag("monogram.person.commander", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Porträt von Ari Sol").assertDoesNotExist()
        capture("03-heute")

        tap("Galaxis")
        waitFor("71 Systeme · Hyperraumkorridore")
        capture("04-galaxis")
        tap("Heute")
        tap("Einsatzverband öffnen")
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

        tap("Verwalten")
        tapInList("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        capture("07-werft")
        tap("Arquitens")
        tag("confirm_build").performScrollTo().performClick()
        waitFor("Fertigung läuft")
        back()

        tap("HoloNet")
        waitFor("Bauauftrag angenommen")
        capture("08-holonet")
        tag("clock").performClick()
        tag("speed_100").performClick()
        waitFor("Schiff in Dienst gestellt", timeout = 45_000)
        waitFor("Korridor wieder offen", timeout = 45_000)
        tag("clock").performClick()
        tag("speed_0").performClick()
        tap("Profil")
        waitFor("Dienstakte")
        capture("09-profil")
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
        tap("Galaxis")
        waitFor("71 Systeme · Hyperraumkorridore")
        capture("10-galaxis-querformat")
        tap("Verwalten")
        tag("campaign_list").performScrollToIndex(0)
        waitFor("Flotten, Fertigung und Dienstkonto")
        tapInList("1. Einsatzverband")
        waitFor("Verbandsakte")
        waitFor("Stationiert")
        capture("11-flotte-querformat")
        compose.activityRule.scenario.recreate()
        waitFor("Verbandsakte")
        waitFor("Stationiert")
        back()
        tap("HoloNet")
        waitFor("Korridor wieder offen")
    }

    private fun portrait() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(30_000) {
            compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        }
    }

    private fun waitFor(text: String, timeout: Long = 30_000) {
        compose.waitUntil(timeout) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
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
        tap(text)
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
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
