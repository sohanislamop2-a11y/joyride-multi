package com.brokotha.core

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Voxa update check (feature 4): GitHub release theke notun version ache kina.
// Release tag joyride app-er version (v0.6.9), Voxa-r na — tai tag na dekhe
// release-er vitore "voxa-X.Y.Z.apk" asset-er version-i compare hoy.
// Shudhu khobor dey: download/install nije kore na, user chaple browser-e
// download link khulbe (interface/wiring alada kaj). Purono version kokhonoi
// "update" bole deya hoy na (downgrade bondho). Token/key lage na —
// GitHub public API, ghontay 60 request/IP sima ache.

/** Notun version-er khobor. [digest] GitHub dile "sha256:..." thake, na hole null. */
data class UpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseUrl: String,
    val digest: String?,
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()

    /** [message] user-ke dekhanor moto Bangla karon. */
    data class Failed(val message: String) : UpdateCheckResult()
}

/**
 * [currentVersion] cholti app-er versionName (caller PackageManager theke
 * niye dibe, jemon "0.2.0"). [check] blocking network kaj — background
 * thread theke dakbe.
 */
class UpdateChecker(
    private val currentVersion: String,
    private val repo: String = DEFAULT_REPO,
) {

    fun check(): UpdateCheckResult {
        val (code, text) = try {
            getJson("https://api.github.com/repos/$repo/releases/latest")
        } catch (e: Exception) {
            return UpdateCheckResult.Failed("ইন্টারনেটে আপডেট দেখা যাচ্ছে না। নেট দেখে আবার চেষ্টা করুন।")
        }
        if (code !in 200..299) {
            return UpdateCheckResult.Failed(httpErrorBangla(code))
        }
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            return UpdateCheckResult.Failed("আপডেটের উত্তর বুঝতে পারিনি।")
        }
        // Release link-o shudhu github.com thekei neya hobe — onno link
        // ele khali rakhi, user-ke ajana jaygay pathabo na.
        val releaseUrl = json.optStringOrEmpty("html_url").trim()
            .takeIf { isGithubDownloadUrl(it) } ?: ""
        val assets = json.optJSONArray("assets")
            ?: return UpdateCheckResult.Failed("আপডেটের খবর পাওয়া যায়নি।")

        // Sobcheye boro voxa version-er asset-ta nao (ekadhik thakle-o).
        var best: UpdateInfo? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val version = parseVoxaAssetVersion(asset.optStringOrEmpty("name")) ?: continue
            val url = asset.optStringOrEmpty("browser_download_url").trim()
            if (!isGithubDownloadUrl(url)) continue
            val currentBest = best
            if (currentBest == null || compareVersions(version, currentBest.latestVersion) > 0) {
                best = UpdateInfo(
                    latestVersion = version,
                    downloadUrl = url,
                    releaseUrl = releaseUrl,
                    digest = validDigest(asset.optStringOrEmpty("digest")),
                )
            }
        }
        val latest = best
            ?: return UpdateCheckResult.Failed("সর্বশেষ রিলিজে Voxa অ্যাপটা পাওয়া যায়নি।")
        return if (compareVersions(latest.latestVersion, currentVersion) > 0) {
            UpdateCheckResult.UpdateAvailable(latest)
        } else {
            UpdateCheckResult.UpToDate(currentVersion)
        }
    }

    /**
     * JSON null hole khali string. Android org.json-e optString JSON
     * null-ke "null" lekha baniye dey — seta URL/digest hisebe dhora
     * jabe na. Key na thakleo khali.
     */
    private fun JSONObject.optStringOrEmpty(key: String): String =
        if (isNull(key)) "" else optString(key)

    private fun getJson(url: String): Pair<Int, String> {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            // GitHub API User-Agent chara 403 dey.
            connection.setRequestProperty("User-Agent", "Voxa-Android")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val bytes = stream?.use { input ->
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                while (out.size() < MAX_RESPONSE_BYTES) {
                    val read = input.read(buffer, 0, minOf(buffer.size, MAX_RESPONSE_BYTES - out.size()))
                    if (read < 0) break
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: ByteArray(0)
            return code to String(bytes, Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_REPO = "sohanislamop2-a11y/joyride-multi"
        private const val TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE_BYTES = 512_000

        private val VOXA_ASSET_RE = Regex("""^voxa-(\d+\.\d+\.\d+)\.apk$""")

        /** "voxa-0.3.1.apk" -> "0.3.1", onno naam hole null. */
        fun parseVoxaAssetVersion(assetName: String): String? =
            VOXA_ASSET_RE.matchEntire(assetName.trim())?.groupValues?.get(1)

        /**
         * Version compare songkha diye (lekha diye na — "0.10.0" > "0.9.0").
         * Fera: a boro hole >0, soman 0, choto hole <0. "v" age thakle ba
         * "-beta" pore thakle seta bad diye mul songkha-i dhora hoy.
         */
        fun compareVersions(a: String, b: String): Int {
            val pa = versionParts(a)
            val pb = versionParts(b)
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val diff = pa.getOrElse(i) { 0L } - pb.getOrElse(i) { 0L }
                if (diff != 0L) return if (diff > 0L) 1 else -1
            }
            return 0
        }

        // Long diye hisab: "9999999999.0.0"-er moto boro ongsho Int-e
        // dhore na bole 0 hoye jeto, purono version update bole cholto.
        private fun versionParts(version: String): List<Long> =
            version.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { part -> part.takeWhile { it.isDigit() }.toLongOrNull() ?: 0L }

        /** HTTP code onujayi Bangla karon (pure, test kora jay). */
        fun httpErrorBangla(code: Int): String = when {
            code == 403 || code == 429 ->
                "এখন অনেকবার আপডেট দেখা হয়েছে। একটু পরে আবার চেষ্টা করুন।"
            code == 404 -> "আপডেটের খবর এখনো পাওয়া যায়নি।"
            code in 500..599 -> "আপডেট সার্ভারে সমস্যা হচ্ছে। একটু পরে আবার চেষ্টা করুন।"
            else -> "আপডেটের খবর পাওয়া যায়নি (কোড $code)।"
        }

        /** Digest shudhu thik "sha256:<64 hex>" holei rakha hobe. */
        fun validDigest(raw: String): String? {
            val digest = raw.trim().lowercase()
            val hex = digest.removePrefix("sha256:")
            return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) {
                "sha256:$hex"
            } else {
                null
            }
        }

        /** Download link shudhu https://github.com/ thekei neya hobe. */
        fun isGithubDownloadUrl(url: String): Boolean = try {
            val parsed = URL(url)
            parsed.protocol == "https" && parsed.host == "github.com"
        } catch (e: Exception) {
            false
        }
    }
}
