package ascendancy.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.sin

/**
 * Finds out where a hiss comes from, on the phone where it is heard. Three sounds, one after the other: an open output that carries nothing, a pure tone made here
 * without any file, and the music of the game. A hiss that is there already in the first or second one belongs to the way out of the phone and not to a sound of the game.
 * Nothing is recorded and nothing leaves the device.
 */
class NoiseCheck(private val context: Context) {
    enum class Step(val label: String, val text: String) {
        SILENCE("1 · Stille", "Der Ausgang ist offen, aber es wird nichts gespielt."),
        TONE("2 · Reiner Ton", "Ein gerechneter Ton ohne Datei, Mixer und Musik des Spiels."),
    }
    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private val stop = Runnable { end() }

    fun play(step: Step) {
        end()
        val rate = rate(); val seconds = 4; val frames = rate * seconds
        val samples = ShortArray(frames)
        // Quiet enough for a headset and with soft edges, so that the tone itself brings no click.
        if (step == Step.TONE) for (i in 0 until frames) { val edge = minOf(1.0, i / (rate * 0.05), (frames - i) / (rate * 0.05)); samples[i] = (sin(2 * PI * 440 * i / rate) * 0.12 * edge * Short.MAX_VALUE).toInt().toShort() }
        track = try {
            AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(frames * 2).build().also { it.write(samples, 0, frames); it.play() }
        } catch (_: Exception) { null }
        handler.postDelayed(stop, seconds * 1_000L + 200)
    }

    fun end() { handler.removeCallbacks(stop); track?.let { runCatching { it.stop() }; it.release() }; track = null }

    private val manager get() = context.getSystemService(AudioManager::class.java)
    private fun rate() = manager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.takeIf { it in 8_000..192_000 } ?: 48_000

    /** What helps to compare two phones: the way out, its rate and the volume. No names of devices and nothing personal. */
    fun report(audio: GameAudio): String {
        val sound = manager ?: return "Kein Tondienst"
        val ways = sound.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { when (it.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Lautsprecher"; AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET -> "Kabel"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"; AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY -> null; else -> "Ausgang ${it.type}" } }.filterNotNull().distinct()
        val top = sound.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return "Android ${Build.VERSION.RELEASE}, ${Build.MODEL} · Ausgang ${ways.joinToString().ifEmpty { "unbekannt" }} · ${rate()} Hz (Spiel: 48000 Hz) · Puffer ${sound.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER) ?: "?"} · " +
            "Medienlautstärke ${sound.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / top} % · Regler Gesamt ${audio.master}, Musik ${audio.music}, Raum ${audio.atmosphere}, Effekte ${audio.effects} · ${audio.status()}"
    }
}
