package ascendancy.app

import android.util.Log
import androidx.compose.ui.test.*
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walks through the whole app while a recorder outside of Android listens to what the system really puts out. Called by the pipeline with the argument audio=1.
 * The marks in the log say which second belongs to which place and to which slider. tools/audio/listen.py measures the recording.
 */
@RunWith(AndroidJUnit4::class)
class AudioTourDeviceTest : SpaceFlow(2, 1, "ton") {
    private fun mark(text: String) { Log.i("RepublicOS", "AUDIO_MARK ${System.currentTimeMillis()} $text") }
    /** The first second belongs to the change before it. */
    private fun part(name: String, seconds: Long = 7) { Thread.sleep(1_200); mark("$name an"); Thread.sleep(seconds * 1_000); mark("$name aus") }
    private fun mix(master: Int = 100, music: Int = 35, effects: Int = 70, ui: Int = 40, air: Int = 0) { val app = vm; compose.runOnIdle { app.volumes(music = music, effects = effects, ui = ui, air = air, master = master) } }

    @Test fun everyPlaceIsRecorded() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("audio") == "1")
        compose.waitUntil(120_000) { compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        mix(master = 0); Thread.sleep(1_500); part("stumm-hauptmenue")
        mix(); part("standard-hauptmenue", 12)
        begin(); mark("gefecht bereit"); mix(music = 100, effects = 0, ui = 0); part("nur-musik-gefecht", 10)
        mix(music = 0, effects = 100, ui = 0); part("nur-effekte-pause", 5)
        tag("battle_pause").performClick(); part("nur-effekte-gefecht", 14); compose.runOnUiThread { vm.playBattle(0) }; Thread.sleep(800)
        mix(); tag("battle_pause").performClick(); part("standard-gefecht", 14); compose.runOnUiThread { vm.playBattle(0) }; Thread.sleep(800)
        mix(master = 0); part("stumm-gefecht", 5); mix()
        tag("battle_leave").performClick(); repeat(8) { compose.waitForIdle(); if (!seen("nav_TODAY")) { compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; Thread.sleep(700) } }; tag("nav_TODAY")
        for (page in listOf("nav_TODAY", "nav_PROFILE", "nav_GALAXY", "nav_MANAGE", "nav_HOLONET")) { tab(page); part("standard-${page.removePrefix("nav_").lowercase()}", 5) }
        tab("nav_PROFILE"); mix(music = 0, effects = 0, ui = 0, air = 100); part("nur-raum-person", 9)
        mix(music = 0, effects = 0, ui = 0, air = 0); part("alle-regler-null", 5); mix()
        // Ten changes in a row, as somebody does who looks for something: pages, a conversation, the background and back.
        repeat(10) { i -> tab(listOf("nav_TODAY", "nav_HOLONET", "nav_GALAXY", "nav_MANAGE")[i % 4]); Thread.sleep(250)
            if (i % 3 == 2) { compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); Thread.sleep(500); compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); Thread.sleep(300) } }
        tab("nav_TODAY"); part("nach-zehn-wechseln", 8)
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); part("hintergrund", 5); compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); part("wieder-vorn", 6)
        mix(master = 0); part("stumm-ende", 5); mix()
        mark("ende")
    }
}
