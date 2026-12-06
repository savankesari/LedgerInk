package com.example.domain.parser

enum class SourceKind {
    UPI_APP,
    BANK_APP,
    SMS_APP
}

data class AllowlistedAppInfo(
    val packageName: String,
    val displayName: String,
    val sourceKind: SourceKind
)

object PackageAllowlist {

    val UPI_APPS: Map<String, AllowlistedAppInfo> = mapOf(
        "com.google.android.apps.nbu.paisa.user" to AllowlistedAppInfo(
            packageName = "com.google.android.apps.nbu.paisa.user",
            displayName = "Google Pay",
            sourceKind = SourceKind.UPI_APP
        ),
        "com.phonepe.app" to AllowlistedAppInfo(
            packageName = "com.phonepe.app",
            displayName = "PhonePe",
            sourceKind = SourceKind.UPI_APP
        ),
        "net.one97.paytm" to AllowlistedAppInfo(
            packageName = "net.one97.paytm",
            displayName = "Paytm",
            sourceKind = SourceKind.UPI_APP
        ),
        "com.dreamplug.androidapp" to AllowlistedAppInfo(
            packageName = "com.dreamplug.androidapp",
            displayName = "CRED",
            sourceKind = SourceKind.UPI_APP
        ),
        "in.org.npci.upiapp" to AllowlistedAppInfo(
            packageName = "in.org.npci.upiapp",
            displayName = "BHIM",
            sourceKind = SourceKind.UPI_APP
        ),
        "in.amazon.mShop.android.shopping" to AllowlistedAppInfo(
            packageName = "in.amazon.mShop.android.shopping",
            displayName = "Amazon Pay",
            sourceKind = SourceKind.UPI_APP
        ),
        "money.super.payments" to AllowlistedAppInfo(
            packageName = "money.super.payments",
            displayName = "Super.money",
            sourceKind = SourceKind.UPI_APP
        ),
        "com.naviapp" to AllowlistedAppInfo(
            packageName = "com.naviapp",
            displayName = "Navi",
            sourceKind = SourceKind.UPI_APP
        ),
        "com.tatadigital.tcp" to AllowlistedAppInfo(
            packageName = "com.tatadigital.tcp",
            displayName = "Tata Neu",
            sourceKind = SourceKind.UPI_APP
        )
    )

    val BANKING_APPS: Map<String, AllowlistedAppInfo> = mapOf(
        "com.snapwork.hdfc" to AllowlistedAppInfo(
            packageName = "com.snapwork.hdfc",
            displayName = "HDFC Bank",
            sourceKind = SourceKind.BANK_APP
        ),
        "com.snapwork.hdfcbank" to AllowlistedAppInfo(
            packageName = "com.snapwork.hdfcbank",
            displayName = "HDFC Bank",
            sourceKind = SourceKind.BANK_APP
        ),
        "com.csam.icici.bank.imobile" to AllowlistedAppInfo(
            packageName = "com.csam.icici.bank.imobile",
            displayName = "ICICI iMobile",
            sourceKind = SourceKind.BANK_APP
        ),
        "com.axis.mobile" to AllowlistedAppInfo(
            packageName = "com.axis.mobile",
            displayName = "Axis Mobile",
            sourceKind = SourceKind.BANK_APP
        ),
        "com.sbi.upi" to AllowlistedAppInfo(
            packageName = "com.sbi.upi",
            displayName = "SBI Pay",
            sourceKind = SourceKind.BANK_APP
        ),
        "com.sbi.lotusintouch" to AllowlistedAppInfo(
            packageName = "com.sbi.lotusintouch",
            displayName = "SBI YONO",
            sourceKind = SourceKind.BANK_APP
        )
    )

    val SMS_APPS: Map<String, AllowlistedAppInfo> = mapOf(
        "com.google.android.apps.messaging" to AllowlistedAppInfo(
            packageName = "com.google.android.apps.messaging",
            displayName = "Bank SMS (Google Messages)",
            sourceKind = SourceKind.SMS_APP
        ),
        "com.samsung.android.messaging" to AllowlistedAppInfo(
            packageName = "com.samsung.android.messaging",
            displayName = "Bank SMS (Samsung Messages)",
            sourceKind = SourceKind.SMS_APP
        )
    )

