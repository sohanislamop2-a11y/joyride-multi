// Adapted for Skydroid from nOS setup. Copyright 2026 Fun Limited Liability Company.
// SPDX-License-Identifier: Apache-2.0
package inc.`fun`.joyride.art

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator

/** Small interface sounds. One generator lives for the whole app; it is never released. */
object SoundFx {
    private var generator: ToneGenerator? = null

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences("setup", Context.MODE_PRIVATE)
            .getBoolean("sound_fx", true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("setup", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sound_fx", enabled)
            .apply()
    }

    fun tap(context: Context) = play(context, ToneGenerator.TONE_PROP_BEEP, 50)

    fun success(context: Context) = play(context, ToneGenerator.TONE_PROP_ACK, 180)

    fun error(context: Context) = play(context, ToneGenerator.TONE_PROP_NACK, 200)

    fun listen(context: Context) = play(context, ToneGenerator.TONE_PROP_PROMPT, 150)

    private fun play(context: Context, tone: Int, durationMs: Int) {
        try {
            if (!enabled(context)) return
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
            synchronized(this) {
                val gen = generator
                    ?: ToneGenerator(AudioManager.STREAM_MUSIC, 55).also { generator = it }
                gen.startTone(tone, durationMs)
            }
        } catch (_: Exception) {
            // Interface sound is optional; never let it break a tap.
        }
    }
}
