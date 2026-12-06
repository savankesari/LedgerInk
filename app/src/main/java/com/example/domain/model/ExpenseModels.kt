package com.example.domain.model

enum class TransactionType(val displayName: String) {
    DEBIT("Expense"),
    CREDIT("Income / Refund"),
    EXCLUDED("Self-Transfer / CC Bill")
}

enum class PaymentMode(val displayName: String, val shortLabel: String) {
    UPI("UPI", "UPI"),
    CREDIT_CARD("Credit Card", "Card • Credit"),
    DEBIT_CARD("Debit Card", "Card • Debit"),
    BANK_TRANSFER("Bank Transfer", "NEFT/IMPS"),
    CASH("Cash / Manual", "Cash")
}

enum class ExpenseCategory(
    val displayName: String,
    val colorHex: Long,
    val defaultKeywords: List<String>
) {
    FOOD_AND_DINING(
        displayName = "Food & Dining",
        colorHex = 0xFF3A2E2B,
        defaultKeywords = listOf(
            "swiggy", "zomato", "starbucks", "mcdonald", "domino", "kfc", "burger king",
            "cafe", "restaurant", "bistro", "bakery", "chai", "coffee", "haldiram", "barbeque",
            "eatfit", "eatsure", "box8", "pizza", "biryani", "diner", "sweet"
        )
    ),
    GROCERIES(
        displayName = "Groceries",
        colorHex = 0xFF8A6D5A,
        defaultKeywords = listOf(
            "blinkit", "zepto", "bigbasket", "instamart", "dmart", "reliance fresh",
            "more supermarket", "nature basket", "kirana", "supermarket", "grocery",
            "dairy", "milk", "country delight", "fresh", "veggie", "fruits", "licious"
        )
    ),
    TRANSPORT_AND_FUEL(
        displayName = "Transport & Fuel",
        colorHex = 0xFF6E5648,
        defaultKeywords = listOf(
            "uber", "ola", "rapido", "namma yatri", "irctc", "indigo", "air india",
            "vistara", "redbus", "metro", "fastag", "hpcl", "bpcl", "indian oil",
            "iocl", "shell", "petrol", "fuel", "filling station", "parking", "toll"
        )
    ),
    SHOPPING(
        displayName = "Shopping",
        colorHex = 0xFFA2856E,
        defaultKeywords = listOf(
            "amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "tatacliq",
            "croma", "reliance digital", "decathlon", "zara", "h&m", "uniqlo", "ikea",
            "westside", "pantaloons", "lifestyle", "Titan", "lenskart"
        )
    ),
    BILLS_AND_UTILITIES(
        displayName = "Bills & Utilities",
        colorHex = 0xFFBDA890,
        defaultKeywords = listOf(
            "airtel", "jio", "vi ", "vodafone", "bsnl", "act fibernet", "bescom",
            "tata power", "adani electricity", "mahadiscom", "electricity", "water bill",
            "piped gas", "indane", "bharatgas", "hp gas", "broadband", "recharge", "bbps"
        )
    ),
    SUBSCRIPTIONS(
        displayName = "Subscriptions",
        colorHex = 0xFF56443F,
        defaultKeywords = listOf(
            "netflix", "spotify", "youtube", "google play", "apple.com", "prime video",
            "hotstar", "jiocinema", "sonyliv", "chatgpt", "openai", "claude", "icloud",
            "microsoft", "adobe", "notion", "autopay"
        )
    ),
    RENT_AND_EMI(
        displayName = "Rent & EMI",
        colorHex = 0xFF4A3B36,
        defaultKeywords = listOf(
            "nobroker", "rent", "landlord", "housing", "society maintenance", "mygate",
            "adda", "bajaj finance", "emi", "loan", "home loan", "auto loan", "equated"
        )
    ),
    HEALTH(
        displayName = "Health",
        colorHex = 0xFF7B6354,
        defaultKeywords = listOf(
            "apollo", "pharmeasy", "tata 1mg", "1mg", "netmeds", "medplus", "pharmacy",
            "chemist", "hospital", "clinic", "diagnostics", "practo", "cult.fit", "curefit",
            "gym", "dental", "doctor", "medical"
        )
    ),
    ENTERTAINMENT(
        displayName = "Entertainment",
        colorHex = 0xFF9C826E,
        defaultKeywords = listOf(
            "bookmyshow", "pvr", "inox", "cinepolis", "district", "paytm insider",
            "steam", "playstation", "xbox", "bowling", "arcade", "concert", "theatre"
        )
    ),
    TRANSFERS(
        displayName = "Transfers",
        colorHex = 0xFFAF9B84,
        defaultKeywords = listOf(
            "self transfer", "credit card bill", "cc bill", "cred club", "cheq",
            "neft", "imps", "rtgs", "fund transfer"
        )
    ),
    OTHER(
        displayName = "Other",
        colorHex = 0xFF8C7A6B,
        defaultKeywords = emptyList()
    )
}

data class RawNotificationEvent(
    val packageName: String,
    val postTime: Long,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val isSimulated: Boolean = false
)

enum class PipelineOutcome(val label: String, val isSuccess: Boolean) {
    SAVED_NEW("Captured & Logged", true),
    MERGED_90S_DUPLICATE("Merged (90s Deduplication)", true),
    DROPPED_NOT_ALLOWLISTED("Dropped: Package Not Allowlisted", false),
    DROPPED_SMS_BANNER_DISABLED("Dropped: Bank SMS Banner Mode Off", false),
    DROPPED_SMS_PHONE_NUMBER("Dropped: 10-Digit Phone Number SMS", false),
    DROPPED_REDACTED("Dropped: Android 15/16 Redacted Content", false),
    DROPPED_OTP_OR_AUTH("Dropped: OTP / Security Code Ignored", false),
    DROPPED_PROMO_OR_FAILED("Dropped: Offer / Failed / Collect Request", false),
    DROPPED_NO_AMOUNT_FOUND("Dropped: No Valid Currency Amount", false)
}

data class PipelineInspectionEvent(
    val id: Long,
    val timestamp: Long,
    val packageName: String,
    val sourceLabel: String,
    val titlePreview: String,
    val bodyPreview: String,
    val outcome: PipelineOutcome,
    val detailMessage: String,
    val parsedAmountPaise: Long? = null,
    val parsedMerchant: String? = null,
    val parsedAccountLast4: String? = null,
    val isSimulated: Boolean = false
)

enum class ThemeMode(val displayName: String) {
    SYSTEM("System Default"),
    LIGHT("Parchment Light"),
    DARK("Obsidian Dark")
}
