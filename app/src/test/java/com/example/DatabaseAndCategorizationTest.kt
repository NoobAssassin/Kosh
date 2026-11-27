package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.DatabaseMigrations
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.categorization.CategorizationEngine
import com.example.domain.deduplication.DeduplicationEngine
import com.example.domain.models.BankAccountType
import com.example.domain.models.DetectionSource
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.InvestmentType
import com.example.domain.models.ParsedTransaction
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import com.example.domain.transactionprocessing.TransactionProcessor
import com.example.notifications.CategorizationNotificationManager
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseAndCategorizationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private val categorizationEngine = CategorizationEngine()

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `inserts updates category learns merchant rule and deletes transaction`() = runTest {
        repository.ensureDefaultsSeeded()
        val now = System.currentTimeMillis()
        val tx = TransactionEntity(
            id = "tx_1",
            amountPaise = 45000L,
            merchantName = "Fresh Mart Local",
            categoryId = DefaultCategorySeeder.CAT_OTHER,
            transactionDirection = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "PhonePe",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            timestamp = now,
            isReviewed = false,
            createdAt = now,
            updatedAt = now
        )
        repository.upsertTransaction(tx)
        repository.categorizeTransaction("tx_1", DefaultCategorySeeder.CAT_GROCERIES, learnMerchantRule = true)

        val updated = repository.getTransactionById("tx_1")
        assertNotNull(updated)
        assertEquals(DefaultCategorySeeder.CAT_GROCERIES, updated!!.categoryId)
        assertTrue(updated.isReviewed)

        val suggestion = categorizationEngine.suggest(
            merchantName = "Fresh Mart Local",
            direction = TransactionDirection.DEBIT,
            status = TransactionStatus.SUCCESS,
            categories = repository.getAllCategoriesOnce(),
            learnedMerchants = repository.getAllMerchantsOnce()
        )
        assertEquals(DefaultCategorySeeder.CAT_GROCERIES, suggestion.primaryCategory.id)

        repository.deleteTransaction("tx_1")
        assertNull(repository.getTransactionById("tx_1"))
    }

    @Test
    fun `separates income expenses excludes failed and pending and links refunds`() = runTest {
        val prefs = AppPreferencesRepository(context)
        val processor = TransactionProcessor(
            repository = repository,
            preferencesRepository = prefs,
            deduplicationEngine = DeduplicationEngine(repository),
            categorizationEngine = categorizationEngine,
            notificationManager = CategorizationNotificationManager(context)
        )
        val now = System.currentTimeMillis()

        processor.process(
            ParsedTransaction(
                amountPaise = 50000L,
                merchantName = "Zomato",
                transactionReference = "100000000001",
                timestamp = now - 60_000L,
                direction = TransactionDirection.DEBIT,
                transactionType = TransactionType.EXPENSE,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Google Pay",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                sourcePackage = "com.google.android.apps.nbu.paisa.user",
                eventFingerprint = "fp_exp_1"
            )
        )
        processor.process(
            ParsedTransaction(
                amountPaise = 200000L,
                merchantName = "Client Payment",
                transactionReference = "100000000002",
                timestamp = now - 50_000L,
                direction = TransactionDirection.CREDIT,
                transactionType = TransactionType.INCOME,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Google Pay",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                sourcePackage = "com.google.android.apps.nbu.paisa.user",
                eventFingerprint = "fp_inc_1"
            )
        )
        processor.process(
            ParsedTransaction(
                amountPaise = 99900L,
                merchantName = "Failed Store",
                transactionReference = "100000000003",
                timestamp = now - 40_000L,
                direction = TransactionDirection.DEBIT,
                transactionType = TransactionType.EXPENSE,
                status = TransactionStatus.FAILED,
                paymentApp = "Paytm",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                sourcePackage = "net.one97.paytm",
                eventFingerprint = "fp_fail_1"
            )
        )
        processor.process(
            ParsedTransaction(
                amountPaise = 50000L,
                merchantName = "Zomato",
                transactionReference = "100000000004",
                timestamp = now - 10_000L,
                direction = TransactionDirection.CREDIT,
                transactionType = TransactionType.REFUND,
                status = TransactionStatus.REFUNDED,
                paymentApp = "Google Pay",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                sourcePackage = "com.google.android.apps.nbu.paisa.user",
                eventFingerprint = "fp_ref_1"
            )
        )

        val all = repository.getAllTransactionsOnce()
        val expenseTotal = all.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.DEBIT &&
                it.transactionType == TransactionType.EXPENSE
        }.sumOf { it.amountPaise }
        val incomeTotal = all.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.CREDIT &&
                it.transactionType == TransactionType.INCOME
        }.sumOf { it.amountPaise }

        assertEquals(50000L, expenseTotal)
        assertEquals(200000L, incomeTotal)

        val refundTx = all.first { it.status == TransactionStatus.REFUNDED }
        val origTx = all.first { it.transactionReference == "100000000001" }
        assertEquals(origTx.id, refundTx.linkedOriginalTransactionId)
    }

    @Test
    fun `bank accounts self transfers investments savings and ideal caps work atomically`() = runTest {
        repository.ensureDefaultsSeeded()
        val now = System.currentTimeMillis()
        val hdfc = AccountAliasEntity(
            id = "acc_hdfc",
            displayName = "HDFC Savings",
            bankName = "HDFC",
            maskedAccountSuffix = "1234",
            accountType = BankAccountType.SAVINGS,
            currentBalancePaise = 10_000_00L, // ₹10,000
            isDefault = true,
            createdAt = now,
            updatedAt = now
        )
        val sbi = AccountAliasEntity(
            id = "acc_sbi",
            displayName = "SBI Checking",
            bankName = "SBI",
            maskedAccountSuffix = "5678",
            accountType = BankAccountType.SAVINGS,
            currentBalancePaise = 2_000_00L, // ₹2,000
            isDefault = false,
            createdAt = now,
            updatedAt = now
        )
        repository.upsertAccountAlias(hdfc)
        repository.upsertAccountAlias(sbi)

        // Self-transfer ₹3,000 from HDFC -> SBI
        val transferTx = repository.recordSelfTransfer("acc_hdfc", "acc_sbi", 3_000_00L, "Sweep")
        assertNotNull(transferTx)
        assertEquals(TransactionType.TRANSFER, transferTx!!.transactionType)
        assertEquals(7_000_00L, repository.getAccountAliasById("acc_hdfc")!!.currentBalancePaise)
        assertEquals(5_000_00L, repository.getAccountAliasById("acc_sbi")!!.currentBalancePaise)

        // Investment SIP installment ₹1,000 from HDFC
        val sip = InvestmentEntity(
            id = "inv_sip",
            name = "Nifty 50 SIP",
            type = InvestmentType.SIP,
            investedPaise = 10_000_00L,
            currentValuePaise = 11_000_00L,
            installmentPaise = 1_000_00L,
            frequency = InvestmentFrequency.MONTHLY,
            accountId = "acc_hdfc",
            createdAt = now,
            updatedAt = now
        )
        repository.upsertInvestment(sip)
        repository.recordInvestmentInstallment("inv_sip", 1_000_00L, 1_000_00L, "acc_hdfc", "Monthly SIP")
        assertEquals(6_000_00L, repository.getAccountAliasById("acc_hdfc")!!.currentBalancePaise)
        assertEquals(11_000_00L, repository.getInvestmentById("inv_sip")!!.investedPaise)

        // Savings goal deposit ₹500 from SBI
        val goal = SavingsGoalEntity(
            id = "goal_emg",
            name = "Emergency Fund",
            categoryLabel = "Emergency",
            targetPaise = 5_000_00L,
            savedPaise = 1_500_00L,
            linkedAccountId = "acc_sbi",
            createdAt = now,
            updatedAt = now
        )
        repository.upsertSavingsGoal(goal)
        repository.contributeToSavingsGoal("goal_emg", 500_00L, isDeposit = true, accountId = "acc_sbi", notes = "Top-up")
        assertEquals(4_500_00L, repository.getAccountAliasById("acc_sbi")!!.currentBalancePaise)
        assertEquals(2_000_00L, repository.getSavingsGoalById("goal_emg")!!.savedPaise)

        // Verify none of Transfer / Investment / Savings pollute pure EXPENSE or INCOME sums
        val txs = repository.getAllTransactionsOnce()
        val expenseSum = txs.filter { it.transactionType == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val incomeSum = txs.filter { it.transactionType == TransactionType.INCOME }.sumOf { it.amountPaise }
        assertEquals(0L, expenseSum)
        assertEquals(0L, incomeSum)

        // Ideal Expense Cap storage
        repository.upsertIdealCap(IdealExpenseCapEntity(DefaultCategorySeeder.CAT_FOOD, 10f, now))
        val caps = repository.getAllIdealCapsOnce()
        assertEquals(1, caps.size)
        assertEquals(10f, caps.first().targetPercent, 0.01f)
    }

    @Test
    fun `migration 1 to 2 and 2 to 3 preserve data and create new tables`() {
        val dbName = "migration_test_db"
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS budgets (id TEXT NOT NULL PRIMARY KEY, categoryId TEXT NOT NULL, monthlyLimitPaise INTEGER NOT NULL, month INTEGER NOT NULL, year INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS backup_metadata (backupId TEXT NOT NULL PRIMARY KEY, createdAt INTEGER NOT NULL, backupVersion INTEGER NOT NULL, fileId TEXT, backupStatus TEXT NOT NULL, accountIdentifier TEXT, transactionCount INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS transactions (id TEXT NOT NULL PRIMARY KEY, amountPaise INTEGER NOT NULL, merchantName TEXT NOT NULL, merchantAlias TEXT, categoryId TEXT, transactionDirection TEXT NOT NULL, transactionType TEXT NOT NULL, status TEXT NOT NULL, paymentApp TEXT NOT NULL, detectionSource TEXT NOT NULL, transactionReference TEXT, timestamp INTEGER NOT NULL, accountAlias TEXT, notes TEXT, isReviewed INTEGER NOT NULL, isManuallyEntered INTEGER NOT NULL, possibleDuplicateOfId TEXT, linkedOriginalTransactionId TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS account_aliases (id TEXT NOT NULL PRIMARY KEY, displayName TEXT NOT NULL, bankName TEXT NOT NULL, maskedAccountSuffix TEXT, isDefault INTEGER NOT NULL)")
                        db.execSQL("INSERT INTO budgets VALUES ('b1', 'OVERALL', 1000000, 11, 2026, 100)")
                        db.execSQL("INSERT INTO account_aliases VALUES ('a1', 'HDFC XX1234', 'HDFC', '1234', 1)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        DatabaseMigrations.MIGRATION_1_2.migrate(rawDb)
        DatabaseMigrations.MIGRATION_2_3.migrate(rawDb)

        rawDb.query("SELECT warningThresholdPercent FROM budgets WHERE id = 'b1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(80, c.getInt(0))
        }
        rawDb.query("SELECT currentBalancePaise FROM account_aliases WHERE id = 'a1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0L, c.getLong(0))
        }
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('ideal_expense_caps', 'investments', 'savings_goals')").use { c ->
            assertEquals(3, c.count)
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }
}
