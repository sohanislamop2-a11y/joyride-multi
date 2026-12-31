package inc.`fun`.joyride.agent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import java.security.Key
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** The chosen AI. API keys are encrypted with a key that never leaves the phone's keystore. */
internal class LlmSettings(private val context: Context) : RestBook {
    private val store = context.getSharedPreferences("llm", Context.MODE_PRIVATE)
    private val alias = "joyride.llm"

    var provider: LlmProvider
        get() = LlmProvider.of(store.getString("provider", null))
        set(value) = store.edit().putString("provider", value.id).apply()

    var speak: Boolean
        get() = store.getBoolean("speak", true)
        set(value) = store.edit().putBoolean("speak", value).apply()

    var autoSwitch: Boolean
        get() = store.getBoolean("auto_switch", true)
        set(value) = store.edit().putBoolean("auto_switch", value).apply()

    fun model(provider: LlmProvider) = store.getString("model." + provider.id, null) ?: provider.defaultModel
    // The backend contract is text-only, so it never carries a screenshot.
    fun vision(provider: LlmProvider) = provider != LlmProvider.BRO_BACKEND &&
        store.getBoolean("vision." + provider.id, true) // capability; capture policy is text-first in AgentPeer
    fun baseUrl(provider: LlmProvider) = if (provider == LlmProvider.CUSTOM) store.getString("url", null).orEmpty() else provider.baseUrl
    fun hasKey(provider: LlmProvider) =
        if (provider == LlmProvider.GEMINI) geminiKeyCount() > 0 else store.contains("key." + provider.id)

    fun key(provider: LlmProvider): String {
        // Gemini's single-key view is its first saved vault slot.
        if (provider == LlmProvider.GEMINI)
            return (1..GEMINI_SLOTS).firstNotNullOfOrNull { geminiKey(it).takeIf { it.isNotEmpty() } } ?: ""
        return decryptStored("key." + provider.id)
    }

    // ---- Bro Backend: pairing token + optional backup endpoint. ----
    // The token is stored like every other secret here: Keystore-encrypted at key.bro_backend.
    // It is not an AI key; the AI keys never leave Boss's server.

    /** Full backup endpoint (e.g. the Lovable publish), or empty when only the primary is used. */
    val backendBackupUrl: String get() = store.getString(BACKEND_BACKUP_PREF, null).orEmpty()

    /**
     * Save the pairing token and backup endpoint from Settings, and make the backend the
     * chosen AI (direct providers stay as auto-switch backups). A blank token keeps the
     * saved one; a blank backup URL clears it. False when either value is unusable —
     * then nothing is saved. Plain-HTTP backup addresses are refused outside the local
     * network, so the token never travels in the clear (Endpoint.clean).
     */
    fun saveBackend(token: String, backupUrl: String): Boolean {
        val cleanToken = token.trim()
        if (cleanToken.isNotEmpty() && !Credentials.validKey(cleanToken)) return false
        val cleanBackup = if (backupUrl.isBlank()) "" else Endpoint.clean(backupUrl) ?: return false
        val edit = store.edit().putString("provider", LlmProvider.BRO_BACKEND.id)
            .remove("rest." + LlmProvider.BRO_BACKEND.id)
            .remove("rest." + LlmProvider.BRO_BACKEND.id + "/" + model(LlmProvider.BRO_BACKEND))
        if (cleanToken.isNotEmpty()) edit.putString("key." + LlmProvider.BRO_BACKEND.id, encrypt(cleanToken))
        if (cleanBackup.isEmpty()) edit.remove(BACKEND_BACKUP_PREF) else edit.putString(BACKEND_BACKUP_PREF, cleanBackup)
        if (!store.contains("added." + LlmProvider.BRO_BACKEND.id))
            edit.putLong("added." + LlmProvider.BRO_BACKEND.id, System.currentTimeMillis())
        edit.apply()
        return true
    }

    // ---- Gemini Key Vault: three keys the user pastes in the app, rotated round-robin. ----
    // Slots live encrypted at key.gemini.1/2/3; the old single key.gemini reads as slot 1.

    private fun geminiPref(slot: Int) = "key.gemini." + slot.coerceIn(1, GEMINI_SLOTS)

    fun hasGeminiKey(slot: Int): Boolean {
        val slot = slot.coerceIn(1, GEMINI_SLOTS)
        return store.contains(geminiPref(slot)) || (slot == 1 && store.contains("key.gemini"))
    }

    fun geminiKey(slot: Int): String {
        val slot = slot.coerceIn(1, GEMINI_SLOTS)
        val saved = decryptStored(geminiPref(slot))
        // Slot 1 falls back to the legacy single key until the vault writes that slot.
        return if (saved.isNotEmpty() || slot != 1) saved else decryptStored("key.gemini")
    }

