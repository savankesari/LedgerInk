package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.TransactionType

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["amountPaise", "timestamp"]),
        Index(value = ["normalizedMerchantKey"]),
        Index(value = ["category"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val amountPaise: Long,
    val type: TransactionType,
    val merchantName: String,
    val normalizedMerchantKey: String,
    val category: ExpenseCategory,
    val paymentMode: PaymentMode,
    val sourceAppPackage: String,
    val sourceAppLabel: String,
    val mergedSourceLabel: String? = null,
    val accountLast4: String? = null,
    val timestamp: Long,
    val rawNotificationSummary: String,
    val isMergedDuplicate: Boolean = false,
    val mergedCount: Int = 1,
    val isManualEntry: Boolean = false,
    val notes: String = ""
)

@Entity(tableName = "merchant_memory")
data class MerchantCategoryRuleEntity(
    @PrimaryKey
    val normalizedMerchantKey: String,
    val merchantDisplayName: String,
    val category: ExpenseCategory,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_budgets")
data class CategoryBudgetEntity(
    @PrimaryKey
    val categoryKey: String, // "OVERALL" or ExpenseCategory.name
    val monthlyLimitPaise: Long,
    val alertThresholdPercent: Int = 80,
    val updatedAt: Long = System.currentTimeMillis()
)

class RoomTypeConverters {
    @TypeConverter
    fun fromTransactionType(type: TransactionType): String = type.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType =
        runCatching { TransactionType.valueOf(value) }.getOrDefault(TransactionType.DEBIT)

    @TypeConverter
    fun fromPaymentMode(mode: PaymentMode): String = mode.name

    @TypeConverter
    fun toPaymentMode(value: String): PaymentMode =
        runCatching { PaymentMode.valueOf(value) }.getOrDefault(PaymentMode.UPI)

    @TypeConverter
    fun fromExpenseCategory(category: ExpenseCategory): String = category.name

    @TypeConverter
    fun toExpenseCategory(value: String): ExpenseCategory =
        runCatching { ExpenseCategory.valueOf(value) }.getOrDefault(ExpenseCategory.OTHER)
}
