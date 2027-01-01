package com.brokotha.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

// BroKotha server client: Cloudflare Worker-ke screen pathiye porer action ney.
// User-ke token bosate hoy na — app nije register kore token ney:
//   POST {endpoint}register  body: {"deviceId":"<uuid>"}
//   200: {"token":"...","expiresAt":...}  (token encrypted save hoy)
// AI contract: POST {endpoint}
//   header: Authorization: Bearer <device token>
//   body:   {"task":..., "screenText":..., "history":[{"role":"assistant","text":...}], "model":"fast"}
//   200:    {"text":"<ekta JSON action string>", "provider":"cloudflare"}
//   error:  {"error":"Bangla message","code":...}
// AI call 401 dile ekbar re-register kore abar try hoy (token expire hole).
// Cloud account (feature 4): POST {endpoint}account/register|login|change-pin
//   body: {"email":..., "pin":...}  (PIN shudhu HTTPS-e jay, save hoy na)
//   200:  {"token":"v2...","email":...,"expiresAt":"<ISO>","expiresIn":...}
// Cloud token SettingsStore-er encrypted jaygay boshe, tai AI call-e setai
// jay (quota account onujayi). Cloud token-e 401 ele device token-e neme
// jawa hoy na — user-ke abar login korte bola hoy.
// Token shudhu header-e jay — message, log ba exception-e kokhonoi na.
// Clean-room: nijer design, karo code copy na.

/**
 * Server theke decision ney. [decide] blocking network kaj kore, tai
 * caller-ke obosshoi background thread theke chalate hobe.
 *
 * [numberedProvider] bortoman screen-er number deya item gulo dey, jate
 * server "12 number-e tap koro" bolle asol jayga khuje paoa jay.
 * [screenSizeProvider] screen-er (width, height) pixel-e dey.
 *
 * Jekono bhul hole [CoreAction.Stop] Bangla karon shoho ferot ashe —
 * andaje kaj kora hoy na.
 */
/** Cloud register/login-er fol. [message] user-ke dekhanor moto Bangla. */
data class CloudAuthResult(val success: Boolean, val message: String)

/**
 * Server uttor-er pure sidhanto — Android/network charai test kora jay
 * (OfflineVoiceSelfTest-er ServerPolicy ongsho).
 */
internal object ServerPolicy {

    /** Ekbar abar try korar moto samoyik server bhul kina (502/503/504). */
    fun isTransientHttp(code: Int): Boolean = code == 502 || code == 503 || code == 504

    /** Server Bangla bhul na dile HTTP code onujayi Bangla karon. */
    fun httpErrorBangla(code: Int): String = when {
        code == 400 -> "সার্ভার অনুরোধটা বুঝতে পারেনি। আবার চেষ্টা করুন।"
        code == 403 -> "সার্ভার এই অনুরোধটা নিচ্ছে না। একটু পরে আবার চেষ্টা করুন।"
        code == 404 -> "সার্ভারের ঠিকানাটা ঠিক মনে হচ্ছে না। সেটিংসে ঠিকানাটা দেখুন।"
        code == 429 -> "এখন অনেক বেশি অনুরোধ যাচ্ছে। একটু পরে আবার চেষ্টা করুন।"
        code in 500..599 -> "সার্ভারে সমস্যা হচ্ছে। একটু পরে আবার চেষ্টা করুন।"
        else -> "সার্ভার থেকে উত্তর পাইনি (কোড $code)। একটু পরে আবার চেষ্টা করুন।"
    }

    /**
     * Cloud token-er meyad (epoch ms). Age ISO [expiresAtIso], na hole
     * [expiresInSeconds] diye hisab. Dutoi na thakle/baatil hole null —
     * andaje 30 din dhore neya hoy na, caller sotty kotha bolbe.
     */
    fun expiryMs(expiresAtIso: String, expiresInSeconds: Long, nowMs: Long): Long? {
        val iso = expiresAtIso.trim()
        if (iso.isNotEmpty()) {
            try {
                return java.time.Instant.parse(iso).toEpochMilli()
            } catch (e: Exception) {
                // ISO na hole niche expiresIn diye try hobe.
            }
        }
        return if (expiresInSeconds > 0L) nowMs + expiresInSeconds * 1000L else null
    }

