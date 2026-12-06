package com.example.domain.parser

import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.PipelineOutcome
import com.example.domain.model.TransactionType
import kotlin.math.roundToLong

data class ParsedNotificationData(
    val amountPaise: Long,
    val type: TransactionType,
    val merchantName: String,
    val normalizedMerchantKey: String,
    val paymentMode: PaymentMode,
    val accountLast4: String?,
    val sourcePackage: String,
    val sourceLabel: String,
    val sourceKind: SourceKind,
    val timestamp: Long,
    val rawSummary: String
)

sealed class ParseEvaluationResult {
    data class Success(val data: ParsedNotificationData) : ParseEvaluationResult()
    data class Dropped(val outcome: PipelineOutcome, val reason: String) : ParseEvaluationResult()
}

object NotificationParser {

    // Android 15/16 sensitive notification redaction phrases
    private val REDACTED_PATTERNS = listOf(
        "sensitive notification content hidden",
        "contents hidden",
        "notification content hidden",
        "unlock to view notification"
    )

    // Strict OTP & authentication blocker (word-boundary safe)
    private val OTP_AUTH_REGEX = Regex(
        """\b(otp|one[\s\-]?time[\s\-]?password|verification\s+code|auth\s+code|security\s+code|cvv|mpin|upi\s*pin|atm\s*pin|pin\s+is|pin\s+for|do\s+not\s+share)\b""",
        RegexOption.IGNORE_CASE
    )

    // Strict Promotional, Collect Request, and Failed/Declined blocker
    private val PROMO_OR_FAILED_REGEX = Regex(
        """(\bpre[\s\-]?approved\b|\boffer\b|\bcashback\s+up\s+to\b|\bwin\s+up\s+to\b|\bget\s+up\s+to\b|\bfailed\b|\bdeclined\b|\brequested\b|\bcollect\s+request\b|\bpayment\s+request\b|\bapply\s+now\b|\bloan\s+up\s+to\b|\bdiscount\s+up\s+to\b|\bunsuccessful\b|\brejected\b)""",
        RegexOption.IGNORE_CASE
    )

    // Currency Amount Extractor: Matches ₹1,250.50, Rs. 499, Rs 12,000, INR 850.00
    private val AMOUNT_REGEX = Regex(
        """(?:₹|Rs\.?|INR)\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Fallback amount when notification says "Paid 450.00 to ..." or "debited by 1,200.00"
    private val FALLBACK_AMOUNT_REGEX = Regex(
        """\b(?:paid|sent|debited\s+by|debited\s+for|spent|charged|credited\s+by|credited\s+with|received)\s+([0-9]{1,3}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]+\.[0-9]{2})\b""",
        RegexOption.IGNORE_CASE
    )

    // Account / Card Last 4 Digits Extractor
    private val ACCOUNT_LAST4_REGEX = Regex(
        """(?:a/c|acct|account|card|ending(?:\s+with|\s+in)?|xx+|X{2,}|\*{2,}|•{2,})[\s:\.\-\*xX•]*([0-9]{4})\b""",
        RegexOption.IGNORE_CASE
    )

    // Self-transfer / Credit Card bill payment exclusion detection
    private val EXCLUDED_TRANSFER_REGEX = Regex(
        """(\bcredit\s+card\s+bill\b|\bcc\s+bill\s+payment\b|\bpayment\s+received\s+towards\s+your\s+credit\s+card\b|\bself\s+transfer\b|\btransferred\s+to\s+self\b|\bbill\s+payment\s+for\s+.*credit\s+card\b|\bcred\s+credit\s+card\s+bill\b)""",
        RegexOption.IGNORE_CASE
    )

    private val DEBIT_KEYWORDS_REGEX = Regex(
        """\b(paid|sent|debited|spent|charged|purchase|purchased|payment\s+of|payment\s+to|dr\.?|withdrawn|auto[\s\-]?debited)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CREDIT_KEYWORDS_REGEX = Regex(
        """\b(received\s+from|credited|refund|refunded|cashback\s+of|cashback\s+received|money\s+received|cr\.?|deposited)\b""",
        RegexOption.IGNORE_CASE
    )

