package inc.`fun`.joyride.agent

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** The phone's own speech services, so voice works with every AI. Main thread only. */
internal class AgentVoice(private val context: Context, private val speak: Boolean) : AutoCloseable {
    class Unavailable(message: String) : Exception(message)

    /** Whether Bangla speech output can actually be used. Readable so callers never claim it blindly. */
    enum class BanglaTtsState { OFF, STARTING, READY_BN_BD, READY_BN, MISSING, FAILED }

    @Volatile
    var banglaTtsState: BanglaTtsState = if (speak) BanglaTtsState.STARTING else BanglaTtsState.OFF
        private set

    val isBanglaTtsReady: Boolean
        get() = banglaTtsState == BanglaTtsState.READY_BN_BD || banglaTtsState == BanglaTtsState.READY_BN

    /** Simple Bangla explanation for the user, or null when Bangla TTS is ready (or speech is off). */
    val banglaTtsMessage: String?
        get() = when (banglaTtsState) {
            BanglaTtsState.MISSING, BanglaTtsState.FAILED -> BANGLA_TTS_MISSING
            BanglaTtsState.STARTING -> "বাংলা ভয়েস তৈরি হচ্ছে। একটু অপেক্ষা করুন, অথবা কাজটি লিখে দিন।"
            else -> null
        }

    private var recognizer: SpeechRecognizer? = null
    private var listening: CompletableDeferred<String?>? = null
    private var speech: TextToSpeech? = null
    private val speechReady = CompletableDeferred<Boolean>()
    private var speaking: CompletableDeferred<Boolean>? = null
    private var utterance = 0

    init {
        if (speak) {
            lateinit var engine: TextToSpeech
            engine = TextToSpeech(context) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    banglaTtsState = BanglaTtsState.FAILED
                    speechReady.complete(false)
                } else {
                    // Prefer Bangladeshi Bangla, then any Bangla. Never fall back to another
                    // language silently: a missing Bangla voice is reported via the state above.
                    banglaTtsState = when {
                        engine.setLanguage(Locale("bn", "BD")) >= TextToSpeech.LANG_AVAILABLE ->
                            BanglaTtsState.READY_BN_BD
                        engine.setLanguage(Locale("bn")) >= TextToSpeech.LANG_AVAILABLE ->
                            BanglaTtsState.READY_BN
                        else -> BanglaTtsState.MISSING
                    }
                    speechReady.complete(isBanglaTtsReady)
                }
            }
            speech = engine
        }
    }

    private fun recognizer(): SpeechRecognizer {
        recognizer?.let { return it }
        val made = when {
            SpeechRecognizer.isRecognitionAvailable(context) -> SpeechRecognizer.createSpeechRecognizer(context)
            Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ->
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else -> throw Unavailable("এই ফোনে কথা শোনার সুবিধা নেই। বাংলা ভয়েস ডাউনলোড করুন, অথবা কাজটি লিখে দিন।")
        }
        recognizer = made
        return made
    }

    /** One spoken sentence, or null after silence or when interrupted. */
    suspend fun listen(): String? {
        val result = CompletableDeferred<String?>()
        listening = result
        val source = recognizer()
        source.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                // Up to 3 guesses are requested; the first non-empty one wins.
                result.complete(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstNotNullOfOrNull { it.trim().takeIf(String::isNotEmpty) })
            }
            override fun onError(error: Int) {
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        result.completeExceptionally(Unavailable("মাইক্রোফোন ব্যবহারের অনুমতি দিন। না হলে কাজটি লিখে দিন।"))
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        result.completeExceptionally(Unavailable("কথা শুনতে যোগাযোগ হয়নি। ইন্টারনেট সংযোগ দেখুন, অথবা কাজটি লিখে দিন।"))
                    ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE ->
                        result.completeExceptionally(Unavailable(BANGLA_VOICE_MISSING))
                    else -> result.complete(null)
                }
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        source.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, BANGLA_BD)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, BANGLA_BD)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // No partial results: nothing shows them yet, and skipping them keeps listening fast.
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3))
        try {
            // A recognizer that never calls back must not end the conversation.
            val text = withTimeoutOrNull(60_000) { result.await() }
            // Services report "busy" when restarted at once.
            if (text == null) delay(400)
            return text
        } finally {
            if (listening === result) listening = null
            if (!result.isCompleted || result.isCancelled) runCatching { source.cancel() }
        }
    }

    fun stopListening() {
        listening?.complete(null)
        runCatching { recognizer?.cancel() }
    }

    /**
     * Return after the words were spoken, so the microphone never hears them.
     * True only if Bangla TTS actually spoke; false when speech is off, the Bangla
     * voice is missing/failed (see [banglaTtsState] and [banglaTtsMessage]), or the
     * utterance failed or timed out. Callers that ignore the result keep working.
     */
    suspend fun say(text: String): Boolean {
        val engine = speech ?: return false
        if (withTimeoutOrNull(5_000) { speechReady.await() } != true) return false
        val done = CompletableDeferred<Boolean>()
        speaking = done
        val id = "joyride-${++utterance}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == id) done.complete(true) }
            @Deprecated("Required by older releases")
            override fun onError(utteranceId: String?) { if (utteranceId == id) done.complete(false) }
        })
        val spoken = text.take(TextToSpeech.getMaxSpeechInputLength().coerceAtMost(600))
        if (engine.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) return false
        return withTimeoutOrNull(60_000) { done.await() } ?: false
    }

    override fun close() {
        listening?.cancel()
        speaking?.cancel()
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { speech?.stop(); speech?.shutdown() }
        speech = null
        banglaTtsState = BanglaTtsState.OFF
    }

    private companion object {
        const val BANGLA_BD = "bn-BD"
        const val BANGLA_VOICE_MISSING =
            "বাংলা (bn-BD) ভয়েস ডাউনলোড করা নেই। ফোনের সেটিংস থেকে বাংলা ভয়েস ডাউনলোড করুন, অথবা কাজটি লিখে দিন।"
        const val BANGLA_TTS_MISSING =
            "বাংলা পড়ে শোনানোর ভয়েস নেই। ফোনের সেটিংস থেকে বাংলা ভয়েস ডাউনলোড করুন, অথবা কাজটি লিখে দিন।"

        // Named only from Android 12, though older services may already send them.
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