    /** Server-er lekhar vitore token chole ele muche dao. */
    fun cleanToken(text: String, token: String): String =
        if (token.isNotEmpty() && text.contains(token)) text.replace(token, "•••") else text
}

class ServerDecisionMaker(
    private val settings: SettingsStore,
    private val numberedProvider: () -> List<NumberedItem>,
    private val screenSizeProvider: () -> Pair<Int, Int>,
) : DecisionMaker {

    // Register ekbare ekjon-i korbe, nahole duto call eksathe token
    // bodle felte pare. AI call lock-er baire chole.
    private val registerLock = Any()

    override fun decide(task: String, screenSummary: String, history: List<String>): CoreAction {
        val endpoint = settings.endpoint.trim()
        if (endpoint.isEmpty()) {
            return CoreAction.Stop("সার্ভারের ঠিকানা এখনো সেট করা হয়নি। সেটিংসে গিয়ে ঠিকানা দিন।")
        }

        // Token na thakle age nije register kore token nao — user-ke
        // Settings-e token bosate bola hobe na. Register-o network kaj,
        // decide()-er motoi caller-er background thread-ei chole.
        var token = when (val ensured = ensureToken(endpoint)) {
            is TokenOutcome.Ok -> ensured.token
            is TokenOutcome.Failed -> return ensured.stop
        }

        val body = JSONObject()
            .put("task", task)
            .put("screenText", screenSummary)
            .put("history", historyJson(history))
            .put("model", "fast")
            .toString()

        var outcome = callAi(endpoint, token, body)
        if (outcome is CallOutcome.Ok && outcome.code == 401 && token.startsWith("v2.")) {
            // Cloud login-er meyad sesh/baatil: chupchap device token-e
            // neme gele account-er quota/porichoy hariye jabe, tai thambo.
            return CoreAction.Stop("ক্লাউড লগইনের মেয়াদ শেষ হয়ে গেছে। আবার লগইন করুন।")
        }
        if (outcome is CallOutcome.Ok && outcome.code == 401) {
            // Token expire/batil hoyeche mone hoy: ekbar re-register kore
            // notun token diye ekbar-i abar try. Tarporo 401 hole niche
            // Bangla bhul bole thambo, ghurnayman try hobe na.
            token = when (val renewed = synchronized(registerLock) { register(endpoint) }) {
                is TokenOutcome.Ok -> renewed.token
                is TokenOutcome.Failed -> return renewed.stop
            }
            outcome = callAi(endpoint, token, body)
        }
        if (outcome is CallOutcome.Ok && ServerPolicy.isTransientHttp(outcome.code)) {
            // Samoyik server bhul (502/503/504): ektu opekkha kore ekbar-i
            // abar try. AI call-e server-e kono kaj hoy na, shudhu sidhanto
            // ashe, tai abar pathano nirapod. Tarporo bhul hole niche thambo.
            try {
                Thread.sleep(RETRY_DELAY_MS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return CoreAction.Stop("কাজটা থামিয়ে দেওয়া হয়েছে।")
            }
            outcome = callAi(endpoint, token, body)
            if (outcome is CallOutcome.Ok && outcome.code == 401 && token.startsWith("v2.")) {
                return CoreAction.Stop("ক্লাউড লগইনের মেয়াদ শেষ হয়ে গেছে। আবার লগইন করুন।")
            }
        }
        val (code, responseText) = when (outcome) {
            is CallOutcome.Ok -> outcome.code to outcome.text
            is CallOutcome.Failed -> return outcome.stop
        }
        if (code == 401) {
            return CoreAction.Stop("সার্ভার অ্যাপটাকে চিনতে পারছে না। একটু পরে আবার চেষ্টা করুন।")
        }

        val json = try {
            JSONObject(responseText)
        } catch (e: Exception) {
            return CoreAction.Stop("সার্ভারের উত্তর বুঝতে পারিনি।")
        }

        // Server Banglay bhul janale setai user-ke bolo (token thakle muche).
        val serverError = json.optStringOrEmpty("error").trim()
        if (serverError.isNotEmpty()) {
            return CoreAction.Stop(clean(serverError, token))
        }
        if (code !in 200..299) {
            return CoreAction.Stop(ServerPolicy.httpErrorBangla(code))
        }

        val actionText = json.optStringOrEmpty("text").trim()
        if (actionText.isEmpty()) {
            return CoreAction.Stop("সার্ভার কোনো কাজ বলেনি, তাই থামলাম।")
        }
        val actionJson = extractJsonObject(actionText)
            ?: return CoreAction.Stop("সার্ভারের উত্তর বুঝতে পারিনি।")
        return try {
            toCoreAction(actionJson, token)
        } catch (e: Exception) {
            CoreAction.Stop("সার্ভারের বলা কাজটা বুঝতে পারিনি, তাই থামলাম।")
        }
    }


    // --- Cloud account (sob phone-e ek login) ---
    // Blocking network kaj — decide()-er motoi background thread theke dakbe.
    // PIN shudhu HTTPS request-e jay; save/log/message-e kokhonoi na.

    /** Notun cloud account banay (PIN 6-12 digit). Sofol hole login-o hoye jay. */
    fun cloudRegister(email: String, pin: String, account: AccountManager): CloudAuthResult =
        cloudAuth("account/register", email, pin, account, "অ্যাকাউন্ট তৈরি হয়ে গেছে, লগইনও হয়ে গেছে।")

    /** Ager cloud account-e login — onno phone-eo ek-i email+PIN cholbe. */
    fun cloudLogin(email: String, pin: String, account: AccountManager): CloudAuthResult =
        cloudAuth("account/login", email, pin, account, "লগইন হয়ে গেছে।")

    /** PIN bodlay; sofol hole purono sob phone-er token batil, ei phone-e notun token boshe. */
    fun cloudChangePin(
        email: String,
        currentPin: String,
        newPin: String,
        account: AccountManager,
    ): CloudAuthResult {
        val cleanEmail = email.trim().lowercase()
        cloudInputError(cleanEmail, newPin)?.let { return it }
        val body = JSONObject()
            .put("email", cleanEmail)
            .put("currentPin", currentPin)
            .put("newPin", newPin)
            .toString()
        return cloudAuthCall("account/change-pin", body, cleanEmail, account, "PIN বদলে গেছে।")
    }

    private fun cloudAuth(
        path: String,
        email: String,
        pin: String,
        account: AccountManager,
        successMessage: String,
    ): CloudAuthResult {
        val cleanEmail = email.trim().lowercase()
        cloudInputError(cleanEmail, pin)?.let { return it }
        val body = JSONObject().put("email", cleanEmail).put("pin", pin).toString()
        return cloudAuthCall(path, body, cleanEmail, account, successMessage)
    }

    private fun cloudInputError(email: String, pin: String): CloudAuthResult? = when {
        !AccountInputPolicy.isValidEmail(email) ->
            CloudAuthResult(false, "ইমেইলটা ঠিক মনে হচ্ছে না।")
        !AccountInputPolicy.isValidPin(pin, 6, 12) ->
            CloudAuthResult(false, "PIN ৬ থেকে ১২ সংখ্যার হতে হবে।")
        else -> null
    }

    private fun cloudAuthCall(
        path: String,
        body: String,
        email: String,
        account: AccountManager,
        successMessage: String,
    ): CloudAuthResult {
        val endpoint = settings.endpoint.trim()
        if (!endpoint.startsWith("https://")) {
            // PIN plain HTTP-te pathano jabe na, endpoint jai hok.
            return CloudAuthResult(false, "সার্ভারের ঠিকানা নিরাপদ নয়, তাই PIN পাঠানো যাচ্ছে না।")
        }
        val (code, responseText) = try {
            postJson(endpoint.trimEnd('/') + "/" + path, null, body)
        } catch (e: Exception) {
            return CloudAuthResult(false, networkStop(e).reason ?: "সার্ভারের সাথে যোগাযোগ করা যাচ্ছে না।")
        }
        val json = try {
            JSONObject(responseText)
        } catch (e: Exception) {
            return CloudAuthResult(false, "সার্ভারের উত্তর বুঝতে পারিনি।")
        }
        val newToken = json.optStringOrEmpty("token").trim()
        if (code !in 200..299 || newToken.isEmpty()) {
            val serverError = json.optStringOrEmpty("error").trim()
            return CloudAuthResult(
                false,
                clean(serverError, newToken).ifEmpty { ServerPolicy.httpErrorBangla(code) },
            )
        }
        // Meyad server thekei: ISO expiresAt, na hole expiresIn. Dutoi
        // na thakle/baatil hole andaje meyad dhore token rakhi na —
        // sotty kotha bole abar try korte boli.
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = ServerPolicy.expiryMs(
            json.optStringOrEmpty("expiresAt"),
            json.optLong("expiresIn", 0L),
            nowMs,
        )
        if (expiresAtMs == null || expiresAtMs <= nowMs) {
            return CloudAuthResult(false, "সার্ভার লগইনের মেয়াদ ঠিকমতো জানায়নি। আবার চেষ্টা করুন।")
        }
        return try {
            settings.deviceToken = newToken // encrypted jaygay boshe
            account.saveCloudSession(email, expiresAtMs)
            CloudAuthResult(true, successMessage)
        } catch (e: Exception) {
            CloudAuthResult(false, "টোকেন নিরাপদে রাখা যায়নি। আবার চেষ্টা করুন।")
        }
    }

    // --- Auto-register ---

    private sealed class TokenOutcome {
        data class Ok(val token: String) : TokenOutcome()
        data class Failed(val stop: CoreAction.Stop) : TokenOutcome()
    }

    private sealed class CallOutcome {
        data class Ok(val code: Int, val text: String) : CallOutcome()
        data class Failed(val stop: CoreAction.Stop) : CallOutcome()
    }

    /** Save kora token thakle setai, na thakle register kore notun token. */
    private fun ensureToken(endpoint: String): TokenOutcome = synchronized(registerLock) {
        val existing = settings.deviceToken
        if (existing.isNotBlank()) TokenOutcome.Ok(existing) else register(endpoint)
    }

    /**
     * POST {endpoint}register {"deviceId":...} -> {"token":...}.
     * Token pele encrypted save kore (SettingsStore) ferot dey.
     * expiresAt alada kore rakhi na — expire hole AI call 401 dibe,
     * tokhon re-register hoye jabe. RegisterLock dhorei chalate hobe.
     */
    private fun register(endpoint: String): TokenOutcome {
        val registerUrl = endpoint.trimEnd('/') + "/register"
        val body = JSONObject().put("deviceId", settings.deviceId).toString()
        val (code, responseText) = try {
            postJson(registerUrl, null, body)
        } catch (e: Exception) {
            return TokenOutcome.Failed(networkStop(e))
        }
        val json = try {
            JSONObject(responseText)
        } catch (e: Exception) {
            return TokenOutcome.Failed(
                CoreAction.Stop("সার্ভারের সাথে যোগাযোগ করা যাচ্ছে না। নেট দেখে আবার চেষ্টা করুন।")
            )
        }
        val newToken = json.optStringOrEmpty("token").trim()
        if (code !in 200..299 || newToken.isEmpty()) {
            val serverError = json.optStringOrEmpty("error").trim()
            return TokenOutcome.Failed(
                CoreAction.Stop(
                    serverError.ifEmpty { ServerPolicy.httpErrorBangla(code) }
                )
            )
        }
        return try {
            settings.deviceToken = newToken
            TokenOutcome.Ok(newToken)
        } catch (e: Exception) {
            // Encrypt/save na hole plain rekhe deya jabe na.
            TokenOutcome.Failed(
                CoreAction.Stop("টোকেন নিরাপদে রাখা যায়নি। আবার চেষ্টা করুন।")
            )
        }
    }

    /** AI POST; network bhul hole Bangla Stop shoho Failed. */
    private fun callAi(endpoint: String, token: String, body: String): CallOutcome =
        try {
            val (code, text) = postJson(endpoint, token, body)
            CallOutcome.Ok(code, text)
        } catch (e: Exception) {
            CallOutcome.Failed(networkStop(e))
        }

    private class ResponseTooLargeException : IOException("response too large")

    /** Network exception -> user-ke bolar moto Bangla karon. */
    private fun networkStop(e: Exception): CoreAction.Stop = when (e) {
        is ResponseTooLargeException ->
            CoreAction.Stop("সার্ভারের উত্তরটা অনেক বড়, তাই থামলাম। আবার চেষ্টা করুন।")
        is MalformedURLException ->
            CoreAction.Stop("সার্ভারের ঠিকানাটা ঠিক মনে হচ্ছে না। সেটিংসে ঠিকানাটা দেখুন।")
        is SocketTimeoutException ->
            CoreAction.Stop("সার্ভার উত্তর দিতে অনেক দেরি করছে। একটু পরে আবার চেষ্টা করুন।")
        is UnknownHostException ->
            CoreAction.Stop("ইন্টারনেটে সার্ভার খুঁজে পাচ্ছি না। নেট চালু আছে কিনা দেখুন।")
        is IOException ->
            CoreAction.Stop("সার্ভারের সাথে যোগাযোগ করা যাচ্ছে না। নেট দেখে আবার চেষ্টা করুন।")
        else ->
            CoreAction.Stop("সার্ভারের সাথে যোগাযোগে সমস্যা হয়েছে। আবার চেষ্টা করুন।")
    }

    // --- Network ---

    /**
     * POST kore (status code, response body) ferot dey. Body size badha.
     * [token] null hole Authorization header jay na (register call).
     * Shudhu HTTPS: token/PIN/deviceId plain HTTP-te kokhonoi jabe na —
     * endpoint http hole connection kholar agei thamiye dei.
     */
    private fun postJson(endpoint: String, token: String?, body: String): Pair<Int, String> {
        val url = URL(endpoint)
        if (!url.protocol.equals("https", ignoreCase = true)) {
            throw MalformedURLException("endpoint must use https")
        }
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { input ->
                // Limit-er cheye 1 byte beshi pori: beshi ele chupchap
                // kete na diye sposhto bhul janao, nahole ordhek JSON
                // parse bhul hoye "bujhini" message jeto.
                val bytes = input.readBytesUpTo(MAX_RESPONSE_BYTES + 1)
                if (bytes.size > MAX_RESPONSE_BYTES) throw ResponseTooLargeException()
                String(bytes, Charsets.UTF_8)
            } ?: ""
            return code to text
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readBytesUpTo(limit: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        while (out.size() < limit) {
            val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun historyJson(history: List<String>): JSONArray {
        val array = JSONArray()
        // Shesh koyekta kaj-i jothesto; lomba history pathiye labh nai.
        for (entry in history.takeLast(MAX_HISTORY)) {
            array.put(JSONObject().put("role", "assistant").put("text", entry))
        }
        return array
    }

    // --- Server-er action JSON -> CoreAction ---

    private fun toCoreAction(json: JSONObject, token: String): CoreAction {
        return when (val action = json.optStringOrEmpty("action").trim().lowercase()) {
            "tap" -> tapLike(json, longPress = false, token)
            "long_press", "longpress" -> tapLike(json, longPress = true, token)
            "type" -> typeText(json)
            "scroll" -> scroll(json)
            "swipe" -> swipe(json)
            "open_app", "open" -> openApp(json, token)
            "back" -> CoreAction.Back
            "home" -> CoreAction.Home
            "wait" -> waitAction(json)
            "ask" -> CoreAction.Stop(
                clean(json.optStringOrEmpty("text").trim(), token)
                    .ifEmpty { "আপনার কাছে একটা জিনিস জানতে চাই, কিন্তু প্রশ্নটা বুঝিনি।" }
            )
            "done", "stop" -> CoreAction.Stop(
                clean(json.optStringOrEmpty("text").ifBlank { json.optStringOrEmpty("reason") }.trim(), token)
                    .ifEmpty { "কাজ শেষ।" }
            )
            "key", "enter", "press_enter" -> keyAction(json)
            "" -> CoreAction.Stop("সার্ভার কোনো কাজ বলেনি, তাই থামলাম।")
            else -> CoreAction.Stop("সার্ভার এমন একটা কাজ বলেছে যেটা আমি বুঝি না ($action), তাই থামলাম।")
        }
    }

    /**
     * Enter chaple sadharonoto send/submit hoye jay — seta bipodjonok kaj,
     * tai server bollei nije chapi na. User nije Enter chepe abar bolbe.
     * Back/home key hole seta nirapod, kore dei.
     */
    private fun keyAction(json: JSONObject): CoreAction {
        return when (json.optStringOrEmpty("key").trim().lowercase().ifEmpty { "enter" }) {
            "back" -> CoreAction.Back
            "home" -> CoreAction.Home
            else -> CoreAction.Stop(
                "Enter চাপলে পাঠানো বা সাবমিট হয়ে যেতে পারে, তাই আমি নিজে চাপছি না। " +
                    "আপনি Enter চেপে আবার বলুন।"
            )
        }
    }

    private fun tapLike(json: JSONObject, longPress: Boolean, token: String): CoreAction {
        val element = json.optInt("element", -1)
        if (element > 0) {
            val node = numberedProvider().byNumber(element)
                ?: return CoreAction.Stop("স্ক্রিনে $element নম্বর জিনিসটা খুঁজে পাইনি, তাই থামলাম।")
            val bounds = node.bounds?.takeIf { !it.isEmpty }
                ?: return CoreAction.Stop("ওই জিনিসটার জায়গা বুঝতে পারিনি, তাই থামলাম।")
            val label = if (node.password) null else node.label.takeIf { it.isNotBlank() }
            return if (longPress) {
                CoreAction.LongPress(bounds.centerX, bounds.centerY, label)
            } else {
                CoreAction.Tap(bounds.centerX, bounds.centerY, label)
            }
        }
        if (!json.has("x") || !json.has("y")) {
            return CoreAction.Stop("কোথায় ট্যাপ করবো সার্ভার তা বলেনি, তাই থামলাম।")
        }
        val x = json.optInt("x", -1)
        val y = json.optInt("y", -1)
        if (!insideScreen(x, y)) {
            return CoreAction.Stop("ট্যাপের জায়গাটা স্ক্রিনের বাইরে, তাই থামলাম।")
        }
        // Label user-ke bola/log hoy — server token bosiye dile muche dao.
        val label = clean(json.optStringOrEmpty("label").trim(), token)
            .takeIf { it.isNotEmpty() }
        return if (longPress) CoreAction.LongPress(x, y, label) else CoreAction.Tap(x, y, label)
    }

    private fun typeText(json: JSONObject): CoreAction {
        // Sheshe newline thakle seta Enter-er moto submit korte pare —
        // lekha tuku likhbo, submit korbo na.
        val text = json.optStringOrEmpty("text").trimEnd('\n', '\r')
        if (text.isEmpty()) {
            return CoreAction.Stop("কী লিখবো সার্ভার তা বলেনি, তাই থামলাম।")
        }
        val element = json.optInt("element", -1)
        if (element <= 0) return CoreAction.TypeText(text)
        val node = numberedProvider().byNumber(element)
            ?: return CoreAction.Stop("স্ক্রিনে $element নম্বর লেখার জায়গাটা খুঁজে পাইনি, তাই থামলাম।")
        // Password field hole hint-e "password" thakbe, SafetyGate atke dibe.
        val hint = when {
            node.password -> "password"
            node.label.isNotBlank() -> node.label
            else -> null
        }
        return CoreAction.TypeText(text, fieldHint = hint)
    }

    private fun scroll(json: JSONObject): CoreAction {
        val (width, height) = screenSizeProvider()
        if (width <= 0 || height <= 0) {
            return CoreAction.Stop("স্ক্রিনের মাপ জানি না, তাই স্ক্রল করতে পারছি না।")
        }
        val cx = width / 2
        val cy = height / 2
        val dx = width * 3 / 10
        val dy = height * 3 / 10
        // "down" scroll mane niche-r jinish dekhbo: angul upore uthbe.
        return when (json.optStringOrEmpty("direction").trim().lowercase()) {
            "down" -> CoreAction.Swipe(cx, cy + dy, cx, cy - dy, SWIPE_MS)
            "up" -> CoreAction.Swipe(cx, cy - dy, cx, cy + dy, SWIPE_MS)
            "left" -> CoreAction.Swipe(cx + dx, cy, cx - dx, cy, SWIPE_MS)
            "right" -> CoreAction.Swipe(cx - dx, cy, cx + dx, cy, SWIPE_MS)
            else -> CoreAction.Stop("কোন দিকে স্ক্রল করবো বুঝিনি, তাই থামলাম।")
        }
    }

    private fun swipe(json: JSONObject): CoreAction {
        if (!json.has("x") || !json.has("y")) {
            return CoreAction.Stop("সোয়াইপ কোথা থেকে শুরু হবে সার্ভার তা বলেনি, তাই থামলাম।")
        }
        val toX = when {
            json.has("to_x") -> json.optInt("to_x")
            json.has("end_x") -> json.optInt("end_x")
            else -> return CoreAction.Stop("সোয়াইপ কোথায় শেষ হবে সার্ভার তা বলেনি, তাই থামলাম।")
        }
        val toY = when {
            json.has("to_y") -> json.optInt("to_y")
            json.has("end_y") -> json.optInt("end_y")
            else -> return CoreAction.Stop("সোয়াইপ কোথায় শেষ হবে সার্ভার তা বলেনি, তাই থামলাম।")
        }
        val (width, height) = screenSizeProvider()
        if (width <= 0 || height <= 0) {
            return CoreAction.Stop("স্ক্রিনের মাপ জানি না, তাই সোয়াইপ করতে পারছি না।")
        }
        fun clampX(v: Int) = v.coerceIn(0, width - 1)
        fun clampY(v: Int) = v.coerceIn(0, height - 1)
        return CoreAction.Swipe(
            clampX(json.optInt("x")), clampY(json.optInt("y")),
            clampX(toX), clampY(toY), SWIPE_MS,
        )
    }

    private fun openApp(json: JSONObject, token: String): CoreAction {
        val app = clean(json.optStringOrEmpty("app").trim(), token)
        if (app.isEmpty()) {
            return CoreAction.Stop("কোন অ্যাপ খুলবো সার্ভার তা বলেনি, তাই থামলাম।")
        }
        // Shudhu chena app-i khulbo; server package naam pathaleo cholbe na.
        val packageName = APP_PACKAGES[app.lowercase()]
            ?: return CoreAction.Stop("“$app” অ্যাপটা আমি চিনি না, তাই খুলতে পারছি না।")
        return CoreAction.OpenApp(packageName, appName = app)
    }

    private fun waitAction(json: JSONObject): CoreAction {
        val seconds = when {
            json.has("seconds") -> json.optDouble("seconds", 1.0)
            json.has("ms") -> json.optDouble("ms", 1000.0) / 1000.0
            else -> 1.0
        }
        val ms = (seconds * 1000).toLong().coerceIn(0L, MAX_WAIT_MS)
        return CoreAction.Wait(ms)
    }

    // --- Choto helper ---

    private fun insideScreen(x: Int, y: Int): Boolean {
        if (x < 0 || y < 0) return false
        val (width, height) = screenSizeProvider()
        if (width <= 0 || height <= 0) return true // map jana nai, badha dibo na
        return x < width && y < height
    }

    /**
     * JSON null hole khali string. Android org.json-e optString JSON
     * null-ke "null" lekha baniye dey — seta token/error hisebe dhora
     * jabe na (bogus "null" token save hoye jeto). Key na thakleo khali.
     */
    private fun JSONObject.optStringOrEmpty(key: String): String =
        if (isNull(key)) "" else optString(key)

    private fun clean(text: String, token: String): String =
        ServerPolicy.cleanToken(text, token)

    /**
     * Model majhe majhe JSON-er charpashe code fence ba kotha bosiye dey.
     * Prothom "{" theke shesh "}" porjonto niye parse kori.
     */
    private fun extractJsonObject(text: String): JSONObject? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(text.substring(start, end + 1))
        } catch (e: Exception) {
            null
        }
    }

    private companion object {
        const val TIMEOUT_MS = 30_000
        const val MAX_RESPONSE_BYTES = 256_000
        const val MAX_HISTORY = 20
        const val MAX_WAIT_MS = 10_000L
        const val SWIPE_MS = 350L
        const val RETRY_DELAY_MS = 800L

        // Chena app-er naam -> package. Camera/Clock OEM onujayi alada hote
        // pare; package na mille runner false dibe, loop screen-stuck-e thambe.
        val APP_PACKAGES: Map<String, String> = mapOf(
            "youtube" to "com.google.android.youtube",
            "ইউটিউব" to "com.google.android.youtube",
            "facebook" to "com.facebook.katana",
            "ফেসবুক" to "com.facebook.katana",
            "whatsapp" to "com.whatsapp",
            "হোয়াটসঅ্যাপ" to "com.whatsapp",
            "bkash" to "com.bKash.customerapp",
            "বিকাশ" to "com.bKash.customerapp",
            "settings" to "com.android.settings",
            "সেটিংস" to "com.android.settings",
            "camera" to "com.android.camera2",
            "ক্যামেরা" to "com.android.camera2",
            "clock" to "com.google.android.deskclock",
            "ঘড়ি" to "com.google.android.deskclock",
            "chrome" to "com.android.chrome",
            "ক্রোম" to "com.android.chrome",
            "gmail" to "com.google.android.gm",
            "জিমেইল" to "com.google.android.gm",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps",
            "ম্যাপ" to "com.google.android.apps.maps",
        )
    }
}
