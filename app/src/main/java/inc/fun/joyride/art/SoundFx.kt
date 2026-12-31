// Adapted for Skydroid from nOS setup. Copyright 2026 Fun Limited Liability Company.
// SPDX-License-Identifier: Apache-2.0
package inc.`fun`.joyride.art

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Interface sounds Boss can actually hear.
 *
 * The old ToneGenerator beeps were 50 ms at volume 55 and were skipped
 * whenever the ringer was not NORMAL, so on the phone they were inaudible.
 * These are plain generated sine tones (no audio files, no licence issue),
 * longer and near full amplitude, on the sonification stream. The Settings
 * toggle still turns them off.
 */
object SoundFx {
    fun enabled(context: Context): Boolean =
        context.getSharedPreferences("setup", Context.MODE_PRIVATE)
            .getBoolean("sound_fx", true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("setup", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("sound_fx", enabled)
            .apply()
    }

    fun tap(context: Context) = play(context, 880.0, 120)
    fun success(context: Context) = play(context, 1318.0, 240)
    fun error(context: Context) = play(context, 220.0, 280)
    fun listen(context: Context) = play(context, 988.0, 200)

    private fun play(context: Context, freqHz: Double, durationMs: Int) {
        try {
            if (!enabled(context)) return
            val sampleRate = 44100
            val frames = sampleRate * durationMs / 1000
            val pcm = ShortArray(frames)
            for (i in 0 until frames) {
                // Short fade in/out so the tone does not click.
                val envelope = minOf(1.0, minOf(i, frames - i) / (sampleRate * 0.01))
                pcm[i] = (sin(2 * PI * freqHz * i / sampleRate) * 0.9 * envelope * Short.MAX_VALUE)
                    .toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.setNotificationMarkerPosition(frames)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) { t?.release() }
                override fun onPeriodicNotification(t: AudioTrack?) {}
            })
            track.play()
        } catch (_: Exception) {
            // Interface sound is optional; never let it break a tap.
        }
    }
}
