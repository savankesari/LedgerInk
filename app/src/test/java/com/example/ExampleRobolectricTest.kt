package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LedgerDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LedgerRepository
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PipelineOutcome
import com.example.domain.model.RawNotificationEvent
import com.example.domain.parser.NotificationIngestionPipeline
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: LedgerDatabase
    private lateinit var prefsRepository: UserPreferencesRepository
    private lateinit var pipeline: NotificationIngestionPipeline
    private lateinit var ledgerRepository: LedgerRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(
            context,
            LedgerDatabase::class.java
        ).allowMainThreadQueries().build()

        prefsRepository = UserPreferencesRepository(context)
        pipeline = NotificationIngestionPipeline(
            ledgerDao = database.ledgerDao(),
            preferencesRepository = prefsRepository
        )
        ledgerRepository = LedgerRepository(
            context = context,
            ledgerDao = database.ledgerDao(),
            preferencesRepository = prefsRepository
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `read app_name from context matches LedgerInk`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("LedgerInk", appName)
    }

    @Test
    fun `90-second deduplication engine merges GPay merchant name with HDFC SMS account last4`() = runBlocking {
        val baseTime = 1_750_000_000_000L

        // 1. GPay notification arrives first (clean merchant "Zomato", no account digits)
        val gpayEvent = RawNotificationEvent(
            packageName = "com.google.android.apps.nbu.paisa.user",
            postTime = baseTime,
            title = "Paid to Zomato",
            text = "Paid ₹540.00 to Zomato via Google Pay UPI",
            bigText = "Paid ₹540.00 to Zomato via Google Pay UPI"
        )
        val firstOutcome = pipeline.ingest(gpayEvent)
        assertEquals(PipelineOutcome.SAVED_NEW, firstOutcome.outcome)

        // 2. HDFC SMS notification arrives 15 seconds later (within 90s window) with same amount and A/c XX4821
        val hdfcSmsEvent = RawNotificationEvent(
            packageName = "com.google.android.apps.messaging",
            postTime = baseTime + 15_000L,
            title = "AD-HDFCBK",
            text = "Rs.540.00 debited from A/c XX4821 on 06-12-26 to VPA zomato.order@hdfcbank. UPI Ref 918273645.",
            bigText = null
        )
        val secondOutcome = pipeline.ingest(hdfcSmsEvent)
        assertEquals(PipelineOutcome.MERGED_90S_DUPLICATE, secondOutcome.outcome)

        // Verify only ONE transaction exists in Room with merged fields
        val allTxs = database.ledgerDao().getAllTransactionsSnapshot()
        assertEquals(1, allTxs.size)

        val mergedTx = allTxs.first()
        assertEquals(54000L, mergedTx.amountPaise)
        assertEquals("Zomato", mergedTx.merchantName) // Kept clean UPI merchant name
        assertEquals("4821", mergedTx.accountLast4)   // Attached bank SMS last-4 digits
        assertTrue(mergedTx.isMergedDuplicate)
        assertEquals(2, mergedTx.mergedCount)
        assertEquals(ExpenseCategory.FOOD_AND_DINING, mergedTx.category)

        // 3. Another ₹540.00 payment arriving 120 seconds later (>90s) must be logged as a separate transaction
        val laterEvent = RawNotificationEvent(
            packageName = "com.google.android.apps.nbu.paisa.user",
            postTime = baseTime + 120_000L,
            title = "Paid to Zomato",
            text = "Paid ₹540.00 to Zomato via Google Pay UPI",
            bigText = null
        )
        val thirdOutcome = pipeline.ingest(laterEvent)
        assertEquals(PipelineOutcome.SAVED_NEW, thirdOutcome.outcome)
        assertEquals(2, database.ledgerDao().getAllTransactionsSnapshot().size)
    }

    @Test
    fun `merchant memory 1-tap rule retroactively updates past transactions and categorizes future alerts`() = runBlocking {
        val baseTime = 1_750_000_000_000L

        // Ingest an unknown local merchant
        pipeline.ingest(
            RawNotificationEvent(
                packageName = "com.phonepe.app",
                postTime = baseTime,
                title = "Paid to Ramesh Kirana Store",
                text = "Paid ₹310.00 to Ramesh Kirana Store via PhonePe",
                bigText = null
            )
        )

        // User applies 1-tap Merchant Memory rule setting "Ramesh Kirana Store" -> GROCERIES
        val updatedCount = ledgerRepository.applyMerchantMemoryRule(
            merchantDisplayName = "Ramesh Kirana Store",
            normalizedKey = "rameshkiranastore",
            category = ExpenseCategory.GROCERIES
        )
        assertEquals(1, updatedCount)

        // Future payment to Ramesh Kirana Store automatically uses GROCERIES
        pipeline.ingest(
            RawNotificationEvent(
                packageName = "com.google.android.apps.nbu.paisa.user",
                postTime = baseTime + 300_000L,
                title = "Paid to Ramesh Kirana Store",
                text = "Paid ₹180.00 to Ramesh Kirana Store via Google Pay",
                bigText = null
            )
        )

        val txs = database.ledgerDao().getAllTransactionsSnapshot()
        assertEquals(2, txs.size)
        assertTrue(txs.all { it.category == ExpenseCategory.GROCERIES })
    }
}