    // Merchant extraction patterns ordered from most specific to general
    private val MERCHANT_PATTERNS = listOf(
        // UPI info string: UPI/P2M/4123456789/ZEPTO NOW/HDFC or UPI/12345/Swiggy/paytm
        Regex("""UPI/(?:P2M|P2A|P2P)?/?[0-9]+/([A-Za-z0-9\s&\.\-']+?)(?:/|\b|$)""", RegexOption.IGNORE_CASE),
        // "Paid ₹450 to Swiggy" or "Sent Rs. 250 to Blue Tokai Coffee via UPI"
        Regex("""\b(?:paid|sent|transfer(?:red)?|payment\s+of\s+[^\s]+\s+to)\s+(?:(?:₹|Rs\.?|INR)\s*[0-9,\.]+\s+)?(?:to\s+)([A-Za-z0-9\s&\.\-']+?)(?:\s+(?:from|via|on|using|UPI|Ref|A/c|Acct|Card|for|successful)|\s*[\.\,\(\n]|$)""", RegexOption.IGNORE_CASE),
        // "at STARBUCKS COFFEE on your HDFC Bank Credit Card" or "at AMAZON INDIA on 12-Dec"
        Regex("""\b(?:at|towards|merchant:?)\s+([A-Za-z0-9\s&\.\-']+?)(?:\s+(?:on|via|from|using|for|Ref|UPI|A/c|Card|Avl|Available|Bal)|\s*[\.\,\(\n]|$)""", RegexOption.IGNORE_CASE),
        // "debited from A/c XX1234 ... to VPA swiggy@yesbank" or "credited to VPA zomato@hdfcbank"
        Regex("""\bto\s+(?:VPA\s+)?([A-Za-z0-9\s&\.\-_@]+?)(?:\s+(?:on|via|from|Ref|UPI|Avl|Bal|Not\s+you)|\s*[\.\,\(\n]|$)""", RegexOption.IGNORE_CASE),
        // "Received ₹1,200 from Rahul Sharma"
        Regex("""\bfrom\s+([A-Za-z0-9\s&\.\-']+?)(?:\s+(?:in|into|on|via|Ref|UPI|A/c)|\s*[\.\,\(\n]|$)""", RegexOption.IGNORE_CASE)
    )

    /**
     * Full evaluation pipeline from raw notification fields.
     */
    fun evaluateNotification(
        packageName: String,
        postTime: Long,
        title: String?,
        text: String?,
        bigText: String?,
        bankSmsBannerModeEnabled: Boolean
    ): ParseEvaluationResult {
        // Gate 1: Strict Package Allowlist
        val appInfo = PackageAllowlist.getAppInfo(packageName)
            ?: return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_NOT_ALLOWLISTED,
                reason = "Package '$packageName' is not in the strict UPI/Bank allowlist."
            )

        // Gate 2: Optional Bank SMS Banner Mode & Alphanumeric Sender ID check
        if (appInfo.sourceKind == SourceKind.SMS_APP) {
            if (!bankSmsBannerModeEnabled) {
                return ParseEvaluationResult.Dropped(
                    outcome = PipelineOutcome.DROPPED_SMS_BANNER_DISABLED,
                    reason = "Bank SMS Banner Mode is currently turned off in Settings."
                )
            }
            if (!PackageAllowlist.isAlphanumericBankSenderId(title)) {
                return ParseEvaluationResult.Dropped(
                    outcome = PipelineOutcome.DROPPED_SMS_PHONE_NUMBER,
                    reason = "SMS sender '${title.orEmpty()}' is not an alphanumeric bank header (10-digit numbers & personal contacts are blocked)."
                )
            }
        }

