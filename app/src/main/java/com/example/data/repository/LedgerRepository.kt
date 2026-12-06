package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.CategoryBudgetEntity
import com.example.data.local.LedgerDao
import com.example.data.local.MerchantCategoryRuleEntity
import com.example.data.local.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.TransactionType
import com.example.domain.parser.NotificationParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LedgerRepository @Inject constructor(
    private val context: Context,
    private val ledgerDao: LedgerDao,
    private val preferencesRepository: UserPreferencesRepository
) {
    val allTransactions: Flow<List<TransactionEntity>> = ledgerDao.observeAllTransactions()
    val merchantRules: Flow<List<MerchantCategoryRuleEntity>> = ledgerDao.observeMerchantRules()
    val budgets: Flow<List<CategoryBudgetEntity>> = ledgerDao.observeBudgets()

    suspend fun addManualTransaction(
        amountPaise: Long,
        type: TransactionType,
        merchantName: String,
        category: ExpenseCategory,
        paymentMode: PaymentMode,
        accountLast4: String?,
        notes: String,
        timestamp: Long = System.currentTimeMillis()
    ): Long {
        val cleanMerchant = merchantName.trim().ifBlank { "Manual Entry" }
        val normalizedKey = NotificationParser.normalizeMerchantKey(cleanMerchant)
        val entity = TransactionEntity(
            amountPaise = amountPaise,
            type = type,
            merchantName = cleanMerchant,
            normalizedMerchantKey = normalizedKey,
            category = category,
            paymentMode = paymentMode,
            sourceAppPackage = "manual.entry",
            sourceAppLabel = "Manual Ledger",
            mergedSourceLabel = null,
            accountLast4 = accountLast4?.takeIf { it.isNotBlank() },
            timestamp = timestamp,
            rawNotificationSummary = notes.ifBlank { "Manually logged transaction" },
            isMergedDuplicate = false,
            mergedCount = 1,
            isManualEntry = true,
            notes = notes
        )
        return ledgerDao.insertTransaction(entity)
    }

    suspend fun updateTransaction(transaction: TransactionEntity) {
        ledgerDao.updateTransaction(transaction)
    }

    suspend fun deleteTransaction(id: Long) {
        ledgerDao.deleteTransactionById(id)
    }

    /**
     * Updates a single transaction's category AND optionally saves a Merchant Memory rule
     * that retroactively updates all past transactions from the same merchant.
     */
    suspend fun recategorizeTransaction(
        transaction: TransactionEntity,
        newCategory: ExpenseCategory,
        applyToAllFromMerchant: Boolean
    ): Int {
        val updated = transaction.copy(category = newCategory)
        ledgerDao.updateTransaction(updated)

        if (!applyToAllFromMerchant) return 1

        val rule = MerchantCategoryRuleEntity(
            normalizedMerchantKey = transaction.normalizedMerchantKey,
            merchantDisplayName = transaction.merchantName,
            category = newCategory,
            updatedAt = System.currentTimeMillis()
        )
        ledgerDao.upsertMerchantRule(rule)
        return ledgerDao.updateTransactionsCategoryForMerchant(
            normalizedMerchantKey = transaction.normalizedMerchantKey,
            category = newCategory
        )
    }

    suspend fun applyMerchantMemoryRule(
        merchantDisplayName: String,
        normalizedKey: String,
        category: ExpenseCategory
    ): Int {
        val rule = MerchantCategoryRuleEntity(
            normalizedMerchantKey = normalizedKey,
            merchantDisplayName = merchantDisplayName,
            category = category,
            updatedAt = System.currentTimeMillis()
        )
        ledgerDao.upsertMerchantRule(rule)
        return ledgerDao.updateTransactionsCategoryForMerchant(
            normalizedMerchantKey = normalizedKey,
            category = category
        )
    }

    suspend fun deleteMerchantRule(normalizedKey: String) {
        ledgerDao.deleteMerchantRule(normalizedKey)
    }

    suspend fun saveBudget(categoryKey: String, monthlyLimitPaise: Long, alertThresholdPercent: Int = 80) {
        ledgerDao.upsertBudget(
            CategoryBudgetEntity(
                categoryKey = categoryKey,
                monthlyLimitPaise = monthlyLimitPaise,
                alertThresholdPercent = alertThresholdPercent,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeBudget(categoryKey: String) {
        ledgerDao.deleteBudget(categoryKey)
    }

    suspend fun clearAllLedgerData() {
        ledgerDao.deleteAllTransactions()
    }

    /**
     * Keeps initial state at zero by default (no pre-seeded sample transactions on startup).
     * Users can still optionally load sample data from Settings if desired.
     */
    suspend fun ensureInitialSeedIfNeeded() {
        // Default values start at 0; no sample transactions are auto-seeded on launch.
    }

    suspend fun seedSampleLedgerData() {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()

        fun daysAgoAtHour(daysAgo: Int, hourOfDay: Int, minute: Int = 25): Long {
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
            cal.set(Calendar.HOUR_OF_DAY, hourOfDay)
            cal.set(Calendar.MINUTE, minute)
            cal.set(Calendar.SECOND, 0)
            return cal.timeInMillis
        }

        val sampleTransactions = listOf(
            // Today & Recent (Current Month)
            TransactionEntity(
                amountPaise = 48500L, // ₹485.00
                type = TransactionType.DEBIT,
                merchantName = "Swiggy",
                normalizedMerchantKey = "swiggy",
                category = ExpenseCategory.FOOD_AND_DINING,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.google.android.apps.nbu.paisa.user",
                sourceAppLabel = "Google Pay",
                mergedSourceLabel = "HDFC SMS",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(0, 13, 15),
                rawNotificationSummary = "Paid ₹485.00 to Swiggy via Google Pay || [Merged +90s] AD-HDFCBK: Rs.485.00 debited from A/c XX4821 to VPA swiggy@ybl",
                isMergedDuplicate = true,
                mergedCount = 2
            ),
            TransactionEntity(
                amountPaise = 64000L, // ₹640.00
                type = TransactionType.DEBIT,
                merchantName = "Blinkit",
                normalizedMerchantKey = "blinkit",
                category = ExpenseCategory.GROCERIES,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.phonepe.app",
                sourceAppLabel = "PhonePe",
                mergedSourceLabel = "ICICI iMobile",
                accountLast4 = "9014",
                timestamp = daysAgoAtHour(1, 19, 40),
                rawNotificationSummary = "Paid ₹640 to Blinkit on PhonePe || [Merged +90s] ICICI Bank Acct XX9014 debited for Rs 640.00",
                isMergedDuplicate = true,
                mergedCount = 2
            ),
            TransactionEntity(
                amountPaise = 32000L, // ₹320.00
                type = TransactionType.DEBIT,
                merchantName = "Uber",
                normalizedMerchantKey = "uber",
                category = ExpenseCategory.TRANSPORT_AND_FUEL,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.google.android.apps.nbu.paisa.user",
                sourceAppLabel = "Google Pay",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(1, 9, 10),
                rawNotificationSummary = "Paid ₹320.00 to Uber Rides via UPI"
            ),
            TransactionEntity(
                amountPaise = 249900L, // ₹2,499.00
                type = TransactionType.DEBIT,
                merchantName = "Amazon",
                normalizedMerchantKey = "amazon",
                category = ExpenseCategory.SHOPPING,
                paymentMode = PaymentMode.CREDIT_CARD,
                sourceAppPackage = "com.google.android.apps.messaging",
                sourceAppLabel = "HDFC SMS",
                accountLast4 = "7732",
                timestamp = daysAgoAtHour(2, 21, 5),
                rawNotificationSummary = "AD-HDFCBK: Alert! Spent Rs.2,499.00 on HDFC Bank Credit Card ending 7732 at AMAZON INDIA"
            ),
            TransactionEntity(
                amountPaise = 64900L, // ₹649.00
                type = TransactionType.DEBIT,
                merchantName = "Netflix",
                normalizedMerchantKey = "netflix",
                category = ExpenseCategory.SUBSCRIPTIONS,
                paymentMode = PaymentMode.CREDIT_CARD,
                sourceAppPackage = "com.snapwork.hdfc",
                sourceAppLabel = "HDFC Bank",
                accountLast4 = "7732",
                timestamp = daysAgoAtHour(3, 11, 20),
                rawNotificationSummary = "Auto-debit of INR 649.00 towards Netflix on HDFC Credit Card XX7732"
            ),
            TransactionEntity(
                amountPaise = 185000L, // ₹1,850.00
                type = TransactionType.DEBIT,
                merchantName = "HPCL Fuel Station",
                normalizedMerchantKey = "hpclfuelstation",
                category = ExpenseCategory.TRANSPORT_AND_FUEL,
                paymentMode = PaymentMode.CREDIT_CARD,
                sourceAppPackage = "com.csam.icici.bank.imobile",
                sourceAppLabel = "ICICI iMobile",
                accountLast4 = "3319",
                timestamp = daysAgoAtHour(4, 17, 50),
                rawNotificationSummary = "INR 1,850.00 spent on ICICI Bank Credit Card XX3319 at HPCL FUEL STATION"
            ),
            TransactionEntity(
                amountPaise = 142000L, // ₹1,420.00
                type = TransactionType.DEBIT,
                merchantName = "Bescom Electricity",
                normalizedMerchantKey = "bescomelectricity",
                category = ExpenseCategory.BILLS_AND_UTILITIES,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "net.one97.paytm",
                sourceAppLabel = "Paytm",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(5, 10, 30),
                rawNotificationSummary = "Paid Rs. 1,420 to BESCOM Electricity Bill via Paytm UPI"
            ),
            TransactionEntity(
                amountPaise = 89000L, // ₹890.00
                type = TransactionType.DEBIT,
                merchantName = "Apollo Pharmacy",
                normalizedMerchantKey = "apollopharmacy",
                category = ExpenseCategory.HEALTH,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.phonepe.app",
                sourceAppLabel = "PhonePe",
                accountLast4 = "9014",
                timestamp = daysAgoAtHour(6, 15, 15),
                rawNotificationSummary = "Paid ₹890 to Apollo Pharmacy via PhonePe"
            ),
            TransactionEntity(
                amountPaise = 78000L, // ₹780.00
                type = TransactionType.DEBIT,
                merchantName = "PVR Inox Cinemas",
                normalizedMerchantKey = "pvrinoxcinemas",
                category = ExpenseCategory.ENTERTAINMENT,
                paymentMode = PaymentMode.CREDIT_CARD,
                sourceAppPackage = "com.google.android.apps.messaging",
                sourceAppLabel = "HDFC SMS",
                accountLast4 = "7732",
                timestamp = daysAgoAtHour(7, 20, 45),
                rawNotificationSummary = "AD-HDFCBK: Spent Rs.780.00 on Card ending 7732 at PVR INOX CINEMAS"
            ),
            TransactionEntity(
                amountPaise = 36000L, // ₹360.00
                type = TransactionType.DEBIT,
                merchantName = "Blue Tokai Coffee",
                normalizedMerchantKey = "bluetokaicoffee",
                category = ExpenseCategory.FOOD_AND_DINING,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "money.super.payments",
                sourceAppLabel = "Super.money",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(8, 8, 50),
                rawNotificationSummary = "Paid ₹360.00 to Blue Tokai Coffee via Super.money UPI"
            ),
            TransactionEntity(
                amountPaise = 115000L, // ₹1,150.00
                type = TransactionType.DEBIT,
                merchantName = "BigBasket",
                normalizedMerchantKey = "bigbasket",
                category = ExpenseCategory.GROCERIES,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.tatadigital.tcp",
                sourceAppLabel = "Tata Neu",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(10, 18, 10),
                rawNotificationSummary = "Paid ₹1,150.00 to BigBasket on Tata Neu"
            ),
            // Excluded Credit Card Bill Payment sample (not counted as double expense)
            TransactionEntity(
                amountPaise = 1450000L, // ₹14,500.00
                type = TransactionType.EXCLUDED,
                merchantName = "Credit Card Bill Payment",
                normalizedMerchantKey = "creditcardbillpayment",
                category = ExpenseCategory.TRANSFERS,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.dreamplug.androidapp",
                sourceAppLabel = "CRED",
                accountLast4 = "7732",
                timestamp = daysAgoAtHour(9, 12, 0),
                rawNotificationSummary = "CRED: Payment of ₹14,500 towards your HDFC Credit Card bill XX7732 was successful"
            ),
            // Credit / Refund sample
            TransactionEntity(
                amountPaise = 45000L, // ₹450.00
                type = TransactionType.CREDIT,
                merchantName = "Myntra Refund",
                normalizedMerchantKey = "myntrarefund",
                category = ExpenseCategory.SHOPPING,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.snapwork.hdfc",
                sourceAppLabel = "HDFC Bank",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(5, 14, 20),
                rawNotificationSummary = "Refund of Rs. 450.00 from Myntra credited to A/c XX4821"
            ),
            // Previous Month transactions for Month-vs-Last-Month comparison line chart
            TransactionEntity(
                amountPaise = 195000L, // ₹1,950.00
                type = TransactionType.DEBIT,
                merchantName = "Zomato",
                normalizedMerchantKey = "zomato",
                category = ExpenseCategory.FOOD_AND_DINING,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.google.android.apps.nbu.paisa.user",
                sourceAppLabel = "Google Pay",
                accountLast4 = "4821",
                timestamp = daysAgoAtHour(32, 20, 15),
                rawNotificationSummary = "Paid ₹1,950 to Zomato via Google Pay"
            ),
            TransactionEntity(
                amountPaise = 340000L, // ₹3,400.00
                type = TransactionType.DEBIT,
                merchantName = "DMart Supermarket",
                normalizedMerchantKey = "dmartsupermarket",
                category = ExpenseCategory.GROCERIES,
                paymentMode = PaymentMode.DEBIT_CARD,
                sourceAppPackage = "com.sbi.lotusintouch",
                sourceAppLabel = "SBI YONO",
                accountLast4 = "1182",
                timestamp = daysAgoAtHour(35, 17, 30),
                rawNotificationSummary = "Rs. 3,400.00 spent on SBI Debit Card ending 1182 at DMart Supermarket"
            ),
            TransactionEntity(
                amountPaise = 420000L, // ₹4,200.00
                type = TransactionType.DEBIT,
                merchantName = "Myntra",
                normalizedMerchantKey = "myntra",
                category = ExpenseCategory.SHOPPING,
                paymentMode = PaymentMode.CREDIT_CARD,
                sourceAppPackage = "com.google.android.apps.messaging",
                sourceAppLabel = "HDFC SMS",
                accountLast4 = "7732",
                timestamp = daysAgoAtHour(38, 16, 10),
                rawNotificationSummary = "AD-HDFCBK: Spent Rs.4,200.00 on Credit Card XX7732 at MYNTRA"
            ),
            TransactionEntity(
                amountPaise = 210000L, // ₹2,100.00
                type = TransactionType.DEBIT,
                merchantName = "Indian Oil Fuel",
                normalizedMerchantKey = "indianoilfuel",
                category = ExpenseCategory.TRANSPORT_AND_FUEL,
                paymentMode = PaymentMode.UPI,
                sourceAppPackage = "com.phonepe.app",
                sourceAppLabel = "PhonePe",
                accountLast4 = "9014",
                timestamp = daysAgoAtHour(41, 9, 45),
                rawNotificationSummary = "Paid ₹2,100 to Indian Oil via PhonePe"
            )
        )

        ledgerDao.insertTransactions(sampleTransactions)

        // Seed sensible default budgets
        val defaultBudgets = listOf(
            CategoryBudgetEntity(categoryKey = "OVERALL", monthlyLimitPaise = 2500000L), // ₹25,000
            CategoryBudgetEntity(categoryKey = ExpenseCategory.FOOD_AND_DINING.name, monthlyLimitPaise = 500000L), // ₹5,000
            CategoryBudgetEntity(categoryKey = ExpenseCategory.GROCERIES.name, monthlyLimitPaise = 600000L), // ₹6,000
            CategoryBudgetEntity(categoryKey = ExpenseCategory.SHOPPING.name, monthlyLimitPaise = 600000L), // ₹6,000
            CategoryBudgetEntity(categoryKey = ExpenseCategory.TRANSPORT_AND_FUEL.name, monthlyLimitPaise = 400000L), // ₹4,000
            CategoryBudgetEntity(categoryKey = ExpenseCategory.BILLS_AND_UTILITIES.name, monthlyLimitPaise = 350000L) // ₹3,500
        )
        ledgerDao.upsertBudgets(defaultBudgets)
    }

    /**
     * Generates a local CSV or JSON file in cacheDir/exports and opens Android's native Share Sheet.
     * Requires ZERO storage or network permissions.
     */
    suspend fun exportAndShareLedger(asJson: Boolean): Result<Intent> = withContext(Dispatchers.IO) {
        runCatching {
            val transactions = ledgerDao.getAllTransactionsSnapshot()
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val dateStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val isoFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

            val exportFile = if (asJson) {
                val file = File(exportDir, "ledgerink_backup_$dateStamp.json")
                val root = JSONObject()
                root.put("app", "LedgerInk")
                root.put("exportedAt", isoFormat.format(Date()))
                root.put("transactionCount", transactions.size)

                val array = JSONArray()
                for (tx in transactions) {
                    val obj = JSONObject().apply {
                        put("id", tx.id)
                        put("timestamp", tx.timestamp)
                        put("dateFormatted", isoFormat.format(Date(tx.timestamp)))
                        put("amountInr", tx.amountPaise / 100.0)
                        put("amountPaise", tx.amountPaise)
                        put("type", tx.type.name)
                        put("merchantName", tx.merchantName)
                        put("category", tx.category.displayName)
                        put("paymentMode", tx.paymentMode.displayName)
                        put("sourceAppLabel", tx.sourceAppLabel)
                        put("mergedSourceLabel", tx.mergedSourceLabel ?: "")
                        put("accountLast4", tx.accountLast4 ?: "")
                        put("isMergedDuplicate", tx.isMergedDuplicate)
                        put("notes", tx.notes)
                    }
                    array.put(obj)
                }
                root.put("transactions", array)
                file.writeText(root.toString(2))
                file
            } else {
                val file = File(exportDir, "ledgerink_export_$dateStamp.csv")
                val sb = StringBuilder()
                sb.appendLine("ID,Date,Merchant,Category,Type,Amount_INR,Payment_Mode,Source_App,Merged_Source,Account_Last4,Is_Merged_90s,Notes")
                for (tx in transactions) {
                    val dateStr = isoFormat.format(Date(tx.timestamp))
                    val amountInr = String.format(Locale.US, "%.2f", tx.amountPaise / 100.0)
                    val safeMerchant = "\"${tx.merchantName.replace("\"", "\"\"")}\""
                    val safeNotes = "\"${tx.notes.replace("\"", "\"\"")}\""
                    sb.appendLine(
                        "${tx.id},$dateStr,$safeMerchant,${tx.category.displayName},${tx.type.name},$amountInr,${tx.paymentMode.displayName},${tx.sourceAppLabel},${tx.mergedSourceLabel.orEmpty()},${tx.accountLast4.orEmpty()},${tx.isMergedDuplicate},$safeNotes"
                    )
                }
                file.writeText(sb.toString())
                file
            }

            val authority = "${context.packageName}.fileprovider"
            val contentUri: Uri = FileProvider.getUriForFile(context, authority, exportFile)
            val mimeType = if (asJson) "application/json" else "text/csv"

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(
                    Intent.EXTRA_SUBJECT,
                    if (asJson) "LedgerInk JSON Backup ($dateStamp)" else "LedgerInk Expense CSV ($dateStamp)"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(shareIntent, "Export LedgerInk Data").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
