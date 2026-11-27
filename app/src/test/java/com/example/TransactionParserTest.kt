package com.example

import com.example.detection.paymentparsers.AmountParser
import com.example.detection.paymentparsers.BhimParser
import com.example.detection.paymentparsers.GooglePayParser
import com.example.detection.paymentparsers.NotificationContent
import com.example.detection.paymentparsers.PaytmParser
import com.example.detection.paymentparsers.PhonePeParser
import com.example.detection.paymentparsers.SupportedAppsRegistry
import com.example.detection.paymentparsers.WhatsAppPayParser
import com.example.detection.smsnotificationparsers.BankSmsNotificationParser
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionParserTest {

    private val gpay = GooglePayParser()
    private val phonepe = PhonePeParser()
    private val paytm = PaytmParser()
    private val bhim = BhimParser()
    private val whatsapp = WhatsAppPayParser()
    private val smsParser = BankSmsNotificationParser(setOf(SupportedAppsRegistry.PKG_GOOGLE_MESSAGES))

    @Test
    fun `parses successful UPI debit from PhonePe`() {
        val content = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_PHONEPE,
            title = "Payment successful",
            text = "Paid ₹450 to ABC Grocery via UPI. Ref: 432198765432"
        )
        val parsed = phonepe.parse(content)
        assertNotNull(parsed)
        assertEquals(45000L, parsed!!.amountPaise)
        assertEquals("ABC Grocery", parsed.merchantName)
        assertEquals("432198765432", parsed.transactionReference)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals(TransactionStatus.SUCCESS, parsed.status)
        assertEquals("PhonePe", parsed.paymentApp)
    }

    @Test
    fun `parses successful UPI credit from Google Pay`() {
        val content = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_PAY,
            title = "Money received",
            text = "Rohan Sharma paid you ₹1,250.50 via UPI Ref 112233445566"
        )
        val parsed = gpay.parse(content)
        assertNotNull(parsed)
        assertEquals(125050L, parsed!!.amountPaise)
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
        assertEquals(TransactionType.INCOME, parsed.transactionType)
        assertEquals(TransactionStatus.SUCCESS, parsed.status)
    }

    @Test
    fun `parses WhatsApp in-chat payments and rejects casual payment requests`() {
        val debitContent = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_WHATSAPP,
            title = "Ananya Sharma",
            text = "You paid ₹450 to Ananya Sharma"
        )
        val debit = whatsapp.parse(debitContent)
        assertNotNull(debit)
        assertEquals(45000L, debit!!.amountPaise)
        assertEquals(TransactionDirection.DEBIT, debit.direction)
        assertEquals(TransactionStatus.SUCCESS, debit.status)
        assertEquals("WhatsApp Pay", debit.paymentApp)

        val creditContent = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_WHATSAPP,
            title = "Rohan Verma",
            text = "Rohan Verma sent you ₹1,200"
        )
        val credit = whatsapp.parse(creditContent)
        assertNotNull(credit)
        assertEquals(120000L, credit!!.amountPaise)
        assertEquals(TransactionDirection.CREDIT, credit.direction)
        assertEquals(TransactionType.INCOME, credit.transactionType)
        assertEquals(TransactionStatus.SUCCESS, credit.status)

        val w4bFailed = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_WHATSAPP_BUSINESS,
            title = "Fresh Basket",
            text = "Payment of ₹650 failed. Money was not deducted."
        )
        val failed = whatsapp.parse(w4bFailed)
        assertNotNull(failed)
        assertEquals(65000L, failed!!.amountPaise)
        assertEquals(TransactionStatus.FAILED, failed.status)
        assertEquals("WhatsApp Business", failed.paymentApp)

        // Reject casual chat messages & questions
        assertNull(
            whatsapp.parse(
                NotificationContent(
                    packageName = SupportedAppsRegistry.PKG_WHATSAPP,
                    title = "Friend",
                    text = "Hey, can you send me ₹500 on WhatsApp?"
                )
            )
        )
        assertNull(
            whatsapp.parse(
                NotificationContent(
                    packageName = SupportedAppsRegistry.PKG_WHATSAPP,
                    title = "Colleague",
                    text = "Please pay ₹300 for lunch today"
                )
            )
        )
        assertNull(
            whatsapp.parse(
                NotificationContent(
                    packageName = SupportedAppsRegistry.PKG_WHATSAPP,
                    title = "Friend",
                    text = "Send ₹250 when free"
                )
            )
        )
    }

    @Test
    fun `parses pending payment`() {
        val content = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_PAYTM,
            title = "Payment pending",
            text = "Payment of Rs. 899 to Electricity Board is pending confirmation."
        )
        val parsed = paytm.parse(content)
        assertNotNull(parsed)
        assertEquals(89900L, parsed!!.amountPaise)
        assertEquals(TransactionStatus.PENDING, parsed.status)
    }

    @Test
    fun `parses failed payment`() {
        val content = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_BHIM,
            title = "Payment failed",
            text = "Payment of INR 2,500 to Metro Rail failed. Money was not debited."
        )
        val parsed = bhim.parse(content)
        assertNotNull(parsed)
        assertEquals(250000L, parsed!!.amountPaise)
        assertEquals(TransactionStatus.FAILED, parsed.status)
    }

    @Test
    fun `parses refund and reversal`() {
        val refundContent = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_PHONEPE,
            title = "Refund received",
            text = "Refunded ₹349 from Zomato Ref: 998877665544"
        )
        val refund = phonepe.parse(refundContent)
        assertNotNull(refund)
        assertEquals(TransactionStatus.REFUNDED, refund!!.status)
        assertEquals(TransactionType.REFUND, refund.transactionType)
        assertEquals(TransactionDirection.CREDIT, refund.direction)

        val reversalContent = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_PAY,
            title = "Transaction reversed",
            text = "Rs 500 reversed to your bank account"
        )
        val reversal = gpay.parse(reversalContent)
        assertNotNull(reversal)
        assertEquals(TransactionStatus.REVERSED, reversal!!.status)
        assertEquals(TransactionType.REVERSAL, reversal.transactionType)
    }

    @Test
    fun `rejects invalid and zero amounts`() {
        assertNull(AmountParser.extractAmountPaise("Paid ₹0 to Merchant"))
        assertNull(AmountParser.extractAmountPaise("No money value here"))
        assertNull(AmountParser.extractAmountPaise("Paid Rs. abc to Merchant"))
    }

    @Test
    fun `parses varied Indian currency formats and formatting`() {
        assertEquals(12450050L, AmountParser.extractAmountPaise("Paid ₹1,24,500.50 to Landlord"))
        assertEquals(99900L, AmountParser.extractAmountPaise("Rs. 999 debited"))
        assertEquals(120075L, AmountParser.extractAmountPaise("INR 1,200.75 credited"))
        assertEquals(45000L, AmountParser.extractAmountPaise("Sent 450 Rs to Chai Point"))
        assertEquals("₹1,24,500.50", IndianCurrencyFormatter.formatPaise(12450050L))
        assertEquals("₹450", IndianCurrencyFormatter.formatPaise(45000L))
    }

    @Test
    fun `handles missing merchant and missing reference gracefully with review flag`() {
        val content = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_PAYTM,
            title = "Payment successful",
            text = "Paid ₹150"
        )
        val parsed = paytm.parse(content)
        assertNotNull(parsed)
        assertEquals(15000L, parsed!!.amountPaise)
        assertNull(parsed.transactionReference)
        assertTrue(parsed.needsReview)
    }

    @Test
    fun `ignores irrelevant notifications OTPs promos and balance alerts`() {
        val irrelevant = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_PAY,
            title = "Scratch card unlocked!",
            text = "Win up to ₹1,000 cashback offer on your next recharge"
        )
        assertNull(gpay.parse(irrelevant))

        val otpSms = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_MESSAGES,
            title = "HDFC Bank",
            text = "482910 is your OTP for UPI transaction of Rs 500. Do not share with anyone."
        )
        assertNull(smsParser.parse(otpSms))

        val promoSms = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_MESSAGES,
            title = "AXISBK",
            text = "Pre-approved loan offer of Rs 5,00,000! Apply now."
        )
        assertNull(smsParser.parse(promoSms))

        val balanceAlert = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_MESSAGES,
            title = "SBI",
            text = "Available balance in A/c XX1234 is INR 24,500.00"
        )
        assertNull(smsParser.parse(balanceAlert))
    }

    @Test
    fun `parses valid bank UPI SMS notification preview`() {
        val bankSms = NotificationContent(
            packageName = SupportedAppsRegistry.PKG_GOOGLE_MESSAGES,
            title = "VK-HDFCBK",
            text = "Rs. 320.00 debited from A/c XX4321 on 25-11-26 to VPA swiggy@axisbank. UPI Ref: 632987654321"
        )
        val parsed = smsParser.parse(bankSms)
        assertNotNull(parsed)
        assertEquals(32000L, parsed!!.amountPaise)
        assertEquals("632987654321", parsed.transactionReference)
        assertEquals("HDFC XX4321", parsed.accountAlias)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }
}
