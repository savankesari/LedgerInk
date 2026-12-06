package com.example

import com.example.domain.model.ExpenseCategory
import com.example.domain.model.PaymentMode
import com.example.domain.model.PipelineOutcome
import com.example.domain.model.TransactionType
import com.example.domain.parser.NotificationParser
import com.example.domain.parser.PackageAllowlist
import com.example.domain.parser.ParseEvaluationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `package allowlist accepts all 9 UPI and 4 Bank app families and drops WhatsApp`() {
        val requiredUpiPackages = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "com.dreamplug.androidapp",
            "in.org.npci.upiapp",
            "in.amazon.mShop.android.shopping",
            "money.super.payments",
            "com.naviapp",
            "com.tatadigital.tcp"
        )
        requiredUpiPackages.forEach { pkg ->
            assertTrue("Expected UPI package $pkg to be allowlisted", PackageAllowlist.isPackageCandidate(pkg))
        }

        val requiredBankPackages = listOf(
            "com.snapwork.hdfc",
            "com.snapwork.hdfcbank",
            "com.csam.icici.bank.imobile",
            "com.axis.mobile",
            "com.sbi.upi",
            "com.sbi.lotusintouch"
        )
        requiredBankPackages.forEach { pkg ->
            assertTrue("Expected Bank package $pkg to be allowlisted", PackageAllowlist.isPackageCandidate(pkg))
        }

        assertFalse(PackageAllowlist.isPackageCandidate("com.whatsapp"))
        assertFalse(PackageAllowlist.isPackageCandidate("org.telegram.messenger"))
    }

    @Test
    fun `alphanumeric bank SMS sender check blocks 10-digit phone numbers`() {
        assertTrue(PackageAllowlist.isAlphanumericBankSenderId("AD-HDFCBK"))
        assertTrue(PackageAllowlist.isAlphanumericBankSenderId("VM-ICICIB"))
        assertTrue(PackageAllowlist.isAlphanumericBankSenderId("JX-SBIUPI"))
        assertTrue(PackageAllowlist.isAlphanumericBankSenderId("AX-AXISBK-S"))

        assertFalse(PackageAllowlist.isAlphanumericBankSenderId("9876543210"))
        assertFalse(PackageAllowlist.isAlphanumericBankSenderId("+91 98765 43210"))
        assertFalse(PackageAllowlist.isAlphanumericBankSenderId("09876543210"))
        assertFalse(PackageAllowlist.isAlphanumericBankSenderId("Rahul Verma"))
    }

    @Test
    fun `currency parser handles rupee symbol, Rs, INR, Indian commas and decimals`() {
        assertEquals(48500L, NotificationParser.extractAmountPaise("Paid ₹485 to Swiggy"))
        assertEquals(125050L, NotificationParser.extractAmountPaise("Spent Rs. 1,250.50 on HDFC Card"))
        assertEquals(1450000L, NotificationParser.extractAmountPaise("INR 14,500.00 debited from A/c"))
        assertEquals(12500000L, NotificationParser.extractAmountPaise("Transferred ₹1,25,000 to landlord"))
    }

    @Test
    fun `safety gate immediately discards OTP, CVV, PIN, Redacted and Promo alerts`() {
        // Android 15/16 Redacted
        val redactedResult = NotificationParser.evaluateNotification(
            packageName = "com.google.android.apps.nbu.paisa.user",
            postTime = 1000L,
            title = "Google Pay",
            text = "Sensitive notification content hidden",
            bigText = null,
            bankSmsBannerModeEnabled = true
        )
        assertTrue(redactedResult is ParseEvaluationResult.Dropped)
        assertEquals(
            PipelineOutcome.DROPPED_REDACTED,
            (redactedResult as ParseEvaluationResult.Dropped).outcome
        )

        // OTP with currency amount
        val otpResult = NotificationParser.evaluateNotification(
            packageName = "com.google.android.apps.messaging",
            postTime = 1000L,
            title = "AD-HDFCBK",
            text = "482910 is your OTP for transaction of Rs. 2,499.00 at Amazon on Card XX7732.",
            bigText = null,
            bankSmsBannerModeEnabled = true
        )
        assertTrue(otpResult is ParseEvaluationResult.Dropped)
        assertEquals(
            PipelineOutcome.DROPPED_OTP_OR_AUTH,
            (otpResult as ParseEvaluationResult.Dropped).outcome
        )

        // Promotional offer / Failed / Collect request
        val promoResult = NotificationParser.evaluateNotification(
            packageName = "net.one97.paytm",
            postTime = 1000L,
            title = "Paytm Offer",
            text = "Get cashback up to ₹500 on your pre-approved loan!",
            bigText = null,
            bankSmsBannerModeEnabled = true
        )
        assertTrue(promoResult is ParseEvaluationResult.Dropped)
        assertEquals(
            PipelineOutcome.DROPPED_PROMO_OR_FAILED,
            (promoResult as ParseEvaluationResult.Dropped).outcome
        )
    }

    @Test
    fun `parser extracts merchant, payment mode, last4 and auto-categorizes`() {
        val result = NotificationParser.evaluateNotification(
            packageName = "com.google.android.apps.messaging",
            postTime = 1700000000000L,
            title = "AD-HDFCBK",
            text = "Alert! Spent Rs.390.00 on HDFC Bank Credit Card ending 7732 at STARBUCKS COFFEE on 2026-12-06.",
            bigText = null,
            bankSmsBannerModeEnabled = true
        )
        assertTrue(result is ParseEvaluationResult.Success)
        val parsed = (result as ParseEvaluationResult.Success).data
        assertEquals(39000L, parsed.amountPaise)
        assertEquals(TransactionType.DEBIT, parsed.type)
        assertEquals("Starbucks Coffee", parsed.merchantName)
        assertEquals(PaymentMode.CREDIT_CARD, parsed.paymentMode)
        assertEquals("7732", parsed.accountLast4)

        val category = NotificationParser.autoCategorizeByKeywords(
            merchantName = parsed.merchantName,
            rawText = parsed.rawSummary,
            type = parsed.type
        )
        assertEquals(ExpenseCategory.FOOD_AND_DINING, category)
    }

    @Test
    fun `parser detects credit card bill payment as EXCLUDED`() {
        val result = NotificationParser.evaluateNotification(
            packageName = "com.dreamplug.androidapp",
            postTime = 1700000000000L,
            title = "CRED Bill Payment",
            text = "Payment of ₹18,400 towards your HDFC Credit Card bill ending 7732 was successful.",
            bigText = null,
            bankSmsBannerModeEnabled = true
        )
        assertTrue(result is ParseEvaluationResult.Success)
        val parsed = (result as ParseEvaluationResult.Success).data
        assertEquals(TransactionType.EXCLUDED, parsed.type)
        assertEquals("7732", parsed.accountLast4)
    }
}
