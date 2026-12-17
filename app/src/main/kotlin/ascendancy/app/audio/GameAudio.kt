package ascendancy.app.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import ascendancy.app.battle.Cue
import ascendancy.app.battle.CueKind

enum class UiSound(internal val file: String) { TAP("tap"), CONFIRM("confirm"), ALERT("alert"), MESSAGE("message") }
enum class Track(internal val file: String) { CAMPAIGN("music_campaign"), BATTLE("music_battle") }
/** What surrounds the player: the room of a ship, or open ground. In a battle in orbit the engines of the fleet take its place. */
enum class Scene(internal val file: String) { BRIDGE("ambience_bridge"), FIELD("ambience_field") }

/**
 * Sounds of the game. All files are synthesised by tools/audio/make_audio.py and are part of the app, nothing is loaded from elsewhere.
 * Four volumes from 0 to 100: music, atmosphere, battle and controls. At 0 nothing is opened at all. Trouble with the sound hardware never stops the game.
 */
class GameAudio(private val context: Context) {
    var music = 35; private set
    var effects = 70; private set
    var ui = 40; private set
    var atmosphere = 30; private set

    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val loaded = HashSet<Int>()
    private val last = LongArray(CueKind.entries.size)
    private var player: MediaPlayer? = null
    private var track: Track? = null
    private var engines = 0
    private var scene: Scene? = null
    private var air = 0
    /** Headphones were pulled out. What plays by itself stays off, so that the phone does not begin to sound in a quiet room. */
    private val unplugged = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { given = true; silence(); still() } }
    private var listening = false
    private var active = false
    private val manager get() = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var request: AudioFocusRequest? = null
    /** 1 as set, less while something else speaks over the game, 0 while a call or another player has the sound. */
    private var share = 1f
    /** Something else has taken over for good. The music only comes back with the next start of the app or a change of the volume. */
    private var given = false
    /** Nothing may sound: the app is in the background, or somebody else has the sound. */
    val silent get() = !active || share == 0f
    val playing get() = player != null

    private val focus = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> { share = 1f; given = false; level(); if (active && music > 0) track?.let(::start); still(); breathe() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { share = 0.25f; level() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { share = 0f; hush() }
            AudioManager.AUDIOFOCUS_LOSS -> { share = 1f; given = true; request = null; hush() }
        }
    }

    private fun level() = player?.let { safely { it.setVolume(gain(music) * MUSIC * share, gain(music) * MUSIC * share) } } ?: Unit
    private fun hush() { engines(false); still(); safely { pool?.autoPause() }; silence() }

    /** Asks the phone for the sound before the music begins. A refusal means silence, the game goes on. */
    private fun ask(): Boolean {
        if (request != null) return true
        val sound = manager ?: return true
        val fresh = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(focus).setWillPauseWhenDucked(false)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).build()
        if (sound.requestAudioFocus(fresh) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        request = fresh; share = 1f
        return true
    }
    private fun give() { request?.let { old -> request = null; safely { manager?.abandonAudioFocusRequest(old) } }; share = 1f }

    fun volumes(music: Int, effects: Int, ui: Int, atmosphere: Int = this.atmosphere) {
        this.atmosphere = atmosphere.coerceIn(0, 100)
        this.music = music.coerceIn(0, 100); this.effects = effects.coerceIn(0, 100); this.ui = ui.coerceIn(0, 100)
        level()
        if (this.music == 0) { silence(); give() } else if (active) { given = false; track?.let(::start) }
        if (this.effects == 0) engines(false)
        still(); breathe()
    }

    /** Hearing is not linear: half the slider should sound like half. */
    private fun gain(percent: Int) = (percent / 100f).let { it * it }

    private fun open(): SoundPool = pool ?: SoundPool.Builder().setMaxStreams(STREAMS)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build().also { fresh ->
            pool = fresh
            fresh.setOnLoadCompleteListener { _, id, status -> if (status == 0) { synchronized(loaded) { loaded += id }; if (id == scene?.let { ids[it.file] }) breathe() } }
            for (name in CueKind.entries.map { file(it) } + UiSound.entries.map { it.file } + Scene.entries.map { it.file } + "engines")
                safely { context.assets.openFd("audio/$name.ogg").use { ids[name] = fresh.load(it, 1) } }
        }

    private fun file(kind: CueKind) = kind.name.lowercase()

    private fun play(name: String, left: Float, right: Float, rate: Float = 1f, loop: Int = 0, priority: Int = 1): Int {
        val pool = open()
        val id = ids[name] ?: return 0
        if (synchronized(loaded) { id !in loaded }) return 0
        return pool.play(id, left.coerceIn(0f, 1f), right.coerceIn(0f, 1f), priority, loop, rate)
    }

    fun ui(sound: UiSound) { if (!silent && ui > 0) safely { play(sound.file, gain(ui), gain(ui), priority = 5) } }

    /** Loads the effects before the first shot, so it is not the one that stays silent. */
    fun prepare() { if (effects > 0 || ui > 0) safely { open() } }

    /**
     * One event of the battle. [side] runs from -1 at the left edge to 1 at the right, [near] from 0 far away to 1 in view.
     * The same kind sounds only so often, otherwise a fleet becomes one long noise.
     */
    fun battle(cue: Cue, side: Float, near: Float) {
        if (silent || effects == 0 || near <= 0f) return
        val now = SystemClock.uptimeMillis()
        val gap = when (cue.kind) { CueKind.HEAVY -> 65; CueKind.TURBOLASER -> 55; CueKind.LASER, CueKind.SHIELD -> 95; CueKind.FIGHTER, CueKind.HULL -> 120; CueKind.EXPLOSION -> 60; else -> 160 }
        if (now - last[cue.kind.ordinal] < gap) return
        last[cue.kind.ordinal] = now
        val level = gain(effects) * share * near * (0.35f + 0.65f * cue.weight) * when (cue.kind) { CueKind.SHIELD -> 0.5f; CueKind.LASER, CueKind.FIGHTER, CueKind.LAUNCH -> 0.45f; CueKind.HULL -> 0.7f; CueKind.EXPLOSION, CueKind.OVERLOAD -> 1f; else -> 0.75f }
        val pan = side.coerceIn(-1f, 1f) * 0.6f
        // Never twice exactly the same shot.
        val rate = 0.92f + ((cue.x.toInt() * 31 + cue.y.toInt() * 17 + now.toInt()) and 15) / 100f
        safely { play(file(cue.kind), level * minOf(1f, 1f - pan), level * minOf(1f, 1f + pan), rate, priority = if (cue.kind == CueKind.EXPLOSION || cue.kind == CueKind.OVERLOAD) 4 else 2) }
    }

    /** The low hum of the fleet while a battle runs. */
    fun engines(on: Boolean) {
        if (on && engines == 0 && !silent && effects > 0) safely { engines = play("engines", gain(effects) * 0.35f, gain(effects) * 0.35f, loop = -1, priority = 3) }
        if (!on && engines != 0) { safely { pool?.stop(engines) }; engines = 0 }
    }

    /** The sound of the place. Quiet, endless and off as soon as anything else has the sound. */
    fun scene(next: Scene?) {
        if (next == scene) { breathe(); return }
        still(); scene = next; breathe()
    }

    private fun breathe() {
        val place = scene ?: return
        if (air != 0 || silent || given || atmosphere == 0 || request == null && manager?.isMusicActive == true) return
        safely { air = gain(atmosphere).let { play(place.file, it * AIR * share, it * AIR * share, loop = -1, priority = 3) } }
    }
    private fun still() { if (air != 0) { safely { pool?.stop(air) }; air = 0 } }

    fun music(next: Track?) {
        if (next == track && (player != null || music == 0 || !active)) return
        if (next != track) silence()
        track = next
        if (next != null && active && music > 0) start(next)
    }

    private fun start(next: Track) {
        if (player != null || given || share == 0f) return
        // Whoever already listens to something keeps listening to it.
        if (request == null && manager?.isMusicActive == true) return
        if (!ask()) return
        safely {
            val fresh = MediaPlayer()
            try {
                fresh.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                context.assets.openFd("audio/${next.file}.ogg").use { fresh.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                fresh.isLooping = true
                fresh.setVolume(gain(music) * MUSIC * share, gain(music) * MUSIC * share)
                fresh.setOnPreparedListener { if (player === it && active) it.start() }
                fresh.setOnErrorListener { _, _, _ -> silence(); true }
                player = fresh
                fresh.prepareAsync()
            } catch (error: Exception) { player = null; fresh.release(); throw error }
        }
    }

    private fun silence() { player?.let { old -> player = null; safely { old.release() } } }

    /** Follows the app: nothing sounds in the background. */
    fun foreground(on: Boolean) {
        if (active == on) return
        active = on
        if (on) { given = false; safely { pool?.autoResume() }; if (music > 0) track?.let(::start); breathe(); listen(true) } else { listen(false); hush(); give() }
    }

    private fun listen(on: Boolean) {
        if (on == listening) return
        listening = on
        safely { if (on) ContextCompat.registerReceiver(context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED) else context.unregisterReceiver(unplugged) }
    }

    fun release() { listen(false); still(); silence(); give(); safely { pool?.release() }; pool = null; ids.clear(); synchronized(loaded) { loaded.clear() }; engines = 0 }

    private inline fun safely(work: () -> Unit) = try { work() } catch (error: Exception) { Log.w("Ascendancy", "Ton nicht verfügbar", error); Unit }

    private companion object { const val STREAMS = 14; const val MUSIC = 0.7f; const val AIR = 0.6f }
}
