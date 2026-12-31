package inc.`fun`.joyride.agent

import android.content.Context
import android.os.SystemClock
import com.dokar.quickjs.QuickJs
import inc.`fun`.joyride.Compat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Installs hot-reloadable JS/JSON modules from a GitHub Raw manifest URL into filesDir.
 * Every .js file is compiled by QuickJS and every .json file parsed before the active
 * directory is swapped, so a broken edit is rejected instead of crashing the app.
 */
internal object HotModules {
    // Phase 1 safety: remote hot-module code is disabled. No default URL, no
    // install, and previously installed scripts are never loaded or run.
    const val DEFAULT_URL = ""
    const val DISABLED_MESSAGE =
        "Install failed: hot modules disabled for safety (Phase 1): bairer code download/run bondho."
    private const val MAX_FILE = 2 * 1024 * 1024
    private const val MAX_FILES = 40

    private fun root(context: Context) = File(context.filesDir, "hot_modules")
    private fun active(context: Context) = File(root(context), "active")
    private fun staging(context: Context) = File(root(context), "staging")

    fun manifest(context: Context): JSONObject? {
        val file = File(active(context), "manifest.json")
        if (!file.isFile) return null
        return runCatching { JSONObject(file.readText()) }.getOrNull()
    }

    fun installedFiles(context: Context): List<String> {
        val dir = active(context)
        if (!dir.isDirectory) return emptyList()
        return dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path }.sorted().toList()
    }

    fun status(context: Context): String = DISABLED_MESSAGE

    fun normalizeUrl(input: String): String = "" // disabled, Phase 1

    suspend fun install(context: Context, rawUrl: String): String = DISABLED_MESSAGE

    fun activeScripts(context: Context): List<Pair<String, String>> = emptyList() // disabled, Phase 1

    private fun safePath(raw: String): String {
        val path = raw.trim().replace('\\', '/').removePrefix("./")
        if (path.isEmpty() || path.startsWith("/") || path.split('/').contains(".."))
            throw IOException("Unsafe path in manifest: $raw")
        return path
    }

    private fun fetch(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Joyride-HotModules/1.0")
        try {
            val status = conn.responseCode
            if (status != 200) throw IOException("HTTP $status for ${URI(url).path}")
            return String(Compat.readUpTo(conn.inputStream, MAX_FILE), Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    /** Compiles every script without running it: syntax errors never reach the live engine. */
    private fun validateJs(files: List<Pair<String, String>>) {
        if (files.isEmpty()) return
        val executor = Executors.newSingleThreadExecutor { Thread(it, "Joyride-js-validate") }
        val worker: ExecutorCoroutineDispatcher = executor.asCoroutineDispatcher()
        val engine = QuickJs.create(worker)
        try {
            for ((name, code) in files) engine.compile(code, name)
        } finally {
            engine.close()
            executor.shutdownNow()
        }
    }
}

/** Owns the live QuickJS runtime with the native AgentBridge, restartable in under a second. */
internal object HotEngine {
    private val lock = Any()
    private val ref = AtomicReference<Engine?>(null)
    @Volatile private var appContext: Context? = null
    @Volatile var status: String = "Not started"
        private set
    @Volatile var loadErrors: List<String> = emptyList()
        private set

    private class Engine(val js: QuickJs, val worker: ExecutorCoroutineDispatcher,
                         val executor: java.util.concurrent.ExecutorService)

    fun restart(context: Context): String = synchronized(lock) {
        appContext = context.applicationContext
        closeLocked()
        val executor = Executors.newSingleThreadExecutor { Thread(it, "Joyride-hot-engine") }
        val worker: ExecutorCoroutineDispatcher = executor.asCoroutineDispatcher()
        val started = SystemClock.elapsedRealtime()
        val built = try {
            kotlinx.coroutines.runBlocking(worker) {
                val js = QuickJs.create(worker)
                val bridge = AgentBridge(context.applicationContext)
                bridge.install(js)
                val scripts = HotModules.activeScripts(context)
                val errors = ArrayList<String>()
                for ((name, code) in scripts) {
                    try { js.compile(code, name); js.evaluate<Any?>(code, name) }
                    catch (e: Exception) { errors.add("$name: ${e.message ?: "error"}") }
                }
                val manifest = HotModules.manifest(context)
                if (manifest?.optBoolean("autorun") == true) {
                    val entry = manifest.optString("entry")
                    val code = scripts.firstOrNull { it.first == entry }?.second
                    try { if (code != null) js.evaluate<Any?>(code, entry) }
                    catch (e: Exception) { errors.add("$entry: ${e.message ?: "error"}") }
                }
                loadErrors = errors
                Engine(js, worker, executor)
            }
        } catch (e: Exception) {
            executor.shutdownNow()
            status = "Engine error: ${e.message ?: e.javaClass.simpleName}"
            return@synchronized status
        }
        ref.set(built)
        val ms = SystemClock.elapsedRealtime() - started
        status = "Engine ready in ${ms}ms · ${HotModules.activeScripts(context).size} scripts" +
            if (loadErrors.isEmpty()) "" else " · ${loadErrors.size} script error(s)"
        status
    }

    /**
     * Run inline when already on main: AgentBridge.dispatch() and NativeDiagnostics.onMain()
     * both execute inline on main, so no main.post + wait deadlock can occur. All native
     * UI callers still evaluate on background threads to keep main responsive.
     */
    fun evaluate(code: String, filename: String = "call.js"): String = evaluateInner(code, filename)

    private fun evaluateInner(code: String, filename: String): String = synchronized(lock) {
        val engine = ref.get() ?: return@synchronized "Engine not started"
        try {
            kotlinx.coroutines.runBlocking(engine.worker) {
                engine.js.evaluate<String>(code, filename) ?: "undefined"
            }
        } catch (e: Exception) {
            val message = "JS error: ${e.message ?: e.javaClass.simpleName}"
            appContext?.let { ctx ->
                runCatching {
                    JoySettings(ctx).saveFact("last_js_eval_error", "$filename: ${message.take(380)}")
                }
            }
            message
        }
    }

    /** Bounded ANR / JS failure fact for Engine diagnostics. */
    fun saveEvalError(detail: String) {
        appContext?.let { runCatching { JoySettings(it).saveFact("last_js_eval_error", detail.take(480)) } }
    }

    fun close() = synchronized(lock) { closeLocked() }

    private fun closeLocked() {
        val engine = ref.getAndSet(null)
        engine?.js?.close()
        engine?.executor?.shutdownNow()
    }
}
