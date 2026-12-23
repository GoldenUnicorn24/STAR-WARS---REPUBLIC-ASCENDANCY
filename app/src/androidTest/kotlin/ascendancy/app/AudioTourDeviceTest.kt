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
    /** The clock of the pages stands still while a test sleeps, and a battle whose picture does not move makes no sound. So the frames are asked for one by one. */
    private fun fought(name: String, seconds: Long) { fun run(ms: Long, stop: () -> Boolean = { false }) { val end = System.currentTimeMillis() + ms; compose.waitUntil(ms + 20_000) { step(); System.currentTimeMillis() >= end || stop() } }
        run(1_200); mark("$name an"); run(seconds * 1_000); mark("$name aus"); note() }
    private fun note() { val s = vm.battle.value; mark("stand Schritt ${s?.tick} Salven ${s?.salvos?.size} Ende ${s?.finished} | ${vm.audio.status()}") }
    private fun mix(master: Int = 100, music: Int = 35, effects: Int = 70, ui: Int = 40, air: Int = 0) { val app = vm; compose.runOnUiThread { app.volumes(music = music, effects = effects, ui = ui, air = air, master = master) } }

    /** One second and a half times two of 1000 Hz at a tenth of full scale, past the mixer of the game. */
    private fun tone() { val rate = 48_000; val data = ShortArray(rate * 3) { (kotlin.math.sin(2 * Math.PI * 1_000 * it / rate) * 3_276.7).toInt().toShort() }
        val track = android.media.AudioTrack.Builder().setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_GAME).build())
            .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(rate).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build()
        track.write(data, 0, data.size); track.play(); Thread.sleep(600); mark("eichton an"); Thread.sleep(1_800); mark("eichton aus"); Thread.sleep(1_000); track.release() }

    @Test fun everyPlaceIsRecorded() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("audio") == "1")
        compose.waitUntil(120_000) { compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        // A tone of known strength first: what of it arrives says how much the system itself takes away.
        mix(master = 0); Thread.sleep(1_500); tone(); part("stumm-hauptmenue")
        mix(); part("standard-hauptmenue", 12)
        begin(); mark("gefecht bereit"); mix(music = 100, effects = 0, ui = 0); part("nur-musik-gefecht", 10)
        mix(music = 0, effects = 100, ui = 0); part("nur-effekte-pause", 5)
        // The fleets need half a minute until the first shot. Only then there is something to hear.
        val app = vm; note(); compose.runOnUiThread { app.playBattle(2) }; val end = System.currentTimeMillis() + 90_000
        compose.waitUntil(120_000) { step(); val s = app.battle.value; s == null || s.finished || s.impacts.isNotEmpty() || System.currentTimeMillis() >= end }
        mark("erster Treffer"); note(); compose.runOnUiThread { app.playBattle(1) }; fought("nur-effekte-gefecht", 14); mix(); fought("standard-gefecht", 14); compose.runOnUiThread { vm.playBattle(0) }; Thread.sleep(800)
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
