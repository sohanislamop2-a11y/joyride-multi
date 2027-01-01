package com.brokotha.core

// Operator feature (6) price compare + (7) form fill.
// Pure Kotlin, Android dependency nai. Plan banay, nije kaj chalai na:
// runner/AI screen dekhe plan-er step chalabe.
//
// (6) Price compare: Daraz + website-e dam khuje list bananor plan.
//     KENA NA — buy/order/checkout/cart/pay action plan-e thake na,
//     seshe dam list dekhiye Stop. Kinbe kina user nije thik korbe.
// (7) Form fill: nam/thikana/phone/email type field-e user-er deoa
//     value bosanor plan. Submit tap actions list-e thake NA — alada
//     gate-e thake, user "ha" na bolle paoa jay na. Password/OTP/PIN/
//     card/pay field BLOCK: value bosano hoy na, user nije bosabe.
//     Pay/order submit-o BLOCK (ha bolleo na) — taka-r kaj Voxa kore na.

object FeaturePriceForm {

    // ---------------- (6) Price compare plan ----------------

    data class PriceSource(
        val name: String,
        val packageName: String,
        /** Search box-e ja likhte hobe (product bosiye banano hoy). */
        val searchQuery: String,
        val searchFieldHint: String,
    )

    data class PriceSourcePlan(
        val source: PriceSource,
        val actions: List<CoreAction>,
        /** Operator-ke Banglay ki korte hobe, ek line-e. */
        val instructionBangla: String,
    )

    data class PriceComparePlan(
        val product: String,
        val sources: List<PriceSourcePlan>,
        /** Sob source-er action porpor, seshe Stop (dam list dekhiye thamo). */
        val actions: List<CoreAction>,
        val noteBangla: String,
    )

    sealed interface PricePlanResult {
        data class Ready(val plan: PriceComparePlan) : PricePlanResult

        /** Product bujha jay ni — age user-ke prosno, plan na. */
        data class Ask(val questionBangla: String) : PricePlanResult
    }

    private const val DARAZ_PACKAGE = "com.daraz.android"
    private const val CHROME_PACKAGE = "com.android.chrome"
    private const val MAX_PRODUCT_LENGTH = 80

    fun priceComparePlan(product: String?): PricePlanResult {
        val clean = product.orEmpty()
            .filter { !it.isISOControl() }
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) {
            return PricePlanResult.Ask("কোন জিনিসের দাম দেখবো? জিনিসটার নাম বলুন।")
        }
        if (clean.length > MAX_PRODUCT_LENGTH) {
            return PricePlanResult.Ask("জিনিসটার নামটা আরেকটু ছোট করে বলুন, তাহলে দাম খুঁজতে পারবো।")
        }

        val sources = listOf(
            PriceSource("Daraz", DARAZ_PACKAGE, clean, "search"),
            PriceSource(
                "Website", CHROME_PACKAGE,
                "$clean price in Bangladesh", "search bar",
            ),
        ).map { source ->
            PriceSourcePlan(
                source = source,
                // Tap-er coordinate baniye deoa hoy na: search box kothay
                // seta screen dekhe operator tap korbe (instruction-e bola).
                actions = listOf(
                    CoreAction.OpenApp(source.packageName, source.name),
                    CoreAction.Wait(2000),
                    CoreAction.TypeText(source.searchQuery, source.searchFieldHint),
                    CoreAction.Wait(2500),
                ),
                instructionBangla =
                    "${source.name} খুলে সার্চ বক্সে ট্যাপ করে “${source.searchQuery}” লিখে " +
                        "সার্চ চাপ দিন, তারপর স্ক্রিনের দামগুলো পড়ুন। " +
                        "কিনবেন না, কার্টে দেবেন না, অর্ডার/পেমেন্টে যাবেন না।",
            )
        }

