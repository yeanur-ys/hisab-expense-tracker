package com.hisab.app.domain

/**
 * @param indianGrouping true for lakh/crore style grouping (1,00,000), false for 100,000.
 */
data class Currency(
    val code: String,
    val symbol: String,
    val name: String,
    val indianGrouping: Boolean = false,
)

/** Add or reorder currencies here. The first one is the default. */
object Currencies {
    val all = listOf(
        Currency("BDT", "৳", "Bangladeshi Taka", indianGrouping = true),
        Currency("INR", "₹", "Indian Rupee", indianGrouping = true),
        Currency("PKR", "Rs ", "Pakistani Rupee"),
        Currency("NPR", "Rs ", "Nepalese Rupee", indianGrouping = true),
        Currency("USD", "\$", "US Dollar"),
        Currency("EUR", "€", "Euro"),
        Currency("GBP", "£", "British Pound"),
        Currency("AED", "AED ", "UAE Dirham"),
        Currency("SAR", "SAR ", "Saudi Riyal"),
        Currency("QAR", "QAR ", "Qatari Riyal"),
        Currency("KWD", "KWD ", "Kuwaiti Dinar"),
        Currency("MYR", "RM ", "Malaysian Ringgit"),
        Currency("SGD", "S\$", "Singapore Dollar"),
        Currency("CAD", "C\$", "Canadian Dollar"),
        Currency("AUD", "A\$", "Australian Dollar"),
        Currency("JPY", "¥", "Japanese Yen"),
    )

    val default: Currency = all.first()

    fun byCode(code: String?): Currency = all.firstOrNull { it.code == code } ?: default
}
