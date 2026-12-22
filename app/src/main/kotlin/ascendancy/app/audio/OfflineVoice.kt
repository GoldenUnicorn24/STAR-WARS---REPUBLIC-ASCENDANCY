package ascendancy.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Optional on-device reading of a HoloNet message. Uses only installed German voices. */
internal class OfflineVoice(private val context: Context, private val handler: Handler, private val speaking: (Boolean) -> Unit) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var pending: (() -> Unit)? = null

    fun speak(text: String, volume: () -> Float, report: (String) -> Unit) {
        pending = play@{
            val tts = engine ?: return@play
            val voice = if (ready) tts.voices.orEmpty().filter {
                it.locale.language == Locale.GERMAN.language && !it.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }.maxByOrNull { it.quality } else null
            val level = volume()
            if (level <= 0f) return@play
            if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) {
                report("Auf diesem Gerät ist keine deutsche Offline-Stimme eingerichtet.")
            } else if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle().apply {
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, level)
                }, "holo-message") != TextToSpeech.SUCCESS
            ) report("Die Nachricht konnte nicht vorgelesen werden.")
        }
        try {
            if (engine == null) {
                engine = TextToSpeech(context) { result ->
                    handler.post {
                        if (engine != null) {
                            ready = result == TextToSpeech.SUCCESS
                            if (ready) engine?.setAudioAttributes(AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                            if (ready) engine?.setOnUtteranceProgressListener(progress)
                            playPending()
                            if (!ready) release()
                        }
                    }
                }
            } else if (ready) playPending()
        } catch (_: RuntimeException) {
            release()
            report("Die lokale Sprachausgabe ist nicht verfügbar.")
        }
    }

    /** Called on a thread of the speech engine. */
    private val progress = object : UtteranceProgressListener() {
        private fun tell(on: Boolean) { handler.post { if (engine != null) speaking(on) } }
        override fun onStart(id: String?) = tell(true)
        override fun onDone(id: String?) = tell(false)
        override fun onStop(id: String?, interrupted: Boolean) = tell(false)
        override fun onError(id: String?, code: Int) = tell(false)
        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) = tell(false)
    }

    private fun playPending() {
        val action = pending
        pending = null
        action?.invoke()
    }

    fun stop() {
        pending = null
        engine?.stop()
    }

    fun release() {
        stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
