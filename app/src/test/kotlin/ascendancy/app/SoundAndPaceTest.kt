package ascendancy.app

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.audio.AudioScenes
import ascendancy.app.audio.GameAudio
import ascendancy.app.audio.Scene
import ascendancy.app.audio.SoundChannel
import ascendancy.app.audio.Track
import ascendancy.app.battle.BattleQuality
import ascendancy.app.battle.QualityGuard
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Before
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
    /** Without this the shadow refuses every file, and a test about players would only see closed ones. */
    @Before fun players() = org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(20_000, 5) }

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

    /** Three complete mixes. Quiet stays below the standard in every channel, and only cinema opens the sound of a place. */
    @Test fun aPresetIsACompleteMixAndAnOwnMixHasNoName() {
        for (preset in ascendancy.app.audio.SoundPreset.entries) preset.levels.run { assertEquals(preset, ascendancy.app.audio.SoundPreset.of(music, atmosphere, effects, ui, voice)) }
        assertNull(ascendancy.app.audio.SoundPreset.of(1, 2, 3, 4, 5))
        assertEquals(GameAudio.USUAL, ascendancy.app.audio.SoundPreset.STANDARD.levels)
        val quiet = ascendancy.app.audio.SoundPreset.QUIET.levels; val usual = GameAudio.USUAL
        assertTrue(quiet.music < usual.music && quiet.effects < usual.effects && quiet.ui < usual.ui && quiet.atmosphere == 0)
        val audio = GameAudio(context); audio.foreground(true); audio.music(Track.CAMPAIGN); audio.scene(Scene.BRIDGE)
        quiet.run { audio.volumes(music, effects, ui, atmosphere, 100, voice) }
        assertNull(audio.room); assertTrue(audio.status(), "Raum aus" in audio.status()); assertTrue(audio.playing)
        ascendancy.app.audio.SoundPreset.CINEMA.levels.run { audio.volumes(music, effects, ui, atmosphere, 100, voice) }
        assertNotNull(audio.room); assertEquals(audio.status(), 2, audio.openPlayers)
        audio.foreground(false); assertEquals(0, audio.openPlayers); audio.release()
    }

    /** Off until somebody wants it, and off means that no player is opened for it. */
    @Test fun aNewInstallationHasNoRoomToneAndZeroKeepsItSilent() {
        assertEquals(0, GameAudio.USUAL.atmosphere)
        val audio = GameAudio(context)
        audio.volumes(music = 0, effects = 0, ui = 40, atmosphere = 0)
        audio.foreground(true)
        for (scene in Scene.entries) { audio.scene(scene); assertNull(scene.name, audio.room) }
        audio.volumes(music = 0, effects = 0, ui = 40, atmosphere = 50)
        assertEquals("ambience_field", audio.room)
        // Changing places quickly leaves exactly one room behind, and leaving the app leaves none.
        for (scene in Scene.entries) audio.scene(scene)
        assertEquals("ambience_field", audio.room)
        audio.foreground(false); assertNull(audio.room)
        audio.foreground(true); assertEquals("ambience_field", audio.room)
        audio.scene(null); assertNull(audio.room)
        audio.release()
    }

    @Test fun aTrialSaysWhyNothingIsHeardAndEndsByItself() {
        val audio = GameAudio(context); audio.foreground(true)
        var told = ""
        audio.tryOut(SoundChannel.ATMOSPHERE) { told = it }
        assertTrue(told, told.contains("Aus"))
        audio.volumes(music = 0, effects = 0, ui = 0, atmosphere = 40)
        audio.tryOut(SoundChannel.ATMOSPHERE) { told = it }
        assertEquals("ambience_bridge", audio.room)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(12, java.util.concurrent.TimeUnit.SECONDS)
        assertNull(audio.room)
        audio.volumes(music = 0, effects = 0, ui = 0, atmosphere = 40, master = 0)
        audio.tryOut(SoundChannel.VOICE) { told = it }
        assertTrue(told, told.contains("Gesamtlautstärke"))
        audio.release()
    }

    /** The room follows the place of the own character. Menus, civil places and journeys have none. */
    @Test fun theRoomFollowsThePlace() {
        fun start(path: LifePath) = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander())
        val general = start(LifePath.JEDI_GENERAL)
        fun at(world: WorldState, change: (Person) -> Person) = world.copy(people = world.people.map { if (it.id == world.playerId) change(it) else it })
        val temple = at(general) { it.copy(aboard = null, locationId = general.organizationsById.getValue(EntityId("org.jedi")).systemId!!) }
        assertEquals(Scene.TEMPLE, AudioScenes.of(temple, inCampaign = true))
        assertEquals(Scene.QUARTERS, AudioScenes.of(temple, inCampaign = true, inQuarters = true))
        val fleet = general.fleets.first { general.canCommand(general.playerId, it) }
        assertEquals(Scene.BRIDGE, AudioScenes.of(at(general) { it.copy(aboard = fleet.id, locationId = fleet.systemId) }, inCampaign = true))
        assertEquals(Scene.FIELD, AudioScenes.of(general, inCampaign = true, inBattle = true, onGround = true))
        assertNull("Im Raumkampf klingen die Triebwerke", AudioScenes.of(general, inCampaign = true, inBattle = true))
        assertNull("Im Menü ist es still", AudioScenes.of(general, inCampaign = false))
        assertNull(AudioScenes.of(null, inCampaign = true))
        assertNull("Ein ziviler Ort hat keinen Schiffsraum", AudioScenes.of(start(LifePath.CITIZEN), inCampaign = true))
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
