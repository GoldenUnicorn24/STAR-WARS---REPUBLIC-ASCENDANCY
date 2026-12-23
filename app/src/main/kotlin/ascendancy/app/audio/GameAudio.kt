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
import android.media.VolumeShaper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import ascendancy.app.battle.Cue
import ascendancy.app.battle.CueKind

enum class UiSound(internal val file: String) { TAP("tap"), CONFIRM("confirm"), ALERT("alert"), MESSAGE("message") }
enum class Track(internal val file: String) { CAMPAIGN("music_campaign"), BATTLE("music_battle") }
/** What surrounds the player. In a battle in orbit the engines of the fleet take its place. Which one fits is decided by [AudioScenes]. */
enum class Scene(internal val file: String) {
    BRIDGE("ambience_bridge"), TEMPLE("ambience_temple"), STATION("ambience_station"), QUARTERS("ambience_quarters"), FIELD("ambience_field")
}
/** The sliders of the settings that can be tried out. */
enum class SoundChannel { MUSIC, ATMOSPHERE, EFFECTS, UI, VOICE }

/** Volumes in percent. The atmosphere is off until the player wants it: menus stay calm. */
data class SoundLevels(val master: Int = 100, val music: Int = 35, val atmosphere: Int = 0, val effects: Int = 70, val ui: Int = 40, val voice: Int = 45)

/** Three complete mixes for one touch. The master volume belongs to the player and is never part of a preset. */
enum class SoundPreset(val label: String, val text: String, val levels: SoundLevels) {
    QUIET("Ruhig", "Leise Musik, keine Atmosphäre, gedämpftes Gefecht.", SoundLevels(music = 20, atmosphere = 0, effects = 45, ui = 25, voice = 45)),
    STANDARD("Standard", "Empfohlen. Ohne Atmosphäre.", SoundLevels()),
    CINEMA("Kino", "Kräftige Musik, Klänge des Ortes und volles Gefecht.", SoundLevels(music = 60, atmosphere = 45, effects = 90, ui = 40, voice = 60));

    companion object {
        /** The mix the sliders form at the moment, null for an own one. */
        fun of(music: Int, atmosphere: Int, effects: Int, ui: Int, voice: Int) = entries.find { it.levels.copy(master = 100) == SoundLevels(100, music, atmosphere, effects, ui, voice) }
    }
}

/** Music and ambience each have a single streaming player. Short cues share a bounded SoundPool. */
class GameAudio(private val context: Context) {
    var master = USUAL.master; private set
    var music = USUAL.music; private set
    var effects = USUAL.effects; private set
    var ui = USUAL.ui; private set
    var atmosphere = USUAL.atmosphere; private set
    var voice = USUAL.voice; private set

