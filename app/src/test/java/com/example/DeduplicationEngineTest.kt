package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.categorization.CategorizationEngine
import com.example.domain.deduplication.DeduplicationEngine
import com.example.domain.models.DeduplicationResult
import com.example.domain.models.DetectionSource
import com.example.domain.models.ParsedTransaction
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import com.example.domain.transactionprocessing.ProcessingOutcome
import com.example.domain.transactionprocessing.TransactionProcessor
import com.example.notifications.CategorizationNotificationManager
import kotlinx.coroutines.test.runTest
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
class DeduplicationEngineTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var deduplicationEngine: DeduplicationEngine
    private lateinit var processor: TransactionProcessor

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db)
        val prefs = AppPreferencesRepository(context)
        deduplicationEngine = DeduplicationEngine(repository)
        processor = TransactionProcessor(
            repository = repository,
            preferencesRepository = prefs,
            deduplicationEngine = deduplicationEngine,
            categorizationEngine = CategorizationEngine(),
            notificationManager = CategorizationNotificationManager(context)
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `merges same transaction detected by notification and SMS with matching UTR`() = runTest {
        val now = 1_700_000_000_000L
        val gpay = ParsedTransaction(
            amountPaise = 45000L,
            merchantName = "ABC Grocery",
            transactionReference = "432198765432",
            timestamp = now,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "Google Pay",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            sourcePackage = "com.google.android.apps.nbu.paisa.user",
            eventFingerprint = "fp_gpay_1"
        )
        val sms = ParsedTransaction(
            amountPaise = 45000L,
            merchantName = "HDFC UPI",
            transactionReference = "432198765432",
            timestamp = now + 4000L,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "Bank SMS",
            detectionSource = DetectionSource.SMS_NOTIFICATION,
            sourcePackage = "com.google.android.apps.messaging",
            accountAlias = "HDFC XX1234",
            eventFingerprint = "fp_sms_1"
        )

        val out1 = processor.process(gpay)
        val out2 = processor.process(sms)

        assertTrue(out1 is ProcessingOutcome.Created)
        assertTrue(out2 is ProcessingOutcome.MergedWithExisting)
        val all = repository.getAllTransactionsOnce()
        assertEquals(1, all.size)
        assertEquals("ABC Grocery", all.first().merchantName)
        assertEquals("HDFC XX1234", all.first().accountAlias)
    }

    @Test
    fun `does not merge two legitimate transactions for same amount with different UTRs`() = runTest {
        val now = 1_700_000_000_000L
        val tx1 = ParsedTransaction(
            amountPaise = 10000L,
            merchantName = "Chai Point",
            transactionReference = "111111111111",
            timestamp = now,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "PhonePe",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            sourcePackage = "com.phonepe.app",
            eventFingerprint = "fp_1"
        )
        val tx2 = tx1.copy(
            transactionReference = "222222222222",
            timestamp = now + 20_000L,
            eventFingerprint = "fp_2"
        )

        processor.process(tx1)
        val out2 = processor.process(tx2)
        assertTrue(out2 is ProcessingOutcome.Created)
        assertEquals(2, repository.getAllTransactionsOnce().size)
    }

    @Test
    fun `flags possible duplicate when reference missing and same merchant within window`() = runTest {
        val now = 1_700_000_000_000L
        val tx1 = ParsedTransaction(
            amountPaise = 25000L,
            merchantName = "Swiggy",
            transactionReference = null,
            timestamp = now,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "Paytm",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            sourcePackage = "net.one97.paytm",
            eventFingerprint = "fp_sw_1"
        )
        val tx2 = tx1.copy(
            timestamp = now + 30_000L,
            eventFingerprint = "fp_sw_2"
        )

        processor.process(tx1)
        val eval = deduplicationEngine.evaluate(tx2)
        assertTrue(eval is DeduplicationResult.UncertainDuplicate)
        val out2 = processor.process(tx2)
        assertTrue(out2 is ProcessingOutcome.CreatedWithDuplicateWarning)
    }

    @Test
    fun `handles out-of-order SMS followed by UPI notification enrichment`() = runTest {
        val now = 1_700_000_000_000L
        val smsFirst = ParsedTransaction(
            amountPaise = 79900L,
            merchantName = "Bank UPI Transfer",
            transactionReference = "555566667777",
            timestamp = now + 2_000L,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "Bank SMS",
            detectionSource = DetectionSource.SMS_NOTIFICATION,
            sourcePackage = "com.google.android.apps.messaging",
            accountAlias = "ICICI XX9001",
            eventFingerprint = "fp_sms_ooo"
        )
        val gpayLater = ParsedTransaction(
            amountPaise = 79900L,
            merchantName = "Amazon India",
            transactionReference = "555566667777",
            timestamp = now,
            direction = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "Google Pay",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            sourcePackage = "com.google.android.apps.nbu.paisa.user",
            eventFingerprint = "fp_gpay_ooo"
        )

        processor.process(smsFirst)
        val secondOutcome = processor.process(gpayLater)
        assertTrue(secondOutcome is ProcessingOutcome.MergedWithExisting)
        val stored = repository.getAllTransactionsOnce().single()
        assertEquals("Amazon India", stored.merchantName)
        assertEquals("ICICI XX9001", stored.accountAlias)
    }
}
