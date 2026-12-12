package cz.ingelingo.app.domain

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import android.view.View

/** Plays subtle audio tones and haptic feedback respecting user preferences. */
object FeedbackEffects {

    private var cachedGenerator: ToneGenerator? = null

    @Synchronized
    private fun getOrCreateGenerator(): ToneGenerator? =
        cachedGenerator ?: runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45)
        }.getOrNull()?.also { cachedGenerator = it }

    fun playAnswerFeedback(
        view: View,
        isCorrect: Boolean,
        soundEnabled: Boolean,
        hapticsEnabled: Boolean
    ) {
        if (hapticsEnabled) {
            val constant = if (isCorrect) {
                HapticFeedbackConstants.CONTEXT_CLICK
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(constant)
        }
        if (soundEnabled) {
            val tone = if (isCorrect) {
                ToneGenerator.TONE_PROP_ACK
            } else {
                ToneGenerator.TONE_PROP_NACK
            }
            val durationMs = if (isCorrect) 85 else 140
            runCatching {
                getOrCreateGenerator()?.startTone(tone, durationMs)
            }
        }
    }
}
