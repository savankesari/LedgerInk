package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAllTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllTransactionsSnapshot(): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun getTransactionCount(): Int

    /**
     * 90-Second Deduplication Engine Lookup:
     * Finds any recent transaction with the exact same amount in paise and transaction type
     * within [minTimestamp, maxTimestamp].
     */
    @Query(
        """
        SELECT * FROM transactions
        WHERE amountPaise = :amountPaise
          AND type = :type
          AND timestamp BETWEEN :minTimestamp AND :maxTimestamp
        ORDER BY timestamp DESC
        """
    )
    suspend fun findDeduplicationCandidates(
        amountPaise: Long,
        type: TransactionType,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(transactions: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteTransactionById(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAllTransactions()

    /**
     * Retroactively applies a category to all historical transactions from a merchant.
     */
    @Query(
        """
        UPDATE transactions
        SET category = :category
        WHERE normalizedMerchantKey = :normalizedMerchantKey
        """
    )
    suspend fun updateTransactionsCategoryForMerchant(
        normalizedMerchantKey: String,
        category: ExpenseCategory
    ): Int

    // Merchant Memory Rules
    @Query("SELECT * FROM merchant_memory ORDER BY updatedAt DESC")
    fun observeMerchantRules(): Flow<List<MerchantCategoryRuleEntity>>

    @Query("SELECT * FROM merchant_memory WHERE normalizedMerchantKey = :key LIMIT 1")
    suspend fun getMerchantRule(key: String): MerchantCategoryRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMerchantRule(rule: MerchantCategoryRuleEntity)

    @Query("DELETE FROM merchant_memory WHERE normalizedMerchantKey = :key")
    suspend fun deleteMerchantRule(key: String)

    // Category Budgets
    @Query("SELECT * FROM category_budgets")
    fun observeBudgets(): Flow<List<CategoryBudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudget(budget: CategoryBudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBudgets(budgets: List<CategoryBudgetEntity>)

    @Query("DELETE FROM category_budgets WHERE categoryKey = :categoryKey")
    suspend fun deleteBudget(categoryKey: String)
}

@Database(
    entities = [
        TransactionEntity::class,
        MerchantCategoryRuleEntity::class,
        CategoryBudgetEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomTypeConverters::class)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}
