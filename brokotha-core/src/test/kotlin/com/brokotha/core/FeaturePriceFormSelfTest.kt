package com.brokotha.core

// FeaturePriceForm self-test: kotlinc diye CoreAction + BanglaCommand +
// FeaturePriceForm shoho compile kore main chalalei pass/fail bujha jabe.
// Free Claude draft-er futo-gulo ekhane dhora: submit yes-gate bypass,
// bare number-ke dam dhora, "shipping"-e "pin" bole thikana block.
fun main() {
    var pass = 0
    fun check(name: String, ok: Boolean) {
        check(ok) { "FAIL: $name" }
        pass++
        println("PASS: $name")
    }

    // ---------- (6) Price compare plan ----------
    val ask = FeaturePriceForm.priceComparePlan("   ")
    check("khali product-e prosno", ask is FeaturePriceForm.PricePlanResult.Ask)
    check(
        "null product-e prosno",
        FeaturePriceForm.priceComparePlan(null) is FeaturePriceForm.PricePlanResult.Ask,
    )

    val ready = FeaturePriceForm.priceComparePlan("  wireless   headphone ")
    check("product-e plan", ready is FeaturePriceForm.PricePlanResult.Ready)
    val plan = (ready as FeaturePriceForm.PricePlanResult.Ready).plan
    check("product porishkar", plan.product == "wireless headphone")
    check(
        "Daraz + Website source",
        plan.sources.map { it.source.name } == listOf("Daraz", "Website"),
    )
    check(
        "Daraz package thik",
        plan.sources[0].source.packageName == "com.daraz.android",
    )
    check(
        "search-e product lekha hoy",
        plan.actions.filterIsInstance<CoreAction.TypeText>()
            .all { "wireless headphone" in it.text },
    )
    check("plan-e kena-r action nai", !FeaturePriceForm.planHasBuyAction(plan.actions))
    check("plan seshe Stop", plan.actions.last() is CoreAction.Stop)
    check(
        "banano tap coordinate nai",
        plan.actions.none { it is CoreAction.Tap },
    )
    check(
        "buy guard cart tap dhore",
        FeaturePriceForm.planHasBuyAction(
            listOf(CoreAction.Tap(10, 10, "Add to cart")),
        ),
    )
    check(
        "buy guard Bangla order dhore",
        FeaturePriceForm.planHasBuyAction(
            listOf(CoreAction.Tap(10, 10, "অর্ডার করুন")),
        ),
    )
    check(
        "search lekha kena na",
        !FeaturePriceForm.planHasBuyAction(
            listOf(CoreAction.TypeText("payel dress order book", "search")),
        ),
    )

    // Dam pora: taka-r chinno chara number dam na.
    val darazText = "Rating 4.5, 2026 model, phone 01712345678, " +
        "dam ৳1,299, ager dam ৳1,999, offer Tk 850, abar ৳1,299"
    val daraz = FeaturePriceForm.parsePrices("Daraz", darazText)
    check(
        "dam sort + dedup",
        daraz.map { it.pricePoisha } == listOf(85000L, 129900L, 199900L),
    )
    val web = FeaturePriceForm.parsePrices(
        "Website", "matro ১,০৫০ টাকা, ba 700/- te paben, 999.50 taka",
    )
    check(
        "Bangla digit + /- + poisha",
        web.map { it.pricePoisha } == listOf(70000L, 99950L, 105000L),
    )
    check(
        "bare number dam na",
        FeaturePriceForm.parsePrices("X", "4.5 star, 500 sold, year 2026").isEmpty(),
    )
    check(
        "shunno dam na",
        FeaturePriceForm.parsePrices("X", "৳0 free").isEmpty(),
    )
    val all = FeaturePriceForm.compareOffers(daraz + web)
    check("sob miliye kom age", all.first().pricePoisha == 70000L)
    check(
        "sobcheye kom alada",
        FeaturePriceForm.cheapestOffers(all).map { it.source } == listOf("Website"),
    )
    val tie = FeaturePriceForm.cheapestOffers(
        listOf(
            FeaturePriceForm.PriceOffer("Daraz", 50000, "৳500"),
            FeaturePriceForm.PriceOffer("Website", 50000, "500 taka"),
            FeaturePriceForm.PriceOffer("Website", 60000, "600 taka"),
        ),
    )
    check("tie hole duitai kom", tie.size == 2)
    val listText = FeaturePriceForm.priceListBangla("headphone", all)
    check("list-e sobcheye kom chinno", "সবচেয়ে কম" in listText)
    check("list-e kena hoyni bola", "কিনিনি" in listText)
    check(
        "dam na pele Bangla kotha",
        "কোনো দাম পাইনি" in FeaturePriceForm.priceListBangla("x", emptyList()),
    )
    check("format lakh", FeaturePriceForm.formatTaka(10000000) == "৳1,00,000")
    check("format poisha", FeaturePriceForm.formatTaka(129950) == "৳1,299.50")
    check("format sadharon", FeaturePriceForm.formatTaka(85000) == "৳850")

    // ---------- (7) Form fill ----------
    check(
        "shipping address block na",
        FeaturePriceForm.classifyField("Shipping address") ==
            FeaturePriceForm.FormFieldKind.ADDRESS,
    )
    check(
        "Bangla thikana",
        FeaturePriceForm.classifyField("ঠিকানা") ==
            FeaturePriceForm.FormFieldKind.ADDRESS,
    )
    check(
        "postal code gopon na",
        FeaturePriceForm.classifyField("Postal code") ==
            FeaturePriceForm.FormFieldKind.POSTAL_CODE,
    )
    check(
        "pin gopon",
        FeaturePriceForm.classifyField("PIN") == FeaturePriceForm.FormFieldKind.SECRET,
    )
    check(
        "email password gopon-i",
        FeaturePriceForm.classifyField("Email password") ==
            FeaturePriceForm.FormFieldKind.SECRET,
    )
    check(
        "bkash number phone na",
        FeaturePriceForm.classifyField("bKash number") ==
            FeaturePriceForm.FormFieldKind.PAYMENT,
    )
    check(
        "card holder name naam na",
        FeaturePriceForm.classifyField("Card holder name") ==
            FeaturePriceForm.FormFieldKind.PAYMENT,
    )

    val submit = CoreAction.Tap(100, 200, "Submit")
    val form = FeaturePriceForm.formFillPlan(
        fields = listOf(
            FeaturePriceForm.FormFieldInput("Full name", "Payel Islam"),
            FeaturePriceForm.FormFieldInput("ঠিকানা", "Chowrangi Bazar, Dinajpur"),
            FeaturePriceForm.FormFieldInput("Mobile number", "01712-345678"),
            FeaturePriceForm.FormFieldInput("Email", "sohan@example.com"),
            FeaturePriceForm.FormFieldInput("Postal code", "5200"),
            FeaturePriceForm.FormFieldInput("Password", "hunter2"),
            FeaturePriceForm.FormFieldInput("ওটিপি", "123456"),
            FeaturePriceForm.FormFieldInput("Card number", "4111111111111111"),
            FeaturePriceForm.FormFieldInput("Payment method", "bkash"),
        ),
        submitTap = submit,
    )
    check("sadharon 5 field boshe", form.actions.size == 5)
    check(
        "Payel naam atkay na",
        form.actions.any { it.text == "Payel Islam" },
    )
    check(
        "gopon/pay value boshe na",
        form.actions.none {
            it.text in setOf("hunter2", "123456", "4111111111111111", "bkash")
        },
    )
    check("4 field blocked", form.blocked.size == 4)
    check("prosno nai", form.questionsBangla.isEmpty())
    check(
        "submit actions-e nai",
        form.actions.none { it.fieldHint == "Submit" },
    )
    check(
        "submit-e yes gate",
        form.submitDecision == SafetyDecision.NEED_CONFIRMATION,
    )
    check("ha na bolle submit na", form.confirmedSubmitAction(false) == null)
    check("ha bolle submit tap", form.confirmedSubmitAction(true) == submit)

    // Pay/order submit: ha bolleo na.
    for (label in listOf("Pay now", "Place order", "অর্ডার করুন", "Checkout")) {
        val payForm = FeaturePriceForm.formFillPlan(
            fields = listOf(FeaturePriceForm.FormFieldInput("Full name", "Sohan Islam")),
            submitTap = CoreAction.Tap(1, 2, label),
        )
        check(
            "pay submit BLOCK: $label",
            payForm.submitDecision == SafetyDecision.BLOCK &&
                payForm.confirmedSubmitAction(true) == null,
        )
    }
    check(
        "sadharon submit pay na",
        !FeaturePriceForm.isPaymentSubmit("জমা দিন"),
    )

    // Ajana/khali/vul field: prosno, lekha na; prosno thakle submit-o na.
    val messy = FeaturePriceForm.formFillPlan(
        fields = listOf(
            FeaturePriceForm.FormFieldInput("Favourite colour", "nil"),
            FeaturePriceForm.FormFieldInput("Full name", "  "),
            FeaturePriceForm.FormFieldInput("Email", "sohan-example"),
            FeaturePriceForm.FormFieldInput("Mobile number", "12345"),
            FeaturePriceForm.FormFieldInput("", "kichu"),
        ),
        submitTap = submit,
    )
    check("ajana/khali/vul-e lekha nai", messy.actions.isEmpty())
    check("5 prosno", messy.questionsBangla.size == 5)
    check(
        "prosno thakle ha bolleo submit na",
        messy.confirmedSubmitAction(true) == null,
    )
    val unknownAllowed = FeaturePriceForm.formFillPlan(
        fields = listOf(FeaturePriceForm.FormFieldInput("Favourite colour", "nil")),
        allowUnknownFields = true,
    )
    check("allowUnknown hole boshe", unknownAllowed.actions.size == 1)
    val unknownSecret = FeaturePriceForm.formFillPlan(
        fields = listOf(FeaturePriceForm.FormFieldInput("Password", "hunter2")),
        allowUnknownFields = true,
    )
    check(
        "allowUnknown holeo password na",
        unknownSecret.actions.isEmpty() && unknownSecret.blocked.size == 1,
    )

    // Value-r bhitore gopon kotha thakle-o boshe na.
    val secretValue = FeaturePriceForm.formFillPlan(
        fields = listOf(
            FeaturePriceForm.FormFieldInput("Note", "amar password holo hunter2"),
        ),
    )
    check(
        "value-te password thakle block",
        secretValue.actions.isEmpty() && secretValue.blocked.size == 1,
    )

    // Submit chara plan-e gate nai.
    val noSubmit = FeaturePriceForm.formFillPlan(
        fields = listOf(FeaturePriceForm.FormFieldInput("Full name", "Sohan Islam")),
    )
    check(
        "submit na thakle gate nai",
        noSubmit.submitDecision == null && noSubmit.confirmedSubmitAction(true) == null,
    )

    println("MOT PASS: $pass")
}
