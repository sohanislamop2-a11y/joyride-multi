package com.brokotha.core

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

// BroKotha clean-room Part3: Bangla voice shona (SpeechRecognizer) + bola (TextToSpeech).
// Shona: bn-BD, partial result shoho — user bolte boltei lekha pawa jay.
// Bola: bn-BD voice try, na thakle phone-er default voice.
// Sob kaj main thread-e hoy, karon SpeechRecognizer main thread chara banano jay na.

class VoiceManager(
    context: Context,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val banglaLocale = Locale("bn", "BD")

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var shutDown = false

    // TTS init hobar age speak() ashle lekha ekhane joma thake, init hole bola hoy.
    private val pendingSpeech = mutableListOf<String>()

    init {
        // TTS age thekei baniye rakha hoy jate prothom speak()-e deri na hoy.
        mainHandler.post { createTts() }
    }

    /** Bangla shona shuru. Result ashle onResult, somossa hole Bangla onError. */
    fun startListening() {
        mainHandler.post {
            if (shutDown) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                onError("এই ফোনে ভয়েস চেনার সুবিধা নেই। লিখে কমান্ড দিন।")
                return@post
            }
            // Nijer bola kotha jate nijei na shune fele, age TTS thamano hoy.
            if (ttsReady) tts?.stop()

            val active = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                it.setRecognitionListener(recognitionListener)
                recognizer = it
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            }
            try {
                active.startListening(intent)
            } catch (e: SecurityException) {
                onError("মাইক্রোফোনের অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন।")
            } catch (e: RuntimeException) {
                onError("ভয়েস শোনা শুরু করা গেল না। আবার চেষ্টা করুন।")
            }
        }
    }

    /** Lekha bole shonano hoy. Ager bola theme notun ta shuru hoy (QUEUE_FLUSH). */
    fun speak(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        mainHandler.post {
            if (shutDown) return@post
            if (ttsReady) {
                speakNow(trimmed, TextToSpeech.QUEUE_FLUSH)
            } else {
                // Init ekhono hoyni (ba TTS bananoi hoyni) — queue-te rekhe dao.
                if (tts == null) createTts()
                pendingSpeech.add(trimmed)
            }
        }
    }

    /** Recognizer + TTS bondho kore resource chere dey. Erpor ar kaj korbe na. */
    fun shutdown() {
        mainHandler.post {
            if (shutDown) return@post
            shutDown = true
            pendingSpeech.clear()
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            tts?.stop()
            tts?.shutdown()
            tts = null
            ttsReady = false
        }
    }

    // Main thread-ei daka hoy (init / speak theke post kore).
    private fun createTts() {
        if (shutDown || tts != null) return
        tts = TextToSpeech(appContext) { status ->
            // Ei callback main thread-e ashe.
            if (shutDown) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                pendingSpeech.clear()
                onError("ভয়েসে বলা যাচ্ছে না। ফোনের Text-to-Speech সেটিংস দেখুন।")
                return@TextToSpeech
            }
            val engine = tts ?: return@TextToSpeech
            val result = engine.setLanguage(banglaLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA ||
                result == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                // Bangla voice nai — phone-er default voice-ei bolbe.
                engine.setLanguage(Locale.getDefault())
            }
            ttsReady = true
            // Init-er age joma lekha gula por por bola hoy.
            val queued = pendingSpeech.toList()
            pendingSpeech.clear()
            queued.forEachIndexed { index, line ->
                speakNow(
                    line,
                    if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                )
            }
        }
    }

    private fun speakNow(text: String, queueMode: Int) {
        tts?.speak(text, queueMode, null, "brokotha-${System.nanoTime()}")
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (text.isNullOrEmpty()) {
                onError("কিছু শোনা যায়নি। আবার বলুন।")
            } else {
                onResult(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (!text.isNullOrEmpty()) onResult(text)
        }

        override fun onError(error: Int) {
            onError(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH ->
                        "কথা বোঝা যায়নি। আবার বলুন।"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        "কোনো কথা শোনা যায়নি। আবার বলুন।"
                    SpeechRecognizer.ERROR_AUDIO ->
                        "মাইক্রোফোনে সমস্যা হচ্ছে। আবার চেষ্টা করুন।"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "মাইক্রোফোনের অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন।"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "ইন্টারনেট সংযোগ নেই। সংযোগ ঠিক করে আবার বলুন।"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        recognizer?.cancel()
                        "একটু অপেক্ষা করে আবার বলুন।"
                    }
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    ->
                        "এই ফোনে বাংলা ভয়েস চেনা যায় না।"
                    else ->
                        "ভয়েস শুনতে সমস্যা হলো। আবার চেষ্টা করুন।"
                },
            )
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
