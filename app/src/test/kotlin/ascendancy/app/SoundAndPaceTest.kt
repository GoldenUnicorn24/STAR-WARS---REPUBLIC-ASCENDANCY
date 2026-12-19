package ascendancy.app

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.audio.GameAudio
import ascendancy.app.audio.Track
import ascendancy.app.battle.BattleQuality
import ascendancy.app.battle.QualityGuard
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Who may make a sound and when, and when a battle takes light out by itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SoundAndPaceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun change(kind: Int) = shadowOf(manager).lastAudioFocusRequest.let { (it.listener ?: it.audioFocusRequest.let { r -> r.javaClass.getMethod("getOnAudioFocusChangeListener").invoke(r) as AudioManager.OnAudioFocusChangeListener }).onAudioFocusChange(kind) }

    @Test fun theGameFallsSilentWhenSomebodyElseSpeaks() {
        val audio = GameAudio(context)
        assertNull(shadowOf(manager).lastAudioFocusRequest)
        assertTrue(audio.silent)
        audio.foreground(true); assertNull("Ohne Musik wird nichts angefragt", shadowOf(manager).lastAudioFocusRequest)
        audio.music(Track.CAMPAIGN)
        assertNotNull(shadowOf(manager).lastAudioFocusRequest); assertFalse(audio.silent)
        // A call: everything stops, and everything comes back afterwards.
        change(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT); assertTrue(audio.silent); assertFalse(audio.playing)
        change(AudioManager.AUDIOFOCUS_GAIN); assertFalse(audio.silent)
        // A navigation voice: quieter, but not silent.
        change(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK); assertFalse(audio.silent)
        change(AudioManager.AUDIOFOCUS_GAIN)
        // Another player takes over: the music stays off until the game is opened again.
        change(AudioManager.AUDIOFOCUS_LOSS); assertFalse(audio.playing); assertTrue(audio.silent)
        audio.foreground(false); assertTrue(audio.silent); assertFalse(audio.playing)
        audio.release()
    }

    @Test fun mutedMeansThatNothingIsAskedFor() {
        val audio = GameAudio(context); audio.volumes(0, 0, 0); audio.foreground(true)
        audio.music(Track.BATTLE)
        assertNull(shadowOf(manager).lastAudioFocusRequest); assertFalse(audio.playing)
    }

    @Test fun masterMuteAlsoStopsAnActiveAmbientOnlyScene() {
        val audio = GameAudio(context)
        audio.volumes(music = 0, effects = 0, ui = 0, atmosphere = 60)
        audio.foreground(true)
        audio.scene(ascendancy.app.audio.Scene.BRIDGE)
        assertNotNull(shadowOf(manager).lastAudioFocusRequest)
        audio.volumes(music = 0, effects = 0, ui = 0, master = 0)
        assertTrue(audio.silent)
        assertEquals(60, audio.atmosphere)
        audio.release()
    }

    /** Every sound of the app is named with its origin, and all of them come from the script of this project. */
    @Test fun everySoundHasAnOrigin() {
        val files = File("src/main/assets/audio").listFiles()!!.filter { it.extension == "ogg" }
        assertTrue(files.size >= 15)
        val script = File("../tools/audio/make_audio.py").readText()
        for (file in files) assertTrue(file.name, script.contains(file.nameWithoutExtension))
    }

    @Test fun aBattleThatStuttersLosesLightAndNothingElse() {
        val guard = QualityGuard()
        fun run(millis: Double, seconds: Int) { var left = seconds * 1e9; while (left > 0) { guard.frame((millis * 1e6).toLong(), BattleQuality.HIGH.ordinal); left -= millis * 1e6 } }
        run(16.7, 30); assertEquals(BattleQuality.HIGH, guard.level(BattleQuality.HIGH))
        // Single hitches and returning from the background are no reason.
        repeat(6) { run(16.7, 2); guard.frame(120_000_000, 2); guard.frame(3_000_000_000, 2) }
        assertEquals(0, guard.steps)
        run(50.0, 6); assertEquals(BattleQuality.MEDIUM, guard.level(BattleQuality.HIGH))
        // The new level first gets time, and it never goes below the simplest one.
        run(50.0, 40); assertEquals(BattleQuality.LOW, guard.level(BattleQuality.HIGH)); assertEquals(2, guard.steps)
        run(16.7, 60); assertEquals("kein Hin und Her", 2, guard.steps)
        assertEquals(BattleQuality.LOW, QualityGuard().level(BattleQuality.LOW))
    }
}
