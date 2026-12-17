package ascendancy.app

import android.app.Application
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.SaveKind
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

/**
 * A tap on the way into a campaign must never vanish. The cause of the lost taps of 0.3.6: reading the saves began inside the constructor
 * of the view model. When the disk answered at once, a property further down did not exist yet, the reading failed, and the message about
 * it lay down on "Zur Startakte" and swallowed every tap.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class StartTapTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    private fun pump() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    private fun wait(tag: String) = compose.waitUntil(20_000) { pump(); compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
    private fun say(model: CampaignViewModel, text: String) = compose.runOnIdle {
        CampaignViewModel::class.java.getDeclaredMethod("setNotice", String::class.java).apply { isAccessible = true }.invoke(model, text)
    }
    private fun toDossier() {
        compose.waitUntil(20_000) { pump(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("new_campaign").performScrollTo().performClick()
        for (tag in listOf("templates", "v1.JEDI_GENERAL")) { wait(tag); compose.onNodeWithTag(tag).performScrollTo().performClick() }
        wait("origins_name_input")
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
    }

    @Test fun aMessageNeverLiesOnTheButtonThatLeadsOn() {
        val model = vm
        toDossier()
        say(model, "Spielstände konnten nicht geöffnet werden. Eine lange Meldung braucht auf einem schmalen Bildschirm mehrere Zeilen.")
        wait("notice")
        assertFalse("${bounds("notice")} / ${bounds("origins_begin")}", bounds("notice").overlaps(bounds("origins_begin")))
        compose.onNodeWithTag("origins_begin").performClick()
        wait("origins_launch_campaign")
        assertEquals(1, model.originDraft?.stepIndex)
    }

    @Test fun twoFastTapsStartOneCampaign() {
        val model = vm
        toDossier()
        compose.onNodeWithTag("origins_begin").performTouchInput { click(); advanceEventTime(60); click() }
        wait("origins_launch_campaign")
        assertEquals("ein Schritt, nicht zwei", 1, model.originDraft?.stepIndex)
        assertNull("der zweite Tipp startet nichts", model.world.value)
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS); compose.waitForIdle()
        compose.onNodeWithTag("origins_launch_campaign").performTouchInput { click(); advanceEventTime(60); click() }
        wait("campaign_list")
        compose.waitUntil(20_000) { pump(); !model.busy }
        compose.runOnIdle { model.refreshSlots() }
        compose.waitUntil(20_000) { pump(); !model.busy && model.slots.isNotEmpty() }
        assertEquals(1, model.slots.count { it.kind == SaveKind.AUTO })
        assertTrue(model.slots.none { it.kind == SaveKind.RECOVERY })
    }

    @Test fun readingTheSavesNeverRunsAheadOfTheViewModel() {
        compose.waitUntil(20_000) { pump(); !vm.busy }
        repeat(120) { round ->
            val store = ViewModelStore()
            val model = compose.runOnIdle { ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(ApplicationProvider.getApplicationContext<Application>()))[CampaignViewModel::class.java] }
            compose.waitUntil(20_000) { pump(); !model.busy }
            assertNull("Runde $round", model.notice)
            compose.runOnIdle { store.clear() }
        }
        // The loop can miss the moment. The order of the declarations cannot.
        val source = File("src/main/kotlin/ascendancy/app/CampaignViewModel.kt").readText()
        val start = source.lastIndexOf("\n    init {")
        assertTrue(start > 0)
        assertFalse("A property is declared after the reading has begun", Regex("\\n {4}(private |internal )?va[lr] \\w+( by |: [^\\n]*=| = )").containsMatchIn(source.substring(start).substringBefore("companion object")))
        assertEquals(source.indexOf("\n    init {"), start)
    }
}
