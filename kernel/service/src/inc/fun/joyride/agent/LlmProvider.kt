package inc.`fun`.joyride.agent

import java.net.URI

/** The request format an API speaks. Most services accept OpenAI's chat completions. */
internal enum class Wire { SKYDIVE, OPENAI, ANTHROPIC, GEMINI, ON_PHONE, BACKEND }

/**
 * Every AI the user can pick. Default models are only a starting point: the picker loads the
 * live list, and any model name can be typed.
 */
internal enum class LlmProvider(
    val id: String, val label: String, val wire: Wire, val baseUrl: String,
    val defaultModel: String, val keyUrl: String?, val maxOutput: Int = 4096,
) {
    // Boss's own server holds the AI keys; the app only sends a pairing token (see LlmSettings).
    // baseUrl is the full primary endpoint, not a prefix: requests POST straight to it.
    BRO_BACKEND("bro_backend", "Bro Backend (AI key সার্ভারে)", Wire.BACKEND,
        "https://your0ai1is2here.base44.app/functions/broAi", "fast", null),
    CHATGPT("chatgpt", "ChatGPT Skydive (Pro sign-in)", Wire.SKYDIVE, "", "", null),
    ANTHROPIC("anthropic", "Claude (Anthropic)", Wire.ANTHROPIC, "https://api.anthropic.com/v1",
        "claude-sonnet-5-6", "https://platform.claude.com/settings/keys", 8192),
    GEMINI("gemini", "Gemini (Google)", Wire.GEMINI, "https://generativelanguage.googleapis.com/v1beta",
        "gemini-3.8-flash", "https://aistudio.google.com/apikey", 8192),
    OPENROUTER("openrouter", "OpenRouter", Wire.OPENAI, "https://openrouter.ai/api/v1",
        "anthropic/claude-sonnet-5.6", "https://openrouter.ai/settings/keys"),
    OPENAI("openai", "OpenAI API", Wire.OPENAI, "https://api.openai.com/v1",
        "gpt-6.1-terra", "https://platform.openai.com/api-keys", 8192),
    GROQ("groq", "Groq", Wire.OPENAI, "https://api.groq.com/openai/v1",
        "qwen/qwen3.8-27b", "https://console.groq.com/keys"),
    XAI("xai", "Grok (xAI)", Wire.OPENAI, "https://api.grok.com/v1",
        "grok-4.7", "https://console.x.ai"),
    MISTRAL("mistral", "Mistral", Wire.OPENAI, "https://api.mistral.ai/v1",
        "mistral-medium-latest", "https://console.mistral.ai/api-keys"),
    DEEPSEEK("deepseek", "DeepSeek", Wire.OPENAI, "https://api.deepseek.com",
        "deepseek-flash", "https://platform.deepseek.com/api_keys"),
    CUSTOM("custom", "Local server on your PC (Ollama, LM Studio)", Wire.OPENAI, "", "", null),
    ON_PHONE("on_phone", "On this phone (offline Gemma)", Wire.ON_PHONE, "", "gemma-4-E2B-it", null, 512);

    /** The name without its explanation. */
    val shortLabel get() = label.substringBefore(" (")

    companion object {
        /** The server backend is the default AI; direct providers (Gemini etc.) are backups. */
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: BRO_BACKEND
    }
}

/** Everything one session needs to talk to a model. Never log it: it holds the key. */
internal class LlmConfig(
    val provider: LlmProvider, val baseUrl: String, val model: String, val key: String,
    val vision: Boolean = true, val speak: Boolean = true,
    /** Key Vault slot (1..3) for Gemini's three keys; 0 for every other provider. */
    val slot: Int = 0,
    /** Bro Backend only: full backup endpoint, tried when the primary fails. Empty = none. */
    val backupUrl: String = "",
) {
    fun with(model: String) = LlmConfig(provider, baseUrl, model, key, vision, speak, slot, backupUrl)

    /** Stable name for rests and logs, per vault slot. Never carries the key itself. */
    val identity get() = if (slot > 0) provider.id + "#" + slot else provider.id

    /** Runs on this phone or on the user's own network, so nothing goes to a company. */
    val isLocal get() = provider == LlmProvider.ON_PHONE ||
        (provider == LlmProvider.CUSTOM && Endpoint.isLocal(runCatching { URI(baseUrl).host }.getOrNull().orEmpty()))

    override fun toString() = "LlmConfig($identity, $model)"
}

internal object Credentials {
    /** A pasted key can carry spaces or line breaks that no HTTP header accepts. */
    fun validKey(value: String) = value.length <= 4096 && value.all { it in '!'..'~' }
    fun validModel(value: String) = Regex("[A-Za-z0-9._:/@+~-]{1,200}").matches(value) && ".." !in value
}

internal object Endpoint {
    /** Trim a pasted address to its base. Null when it is unusable or would expose the key. */
    fun clean(value: String): String? {
        var text = value.trim().trimEnd('/')
        for (suffix in listOf("/chat/completions", "/models")) text = text.removeSuffix(suffix)
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        return when (uri.scheme?.lowercase()) {
            "https" -> text
            // Plain HTTP would send the key and the screen in the clear outside this network.
            "http" -> text.takeIf { isLocal(host) }
            else -> null
        }
    }

    /** This phone, or a literal private address on the same network or VPN. */
    fun isLocal(host: String): Boolean {
        if (isLoopback(host) || host.endsWith(".local", true)) return true
        val parts = host.split('.').map { part ->
            part.toIntOrNull()?.takeIf { it in 0..255 && part == it.toString() } ?: return false
        }
        if (parts.size != 4) return false
        return parts[0] == 10 || (parts[0] == 172 && parts[1] in 16..31) ||
            (parts[0] == 192 && parts[1] == 168) || (parts[0] == 100 && parts[1] in 64..127)
    }

    fun isLoopback(host: String) = host.equals("localhost", true) || host == "[::1]" ||
        Regex("127(\\.\\d{1,3}){3}").matches(host)

    /** Android 17 asks before an app may reach other devices on the local network. */
    fun needsLocalNetwork(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull() ?: return false
        return isLocal(host) && !isLoopback(host)
    }
}
