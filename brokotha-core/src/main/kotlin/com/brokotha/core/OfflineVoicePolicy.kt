package com.brokotha.core

// OfflineVoicePolicy: VoiceManager.kt theke alada pure file-e sorano
// (Fix D, TEST-AUDIT-FINAL Problem 1) — Android import nai bole
// OfflineVoiceSelfTest pure kotlinc/CI-te as-is chole. Logic ekdom
// ager motoi, shudhu jayga bodleche; VoiceManager eki package theke
// OfflineVoicePolicy.decideStart/... call kore, call site bodlay nai.

/**
 * Offline fallback-er sidhanto — pure logic, Android charai test kora jay
 * (OfflineVoiceSelfTest). VoiceManager shudhu ei sidhanto follow kore.
 */
internal object OfflineVoicePolicy {

    enum class Route { ONLINE, OFFLINE_NO_INTERNET, OFFLINE_NO_RECOGNIZER }

    // SpeechRecognizer error code: 1=NETWORK_TIMEOUT, 2=NETWORK,
    // 4=SERVER, 12=language not supported (API 31+), 13=language
    // unavailable (API 31+). Literal — minSdk 26 Lint NewApi atkabe na.
    val FALLBACK_ERROR_CODES: Set<Int> = setOf(1, 2, 4, 12, 13)

    fun decideStart(
        hasInternet: Boolean,
        modelAvailable: Boolean,
        recognizerAvailable: Boolean,
    ): Route = when {
        !hasInternet && modelAvailable -> Route.OFFLINE_NO_INTERNET
        !recognizerAvailable -> Route.OFFLINE_NO_RECOGNIZER
        else -> Route.ONLINE
    }

    /** Online error-e offline fallback hobe kina. NO_MATCH(7) /
     *  SPEECH_TIMEOUT(6) / permission(9)-e na — online kaj koreche,
     *  kotha shona jay ni ba permission offline-eo lagbe. */
    fun shouldFallbackOnError(errorCode: Int): Boolean =
        errorCode in FALLBACK_ERROR_CODES

    fun fallbackReason(errorCode: Int): String = when (errorCode) {
        // 1=NETWORK_TIMEOUT, 2=NETWORK, 4=SERVER: karon alada, message-o
        // alada — server-er somossay "internet nai" bola bhul hobe.
        1 -> "সার্ভার উত্তর দিতে অনেক দেরি করছে।"
        4 -> "ভয়েস সার্ভারে সমস্যা হচ্ছে।"
        12, 13 -> "এই ফোনে অনলাইনে বাংলা ভয়েস চেনা যায় না।"
        else -> "ইন্টারনেট সংযোগ নেই।"
    }

    /** Model-o nai, network-o nai: Bangla message + likhe local command-er
     *  poth (local command internet charai chole). */
    fun offlineUnavailableMessage(reason: String?): String {
        val cleanReason = reason?.trim().orEmpty()
        val prefix = if (cleanReason.isEmpty()) "" else "$cleanReason "
        return prefix + "অফলাইন বাংলা মডেল পাওয়া যায়নি। " +
            "ইন্টারনেট চালু করে আবার বলুন, বা লিখে কমান্ড দিন — " +
            "লেখা লোকাল কমান্ড (যেমন ‘টর্চ জ্বালাও’) ইন্টারনেট ছাড়াই চলবে।"
    }
}
