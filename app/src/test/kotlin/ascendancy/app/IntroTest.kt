package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The introduction of a fresh installation: once, before everything else, and without a trace in any campaign. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class IntroTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule(introduced = false)).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private fun exists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun wait(tag: String) { compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); exists(tag) }; compose.waitForIdle() }
    private fun ready() { val model = vm; compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy }; compose.waitForIdle() }
    private fun next() { compose.onNodeWithTag("intro_next").performClick(); compose.waitForIdle() }
    private fun page(number: Int) = compose.onNodeWithContentDescription("Seite $number von 5").assertExists()
    private fun stored() = runBlocking { CampaignRepository(ApplicationProvider.getApplicationContext()).run { preference("intro").also { close() } } }
    private fun untouched() { val model = vm; assertNull(model.world.value); assertTrue(model.slots.isEmpty()); assertNull(model.originDraft) }

    private fun walk(name: String) {
        wait("intro")
        assertFalse("no menu behind it", exists("new_campaign"))
        for (number in 1..5) {
            page(number)
            compose.onNodeWithTag("intro_title").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("intro_next").assertIsDisplayed().assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(44f))
            capture("$name-$number")
            if (number < 5) next()
        }
    }

    @Test fun firstStartExplainsAndThenOpensTheOrdinaryMenu() {
        walk("70-einfuehrung")
        compose.onNodeWithTag("intro_back").performClick(); page(4)
        next(); page(5)
        next()
        wait("new_campaign"); ready()
        assertFalse(exists("intro"))
        untouched()
        assertEquals("done", stored())
        // Turning the phone and a new campaign do not bring it back.
        compose.activityRule.scenario.recreate()
        wait("new_campaign"); assertFalse(exists("intro"))
        compose.onNodeWithTag("new_campaign").performScrollTo().performClick()
        wait("recommended_JEDI_GENERAL")
        capture("71-einstieg")
        // The prepared stories stay open when Android restarts the page, for example after turning the phone.
        compose.onNodeWithTag("templates").performScrollTo().performClick(); wait("v1.COMMANDER")
        compose.activityRule.scenario.recreate()
        wait("v1.COMMANDER")
        compose.onNodeWithText("Zurück").performScrollTo().performClick(); wait("recommended_JEDI_GENERAL")
        compose.onNodeWithTag("recommended_JEDI_GENERAL").performScrollTo().performClick()
        wait("origins_name_input")
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        compose.onNodeWithTag("origins_begin").performClick(); wait("origins_launch_campaign")
        compose.onNodeWithTag("origins_launch_campaign").performClick(); wait("campaign_list"); ready()
        assertFalse(exists("intro"))
        val model = vm
        compose.runOnIdle { model.save("Zweiter Stand") {} }; ready()
        val slot = model.slots.first { it.name == "Zweiter Stand" }
        compose.runOnIdle { model.restore(slot) {} }; ready()
        assertFalse(exists("intro"))
    }

    @Test fun skippingCountsAsSeenAndTheRepetitionChangesNothing() {
        wait("intro"); next(); page(2)
        compose.onNodeWithTag("intro_skip").performClick()
        wait("new_campaign"); ready()
        assertEquals("done", stored())
        untouched()
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        wait("intro_replay")
        compose.onNodeWithTag("intro_replay").performScrollTo().performClick()
        wait("intro"); page(1); next(); page(2)
        compose.onNodeWithTag("intro_skip").performClick()
        wait("new_campaign")
        assertEquals("done", stored())
        untouched()
    }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") fun smallPhone() = walk("72-einfuehrung-360dp")

    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f) fun doubleType() = walk("73-einfuehrung-schrift200")

    private fun capture(name: String) {
        repeat(6) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.5.1").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle { compose.activity.window.decorView.rootView.let { root -> Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } } }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** The app was closed on the third page without skipping. The next process goes on there. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class IntroResumeTest {
    private val stopped = object : org.junit.rules.ExternalResource() {
        override fun before() = runBlocking { CampaignRepository(ApplicationProvider.getApplicationContext()).run { writePreference("intro", "2"); close() } }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule(introduced = false)).around(stopped).around(compose)

    @Test fun aClosedAppContinuesWhereItStopped() {
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodesWithTag("intro").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Seite 3 von 5").assertExists()
        compose.onNodeWithText("Bauen und ausbilden").assertExists()
    }
}
