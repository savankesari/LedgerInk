package com.example.domain.parser

import com.example.data.local.LedgerDao
import com.example.data.local.TransactionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.PipelineInspectionEvent
import com.example.domain.model.PipelineOutcome
import com.example.domain.model.RawNotificationEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationIngestionPipeline @Inject constructor(
    private val ledgerDao: LedgerDao,
    private val preferencesRepository: UserPreferencesRepository
) {
    companion object {
        const val DEDUPLICATION_WINDOW_MS = 90_000L // 90 seconds
        private const val MAX_LOG_ENTRIES = 60
    }

    private val ingestionMutex = Mutex()
    private val logIdGenerator = AtomicLong(1L)

    private val _inspectionLog = MutableStateFlow<List<PipelineInspectionEvent>>(emptyList())
    val inspectionLog: StateFlow<List<PipelineInspectionEvent>> = _inspectionLog.asStateFlow()

    /**
     * Quick package pre-filter called before extracting notification text extras.
     */
    fun isPackageCandidate(packageName: String): Boolean {
        return PackageAllowlist.isPackageCandidate(packageName)
    }

    /**
     * Processes a notification through all privacy gates, merchant memory lookup,
     * and the 90-second deduplication engine.
     */
    suspend fun ingest(event: RawNotificationEvent): PipelineInspectionEvent = ingestionMutex.withLock {
        val smsModeEnabled = preferencesRepository.isBankSmsBannerModeEnabled()

        val evalResult = NotificationParser.evaluateNotification(
            packageName = event.packageName,
            postTime = event.postTime,
            title = event.title,
            text = event.text,
            bigText = event.bigText,
            bankSmsBannerModeEnabled = smsModeEnabled
        )

        val sourceLabel = PackageAllowlist.getAppInfo(event.packageName)?.displayName ?: event.packageName
        val titlePreview = event.title?.take(48) ?: "(No Title)"
        val bodyPreview = (event.bigText ?: event.text ?: "(Empty / Redacted)").take(140)

        when (evalResult) {
            is ParseEvaluationResult.Dropped -> {
                val inspection = PipelineInspectionEvent(
                    id = logIdGenerator.getAndIncrement(),
                    timestamp = event.postTime,
                    packageName = event.packageName,
                    sourceLabel = sourceLabel,
                    titlePreview = titlePreview,
                    bodyPreview = bodyPreview,
                    outcome = evalResult.outcome,
                    detailMessage = evalResult.reason,
                    isSimulated = event.isSimulated
                )
                appendInspectionEvent(inspection)
                return inspection
            }

            is ParseEvaluationResult.Success -> {
                val parsed = evalResult.data
                val category = resolveCategory(parsed)

                // Check 90-Second Deduplication Engine
                val minTime = parsed.timestamp - DEDUPLICATION_WINDOW_MS
                val maxTime = parsed.timestamp + DEDUPLICATION_WINDOW_MS
                val candidates = ledgerDao.findDeduplicationCandidates(
                    amountPaise = parsed.amountPaise,
                    type = parsed.type,
                    minTimestamp = minTime,
                    maxTimestamp = maxTime
                )

                val duplicateToMerge = candidates.firstOrNull { existing ->
                    shouldMergeAsDuplicate(existing, parsed)
                }

                if (duplicateToMerge != null) {
                    val mergedEntity = mergeTransactions(existing = duplicateToMerge, incoming = parsed)
                    // Re-resolve category using the cleaner merged merchant name
                    val mergedCategory = resolveCategoryForMerchant(
                        merchantName = mergedEntity.merchantName,
                        normalizedKey = mergedEntity.normalizedMerchantKey,
                        rawSummary = mergedEntity.rawNotificationSummary,
                        type = mergedEntity.type
                    )
                    val finalMerged = mergedEntity.copy(category = mergedCategory)
                    ledgerDao.updateTransaction(finalMerged)

                    val inspection = PipelineInspectionEvent(
                        id = logIdGenerator.getAndIncrement(),
                        timestamp = event.postTime,
                        packageName = event.packageName,
                        sourceLabel = parsed.sourceLabel,
                        titlePreview = titlePreview,
                        bodyPreview = bodyPreview,
                        outcome = PipelineOutcome.MERGED_90S_DUPLICATE,
                        detailMessage = "Merged within 90s: kept UPI merchant '${finalMerged.merchantName}' + attached Account/Card ••${finalMerged.accountLast4 ?: "N/A"} (${finalMerged.sourceAppLabel} + ${finalMerged.mergedSourceLabel}).",
                        parsedAmountPaise = finalMerged.amountPaise,
                        parsedMerchant = finalMerged.merchantName,
                        parsedAccountLast4 = finalMerged.accountLast4,
                        isSimulated = event.isSimulated
                    )
                    appendInspectionEvent(inspection)
                    return inspection
                } else {
                    val newEntity = TransactionEntity(
                        amountPaise = parsed.amountPaise,
                        type = parsed.type,
                        merchantName = parsed.merchantName,
                        normalizedMerchantKey = parsed.normalizedMerchantKey,
                        category = category,
                        paymentMode = parsed.paymentMode,
                        sourceAppPackage = parsed.sourcePackage,
                        sourceAppLabel = parsed.sourceLabel,
                        mergedSourceLabel = null,
                        accountLast4 = parsed.accountLast4,
                        timestamp = parsed.timestamp,
                        rawNotificationSummary = parsed.rawSummary,
                        isMergedDuplicate = false,
                        mergedCount = 1,
                        isManualEntry = false
                    )
                    ledgerDao.insertTransaction(newEntity)

                    val inspection = PipelineInspectionEvent(
                        id = logIdGenerator.getAndIncrement(),
                        timestamp = event.postTime,
                        packageName = event.packageName,
                        sourceLabel = parsed.sourceLabel,
                        titlePreview = titlePreview,
                        bodyPreview = bodyPreview,
                        outcome = PipelineOutcome.SAVED_NEW,
                        detailMessage = "Logged ${parsed.type.displayName} • ${parsed.merchantName} (${category.displayName})",
                        parsedAmountPaise = parsed.amountPaise,
                        parsedMerchant = parsed.merchantName,
                        parsedAccountLast4 = parsed.accountLast4,
                        isSimulated = event.isSimulated
                    )
                    appendInspectionEvent(inspection)
                    return inspection
                }
            }
        }
    }

    /**
     * Determines if an incoming notification within 90 seconds of an existing transaction
     * with the exact same amount represents the same underlying payment (e.g., GPay alert + HDFC SMS alert).
     */
    private fun shouldMergeAsDuplicate(
        existing: TransactionEntity,
        incoming: ParsedNotificationData
    ): Boolean {
        if (existing.isManualEntry) return false
        val existingSourceKind = PackageAllowlist.getAppInfo(existing.sourceAppPackage)?.sourceKind
            ?: SourceKind.UPI_APP

        // Complementary sources (UPI App + Bank/SMS App) or distinct packages reporting same amount within 90s
        if (existingSourceKind != incoming.sourceKind) return true
        if (existing.sourceAppPackage != incoming.sourcePackage) return true

        // Also deduplicate if the exact same app fires an updated banner within 90s
        if (existing.normalizedMerchantKey == incoming.normalizedMerchantKey) return true

        return false
    }

    /**
     * Merging Priority Rule:
     * 1. Keep the cleaner Merchant Name from the UPI app notification.
     * 2. Attach the Account/Card Last 4 Digits from the bank/SMS notification.
     */
    private fun mergeTransactions(
        existing: TransactionEntity,
        incoming: ParsedNotificationData
    ): TransactionEntity {
        val existingSourceKind = PackageAllowlist.getAppInfo(existing.sourceAppPackage)?.sourceKind
            ?: SourceKind.UPI_APP

        val existingIsUpi = existingSourceKind == SourceKind.UPI_APP
        val incomingIsUpi = incoming.sourceKind == SourceKind.UPI_APP

        val chosenMerchant = when {
            existingIsUpi && !incomingIsUpi -> {
                if (!NotificationParser.isGenericOrVpaMerchantName(existing.merchantName)) {
                    existing.merchantName
                } else {
                    incoming.merchantName
                }
            }
            incomingIsUpi && !existingIsUpi -> {
                if (!NotificationParser.isGenericOrVpaMerchantName(incoming.merchantName)) {
                    incoming.merchantName
                } else {
                    existing.merchantName
                }
            }
            else -> {
                // Both are same kind: pick the more specific non-generic name
                if (NotificationParser.isGenericOrVpaMerchantName(existing.merchantName)) {
                    incoming.merchantName
                } else {
                    existing.merchantName
                }
            }
        }

        val chosenLast4 = existing.accountLast4 ?: incoming.accountLast4

        val chosenPaymentMode = when {
            existing.paymentMode == PaymentMode.CREDIT_CARD || incoming.paymentMode == PaymentMode.CREDIT_CARD ->
                PaymentMode.CREDIT_CARD
            existingIsUpi || incomingIsUpi -> PaymentMode.UPI
            else -> existing.paymentMode
        }

        val primaryLabel = if (existingIsUpi) existing.sourceAppLabel else incoming.sourceLabel
        val secondaryLabel = if (existingIsUpi) incoming.sourceLabel else existing.sourceAppLabel

        return existing.copy(
            merchantName = chosenMerchant,
            normalizedMerchantKey = NotificationParser.normalizeMerchantKey(chosenMerchant),
            accountLast4 = chosenLast4,
            paymentMode = chosenPaymentMode,
            sourceAppLabel = primaryLabel,
            mergedSourceLabel = secondaryLabel,
            isMergedDuplicate = true,
            mergedCount = existing.mergedCount + 1,
            rawNotificationSummary = "${existing.rawNotificationSummary} || [Merged +90s] ${incoming.rawSummary}".take(420)
        )
    }

    private suspend fun resolveCategory(parsed: ParsedNotificationData): ExpenseCategory {
        return resolveCategoryForMerchant(
            merchantName = parsed.merchantName,
            normalizedKey = parsed.normalizedMerchantKey,
            rawSummary = parsed.rawSummary,
            type = parsed.type
        )
    }

    private suspend fun resolveCategoryForMerchant(
        merchantName: String,
        normalizedKey: String,
        rawSummary: String,
        type: com.example.domain.model.TransactionType
    ): ExpenseCategory {
        // 1. Check user's saved Merchant Memory first
        val memoryRule = ledgerDao.getMerchantRule(normalizedKey)
        if (memoryRule != null) {
            return memoryRule.category
        }
        // 2. Fall back to deterministic keyword categorizer
        return NotificationParser.autoCategorizeByKeywords(
            merchantName = merchantName,
            rawText = rawSummary,
            type = type
        )
    }

    fun clearInspectionLog() {
        _inspectionLog.value = emptyList()
    }

    private fun appendInspectionEvent(event: PipelineInspectionEvent) {
        _inspectionLog.update { current ->
            (listOf(event) + current).take(MAX_LOG_ENTRIES)
        }
    }
}
