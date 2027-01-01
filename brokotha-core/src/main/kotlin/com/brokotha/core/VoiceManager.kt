package com.brokotha.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.max

// Voxa voice: Bangla shona + bola (TextToSpeech).
//
// Shona-r poth (online age, offline fallback):
//   1. Internet thakle phone-er SpeechRecognizer (bn-BD) age try hoy.
//   2. Internet na thakle, ba online recognizer network/language error dile,
//      sherpa-onnx OnlineRecognizer diye assets/model theke offline Bangla
//      streaming STT chole (AudioRecord 16 kHz mono, 2 thread — Vivo Y21).
//   3. Offline model lazy-load: prothom offline shona-tei load hoy, app
//      shuru-te na; load howa model cache thake, shutdown()-e release hoy.
//
// Partial vs final (bug fix): partial result SHUDHU onPartial-e jay —
// lekha dekhanor jonno. Command chalano-r onResult shudhu final result-e
// ekbar-i daka hoy. Age onPartialResults soja onResult dakto bole kotha
// bolar majhe ek-i command bar bar cholte parto.

class VoiceManager(
    context: Context,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    // Optional: bolte bolte asha partial lekha (UI-te dekhanor jonno).
    // Eta diye kokhonoi command chalabe na — command shudhu onResult-e.
    private val onPartial: ((String) -> Unit)? = null,
) {
    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val banglaLocale = Locale("bn", "BD")

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    @Volatile
    private var shutDown = false

    // Ekta shona-session-er obostha. sessionId bodle gele purono callback
    // (online hok ba offline thread hok) ar result dite pare na.
    @Volatile
    private var listening = false

    @Volatile
    private var sessionId = 0

    @Volatile
    private var finalDelivered = false

    /** Sesh partial lekha — onPartial na dileo UI chaile eta porte pare. */
    @Volatile
    var lastPartialText: String = ""
        private set

    // Offline engine: ekta-i background thread, model load + decode sekhane.
    private val offlineExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var offlineRecognizer: OnlineRecognizer? = null

    @Volatile
    private var offlineModelFailed = false

    @Volatile
    private var offlineStopRequested = false

    // TTS init hobar age speak() ashle lekha ekhane joma thake, init hole bola hoy.
    private val pendingSpeech = mutableListOf<String>()

    init {
        // TTS age thekei baniye rakha hoy jate prothom speak()-e deri na hoy.
        // Offline model ekhane load hoy NA (lazy — prothom dorkare).
        mainHandler.post { createTts() }
    }

    /**
     * Bangla shona shuru. Online age, na hole offline.
     * Final lekha onResult-e ekbar, partial lekha onPartial-e, somossa
     * hole Bangla onError. Age thekei shunchhe hole notun call ignore hoy.
     */
    fun startListening() {
        mainHandler.post {
            if (shutDown || listening) return@post
            // Nijer bola kotha jate nijei na shune fele, age TTS thamano hoy.
            if (ttsReady) tts?.stop()

            sessionId++
            val session = sessionId
            finalDelivered = false
            lastPartialText = ""
            offlineStopRequested = false
            listening = true

            // Route sidhanto OfflineVoicePolicy-te (test kora jay):
            // internet nai + model ache = soja offline; online recognizer
            // nai = offline try; na hole online age.
            when (
                OfflineVoicePolicy.decideStart(
                    hasInternet = hasInternet(),
                    modelAvailable = findModelFiles() != null,
                    recognizerAvailable =
                        SpeechRecognizer.isRecognitionAvailable(appContext),
                )
            ) {
                OfflineVoicePolicy.Route.OFFLINE_NO_INTERNET -> {
                    startOffline(session, fallbackReason = null)
                    return@post
                }
                OfflineVoicePolicy.Route.OFFLINE_NO_RECOGNIZER -> {
                    startOffline(
                        session,
                        fallbackReason = "এই ফোনে অনলাইন ভয়েস চেনার সুবিধা নেই।",
                    )
                    return@post
                }
                OfflineVoicePolicy.Route.ONLINE -> Unit
            }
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
                deliverError(
                    session,
                    "মাইক্রোফোনের অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন।",
                )
            } catch (e: RuntimeException) {
                // Online shuru-i holo na — offline diye try kori.
                startOffline(session, fallbackReason = "অনলাইন ভয়েস শুরু করা গেল না।")
            }
        }
    }

    /** Shona majhpothe thamano. Erpor ei session-er kono callback asbe na. */
    fun stopListening() {
        mainHandler.post {
            if (!listening) return@post
            sessionId++
            listening = false
            offlineStopRequested = true
            recognizer?.cancel()
        }
    }

    /**
     * Offline Bangla model APK-te ache kina (additive API, UI badge-er
     * jonno). true hole internet charao voice command cholbe; false hole
     * network na thakle Bangla message diye likhe local command dite hobe.
     */
    fun isOfflineModelAvailable(): Boolean = findModelFiles() != null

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

    /** Recognizer + offline model + TTS bondho kore resource chere dey. */
    fun shutdown() {
        mainHandler.post {
            if (shutDown) return@post
            shutDown = true
            sessionId++
            listening = false
            offlineStopRequested = true
            pendingSpeech.clear()
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = null
            tts?.stop()
            tts?.shutdown()
            tts = null
            ttsReady = false
            // Model release offline thread-ei hoy: decode cholle seta shesh
            // howar porei release hobe (ek-i single-thread executor).
            try {
                offlineExecutor.execute {
                    offlineRecognizer?.release()
                    offlineRecognizer = null
                }
            } catch (e: RejectedExecutionException) {
                // Executor agei bondho — release korar kichu nai.
            }
            offlineExecutor.shutdown()
        }
    }

    // ---------- result delivery (sob main thread-e, session check shoho) ----------

    private fun deliverPartial(session: Int, text: String) {
        mainHandler.post {
            if (shutDown || session != sessionId || finalDelivered) return@post
            lastPartialText = text
            // Partial diye command chole na — shudhu lekha dekhao.
            onPartial?.invoke(text)
        }
    }

    private fun deliverFinal(session: Int, text: String) {
        mainHandler.post {
            if (shutDown || session != sessionId || finalDelivered) return@post
            finalDelivered = true
            listening = false
            onResult(text)
        }
    }

    private fun deliverError(session: Int, message: String) {
        mainHandler.post {
            if (shutDown || session != sessionId || finalDelivered) return@post
            finalDelivered = true
            listening = false
            onError(message)
        }
    }

    // ---------- online SpeechRecognizer ----------

    private val recognitionListener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            val session = sessionId
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (text.isNullOrEmpty()) {
                deliverError(session, "কিছু শোনা যায়নি। আবার বলুন।")
            } else {
                deliverFinal(session, text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            // BUG FIX: partial kokhonoi onResult-e jabe na (command cholbe na).
            if (!text.isNullOrEmpty()) deliverPartial(sessionId, text)
        }

        override fun onError(error: Int) {
            val session = sessionId
            when (error) {
                // Internet/server somossa ba phone-e Bangla online nai:
                // error na dekhiye offline model diye abar shona shuru.
                // Network/server/language error-e OfflineVoicePolicy
                // fallback bole — error na dekhiye offline shuru.
                in OfflineVoicePolicy.FALLBACK_ERROR_CODES ->
                    startOffline(
                        session,
                        fallbackReason =
                            OfflineVoicePolicy.fallbackReason(error),
                    )
                SpeechRecognizer.ERROR_NO_MATCH ->
                    deliverError(session, "কথা বোঝা যায়নি। আবার বলুন।")
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    deliverError(session, "কোনো কথা শোনা যায়নি। আবার বলুন।")
                SpeechRecognizer.ERROR_AUDIO ->
                    deliverError(session, "মাইক্রোফোনে সমস্যা হচ্ছে। আবার চেষ্টা করুন।")
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    deliverError(
                        session,
                        "মাইক্রোফোনের অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন।",
                    )
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recognizer?.cancel()
                    deliverError(session, "একটু অপেক্ষা করে আবার বলুন।")
                }
                else ->
                    deliverError(session, "ভয়েস শুনতে সমস্যা হলো। আবার চেষ্টা করুন।")
            }
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    // ---------- offline sherpa-onnx ----------

    private data class ModelFiles(
        val encoder: String,
        val decoder: String,
        val joiner: String,
        val tokens: String,
    )

    /**
     * assets/model theke model file khuje ber kore. Naam exact dhore newa
     * hoy na: encoder*.onnx / decoder*.onnx / joiner*.onnx / tokens.txt
     * (model/-er bhetore ek level subfolder-e thakleo cholbe), int8 file
     * thakle setai age newa hoy (Y21-te halka + druto). Na paile null.
     */
    private fun findModelFiles(): ModelFiles? {
        if (offlineModelFailed) return null
        val assets = appContext.assets
        val paths = mutableListOf<String>()
        try {
            for (entry in assets.list(MODEL_DIR).orEmpty()) {
                val children = try {
                    assets.list("$MODEL_DIR/$entry").orEmpty()
                } catch (e: Exception) {
                    emptyArray()
                }
                if (children.isEmpty()) {
                    paths.add(entry)
                } else {
                    children.forEach { paths.add("$entry/$it") }
                }
            }
        } catch (e: Exception) {
            return null
        }
        fun pick(prefix: String, suffix: String): String? =
            paths
                .filter {
                    val name = it.substringAfterLast('/')
                    name.startsWith(prefix) && name.endsWith(suffix)
                }
                .sortedWith(
                    compareByDescending<String> {
                        it.substringAfterLast('/').contains("int8")
                    }.thenBy { it.length },
                )
                .firstOrNull()
                ?.let { "$MODEL_DIR/$it" }

        val encoder = pick("encoder", ".onnx") ?: return null
        val decoder = pick("decoder", ".onnx") ?: return null
        val joiner = pick("joiner", ".onnx") ?: return null
        val tokens = pick("tokens", ".txt") ?: return null
        return ModelFiles(encoder, decoder, joiner, tokens)
    }

    // Main thread theke daka hoy. Model/mic na thakle Bangla error.
    private fun startOffline(session: Int, fallbackReason: String?) {
        if (shutDown || session != sessionId || finalDelivered) return
        val model = findModelFiles()
        if (model == null) {
            deliverError(
                session,
                OfflineVoicePolicy.offlineUnavailableMessage(fallbackReason),
            )
            return
        }
        if (appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            deliverError(
                session,
                "মাইক্রোফোনের অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন।",
            )
            return
        }
        offlineStopRequested = false
        try {
            offlineExecutor.execute { runOffline(session, model) }
        } catch (e: RejectedExecutionException) {
            deliverError(session, "ভয়েস শোনা শুরু করা গেল না। আবার চেষ্টা করুন।")
        }
    }

    // Lazy load: prothom offline shona-tei model load hoy (background
    // thread-e), pore cache theke chole. 2 thread — Vivo Y21 (Helio P35,
    // Cortex-A53) te beshi thread dile ulto slow + gorom hoy.
    private fun createOfflineRecognizer(model: ModelFiles): OnlineRecognizer {
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(SAMPLE_RATE, FEATURE_DIM),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    model.encoder,
                    model.decoder,
                    model.joiner,
                ),
                tokens = model.tokens,
                numThreads = NUM_THREADS,
                debug = false,
                provider = "cpu",
                modelType = "zipformer",
            ),
            endpointConfig = EndpointConfig(
                // Kotha na bole chup thakle 2.4s-e shesh (error jabe).
                EndpointRule(false, 2.4f, 0f),
                // Kotha bolar por 1.0s chup thaklei final command.
                EndpointRule(true, 1.0f, 0f),
                // Ekbare 20s-er beshi ek utterance na.
                EndpointRule(false, 0f, 20f),
            ),
            enableEndpoint = true,
            decodingMethod = "greedy_search",
        )
        return OnlineRecognizer(assetManager = appContext.assets, config = config)
    }

    // Background thread: AudioRecord 16 kHz mono PCM16 -> Float sample ->
    // sherpa streaming decode. Partial onPartial-e, endpoint-e final
    // onResult ekbar. Mic permission startOffline()-e check kora ache.
    @SuppressLint("MissingPermission")
    private fun runOffline(session: Int, model: ModelFiles) {
        var recorder: AudioRecord? = null
        var stream: OnlineStream? = null
        try {
            val engine = offlineRecognizer ?: try {
                createOfflineRecognizer(model).also { offlineRecognizer = it }
            } catch (t: Throwable) {
                // Model file/native lib somossa: bar bar load try kore
                // labh nai, ei process-e offline bondho dhore newa holo.
                offlineModelFailed = true
                throw t
            }
            val activeStream = engine.createStream()
            stream = activeStream

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            check(minBuffer > 0) { "AudioRecord buffer paoa jay ni" }
            val activeRecorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuffer, CHUNK_SAMPLES * 2 * 4),
            )
            recorder = activeRecorder
            check(activeRecorder.state == AudioRecord.STATE_INITIALIZED) {
                "AudioRecord toiri hoy ni"
            }
            activeRecorder.startRecording()
            check(activeRecorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "AudioRecord shuru hoy ni"
            }

            val buffer = ShortArray(CHUNK_SAMPLES)
            val samples = FloatArray(CHUNK_SAMPLES)
            val startedAt = System.currentTimeMillis()
            var lastPartial = ""

            while (!offlineStopRequested && !shutDown && session == sessionId) {
                val read = activeRecorder.read(buffer, 0, CHUNK_SAMPLES)
                if (read < 0) {
                    deliverError(session, "মাইক্রোফোনে সমস্যা হচ্ছে। আবার চেষ্টা করুন।")
                    return
                }
                if (read == 0) continue
                for (i in 0 until read) {
                    samples[i] = buffer[i] / 32768f
                }
                activeStream.acceptWaveform(
                    if (read == CHUNK_SAMPLES) samples else samples.copyOf(read),
                    SAMPLE_RATE,
                )
                while (engine.isReady(activeStream)) {
                    engine.decode(activeStream)
                }
                val text = engine.getResult(activeStream).text.trim()
                val endpoint = engine.isEndpoint(activeStream)
                if (endpoint) {
                    if (text.isNotEmpty()) {
                        deliverFinal(session, text)
                    } else {
                        deliverError(session, "কিছু শোনা যায়নি। আবার বলুন।")
                    }
                    return
                }
                if (text.isNotEmpty() && text != lastPartial) {
                    lastPartial = text
                    deliverPartial(session, text)
                }
                if (System.currentTimeMillis() - startedAt > MAX_OFFLINE_MS) {
                    if (text.isNotEmpty()) {
                        deliverFinal(session, text)
                    } else {
                        deliverError(session, "কিছু শোনা যায়নি। আবার বলুন।")
                    }
                    return
                }
            }
            // stopListening()/shutdown() diye thamano hoyeche — callback nai.
        } catch (t: Throwable) {
            if (!offlineStopRequested && !shutDown) {
                deliverError(
                    session,
                    "অফলাইন ভয়েসে সমস্যা হলো। আবার চেষ্টা করুন, বা লিখে কমান্ড দিন।",
                )
            }
        } finally {
            try {
                recorder?.stop()
            } catch (e: RuntimeException) {
                // Agei theme geche / shuru-i hoy ni.
            }
            recorder?.release()
            stream?.release()
        }
    }

    // Internet ache kina. ACCESS_NETWORK_STATE permission manifest-e na
    // thakle SecurityException ashe — tokhon online age try hoy, network
    // error ele offline fallback emnitei chole.
    private fun hasInternet(): Boolean {
        return try {
            val connectivity =
                appContext.getSystemService(ConnectivityManager::class.java)
                    ?: return true
            val network = connectivity.activeNetwork ?: return false
            val capabilities = connectivity.getNetworkCapabilities(network)
                ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: SecurityException) {
            true
        } catch (e: RuntimeException) {
            true
        }
    }

    // ---------- TTS ----------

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

    private companion object {
        const val MODEL_DIR = "model"
        const val SAMPLE_RATE = 16000
        const val FEATURE_DIM = 80
        const val NUM_THREADS = 2
        const val CHUNK_SAMPLES = 1600 // 100 ms kore audio
        const val MAX_OFFLINE_MS = 20_000L
    }
}

