package com.brokotha.core

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/**
 * Choto choto sound feedback — ToneGenerator diye, kono audio file lage na.
 * User chaile bondho korte pare; choice-ta prefs-e thake.
 */
class SoundFx(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var tone: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        }

    private fun generator(): ToneGenerator? {
        if (tone == null) {
            tone = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME)
            } catch (e: RuntimeException) {
                null
            }
        }
        return tone
    }

    private fun play(toneType: Int, durationMs: Int) {
        if (!enabled) return
        try {
            generator()?.startTone(toneType, durationMs)
        } catch (e: RuntimeException) {
            // Sound na bajle app-er kaj atkabe na.
        }
    }

    /** Button chaple halka click. */
    fun tap() = play(ToneGenerator.TONE_DTMF_5, 70)

    /** Mic shuru hole — "shunchi" bojhate duto choto beep. */
    fun listen() {
        play(ToneGenerator.TONE_DTMF_1, 90)
        handler.postDelayed({ play(ToneGenerator.TONE_DTMF_3, 110) }, 120)
    }

    /** Kaj shesh hole khushi-r sur: nichu theke uchu. */
    fun success() {
        play(ToneGenerator.TONE_DTMF_4, 100)
        handler.postDelayed({ play(ToneGenerator.TONE_DTMF_8, 140) }, 130)
    }

    /** Vul hole lomba nichu tone. */
    fun error() = play(ToneGenerator.TONE_PROP_NACK, 260)

    /** STOP chaple kora tone. */
    fun stop() = play(ToneGenerator.TONE_DTMF_0, 200)

    fun release() {
        handler.removeCallbacksAndMessages(null)
        tone?.release()
        tone = null
    }

    private companion object {
        const val PREFS_NAME = "brokotha_sound"
        const val KEY_ENABLED = "sound_enabled"
        const val VOLUME = 70
    }
}
