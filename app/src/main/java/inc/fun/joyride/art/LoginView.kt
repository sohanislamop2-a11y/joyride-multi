package inc.`fun`.joyride.art

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout

/** Bangla login screen: email + PIN account, or a 30-minute trial without logging in. */
internal class LoginView(context: Context, private val actions: Actions) : LinearLayout(context) {
    interface Actions {
        fun login(email: String, pin: String)
        fun createAccount(email: String, pin: String)
        fun startTrial()
    }

    private val emailField = field("ইমেইল ঠিকানা").apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_NEXT
        autofillHints = arrayOf(AUTOFILL_HINT_EMAIL_ADDRESS)
    }
    private val pinField = field("PIN (৪–৮ ডিজিট)").apply {
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        filters = arrayOf(InputFilter.LengthFilter(8))
        imeOptions = EditorInfo.IME_ACTION_DONE
        autofillHints = arrayOf(AUTOFILL_HINT_PASSWORD)
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { submit(create = false); true } else false
        }
    }
    private val errorLabel = context.label("", color = 0xffff453a.toInt()).apply {
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val trialLabel = context.label("", color = 0xff34c759.toInt()).apply {
        visibility = GONE
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPagePadding(top = context.dp(24))
        addView(context.title("লগইন করুন"), MATCH_PARENT, WRAP_CONTENT)
        addView(
            context.label("Gemini API key অ্যাপের ভিতরে আলাদাভাবে বসাতে হবে — এই লগইন শুধু আপনার অ্যাকাউন্টের জন্য।"),
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(12) },
        )
        addView(emailField, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(28) })
        addView(pinField, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(12) })
        addView(errorLabel, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(14) })
        addView(
            context.pill("লগইন") { submit(create = false) },
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(20) },
        )
        addView(
            context.pill("নতুন অ্যাকাউন্ট বানান", primary = false) { submit(create = true) },
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(12) },
        )
        addView(
            context.pill("লগইন ছাড়া ৩০ মিনিট ট্রায়াল", primary = false) { actions.startTrial() },
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(12) },
        )
        addView(trialLabel, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = context.dp(14) })
    }

    fun showError(text: String) {
        errorLabel.text = text
        errorLabel.visibility = if (text.isEmpty()) GONE else VISIBLE
    }

    fun showTrial(text: String?) {
        trialLabel.text = text.orEmpty()
        trialLabel.visibility = if (text.isNullOrEmpty()) GONE else VISIBLE
    }

    private fun submit(create: Boolean) {
        val email = emailField.text.toString().trim()
        val pin = pinField.text.toString().trim()
        when {
            '@' !in email || email.substringBefore('@').isEmpty() || email.substringAfter('@').isEmpty() ->
                showError("সঠিক ইমেইল ঠিকানা দিন — ইমেইলে @ থাকতে হবে।")
            pin.length < 4 -> showError("PIN কমপক্ষে ৪ ডিজিটের হতে হবে।")
            pin.length > 8 -> showError("PIN সর্বোচ্চ ৮ ডিজিটের হতে পারে।")
            else -> {
                showError("")
                if (create) actions.createAccount(email, pin) else actions.login(email, pin)
            }
        }
    }

    private fun field(hintText: String) = EditText(context).apply {
        hint = hintText
        contentDescription = hintText
        isSingleLine = true
        textSize = 16f
        setTextColor(ink)
        setHintTextColor(muted)
        minimumHeight = context.dp(52)
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        background = GradientDrawable().apply {
            cornerRadius = context.dp(14).toFloat()
            setColor(0xff1c1c1e.toInt())
        }
    }
}