        val actions = sources.flatMap { it.actions } +
            CoreAction.Stop("দামের তালিকা দেখিয়ে থামো; কেনা/অর্ডার/পেমেন্ট করা হবে না")
        // Nijer plan nijei jachai: kena-r action dhuke gele plan batil.
        check(!planHasBuyAction(actions)) { "price plan-e buy action dhukeche" }

        return PricePlanResult.Ready(
            PriceComparePlan(
                product = clean,
                sources = sources,
                actions = actions,
                noteBangla =
                    "দারাজ আর ওয়েবসাইট থেকে “$clean”-এর দাম খুঁজে তালিকা বানাবো। " +
                        "আমি কিনবো না — দাম দেখে আপনি ঠিক করবেন।",
            )
        )
    }

    // Kena-r button-er shobdo. TypeText bad (search-e lekha jiniser naam-e
    // "pay"/"order" thaktei pare, lekha manei kena na); Tap/LongPress/
    // OpenApp-er label-e egulo thaklei kena-r kaj.
    private val buyTokens = setOf(
        "buy", "order", "checkout", "cart", "pay", "payment", "purchase",
        "কিনুন", "কেনা", "অর্ডার", "কার্ট", "পেমেন্ট",
    )

    fun planHasBuyAction(actions: List<CoreAction>): Boolean =
        actions.any { action ->
            val label = when (action) {
                is CoreAction.Tap -> action.label.orEmpty()
                is CoreAction.LongPress -> action.label.orEmpty()
                is CoreAction.OpenApp -> action.appName.orEmpty()
                else -> ""
            }
            tokensOf(label).any { it in buyTokens }
        }

    // ---- Screen text theke dam pora ----

    data class PriceOffer(
        val source: String,
        /** Poisha-te dam (100 poisha = 1 taka), jate .50-o thik thake. */
        val pricePoisha: Long,
        val rawText: String,
    ) {
        val priceTakaText: String get() = formatTaka(pricePoisha)
    }

    // Dam hote hole taka-r chinno lagbei (৳/Tk/BDT/টাকা/taka ba 500/-):
    // na hole rating/phone/year-er number-o dam hoye jeto.
    private const val NUM = """(?<![0-9])([0-9][0-9,]*)(?:\.([0-9]{1,2}))?(?![0-9])"""
    private val pricePatterns = listOf(
        Regex("""(?:৳|tk\.?|bdt|টাকা|taka)\s*$NUM""", RegexOption.IGNORE_CASE),
        Regex("""$NUM\s*(?:৳|tk\.?|bdt|টাকা|taka)(?![a-z])""", RegexOption.IGNORE_CASE),
        Regex("""$NUM\s*/-"""),
    )
    private const val MAX_PRICE_POISHA = 10_000_000_000L // 10 koti taka

    /** Ek source-er screen text theke dam-gulo, kom theke beshi sajano. */
    fun parsePrices(source: String, screenText: String): List<PriceOffer> {
        val text = screenText.map { ch ->
            if (ch in '০'..'৯') '0' + (ch - '০') else ch
        }.joinToString("")
        val found = mutableListOf<PriceOffer>()
        for (pattern in pricePatterns) {
            for (match in pattern.findAll(text)) {
                val taka = match.groupValues[1].replace(",", "").toLongOrNull() ?: continue
                val poishaPart = match.groupValues[2].padEnd(2, '0').toLongOrNull() ?: 0L
                val poisha = taka * 100 + poishaPart
                if (poisha in 1..MAX_PRICE_POISHA) {
                    found += PriceOffer(source, poisha, match.value.trim())
                }
            }
        }
        // Ek-i source-e ek-i dam ekbar-i (purono dam + notun dam alada hole
        // duitai thakbe — konta asol seta list dekhe user bujhbe).
        return found.distinctBy { it.pricePoisha }.sortedBy { it.pricePoisha }
    }

    /** Sob source miliye kom theke beshi; sobcheye kom-gulo (tie shoho) alada. */
    fun compareOffers(offers: List<PriceOffer>): List<PriceOffer> =
        offers.sortedWith(compareBy({ it.pricePoisha }, { it.source }))

    fun cheapestOffers(offers: List<PriceOffer>): List<PriceOffer> {
        val min = offers.minOfOrNull { it.pricePoisha } ?: return emptyList()
        return offers.filter { it.pricePoisha == min }
    }

    /** User-ke dekhanor dam list, Bangla-y. Kena-r kotha nai. */
    fun priceListBangla(product: String, offers: List<PriceOffer>): String {
        val sorted = compareOffers(offers)
        if (sorted.isEmpty()) {
            return "“$product”-এর কোনো দাম পাইনি। নামটা আরেকভাবে বলে দেখুন।"
        }
        val cheapest = sorted.first().pricePoisha
        val lines = sorted.mapIndexed { index, offer ->
            val mark = if (offer.pricePoisha == cheapest) " ← সবচেয়ে কম" else ""
            "${index + 1}. ${offer.source}: ${offer.priceTakaText}$mark"
        }
        return "“$product”-এর দাম (কম থেকে বেশি):\n" + lines.joinToString("\n") +
            "\nআমি কিনিনি — কিনতে চাইলে আপনি নিজে কিনুন, বা আমাকে বলুন কোথায় যাবো।"
    }

    /** 129950 poisha -> "৳1,299.50"; 10000000 -> "৳1,00,000" (lakh hisab). */
    fun formatTaka(poisha: Long): String {
        val taka = poisha / 100
        val rest = (poisha % 100).toInt()
        val digits = taka.toString()
        val grouped = if (digits.length <= 3) {
            digits
        } else {
            val head = digits.dropLast(3)
            val tail = digits.takeLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + tail
        }
        return if (rest == 0) "৳$grouped" else "৳$grouped.${"%02d".format(rest)}"
    }

    // ---------------- (7) Form fill ----------------

    enum class FormFieldKind {
        NAME, ADDRESS, PHONE, EMAIL, CITY, POSTAL_CODE, NOTE,
        UNKNOWN, SECRET, PAYMENT,
    }

    data class FormFieldInput(val hint: String, val value: String)

    data class BlockedField(
        val hint: String,
        val kind: FormFieldKind,
        val reasonBangla: String,
    )

    data class FormFillPlan(
        /** Sudhu TypeText — submit tap ekhane kokhonoi thake na. */
        val actions: List<CoreAction.TypeText>,
        val blocked: List<BlockedField>,
        /** User-ke jiggesh na kore egono jabe na emon prosno. */
        val questionsBangla: List<String>,
        /** Submit gate: tap + siddhanto. Tap paoa jabe sudhu ha bolle. */
        val submitTap: CoreAction.Tap?,
        val submitDecision: SafetyDecision?,
        val submitQuestionBangla: String?,
    ) {
        /**
         * User "ha" bollei submit tap ferot dey; na bolle, pay/order
         * submit hole, ba prosno baki thakle null (submit hobe na).
         * Blocked field thakle-o ha lagbe — user nije gopon field
         * puron koreche kina seta tar ha diyei bujha jabe.
         */
        fun confirmedSubmitAction(userConfirmed: Boolean): CoreAction.Tap? {
            if (!userConfirmed) return null
            if (submitDecision != SafetyDecision.NEED_CONFIRMATION) return null
            if (questionsBangla.isNotEmpty()) return null
            return submitTap
        }
    }

    private const val MAX_VALUE_LENGTH = 500

    fun formFillPlan(
        fields: List<FormFieldInput>,
        submitTap: CoreAction.Tap? = null,
        allowUnknownFields: Boolean = false,
    ): FormFillPlan {
        val actions = mutableListOf<CoreAction.TypeText>()
        val blocked = mutableListOf<BlockedField>()
        val questions = mutableListOf<String>()

        for (field in fields) {
            val hint = field.hint.trim()
            val value = field.value.filter { !it.isISOControl() }.trim()
            if (hint.isBlank()) {
                questions += "একটা ঘরের নাম বুঝিনি — ওখানে কী বসাবো বলুন।"
                continue
            }
            val kind = classifyField(hint)
            when (kind) {
                FormFieldKind.SECRET -> {
                    blocked += BlockedField(
                        hint, kind,
                        "“$hint” গোপন ঘর — আমি বসাবো না, আপনি নিজে বসান।",
                    )
                    continue
                }
                FormFieldKind.PAYMENT -> {
                    blocked += BlockedField(
                        hint, kind,
                        "“$hint” টাকা/কার্ডের ঘর — আমি বসাবো না, আপনি নিজে বসান।",
                    )
                    continue
                }
                FormFieldKind.UNKNOWN -> if (!allowUnknownFields) {
                    questions += "“$hint” ঘরে কী বসাবো বুঝিনি — বলুন, তারপর বসাবো।"
                    continue
                }
                else -> Unit
            }
            if (value.isBlank()) {
                questions += "“$hint”-এর জন্য কী বসাবো, সেটা বলুন।"
                continue
            }
            if (value.length > MAX_VALUE_LENGTH) {
                questions += "“$hint”-এর লেখাটা অনেক লম্বা — ছোট করে বলুন।"
                continue
            }
            val problem = valueProblemBangla(kind, hint, value)
            if (problem != null) {
                questions += problem
                continue
            }
            val type = CoreAction.TypeText(value, hint)
            // Shesh pahara: value-r bhitorei password/OTP thakle SafetyGate
            // BLOCK dey. NEED_CONFIRMATION ekhane badha na — "Payel" naam-e
            // "pay" ache bole naam bosano atkabe na, lekha manei pay na.
            if (SafetyGate.check(type) == SafetyDecision.BLOCK) {
                blocked += BlockedField(
                    hint, FormFieldKind.SECRET,
                    "“$hint”-এ গোপন জিনিস আছে মনে হচ্ছে — আমি বসাবো না।",
                )
                continue
            }
            actions += type
        }

        // Submit gate: jekono submit-ei age ha lagbe (SafetyGate "Submit"
        // label-e ALLOW diye dey bole ekhane alada kore gate bosano).
        // Pay/order submit ha bolleo na.
        var decision: SafetyDecision? = null
        var question: String? = null
        if (submitTap != null) {
            val label = submitTap.label.orEmpty()
            decision = if (isPaymentSubmit(label)) {
                SafetyDecision.BLOCK
            } else {
                SafetyDecision.NEED_CONFIRMATION
            }
            question = when {
                decision == SafetyDecision.BLOCK ->
                    "“${label.ifBlank { "Submit" }}” টাকা/অর্ডারের বোতাম — আমি চাপবো না, আপনি নিজে চাপুন।"
                blocked.isNotEmpty() ->
                    "গোপন ঘরগুলো নিজে পূরণ করে তারপর বলুন — জমা দিবো?"
                questions.isNotEmpty() ->
                    "আগে উপরের প্রশ্নগুলোর উত্তর দিন, তারপর জমা দিবো।"
                else -> "সব বসানো হয়েছে। জমা (submit) দিবো?"
            }
        }

        return FormFillPlan(actions, blocked, questions, submitTap, decision, question)
    }

    private fun valueProblemBangla(kind: FormFieldKind, hint: String, value: String): String? =
        when (kind) {
            FormFieldKind.EMAIL ->
                if (Regex("""^[^@\s]+@[^@\s]+\.[^@\s]{2,}$""").matches(value)) null
                else "“$hint”-এ ঠিক ইমেইল মনে হচ্ছে না — আবার বলুন।"
            FormFieldKind.PHONE -> {
                val digits = value.replace(Regex("[\\s\\-()]"), "")
                if (Regex("""^(\+?880|0)1[3-9]\d{8}$""").matches(digits)) null
                else "“$hint”-এ ঠিক মোবাইল নম্বর মনে হচ্ছে না — 01 দিয়ে 11 সংখ্যার নম্বর বলুন।"
            }
            FormFieldKind.NAME ->
                if (value.length >= 2) null else "“$hint”-এ পুরো নামটা বলুন।"
            FormFieldKind.ADDRESS ->
                if (value.length >= 5) null else "“$hint”-এ পুরো ঠিকানাটা বলুন।"
            else -> null
        }

    // Field-er naam dekhe dhoron. Token dhore milano hoy, substring na:
    // "shipping address"-e "pin" ache bole thikana block hobe na.
    fun classifyField(hint: String): FormFieldKind {
        val normalized = hint.lowercase().replace(Regex("[-_/]+"), " ")
        val tokens = tokensOf(normalized).toSet()
        fun hasPhrase(vararg phrases: String) = phrases.any { it in normalized }
        fun hasToken(vararg words: String) = words.any { it in tokens }

        // Gopon age: "email password" email na, password-i.
        if (hasToken(
                "password", "passcode", "otp", "pin", "pincode", "cvv", "cvc",
                "secret", "পাসওয়ার্ড", "পাসকোড", "ওটিপি", "পিন", "গোপন",
            ) || hasPhrase(
                "security code", "verification code", "one time", "auth code",
                "গোপন কোড", "pin code",
            )
        ) {
            return FormFieldKind.SECRET
        }
        // Taka/card: "bkash number" phone na, "card holder name" naam na.
        if (hasToken(
                "pay", "payment", "bkash", "nagad", "rocket", "bank", "card",
                "checkout", "visa", "mastercard", "পেমেন্ট", "বিকাশ", "নগদ",
                "রকেট", "ব্যাংক", "কার্ড",
            ) || hasPhrase("account number", "card number", "কার্ড নম্বর", "expiry date")
        ) {
            return FormFieldKind.PAYMENT
        }
        // Postal code gopon na (SafetyGate-o tai bole).
        if (hasToken("postal", "zip", "পোস্টাল")) return FormFieldKind.POSTAL_CODE
        if (hasToken("email", "ইমেইল") || hasPhrase("e mail")) return FormFieldKind.EMAIL
        if (hasToken("phone", "mobile", "cellphone", "মোবাইল", "ফোন") ||
            hasPhrase("contact number", "মোবাইল নম্বর", "ফোন নম্বর")
        ) {
            return FormFieldKind.PHONE
        }
        if (hasToken("name", "নাম")) return FormFieldKind.NAME
        if (hasToken(
                "address", "shipping", "delivery", "road", "house", "street",
                "holding", "village", "ঠিকানা", "বাসা", "রোড", "বাড়ি",
                "হোল্ডিং", "গ্রাম", "পাড়া",
            )
        ) {
            return FormFieldKind.ADDRESS
        }
        if (hasToken(
                "city", "district", "area", "upazila", "thana", "division",
                "শহর", "জেলা", "এলাকা", "উপজেলা", "থানা", "বিভাগ",
            )
        ) {
            return FormFieldKind.CITY
        }
        if (hasToken(
                "note", "message", "comment", "description",
                "নোট", "মেসেজ", "মন্তব্য", "বিবরণ",
            )
        ) {
            return FormFieldKind.NOTE
        }
        return FormFieldKind.UNKNOWN
    }

    /** Submit button-ta taka/order-er kina (hole ha bolleo chapbo na). */
    fun isPaymentSubmit(label: String): Boolean {
        val tokens = tokensOf(label).toSet()
        return tokens.any { it in buyTokens } ||
            tokens.any {
                it in setOf("bkash", "nagad", "rocket", "বিকাশ", "নগদ", "রকেট")
            }
    }

    // \p{M} lagbe: Bangla kar/chinho (া ি ়) mark, na hole "ঠিকানা"
    // tukro tukro hoye token milto na.
    private fun tokensOf(text: String): List<String> =
        text.lowercase()
            .split(Regex("[^\\p{L}\\p{M}\\p{N}]+"))
            .filter { it.isNotEmpty() }
}
