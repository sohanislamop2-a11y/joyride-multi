package inc.`fun`.joyride.art

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import inc.`fun`.joyride.R
import inc.`fun`.joyride.agent.HotModules
import inc.`fun`.joyride.agent.JoySettings
import inc.`fun`.joyride.agent.LlmProvider
import inc.`fun`.joyride.agent.LlmSettings

/** Settings (⚙️) after setup: hot-sync, instructions, personality, provider tags, toggles, workspace. */
internal class SettingsView(context: Context, private val llm: LlmSettings, private val actions: Actions) :
    ScrollView(context) {
    interface Actions {
        fun back()
        fun chooseProvider()
        fun changed()
        fun openEngine()
        fun openTools()
        fun openDrawGuide()
        fun openPreview()
        fun openChat()
        fun openHistory()
        fun openWorkspace()
    }

    private val joy = JoySettings(context)
    private var loaded = false
    private val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPagePadding(top = context.dp(4))
    }
    private val providers = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val hotSync = HotSyncBar(context)
    private val rules = EditText(context).apply {
        setText(joy.globalRules)
        hint = "প্রতিটি কাজের আগে যোগ হওয়া স্থায়ী নির্দেশনা…"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        minLines = 3
        maxLines = 8
        textSize = 15f
        setTextColor(ink)
        setHintTextColor(muted)
        setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        background = GradientDrawable().apply {
            cornerRadius = context.dp(14).toFloat()
            setColor(0xff1c1c1e.toInt())
        }
    }
    private val personality = Spinner(context).apply {
        val names = JoySettings.PERSONALITIES.keys.toList()
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
        setSelection(names.indexOf(joy.personality).coerceAtLeast(0))
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, pos: Int, id: Long) {
                if (!loaded) return
                joy.personality = names[pos]
                actions.changed()
            }
        }
    }

    // Bro Backend pairing: the AI keys stay on the server, Boss pastes the device token once.
    private val backendToken = EditText(context).apply {
        hint = if (llm.hasKey(LlmProvider.BRO_BACKEND)) "Pairing token সেভ করা আছে — বদলাতে নতুনটা বসান"
            else "Pairing token বসান (একবারই)"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        isSingleLine = true
        textSize = 15f
        setTextColor(ink)
        setHintTextColor(muted)
        setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        background = GradientDrawable().apply {
            cornerRadius = context.dp(14).toFloat()
            setColor(0xff1c1c1e.toInt())
        }
    }
    private val backendBackup = EditText(context).apply {
        setText(llm.backendBackupUrl)
        hint = "Backup backend URL (ঐচ্ছিক, https://…)"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        isSingleLine = true
        textSize = 15f
        setTextColor(ink)
        setHintTextColor(muted)
        setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
        background = GradientDrawable().apply {
            cornerRadius = context.dp(14).toFloat()
            setColor(0xff1c1c1e.toInt())
        }
    }

    init {
        loaded = true
        addView(body, MATCH_PARENT, WRAP_CONTENT)
        body.addView(ImageButton(context).apply {
            setImageResource(R.drawable.back)
            contentDescription = "পিছনে"
            background = null
            setOnClickListener { actions.back() }
        }, LayoutParams(context.dp(48), context.dp(48)).apply { marginStart = -context.dp(18) })
        body.addView(context.title("সেটিংস"), MATCH_PARENT, WRAP_CONTENT)

        section("GitHub Hot-Sync") {
            addView(hotSync, MATCH_PARENT, WRAP_CONTENT)
        }
        section("Engine") {
            addView(context.label(HotModules.status(context), 13), MATCH_PARENT, WRAP_CONTENT)
            addView(context.pill("Engine খোলো · স্ট্যাটাস ও টেস্ট", true) { actions.openEngine() },
                LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
        }
        section("টুলস") {
            val count = joy.getFact("installed_tools_count").ifBlank { "?" }
            addView(context.label("ইনস্টল করা টুলস: $count · ${
                joy.getFact("installed_tools").lineSequence().count { it.startsWith("[") }
            } সক্রিয়", 13), MATCH_PARENT, WRAP_CONTENT)
            addView(context.pill("টুলস খোলো · রেজিস্ট্রি ও কুইক টেস্ট", false) { actions.openTools() },
                LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
        }
        section("DOJ-Tools · স্ক্রিন") {
            val screens = listOf(
                "✏️ ড্র গাইড" to { actions.openDrawGuide() },
                "👁 প্রিভিউ (0 touches)" to { actions.openPreview() },
                "💬 চ্যাট" to { actions.openChat() },
                "🕘 হিস্টরি" to { actions.openHistory() },
                "📁 ওয়ার্কস্পেস" to { actions.openWorkspace() }
            )
            for ((label, open) in screens) {
                addView(context.pill(label, false) { open() },
                    LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(8) })
            }
        }
        section("গ্লোবাল নিয়ম / নির্দেশনা") {
            addView(rules, MATCH_PARENT, WRAP_CONTENT)
            addView(context.pill("নির্দেশনা সেভ করো", false) {
                joy.globalRules = rules.text.toString()
                Toast.makeText(context, "নির্দেশনা সেভ হয়েছে", Toast.LENGTH_SHORT).show()
                actions.changed()
            }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
        }
        section("ব্যক্তিত্ব") {
            addView(personality, MATCH_PARENT, WRAP_CONTENT)
        }
        section("টাচ ও ওভারলে") {
            addView(toggle("টাচ-শিল্ড (ভুল ট্যাপ আটকাও)", joy.touchShield) {
                joy.touchShield = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("Canvas ড্র-লাইন ও অ্যানোটেশন", joy.overlayEnabled) {
                joy.overlayEnabled = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("ট্যাপ রিপল, ট্রেইল ও অ্যানিমেশন", joy.animationsEnabled) {
                joy.animationsEnabled = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("ভাসমান PiP টেক্সট বার", joy.pipEnabled) {
                joy.pipEnabled = it
                inc.`fun`.joyride.skydive.SkydiveWindows.instance?.refreshIdlePip()
                actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("বাংলা ভয়েস (ঐচ্ছিক)", joy.voiceEnabled) {
                joy.voiceEnabled = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("স্ক্রিনশট পাঠাও (ডেটা বেশি লাগে)", joy.screenshotEnabled) {
                joy.screenshotEnabled = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("ইন্টারফেস সাউন্ড (বাটন/সফল শব্দ)", SoundFx.enabled(context)) {
                SoundFx.setEnabled(context, it)
                if (it) SoundFx.tap(context)
            }, MATCH_PARENT, WRAP_CONTENT)
            addView(toggle("লার্ন মোড (Touch Memory-তে রেকর্ড করো)", joy.learnEnabled) {
                joy.learnEnabled = it; actions.changed()
            }, MATCH_PARENT, WRAP_CONTENT)
        }
        section("Bro Backend · সার্ভার AI") {
            addView(context.label("AI key সার্ভারে থাকে, অ্যাপে না। এখানে শুধু pairing token একবার বসান। " +
                "Primary server fail হলে backup URL try হবে।", 13), MATCH_PARENT, WRAP_CONTENT)
            addView(backendToken, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
            addView(backendBackup, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(8) })
            addView(context.pill("Backend সেভ করো", true) {
                if (llm.saveBackend(backendToken.text.toString(), backendBackup.text.toString())) {
                    backendToken.setText("")
                    backendToken.hint = "Pairing token সেভ করা আছে — বদলাতে নতুনটা বসান"
                    backendBackup.setText(llm.backendBackupUrl)
                    Toast.makeText(context, "Backend সেভ হয়েছে", Toast.LENGTH_SHORT).show()
                    rebuildProviders()
                    actions.changed()
                } else {
                    Toast.makeText(context, "Token বা backup URL ঠিক না — https URL বসান", Toast.LENGTH_LONG).show()
                }
            }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
        }
        section("প্রোভাইডার পুল · ভিশন / শুধু টেক্সট") {
            addView(providers, MATCH_PARENT, WRAP_CONTENT)
            addView(context.pill("AI key সার্ভারে থাকে", false) { actions.chooseProvider() },
                LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
            rebuildProviders()
        }
        section("ওয়ার্কস্পেস") {
            val playbooks = joy.listPlaybooks()
            val facts = joy.listFacts()
            val modules = HotModules.installedFiles(context)
            val info = context.label("Playbooks: ${playbooks.size} · Facts: ${facts.size} · Hot ফাইল: ${modules.size}", 14)
            addView(info, MATCH_PARENT, WRAP_CONTENT)
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(context.pill("Playbooks", false) { showList("Playbooks", playbooks) { joy.getPlaybook(it) } },
                LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = context.dp(8) })
            row.addView(context.pill("Facts", false) { showList("Facts", facts) { joy.getFact(it) } },
                LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = context.dp(8) })
            row.addView(context.pill("Hot ফাইল", false) { showSimple("Hot Modules", modules) },
                WRAP_CONTENT, WRAP_CONTENT)
            addView(row, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
            addView(context.pill("লোকাল মেমরি মুছো", false) {
                AlertDialog.Builder(context).setTitle("সব playbooks ও facts মুছবে?")
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton("মুছো") { _, _ -> joy.clearWorkspace(); actions.changed() }.show()
            }, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = context.dp(10) })
        }
        section("সম্পর্কে") {
            addView(context.label("Joyride Multi v0.3.3 · Hot ${HotModules.manifest(context)?.optString("version", "?") ?: "none"}", 13),
                MATCH_PARENT, WRAP_CONTENT)
            addView(context.label("DOJ-Engine (offline) · DOJ-Agent (INTERPRETER/FINDER/LEARNER) · " +
                "DOJ-Commander · DOJ-Tools · DOJ-Workspace", 12), MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun rebuildProviders() {
        providers.removeAllViews()
        val order = llm.order()
        if (order.isEmpty()) {
            providers.addView(context.label("এখনো কোনো AI সেট করা হয়নি।", 14))
            return
        }
        for (p in order) {
            val model = if (p == LlmProvider.CHATGPT) "Gemini" else llm.model(p)
            val cap = joy.capability(p.id, model)
            val isVision = if (cap == "auto") llm.vision(p) else cap == "vision"
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, context.dp(6), 0, context.dp(6))
            }
            val text = context.label("${p.shortLabel} · ${model.take(40)}", 14, ink, 600).apply {
                gravity = Gravity.START
            }
            row.addView(text, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = context.dp(8) })
            val tag = context.pill(if (isVision) "ভিশন" else "শুধু টেক্সট", !isVision) {
                joy.setCapability(p.id, model, if (isVision) "text" else "vision")
                rebuildProviders()
                actions.changed()
            }
            row.addView(tag, WRAP_CONTENT, WRAP_CONTENT)
            providers.addView(row, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun section(name: String, build: LinearLayout.() -> Unit) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(14), context.dp(16), context.dp(16))
            background = GradientDrawable().apply {
                cornerRadius = context.dp(18).toFloat()
                setColor(0xff161618.toInt())
            }
            addView(context.label(name, 16, ink, 700).apply { gravity = Gravity.START },
                LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = context.dp(10) })
            build()
        }
        body.addView(card, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = context.dp(14) })
    }

    private fun toggle(name: String, checked: Boolean, on: (Boolean) -> Unit) =
        Switch(context).apply {
            text = name
            isChecked = checked
            textSize = 14f
            setTextColor(ink)
            minimumHeight = context.dp(44)
            setOnCheckedChangeListener { _, onChecked -> on(onChecked) }
        }

    private fun showSimple(title: String, items: List<String>) {
        val list = items.ifEmpty { listOf("(খালি)") }.toTypedArray()
        AlertDialog.Builder(context).setTitle(title).setItems(list, null)
            .setPositiveButton(android.R.string.ok, null).show()
    }

    private fun showList(title: String, keys: List<String>, read: (String) -> String) {
        if (keys.isEmpty()) return showSimple(title, emptyList())
        AlertDialog.Builder(context).setTitle(title).setItems(keys.toTypedArray()) { _, which ->
            val key = keys[which]
            val scroll = ScrollView(context).apply {
                addView(context.label(read(key), 13, ink).apply {
                    gravity = Gravity.START
                    setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
                })
            }
            AlertDialog.Builder(context).setTitle(key).setView(scroll)
                .setPositiveButton(android.R.string.ok, null).show()
        }.setPositiveButton(android.R.string.ok, null).show()
    }
}