    /** Save one vault slot; an empty key clears that slot. Keys only ever come from the app. */
    fun saveGeminiKey(slot: Int, key: String) {
        val slot = slot.coerceIn(1, GEMINI_SLOTS)
        val clean = key.trim()
        val edit = store.edit()
        if (clean.isEmpty()) {
            edit.remove(geminiPref(slot))
            if (slot == 1) edit.remove("key.gemini")
        } else {
            edit.putString(geminiPref(slot), encrypt(clean))
            // The vault slot replaces the legacy key, so a stale one cannot resurface.
            if (slot == 1) edit.remove("key.gemini")
            if (!store.contains("added.gemini")) edit.putLong("added.gemini", System.currentTimeMillis())
        }
        edit.apply()
    }

    fun geminiKeyCount(): Int = (1..GEMINI_SLOTS).count { hasGeminiKey(it) }

    /** The vault slot the next rotation starts from, persisted across sessions. */
    val nextGeminiSlot: Int
        get() = store.getInt("vault.next", 1).takeIf { it in 1..GEMINI_SLOTS } ?: 1

    /**
     * Every saved Gemini key as its own config, starting at [nextGeminiSlot] and wrapping.
     * Each call moves the rotation on, so consecutive sessions start on the next key.
     */
    fun geminiConfigs(): List<LlmConfig> = geminiConfigs(advance = true)

    private fun geminiConfigs(advance: Boolean): List<LlmConfig> {
        val start = nextGeminiSlot
        val rotated = (0 until GEMINI_SLOTS).map { (start - 1 + it) % GEMINI_SLOTS + 1 }
        val configs = rotated.mapNotNull { slot ->
            geminiKey(slot).takeIf { it.isNotEmpty() }?.let { key ->
                LlmConfig(LlmProvider.GEMINI, baseUrl(LlmProvider.GEMINI), model(LlmProvider.GEMINI),
                    key, vision(LlmProvider.GEMINI), speak, slot)
            }
        }
        if (advance && configs.isNotEmpty())
            store.edit().putInt("vault.next", configs.first().slot % GEMINI_SLOTS + 1).apply()
        return configs
    }

    private fun decryptStored(pref: String): String {
        val saved = store.getString(pref, null) ?: return ""
        return runCatching { decrypt(saved) }.getOrElse {
            // The keystore can be reset, for example by a restore. The value is useless then.
            store.edit().remove(pref).apply()
            ""
        }
    }

    /** Store a provider. A backup keeps the current choice and only joins the line behind it. */
    fun save(config: LlmConfig, main: Boolean = true) {
        val id = config.provider.id
        val edit = store.edit().putString("model.$id", config.model)
            .putBoolean("vision.$id", config.vision).putBoolean("speak", config.speak)
            // It just answered, so an old limit no longer counts.
            .remove("rest.$id").remove("rest." + LlmRouter.name(config))
        if (main) edit.putString("provider", id)
        if (!store.contains("added.$id")) edit.putLong("added.$id", System.currentTimeMillis())
        if (config.provider == LlmProvider.CUSTOM) edit.putString("url", config.baseUrl)
        // Only a config that carries a backup endpoint may replace it; a blank one (the
        // provider form) must not wipe the backup URL saved in Settings.
        if (config.provider == LlmProvider.BRO_BACKEND && config.backupUrl.isNotEmpty())
            edit.putString(BACKEND_BACKUP_PREF, config.backupUrl)
        if (config.provider == LlmProvider.GEMINI) {
            // Into its vault slot (slot 0 means the first), never the legacy single key.
            val slot = if (config.slot in 1..GEMINI_SLOTS) config.slot else 1
            val clean = config.key.trim()
            if (clean.isEmpty()) {
                edit.remove(geminiPref(slot))
                if (slot == 1) edit.remove("key.gemini")
            } else {
                edit.putString(geminiPref(slot), encrypt(clean))
                if (slot == 1) edit.remove("key.gemini")
            }
        } else if (config.key.isEmpty()) edit.remove("key.$id")
        else edit.putString("key.$id", encrypt(config.key))
        edit.apply()
    }

    fun forget(provider: LlmProvider) {
        val edit = store.edit().remove("key." + provider.id).remove("added." + provider.id)
        if (provider == LlmProvider.CUSTOM) edit.remove("url")
        if (provider == LlmProvider.BRO_BACKEND) edit.remove(BACKEND_BACKUP_PREF)
        if (provider == LlmProvider.GEMINI) {
            // The whole vault goes, legacy key and rotation included.
            for (slot in 1..GEMINI_SLOTS) edit.remove(geminiPref(slot))
            edit.remove("vault.next")
        }
        edit.apply()
    }

