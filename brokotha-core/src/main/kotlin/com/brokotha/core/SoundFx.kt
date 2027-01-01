package com.brokotha.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentHashMap

/**
 * Sound feedback.
 *
 * Choto sound (tap/listen/success/error/stop) assets/sound/ wav files
 * theke [SoundPool]-e preload hoye full volume-e (1.0) baje — chap dilei
 * deri chara shona jay, ekadhik sound ekshatheo bajte pare.
 *
 * Kono asset na thakle, load fail hole, ba load shesh howar agei chap
 * porle ToneGenerator volume 100 fallback baje — sound-er jonno app
 * kokhono atke thake na.
 *
 * Intro music (5s) ar ambient pani loop (8s) lomba bole SoundPool-e na:
 * SoundPool proti sound-e ~1MB decoded PCM porjonto rakhe, ei duita tar
 * cheye boro (1.76MB / 2.82MB) — tai loop duita MediaPlayer-ei baje.
 *
 * User chaile bondho korte pare; choice-ta prefs-e thake.
 */
class SoundFx(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var tone: ToneGenerator? = null
    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var released = false

    // ---------- SoundPool (choto WAV) ----------

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    /** fileName -> SoundPool soundId (load shuru hoyeche). */
    private val soundIds = ConcurrentHashMap<String, Int>()

    /** Load shesh hoye bajanor moto ready soundId gulo. */
    private val loadedIds: MutableSet<Int> =
        ConcurrentHashMap.newKeySet()

    /** Bajche emon stream gulo — enabled=false / release()-e thamate. */
    private val activeStreams: MutableSet<Int> =
        ConcurrentHashMap.newKeySet()

    private var introPlayer: MediaPlayer? = null
    private var ambientPlayer: MediaPlayer? = null

    init {
        soundPool.setOnLoadCompleteListener { _, soundId, status ->
            if (status == 0) loadedIds.add(soundId)
            // status != 0 hole loadedIds-e uthbe na — play() tokhon
            // ToneGenerator fallback bajabe.
        }
        // Ready 5ta WAV preload (stop.wav shoho pack ekhon purno).
        listOf(
                "tap.wav", "listen.wav", "success.wav", "error.wav", "stop.wav",
                "tear.wav", "reveal.wav", "start_press.wav",
            )
            .forEach { preload(it) }
    }

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
            if (!value) {
                introMusicStop()
                stopActiveStreams()
            }
        }

    private fun preload(fileName: String) {
        try {
            val afd = appContext.assets.openFd("sound/$fileName")
            val soundId = soundPool.load(afd, 1)
            afd.close()
            if (soundId != 0) soundIds[fileName] = soundId
        } catch (e: Exception) {
            // Asset nai — ei sound-er jonno tone fallback-i cholbe.
        }
    }

    /**
     * SoundPool diye WAV bajao.
     * @return true hole bajche; false hole caller ToneGenerator fallback bajabe
     * (asset nai / load hoyni / load fail / pool bajate parlo na).
     */
    private fun playWav(fileName: String): Boolean {
        if (released) return false
        val soundId = soundIds[fileName] ?: return false
        if (soundId !in loadedIds) return false
        val streamId = try {
            soundPool.play(soundId, 1.0f, 1.0f, 1, 0, 1.0f)
        } catch (e: RuntimeException) {
            0
        }
        if (streamId == 0) return false
        // Shesh hoye jawa purono streamId jome thakle porishkar kori;
        // thamano stream-e stop() call kora nirapod.
        if (activeStreams.size > 64) activeStreams.clear()
        activeStreams.add(streamId)
        return true
    }

    private fun stopActiveStreams() {
        activeStreams.forEach { streamId ->
            try {
                soundPool.stop(streamId)
            } catch (e: RuntimeException) {
                // Already shesh — kichu korar nai.
            }
        }
        activeStreams.clear()
    }

    // ---------- ToneGenerator fallback (volume 100) ----------

    private fun generator(): ToneGenerator? {
        if (tone == null) {
            tone = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)
            } catch (e: RuntimeException) {
                null
            }
        }
        return tone
    }

    private fun playTone(toneType: Int, durationMs: Int) {
        if (released) return
        try {
            generator()?.startTone(toneType, durationMs)
        } catch (e: RuntimeException) {
            // Sound na bajle app-er kaj atkabe na.
        }
    }

    /** WAV bajle seta-i, na hole purono tone pattern volume 100-e. */
    private fun play(fileName: String, fallback: () -> Unit) {
        if (!enabled || released) return
        if (!playWav(fileName)) fallback()
    }

    // ---------- Public API (ager motoi) ----------

    /** Button chaple click. */
    fun tap() = play("tap.wav") {
        playTone(ToneGenerator.TONE_DTMF_5, 70)
    }

    /** Mic shuru hole — "shunchi" bojhate sur. */
    fun listen() = play("listen.wav") {
        playTone(ToneGenerator.TONE_DTMF_1, 90)
        handler.postDelayed({ playTone(ToneGenerator.TONE_DTMF_3, 110) }, 120)
    }

    /** Kaj shesh hole khushi-r sur. */
    fun success() = play("success.wav") {
        playTone(ToneGenerator.TONE_DTMF_4, 100)
        handler.postDelayed({ playTone(ToneGenerator.TONE_DTMF_8, 140) }, 130)
    }

    /** Vul hole nichu sur. */
    fun error() = play("error.wav") {
        playTone(ToneGenerator.TONE_PROP_NACK, 260)
    }

    /** STOP chaple kora stop.wav, na bajle tone fallback. */
    fun stop() = play("stop.wav") {
        playTone(ToneGenerator.TONE_DTMF_0, 200)
    }

    /** Packet chhera — foil tear noise + crackle. */
    fun tear() = play("tear.wav") {
        playTone(ToneGenerator.TONE_DTMF_7, 180)
    }

    /** Character beriye asha — rising chime arpeggio + sparkle. */
    fun reveal() = play("reveal.wav") {
        playTone(ToneGenerator.TONE_DTMF_1, 90)
        handler.postDelayed({ playTone(ToneGenerator.TONE_DTMF_5, 90) }, 110)
        handler.postDelayed({ playTone(ToneGenerator.TONE_DTMF_9, 160) }, 220)
    }

    /** Start puck chap — deep thock + confirm chime. */
    fun startPress() = play("start_press.wav") {
        playTone(ToneGenerator.TONE_DTMF_0, 120)
    }

    // ---------- Intro music (lomba loop, MediaPlayer) ----------

    /**
     * Intro music loop-e full volume-e baje. Abar call korle dobara
     * shuru hobe na. Sound bondho (enabled=false) thakle bajbe na.
     */
    fun introMusicStart() {
        if (!enabled || released) return
        if (introPlayer == null) {
            introPlayer = loopPlayer("intro_music.wav", 1.0f)
        }
        // Ambient pani loop music-er niche halka (0.25) baje — age
        // ambientPlayer kokhonoi start hoto na, asset-ta mrito chilo.
        // introMusicStop()/enabled=false duitai thamay.
        if (ambientPlayer == null) {
            ambientPlayer = loopPlayer("ambient_pani_loop.wav", AMBIENT_VOLUME)
        }
    }

    /** Intro music + ambient duitai bondho kore release. */
    fun introMusicStop() {
        introPlayer?.let { stopAndRelease(it) }
        introPlayer = null
        ambientPlayer?.let { stopAndRelease(it) }
        ambientPlayer = null
    }

    private fun loopPlayer(fileName: String, volume: Float): MediaPlayer? {
        return try {
            val afd = appContext.assets.openFd("sound/$fileName")
            val player = MediaPlayer()
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            player.isLooping = true
            player.setVolume(volume, volume)
            player.prepare()
            player.start()
            player
        } catch (e: Exception) {
            null
        }
    }

    private fun stopAndRelease(player: MediaPlayer) {
        try {
            if (player.isPlaying) player.stop()
        } catch (e: IllegalStateException) {
            // Already bondho — release korlei hobe.
        }
        player.release()
    }

    /** Sob sound bondho: intro, ambient, SoundPool, tone. Abar call nirapod. */
    fun release() {
        if (released) return
        released = true
        handler.removeCallbacksAndMessages(null)
        introMusicStop()
        stopActiveStreams()
        soundPool.setOnLoadCompleteListener(null)
        soundPool.release()
        tone?.release()
        tone = null
    }

    private companion object {
        const val PREFS_NAME = "brokotha_sound"
        const val KEY_ENABLED = "sound_enabled"
        const val TONE_VOLUME = 100
        const val MAX_STREAMS = 6
        const val AMBIENT_VOLUME = 0.25f
    }
}
