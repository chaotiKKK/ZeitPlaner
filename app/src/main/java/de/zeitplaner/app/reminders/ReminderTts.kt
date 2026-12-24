package de.zeitplaner.app.reminders

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Small helper around Android TextToSpeech. Failures are silent: reminders still work without TTS. */
object ReminderTts {
    @Volatile
    private var engine: TextToSpeech? = null
    @Volatile
    private var utteranceCounter: Long = 0

    fun speak(context: Context, text: String) {
        if (text.isBlank()) return
        try {
            shutdown()
            val appContext = context.applicationContext
            val tts = TextToSpeech(appContext) { status ->
                val current = engine
                if (status != TextToSpeech.SUCCESS || current == null) {
                    shutdown()
                    return@TextToSpeech
                }
                try {
                    val german = current.setLanguage(Locale.GERMAN)
                    if (german == TextToSpeech.LANG_MISSING_DATA || german == TextToSpeech.LANG_NOT_SUPPORTED) {
                        current.setLanguage(Locale.getDefault())
                    }
                    current.setSpeechRate(1.0f)
                    current.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = shutdown()

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = shutdown()
                        override fun onError(utteranceId: String?, errorCode: Int) = shutdown()
                    })
                    val id = "zeitplaner-${++utteranceCounter}"
                    current.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                } catch (_: Throwable) {
                    shutdown()
                }
            }
            engine = tts
        } catch (_: Throwable) {
            shutdown()
        }
    }

    @Synchronized
    fun stop() {
        shutdown()
    }

    private fun shutdown() {
        val current = engine
        engine = null
        if (current != null) {
            try {
                current.stop()
            } catch (_: Throwable) {
                // ignore
            }
            try {
                current.shutdown()
            } catch (_: Throwable) {
                // ignore
            }
        }
    }
}