    /** The line of AIs as the user sees it, starting with the main one. Reading it rotates nothing. */
    fun order(): List<LlmProvider> =
        (plan(advance = false) ?: afterSkydive(advance = false))?.configs.orEmpty().map { it.provider }.distinct()

    private fun config(provider: LlmProvider) = LlmConfig(provider, baseUrl(provider), model(provider),
        key(provider), vision(provider), speak,
        backupUrl = if (provider == LlmProvider.BRO_BACKEND) backendBackupUrl else "")

    /** Whether this provider has everything it needs. ChatGPT tracks its own sign-in. */
    fun isSetUp(provider: LlmProvider): Boolean = model(provider).isNotEmpty() && when (provider) {
        LlmProvider.CHATGPT -> false
        LlmProvider.BRO_BACKEND -> hasKey(provider) // the pairing token
        LlmProvider.GEMINI -> geminiKeyCount() > 0
        LlmProvider.ON_PHONE -> store.contains("added." + provider.id) && OnPhoneModels(context).ready(model(provider))
        LlmProvider.CUSTOM -> baseUrl(provider).isNotEmpty()
        else -> hasKey(provider)
    }

    // A Bro Backend session always starts, token or not: local commands and routines
    // need no server, and a missing token surfaces as its Bangla message only when an
    // AI task is actually asked (LlmClient.backendComplete). Gating the session on the
    // token would block the local commands too.
    val ready get() = provider == LlmProvider.BRO_BACKEND || isSetUp(provider)

    /**
     * The AIs to use, in order, or null for ChatGPT's own Skydive. The Bro Backend leads
     * whenever it is chosen (it is the default); direct providers such as Gemini's vault
     * then join only as auto-switch backups. A tokenless backend still leads, so the
     * missing-token message surfaces instead of a silent switch. Gemini's vault keys lead
     * whenever Gemini is chosen — and also when ChatGPT is, since there is no ChatGPT login:
     * with a vault key saved the plan is Gemini's, and only an empty vault falls to Skydive.
     */
    fun plan(): LlmPlan? = plan(advance = true)

    private fun plan(advance: Boolean): LlmPlan? {
        val chosen = provider
        if (chosen == LlmProvider.CHATGPT || chosen == LlmProvider.GEMINI) {
            val gemini = geminiConfigs(advance)
            if (gemini.isNotEmpty()) {
                val rest = if (autoSwitch) backups(gemini.first(), advance) else emptyList()
                return LlmPlan(gemini + rest, autoSwitch)
            }
            if (chosen == LlmProvider.CHATGPT) return null
            // Gemini chosen with an empty vault keeps the old single-config plan, so the
            // missing key surfaces as the setup error it is instead of a silent switch.
        }
        val main = config(chosen)
        return LlmPlan(if (autoSwitch) listOf(main) + backups(main, advance) else listOf(main), autoSwitch)
    }

    /** What takes over when Skydive's own limit is reached. */
    fun afterSkydive(): LlmPlan? = afterSkydive(advance = true)

    private fun afterSkydive(advance: Boolean): LlmPlan? {
        if (!autoSwitch) return null
        return backups(null, advance).takeIf { it.isNotEmpty() }?.let { LlmPlan(it, true) }
    }

    // In the order the user added them, with the slower models on their own devices last.
    // Gemini joins as all its vault configs, in rotation order, at its added place.
    private fun backups(main: LlmConfig?, advance: Boolean) = LlmProvider.entries
        .filter { it != main?.provider && isSetUp(it) }
        .flatMap { provider ->
            when {
                // Someone who chose a private model did not agree to send the screen to a
                // company, and their plan must not spend a vault rotation either.
                provider == LlmProvider.GEMINI && main?.isLocal == true -> emptyList()
                provider == LlmProvider.GEMINI -> geminiConfigs(advance)
                else -> listOf(config(provider))
            }
        }
        .sortedWith(compareBy({ it.isLocal }, { store.getLong("added." + it.provider.id, 0) }))
        .filter { main?.isLocal != true || it.isLocal }

    override fun until(name: String) = store.getLong("rest.$name", 0)
    override fun rest(name: String, until: Long) = store.edit().putLong("rest.$name", until).apply()

    private fun secret(): Key {
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return keys.getKey(alias, null) ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val data = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data.copyOf(12)))
        return String(cipher.doFinal(data, 12, data.size - 12))
    }

    private companion object {
        /** How many Gemini keys the vault holds. */
        const val GEMINI_SLOTS = 3
        const val BACKEND_BACKUP_PREF = "url.bro_backend.backup"
    }
}