    val ALL_DIRECT_APPS: Map<String, AllowlistedAppInfo> = UPI_APPS + BANKING_APPS

    /**
     * Fast O(1) check called at the very start of onNotificationPosted before reading extras.
     */
    fun isPackageCandidate(packageName: String): Boolean {
        return ALL_DIRECT_APPS.containsKey(packageName) || SMS_APPS.containsKey(packageName)
    }

    fun getAppInfo(packageName: String): AllowlistedAppInfo? {
        return ALL_DIRECT_APPS[packageName] ?: SMS_APPS[packageName]
    }

    // Matches 10-digit Indian phone numbers (+91 98765 43210, 9876543210, 09876543210)
    private val PHONE_NUMBER_REGEX = Regex("""^(?:\+?91[\s\-]?)?[0]?[6-9]\d{4}[\s\-]?\d{5}$""")
    private val RAW_DIGITS_ONLY_REGEX = Regex("""^[\+\d\s\-\(\)]+$""")

    // Standard TRAI / DLT alphanumeric bank sender headers (e.g., AD-HDFCBK, VM-ICICIB-S, JX-SBIUPI, AX-AXISBK, HDFCBK)
    private val ALPHANUMERIC_SENDER_REGEX = Regex(
        """^(?:[A-Z]{2}[\-_])?[A-Z0-9]{5,8}(?:[\-_][A-Z])?$""",
        RegexOption.IGNORE_CASE
    )

    private val KNOWN_BANK_TOKENS = listOf(
        "HDFC", "ICICI", "SBI", "AXIS", "KOTAK", "AMEX", "CITI", "HSBC",
        "IDFC", "INDUS", "BOB", "PNB", "CANBK", "UNION", "RBL", "YESBK",
        "FEDBK", "AU", "ONECARD", "SLICE", "LAZYPAY", "SIMPL", "VISA", "RUPAY"
    )

    /**
     * Validates that an SMS notification title is strictly an alphanumeric bank sender ID
     * and NEVER a 10-digit mobile phone number or personal contact.
     */
    fun isAlphanumericBankSenderId(title: String?): Boolean {
        if (title.isNullOrBlank()) return false
        val cleaned = title.trim()

        // Immediately reject any phone number or numeric string
        if (PHONE_NUMBER_REGEX.matches(cleaned) || RAW_DIGITS_ONLY_REGEX.matches(cleaned)) {
            return false
        }
        // Reject if it contains 10 consecutive digits anywhere in the title
        if (cleaned.count { it.isDigit() } >= 8) {
            return false
        }

        // Check standard DLT sender ID pattern (e.g., AD-HDFCBK, VM-ICICIB, AX-SBIUPI)
        if (ALPHANUMERIC_SENDER_REGEX.matches(cleaned)) {
            val upper = cleaned.uppercase()
            // Must contain letters, and either have a DLT prefix hyphen or match a bank token
            if (cleaned.contains("-") || KNOWN_BANK_TOKENS.any { upper.contains(it) }) {
                return true
            }
        }

        return false
    }

    fun resolveSmsBankLabel(senderTitle: String?): String {
        val upper = senderTitle?.uppercase().orEmpty()
        return when {
            upper.contains("HDFC") -> "HDFC SMS"
            upper.contains("ICICI") -> "ICICI SMS"
            upper.contains("SBI") -> "SBI SMS"
            upper.contains("AXIS") -> "Axis SMS"
            upper.contains("KOTAK") -> "Kotak SMS"
            upper.contains("IDFC") -> "IDFC SMS"
            upper.contains("AMEX") -> "Amex SMS"
            upper.contains("ONECARD") -> "OneCard SMS"
            else -> "Bank SMS (${senderTitle?.trim().orEmpty()})"
        }
    }
}
