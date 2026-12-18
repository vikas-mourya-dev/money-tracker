package com.vbm.money.tracker.core.model

/** A currency the app offers. All use two decimal places, so amounts keep their meaning when switching. */
data class AppCurrency(val code: String, val symbol: String, val name: String)

object Currencies {
    const val DEFAULT = "INR"

    /**
     * The app's currency, from Settings: new sources, transactions and debts get it and amounts
     * show its symbol. MainActivity keeps it in step with the saved setting.
     */
    @Volatile var current: String = DEFAULT

    val all: List<AppCurrency> = listOf(
        AppCurrency("INR", "₹", "Indian rupee"),
        AppCurrency("USD", "$", "US dollar"),
        AppCurrency("EUR", "€", "Euro"),
        AppCurrency("GBP", "£", "British pound"),
        AppCurrency("AED", "AED ", "UAE dirham"),
        AppCurrency("SAR", "SAR ", "Saudi riyal"),
        AppCurrency("QAR", "QAR ", "Qatari riyal"),
        AppCurrency("SGD", "S$", "Singapore dollar"),
        AppCurrency("AUD", "A$", "Australian dollar"),
        AppCurrency("CAD", "C$", "Canadian dollar"),
        AppCurrency("NZD", "NZ$", "New Zealand dollar"),
        AppCurrency("CHF", "CHF ", "Swiss franc"),
        AppCurrency("ZAR", "R", "South African rand"),
        AppCurrency("NPR", "Rs ", "Nepalese rupee"),
        AppCurrency("LKR", "Rs ", "Sri Lankan rupee"),
        AppCurrency("PKR", "Rs ", "Pakistani rupee"),
        AppCurrency("BDT", "৳", "Bangladeshi taka"),
        AppCurrency("MYR", "RM", "Malaysian ringgit"),
        AppCurrency("PHP", "₱", "Philippine peso"),
        AppCurrency("THB", "฿", "Thai baht"),
        AppCurrency("NGN", "₦", "Nigerian naira"),
        AppCurrency("KES", "KSh ", "Kenyan shilling"),
    )

    fun of(code: String): AppCurrency = all.firstOrNull { it.code == code } ?: AppCurrency(code, "$code ", code)
}