    private val handler = Handler(Looper.getMainLooper())
    /** While a message is read aloud, music and room step back. */
    private var talking = false
    private val reader = OfflineVoice(context, handler) { speaking -> if (talking != speaking) { talking = speaking; syncLoops() } }
    private var pool: SoundPool? = null
    /** Short sounds that really went to a player since the start of the app. */
    var sounded = 0; private set
    private val ids = HashMap<String, Int>()
    private val loaded = HashSet<Int>()
    private val cues = CueMix()
    private var track: Track? = null
    private var scene: Scene? = null
    private var engines = false
    private var musicLoop: Loop? = null
    private var roomLoop: Loop? = null
    /** A loop that is just fading out. There is never more than one, whatever changes how fast. */
    private var leaving: Loop? = null
    /** Room and short sound the player is trying out in the settings. */
    private var trial: Scene? = null
    private var wanted: Pair<String, Float>? = null
    private val endTrial = Runnable { trial = null; syncLoops() }
    /** When the own sound was last cut off, and the second question after it. */
    private var ended = -ECHO
    private val again = Runnable { if (!silent) { syncLoops(); prepare() } }
    private var listening = false
    private var active = false
    private var share = 1f
    private var given = false
    private val manager get() = context.getSystemService(AudioManager::class.java)
    private var request: AudioFocusRequest? = null
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            given = true
            hush()
            give()
        }
    }

    private val effectGain get() = gain(effects) * CueMix.EFFECTS

    /** Players that are open right now. Two at most, and a third only for the moment in which one fades out. */
    val openPlayers get() = listOf(musicLoop, roomLoop, leaving).count { it != null && !it.closed }

    /** What the test build shows and what tests read: the real state, not the settings. */
    fun status() = "Musik ${musicLoop?.takeIf { !it.closed }?.let { "${it.file} ${(it.volume * 100).let { v -> "%.1f".format(java.util.Locale.GERMAN, v) }} %${if (it.started) "" else ", lädt"}" } ?: "aus"} · " +
        "Raum ${roomLoop?.takeIf { !it.closed }?.let { "${it.file} ${(it.volume * 100).let { v -> "%.1f".format(java.util.Locale.GERMAN, v) }} %" } ?: "aus"} · Spieler $openPlayers · Klänge $sounded · ${if (silent) "still" else "aktiv"}"
    val playing get() = musicLoop?.closed == false
    /** The file of the room that sounds at the moment, null for none. */
    val room get() = roomLoop?.takeIf { !it.closed }?.file
    val silent get() = !active || given || share == 0f || master == 0

    private val focus = AudioManager.OnAudioFocusChangeListener { change ->
        if (request != null && active) when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> { share = 1f; syncLoops() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { share = 0.25f; reader.stop(); closePool(); syncLoops() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { share = 0f; hush() }
            AudioManager.AUDIOFOCUS_LOSS -> { given = true; hush(); give() }
        }
    }

    private fun attributes(kind: Int) = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(kind).build()

    private fun canPlay(): Boolean {
        if (silent) return false
        if (request != null) return true
        val sound = manager ?: return true
        // Respect audio that was already playing when the game opened. The system also counts the game's own music for a moment after it
        // has ended. Whoever switches the sound off and on again at once would otherwise stay in silence, so it is asked again shortly after.
        if (sound.isMusicActive) {
            if (SystemClock.uptimeMillis() - ended < ECHO) { handler.removeCallbacks(again); handler.postDelayed(again, AGAIN) }
            return false
        }
        val fresh = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setOnAudioFocusChangeListener(focus, handler)
            .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
            .build()
        if (sound.requestAudioFocus(fresh) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        request = fresh
        return true
    }

    private fun give() {
        val old = request
        request = null
        if (old != null) safely { manager?.abandonAudioFocusRequest(old) }
        share = 1f
    }

    fun volumes(
        music: Int,
        effects: Int,
        ui: Int,
        atmosphere: Int = this.atmosphere,
        master: Int = this.master,
        voice: Int = this.voice,
    ) {
        val stopSpeech = this.master != master || this.voice != voice
        val stopCues = this.master != master || this.effects > effects || this.ui > ui
        this.master = master.coerceIn(0, 100)
        this.voice = voice.coerceIn(0, 100)
        if (stopSpeech) reader.stop()
        this.music = music.coerceIn(0, 100)
        this.effects = effects.coerceIn(0, 100)
        this.ui = ui.coerceIn(0, 100)
        this.atmosphere = atmosphere.coerceIn(0, 100)
        // Only a lower or silent slider has to cut off what still rings. Everything else keeps the loaded sounds.
        if (stopCues) closePool()
        given = false
        if (this.master == 0 || listOf(this.music, this.effects, this.ui, this.atmosphere, this.voice).all { it == 0 }) {
            hush()
            give()
        } else {
            syncLoops()
            prepare()
        }
    }

    private fun gain(percent: Int): Float {
        val channel = percent / 100f
        val overall = master / 100f
        return channel * channel * overall * overall
    }

    private fun open(): SoundPool = pool ?: SoundPool.Builder().setMaxStreams(CueMix.STREAMS)
        .setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_SONIFICATION)).build().also { fresh ->
            pool = fresh
            fresh.setOnLoadCompleteListener { source, id, status ->
                if (source === pool && status == 0) {
                    loaded += id
                    wanted?.takeIf { ids[it.first] == id }?.let { (name, level) -> wanted = null; if (!silent) safely { play(name, level, level, priority = 5) } }
                }
            }
            for (name in CueKind.entries.map(CueMix::file) + UiSound.entries.map { it.file }) {
                safely { context.assets.openFd("audio/$name.ogg").use { ids[name] = fresh.load(it, 1) } }
            }
        }

    private fun closePool() {
        val old = pool
        pool = null
        loaded.clear()
        ids.clear()
        safely { old?.release() }
    }

    private fun play(name: String, left: Float, right: Float, rate: Float = 1f, priority: Int) {
        val current = open()
        val id = ids[name] ?: return
        if (id in loaded && current.play(id, left.coerceIn(0f, CueMix.LOUDEST), right.coerceIn(0f, CueMix.LOUDEST), priority, 0, rate) != 0) sounded++
    }

    fun ui(sound: UiSound) {
        val level = gain(ui) * share * 0.35f * CueMix.PRESENCE
        if (level > 0f && canPlay()) safely { play(sound.file, level, level, priority = 5) }
    }

    fun speak(text: String, report: (String) -> Unit) {
        if (voice == 0 || master == 0) return report("Stimmen oder Gesamtlautstärke sind ausgeschaltet.")
        if (!canPlay()) return report("Der Ton ist derzeit nicht verfügbar.")
        reader.speak(text, { if (silent) 0f else (voice / 100f) * gain(100) * share * 0.20f * CueMix.PRESENCE }, report)
    }

    fun stopSpeech() = reader.stop()

    /**
     * Plays a short example of one slider with exactly the volume the game uses. Nothing starts by itself and nothing stays on:
     * a room ends after a few seconds. Returns the reason if there is nothing to hear.
     */
    fun tryOut(channel: SoundChannel, report: (String) -> Unit) {
        val level = when (channel) {
            SoundChannel.MUSIC -> music; SoundChannel.ATMOSPHERE -> atmosphere; SoundChannel.EFFECTS -> effects
            SoundChannel.UI -> ui; SoundChannel.VOICE -> voice
        }
        if (master == 0) return report("Die Gesamtlautstärke steht auf Aus.")
        if (level == 0) return report("Dieser Regler steht auf Aus.")
        given = false
        if (!canPlay()) return report("Gerade spielt eine andere App. Deren Ton hat Vorrang.")
        when (channel) {
            SoundChannel.MUSIC -> { syncLoops(); report("Die Musik läuft mit dieser Lautstärke.") }
            SoundChannel.ATMOSPHERE -> {
                trial = Scene.BRIDGE
                syncLoops()
                handler.removeCallbacks(endTrial)
                handler.postDelayed(endTrial, TRIAL)
                report("Schiffsraum, einige Sekunden lang.")
            }
            SoundChannel.EFFECTS -> sample("turbolaser", effectGain * share * 0.75f)
            SoundChannel.UI -> sample(UiSound.CONFIRM.file, gain(ui) * share * 0.35f * CueMix.PRESENCE)
            SoundChannel.VOICE -> speak("So klingt eine vorgelesene Nachricht.", report)
        }
    }

    private fun sample(name: String, level: Float) = safely {
        open()
        val id = ids[name]
        if (id != null && id in loaded) { play(name, level, level, priority = 5) } else { wanted = Pair(name, level) }
    }

    fun prepare() {
        if (!silent && (effects > 0 || ui > 0)) safely { open() }
    }

    /**
     * One event of the battle. [side] runs from -1 at the left edge to 1 at the right, [near] from 0 far away to 1 in view.
     * The same kind sounds only so often, otherwise a fleet becomes one long noise.
     */
    fun battle(cue: Cue, side: Float, near: Float) {
        if (effectGain == 0f || near <= 0f || !canPlay()) return
        cues.of(cue, side, near, effectGain * share, SystemClock.uptimeMillis())?.let { v -> safely { play(v.file, v.left, v.right, v.rate, v.priority) } }
    }

    fun engines(on: Boolean) {
        if (engines == on) return
        engines = on
        syncLoops()
    }

    fun scene(next: Scene?) {
        if (scene == next) return
        scene = next
        syncLoops()
    }

    fun music(next: Track?) {
        if (track == next) return
        track = next
        syncLoops()
    }

    private fun syncLoops() {
        val back = share * if (talking) 0.35f else 1f
        musicLoop = updateLoop(musicLoop, track?.file, gain(music) * 0.46f * CueMix.PRESENCE * back)
        val room = if (engines && effects > 0) "engines" else (trial ?: scene)?.file
        val level = if (room == "engines") gain(effects) * 0.16f * CueMix.PRESENCE else gain(atmosphere) * 0.35f * CueMix.PRESENCE
        roomLoop = updateLoop(roomLoop, room, level * back)
    }

    private fun updateLoop(old: Loop?, file: String?, volume: Float): Loop? {
        if (file == null || volume <= 0f || !canPlay()) {
            old?.let(::leave)
            return null
        }
        if (old?.file == file && !old.closed) {
            old.volume = volume
            if (old.started) safely { old.player.setVolume(volume, volume) }
            return old
        }
        old?.let(::leave)
        val loop = Loop(file, MediaPlayer(), volume)
        return try {
            val player = loop.player
            player.setAudioAttributes(attributes(AudioAttributes.CONTENT_TYPE_MUSIC))
            context.assets.openFd("audio/$file.ogg").use {
                player.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            player.isLooping = true
            player.setOnPreparedListener {
                // The slider or the scene may have changed while the file was being opened.
                if (loop.closed) return@setOnPreparedListener
                if (silent) return@setOnPreparedListener loop.close()
                safely {
                    it.setVolume(loop.volume, loop.volume)
                    loop.fade = it.createVolumeShaper(FADE_IN)
                    loop.fade?.apply(VolumeShaper.Operation.PLAY)
                    it.start()
                    loop.started = true
                }
            }
            player.setOnErrorListener { _, _, _ -> loop.close(); true }
            player.prepareAsync()
            loop
        } catch (error: Exception) {
            loop.close()
            Log.w("Ascendancy", "Tondatei nicht verfügbar: $file", error)
            null
        }
    }

    /** Lets a loop go without a click. Silence that is demanded at once goes through [hush] instead. */
    private fun leave(loop: Loop) {
        if (loop.closed) return
        if (!loop.started || silent) return loop.close()
        leaving?.close()
        try {
            // A second shaper multiplies with the first one, so leaving during the fade-in stays smooth as well.
            loop.farewell = loop.player.createVolumeShaper(FADE_OUT)
            loop.farewell?.apply(VolumeShaper.Operation.PLAY)
            leaving = loop
            handler.postDelayed({ loop.close(); if (leaving === loop) leaving = null }, FADE + 40)
        } catch (error: Exception) {
            Log.w("Ascendancy", "Ausblenden nicht verfügbar", error)
            loop.close()
        }
    }

    private fun hush() {
        if (openPlayers > 0 || pool != null) ended = SystemClock.uptimeMillis()
        handler.removeCallbacks(again)
        reader.stop()
        talking = false
        handler.removeCallbacks(endTrial)
        trial = null
        wanted = null
        leaving?.close()
        leaving = null
        musicLoop?.close()
        musicLoop = null
        roomLoop?.close()
        roomLoop = null
        closePool()
    }

    fun foreground(on: Boolean) {
        if (active == on) return
        active = on
        if (on) {
            given = false
            listen(true)
            syncLoops()
            prepare()
        } else {
            listen(false)
            hush()
            give()
        }
    }

    private fun listen(on: Boolean) {
        if (on == listening) return
        safely {
            if (on) ContextCompat.registerReceiver(context, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            else context.unregisterReceiver(unplugged)
            listening = on
        }
    }

    fun release() {
        foreground(false)
        reader.release()
        hush()
        give()
    }

    private class Loop(val file: String, val player: MediaPlayer, var volume: Float) {
        var closed = false
            private set
        var started = false
        var fade: VolumeShaper? = null
        var farewell: VolumeShaper? = null

        fun close() {
            if (closed) return
            closed = true
            safely { fade?.close() }
            safely { farewell?.close() }
            safely { player.release() }
        }
    }

    companion object {
        /** Used for a new installation and by "Ton zurücksetzen". Sliders somebody has moved are never changed by an update. */
        val USUAL = SoundLevels()
        private const val FADE = 320L
        private const val TRIAL = 9_000L
        private const val ECHO = 5_000L
        private const val AGAIN = 400L

        private val FADE_OUT: VolumeShaper.Configuration = VolumeShaper.Configuration.Builder()
            .setDuration(FADE).setCurve(floatArrayOf(0f, 1f), floatArrayOf(1f, 0f)).build()

        private val FADE_IN: VolumeShaper.Configuration = VolumeShaper.Configuration.Builder()
            .setDuration(600).setCurve(floatArrayOf(0f, 1f), floatArrayOf(0f, 1f)).build()

        private inline fun safely(work: () -> Unit) {
            try { work() } catch (error: Exception) { Log.w("Ascendancy", "Ton nicht verfügbar", error) }
        }
    }
}