        // Gate 3: Android 15/16 Redacted Content Check
        val primaryBody = bigText?.takeIf { it.isNotBlank() } ?: text
        if (primaryBody.isNullOrBlank()) {
            return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_REDACTED,
                reason = "Notification text is empty or null."
            )
        }

        val combinedText = buildString {
            if (!title.isNullOrBlank()) {
                append(title.trim())
                append(" • ")
            }
            append(primaryBody.trim())
        }

        val lowerCombined = combinedText.lowercase()
        if (REDACTED_PATTERNS.any { lowerCombined.contains(it) }) {
            return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_REDACTED,
                reason = "Android 15/16 redacted notification content detected."
            )
        }

        // Gate 4: Strict OTP / CVV / PIN Security Filter
        val otpMatch = OTP_AUTH_REGEX.find(combinedText)
        if (otpMatch != null) {
            return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_OTP_OR_AUTH,
                reason = "Blocked sensitive authentication keyword '${otpMatch.value}'."
            )
        }

        // Gate 5: Promotional / Offer / Collect Request / Failed Filter
        val promoMatch = PROMO_OR_FAILED_REGEX.find(combinedText)
        if (promoMatch != null) {
            return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_PROMO_OR_FAILED,
                reason = "Ignored non-expense keyword '${promoMatch.value}'."
            )
        }

        // Gate 6: Extract Currency Amount in Paise
        val amountPaise = extractAmountPaise(combinedText)
            ?: return ParseEvaluationResult.Dropped(
                outcome = PipelineOutcome.DROPPED_NO_AMOUNT_FOUND,
                reason = "No valid INR currency amount found in notification."
            )

        // Gate 7: Determine Transaction Type (Debit, Credit, Excluded)
        val transactionType = detectTransactionType(combinedText)

        // Gate 8: Extract Account / Card Last 4 Digits
        val accountLast4 = extractAccountLast4(combinedText)

        // Gate 9: Detect Payment Mode
        val paymentMode = detectPaymentMode(combinedText, appInfo.sourceKind)

        // Gate 10: Extract & Clean Merchant / Payee Name
        val merchantName = extractMerchantName(
            title = title,
            body = primaryBody,
            combined = combinedText,
            sourceKind = appInfo.sourceKind,
            type = transactionType
        )
        val normalizedKey = normalizeMerchantKey(merchantName)

        val effectiveSourceLabel = if (appInfo.sourceKind == SourceKind.SMS_APP) {
            PackageAllowlist.resolveSmsBankLabel(title)
        } else {
            appInfo.displayName
        }

        return ParseEvaluationResult.Success(
            ParsedNotificationData(
                amountPaise = amountPaise,
                type = transactionType,
                merchantName = merchantName,
                normalizedMerchantKey = normalizedKey,
                paymentMode = paymentMode,
                accountLast4 = accountLast4,
                sourcePackage = packageName,
                sourceLabel = effectiveSourceLabel,
                sourceKind = appInfo.sourceKind,
                timestamp = postTime,
                rawSummary = combinedText.replace("\n", " ").take(240)
            )
        )
    }

    fun extractAmountPaise(text: String): Long? {
        val match = AMOUNT_REGEX.find(text) ?: FALLBACK_AMOUNT_REGEX.find(text) ?: return null
        val rawNumber = match.groupValues[1].replace(",", "").trim()
        val valueDouble = rawNumber.toDoubleOrNull() ?: return null
        if (valueDouble <= 0.0) return null
        return (valueDouble * 100.0).roundToLong()
    }

    fun extractAccountLast4(text: String): String? {
        return ACCOUNT_LAST4_REGEX.find(text)?.groupValues?.getOrNull(1)
    }

    fun detectTransactionType(text: String): TransactionType {
        if (EXCLUDED_TRANSFER_REGEX.containsMatchIn(text)) {
            return TransactionType.EXCLUDED
        }
        val hasDebit = DEBIT_KEYWORDS_REGEX.containsMatchIn(text)
        val hasCredit = CREDIT_KEYWORDS_REGEX.containsMatchIn(text)

        return when {
            // Note: Bank SMS often says "Rs 500 debited from A/c XX1234 and credited to VPA swiggy@ybl"
            // If "debited from" or "paid" or "spent" appears, it's a DEBIT from the user's account!
            text.contains("debited from", ignoreCase = true) ||
                text.contains("spent on", ignoreCase = true) ||
                text.contains("paid to", ignoreCase = true) ||
                text.contains("sent to", ignoreCase = true) -> TransactionType.DEBIT
            hasDebit && !hasCredit -> TransactionType.DEBIT
            hasCredit && !hasDebit -> TransactionType.CREDIT
            hasDebit -> TransactionType.DEBIT
            else -> TransactionType.DEBIT
        }
    }

    fun detectPaymentMode(text: String, sourceKind: SourceKind): PaymentMode {
        val lower = text.lowercase()
        return when {
            lower.contains("credit card") || lower.contains("cc ") ||
                (lower.contains("card") && !lower.contains("debit card") && sourceKind != SourceKind.UPI_APP) -> PaymentMode.CREDIT_CARD
            lower.contains("debit card") || lower.contains("pos ") || lower.contains("atm") -> PaymentMode.DEBIT_CARD
            lower.contains("upi") || lower.contains("vpa") || sourceKind == SourceKind.UPI_APP -> PaymentMode.UPI
            lower.contains("neft") || lower.contains("imps") || lower.contains("rtgs") -> PaymentMode.BANK_TRANSFER
            else -> if (sourceKind == SourceKind.UPI_APP) PaymentMode.UPI else PaymentMode.BANK_TRANSFER
        }
    }

    fun extractMerchantName(
        title: String?,
        body: String,
        combined: String,
        sourceKind: SourceKind,
        type: TransactionType
    ): String {
        if (type == TransactionType.EXCLUDED) {
            return if (combined.contains("credit card", ignoreCase = true)) {
                "Credit Card Bill Payment"
            } else {
                "Self Transfer"
            }
        }

        // First check if UPI notification title directly names the payee: e.g. "Paid to Swiggy" or "Swiggy • ₹450 paid"
        if (sourceKind == SourceKind.UPI_APP && !title.isNullOrBlank()) {
            val cleanTitle = title.trim()
            val paidToTitleMatch = Regex("""^(?:Paid\s+to|Sent\s+to|Money\s+sent\s+to)\s+(.+)$""", RegexOption.IGNORE_CASE)
                .find(cleanTitle)
            if (paidToTitleMatch != null) {
                val candidate = cleanRawMerchant(paidToTitleMatch.groupValues[1])
                if (isValidMerchantCandidate(candidate)) {
                    return candidate
                }
            }
        }

        for (pattern in MERCHANT_PATTERNS) {
            val match = pattern.find(body) ?: pattern.find(combined)
            if (match != null) {
                val rawCandidate = match.groupValues[1]
                val cleaned = cleanRawMerchant(rawCandidate)
                if (isValidMerchantCandidate(cleaned)) {
                    return cleaned
                }
            }
        }

        // Fallback to title if it's a UPI app and not a generic app name
        if (sourceKind == SourceKind.UPI_APP && !title.isNullOrBlank()) {
            val cleanedTitle = cleanRawMerchant(title)
            if (isValidMerchantCandidate(cleanedTitle)) {
                return cleanedTitle
            }
        }

        return "General Merchant"
    }

    fun cleanRawMerchant(raw: String): String {
        var working = raw.trim()

        // If it's a UPI VPA like "swiggy.instamart@hdfcbank", take the handle before '@'
        if (working.contains("@")) {
            working = working.substringBefore("@").replace(".", " ").replace("_", " ").replace("-", " ")
        }

        // Strip common trailing corporate suffixes & bank noise
        working = working
            .replace(Regex("""\b(pvt\.?\s*ltd\.?|private\s+limited|limited|india|payments?|services?|online|vpa)\b""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(on|via|from|ref|upi|txn|id|a/c).*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[^A-Za-z0-9\s&'\-]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        if (working.isBlank()) return ""

        // Title-case words while preserving short uppercase acronyms (like PVR, KFC, HPCL)
        return working.split(" ").joinToString(" ") { word ->
            if (word.length <= 4 && word.all { it.isUpperCase() }) {
                word
            } else {
                word.lowercase().replaceFirstChar { it.titlecase() }
            }
        }
    }

    private val INVALID_MERCHANT_STOPWORDS = setOf(
        "google pay", "gpay", "phonepe", "paytm", "cred", "bhim", "amazon pay",
        "super money", "navi", "tata neu", "hdfc bank", "icici bank", "sbi", "axis bank",
        "payment successful", "transaction alert", "money sent", "payment received",
        "debited", "credited", "your account", "account", "upi"
    )

    private fun isValidMerchantCandidate(candidate: String): Boolean {
        if (candidate.length < 2) return false
        val lower = candidate.lowercase()
        if (INVALID_MERCHANT_STOPWORDS.contains(lower)) return false
        if (candidate.all { it.isDigit() }) return false
        return true
    }

    fun normalizeMerchantKey(merchantName: String): String {
        return merchantName
            .lowercase()
            .replace(Regex("""[^a-z0-9]"""), "")
            .takeIf { it.isNotBlank() }
            ?: "unknown"
    }

    fun isGenericOrVpaMerchantName(merchantName: String): Boolean {
        val lower = merchantName.lowercase()
        return lower == "general merchant" ||
            lower.startsWith("vpa ") ||
            lower.contains("upi") ||
            merchantName.length <= 3
    }

    /**
     * Auto-categorizes a transaction based on keyword rules.
     */
    fun autoCategorizeByKeywords(
        merchantName: String,
        rawText: String,
        type: TransactionType
    ): ExpenseCategory {
        if (type == TransactionType.EXCLUDED) {
            return ExpenseCategory.TRANSFERS
        }
        val searchSpace = "${merchantName.lowercase()} ${rawText.lowercase()}"
        for (category in ExpenseCategory.entries) {
            if (category == ExpenseCategory.OTHER) continue
            if (category.defaultKeywords.any { keyword -> searchSpace.contains(keyword.lowercase()) }) {
                return category
            }
        }
        return ExpenseCategory.OTHER
    }
}
