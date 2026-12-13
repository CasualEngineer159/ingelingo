package cz.ingelingo.app.domain

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Lightweight wrapper around Android TextToSpeech for German pronunciation with optional slow mode. */
class PronunciationSpeaker(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.GERMAN)
                isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    fun speak(text: String, speechRate: Float = 1.0f) {
        if (!isReady) return
        tts?.setSpeechRate(speechRate.coerceIn(0.5f, 1.5f))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "${text.hashCode()}_$speechRate")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
