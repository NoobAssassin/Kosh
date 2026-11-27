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
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.analytics.InvestmentMath
import com.example.domain.export.MonthlyPdfReportData
import com.example.domain.export.PdfReportGenerator
import com.example.domain.importers.StatementImporter
import com.example.domain.models.BankAccountType
import com.example.domain.models.DetectionSource
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.InvestmentType
import com.example.domain.models.LoanType
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.NetWorthSummary
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KoshFeaturesTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository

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
    fun `splits settlement and loan emi and credit card bill update balances atomically`() = runTest {
        repository.ensureDefaultsSeeded()
        val now = System.currentTimeMillis()

        repository.upsertAccountAlias(
            AccountAliasEntity(
                id = "bank_1",
                displayName = "HDFC Salary",
                bankName = "HDFC",
                maskedAccountSuffix = "9001",
                accountType = BankAccountType.SALARY,
                currentBalancePaise = 50_000_00L,
                isDefault = true,
                createdAt = now,
                updatedAt = now
            )
        )
        repository.upsertAccountAlias(
            AccountAliasEntity(
                id = "card_1",
                displayName = "Axis RuPay CC",
                bankName = "Axis",
                maskedAccountSuffix = "4412",
                accountType = BankAccountType.CREDIT_CARD,
                currentBalancePaise = -8_000_00L,
                creditLimitPaise = 100_000_00L,
                billingDayOfMonth = 15,
                dueDayOfMonth = 5,
                createdAt = now,
                updatedAt = now
            )
        )

        // Credit card bill payment ₹8,000
        val ccBillTx = repository.payCreditCardBill("bank_1", "card_1", 8_000_00L, "Full statement")
        assertNotNull(ccBillTx)
        assertEquals(42_000_00L, repository.getAccountAliasById("bank_1")!!.currentBalancePaise)
        assertEquals(0L, repository.getAccountAliasById("card_1")!!.currentBalancePaise)

        // Loan EMI payment ₹5,000
        repository.upsertLoan(
            LoanLiabilityEntity(
                id = "loan_1",
                name = "Car Loan",
                lenderName = "HDFC Bank",
                type = LoanType.CAR_LOAN,
                principalPaise = 500_000_00L,
                outstandingPaise = 200_000_00L,
                emiPaise = 5_000_00L,
                interestRatePercent = 8.9f,
                nextDueDate = now + 86_400_000L,
                linkedAccountId = "bank_1",
                createdAt = now,
                updatedAt = now
            )
        )
        repository.recordLoanEmiPayment("loan_1", 5_000_00L, "bank_1")
        assertEquals(37_000_00L, repository.getAccountAliasById("bank_1")!!.currentBalancePaise)
        assertEquals(195_000_00L, repository.getLoanById("loan_1")!!.outstandingPaise)

        // Split IOU partial & full settlement
        repository.upsertSplit(
            SplitRecordEntity(
                id = "split_1",
                personName = "Rohan",
                direction = SplitDirection.LENT,
                totalAmountPaise = 2_000_00L,
                settledAmountPaise = 0L,
                accountId = "bank_1",
                notes = "Goa dinner",
                isSettled = false,
                createdAt = now,
                updatedAt = now
            )
        )
        repository.settleSplit("split_1", 1_000_00L, "bank_1")
        var split = repository.getSplitById("split_1")!!
        assertFalse(split.isSettled)
        assertEquals(1_000_00L, split.settledAmountPaise)
        assertEquals(38_000_00L, repository.getAccountAliasById("bank_1")!!.currentBalancePaise)

        repository.settleSplit("split_1", 1_000_00L, "bank_1")
        split = repository.getSplitById("split_1")!!
        assertTrue(split.isSettled)
        assertEquals(2_000_00L, split.settledAmountPaise)
        assertEquals(39_000_00L, repository.getAccountAliasById("bank_1")!!.currentBalancePaise)
    }

    @Test
    fun `investment math calculates cagr and target allocation deltas`() {
        val now = System.currentTimeMillis()
        val oneYearAgo = now - (365.25 * 24 * 60 * 60 * 1000.0).toLong()
        val sip = InvestmentEntity(
            id = "inv_1",
            name = "Nifty Index SIP",
            type = InvestmentType.SIP,
            investedPaise = 100_000_00L,
            currentValuePaise = 115_000_00L,
            frequency = InvestmentFrequency.MONTHLY,
            createdAt = oneYearAgo,
            updatedAt = now
        )
        val cagr = InvestmentMath.calculateCagrPercent(sip, now)
        assertNotNull(cagr)
        assertEquals(15.0, cagr!!, 0.5)

        val targets = InvestmentMath.decodeTargets("")
        val encoded = InvestmentMath.encodeTargets(targets)
        val decoded = InvestmentMath.decodeTargets(encoded)
        assertEquals(40f, decoded[InvestmentType.SIP] ?: 0f, 0.01f)

        val slices = InvestmentMath.buildAssetAllocationComparison(listOf(sip), decoded)
        val sipSlice = slices.first { it.type == InvestmentType.SIP }
        assertEquals(100f, sipSlice.actualPercent, 0.1f)
        assertEquals(60f, sipSlice.deltaPercent, 0.1f)
    }

    @Test
    fun `csv statement importer parses rows and flags duplicates`() = runTest {
        repository.ensureDefaultsSeeded()
        val categories = repository.getAllCategoriesOnce()
        val now = java.time.LocalDate.of(2026, 11, 20)
            .atTime(12, 0)
            .atZone(java.time.ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val existing = listOf(
            TransactionEntity(
                id = "ex_1",
                amountPaise = 49900L,
                merchantName = "Swiggy",
                categoryId = DefaultCategorySeeder.CAT_FOOD,
                transactionDirection = TransactionDirection.DEBIT,
                transactionType = TransactionType.EXPENSE,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Google Pay",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                transactionReference = "412345678901",
                timestamp = now,
                createdAt = now,
                updatedAt = now
            )
        )

        val csv = """
            Date,Narration,Debit,Credit,Ref
            20/11/2026,UPI/412345678901/SWIGGY,499.00,,412345678901
            21/11/2026,SALARY ACME TECH,,85000.00,998877665544
        """.trimIndent()

        val preview = StatementImporter().parseCsv(csv, existing, categories, emptyList())
        assertEquals(2, preview.rows.size)
        assertTrue(preview.rows[0].isDuplicate)
        assertFalse(preview.rows[0].selected)
        assertFalse(preview.rows[1].isDuplicate)
        assertTrue(preview.rows[1].selected)
        assertEquals(TransactionDirection.CREDIT, preview.rows[1].direction)
        assertEquals(85_000_00L, preview.rows[1].amountPaise)
    }

    @Test
    fun `net worth needs wants future math and migration 3 to 4 upgrade schema`() {
        val netWorth = NetWorthSummary(
            bankBalancesPaise = 50_000_00L,
            investmentsValuePaise = 200_000_00L,
            savingsCorpusPaise = 30_000_00L,
            receivablesPaise = 2_000_00L,
            liabilitiesPaise = 10_000_00L
        )
        assertEquals(282_000_00L, netWorth.totalAssetsPaise)
        assertEquals(272_000_00L, netWorth.netWorthPaise)

        val nwf = NeedsWantsFutureSummary(
            needsPaise = 50_000_00L,
            wantsPaise = 30_000_00L,
            futurePaise = 20_000_00L,
            baseIncomePaise = 100_000_00L
        )
        assertEquals(50f, nwf.needsPercent, 0.01f)
        assertEquals(30f, nwf.wantsPercent, 0.01f)
        assertEquals(20f, nwf.futurePercent, 0.01f)

        val reportData = MonthlyPdfReportData(
            year = 2026,
            month = 11,
            totalIncomePaise = 100_000_00L,
            totalExpensePaise = 80_000_00L,
            monthlyInvestedPaise = 15_000_00L,
            monthlySavedPaise = 5_000_00L,
            netWorth = netWorth,
            needsWantsFuture = nwf,
            topCategories = emptyList(),
            accounts = emptyList()
        )
        assertEquals(2026, reportData.year)

        val dbName = "migration_3_4_test_db"
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS transactions (id TEXT NOT NULL PRIMARY KEY, amountPaise INTEGER NOT NULL, merchantName TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS categories (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS account_aliases (id TEXT NOT NULL PRIMARY KEY, displayName TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        DatabaseMigrations.MIGRATION_3_4.migrate(rawDb)
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('loan_liabilities', 'split_records')").use { c ->
            assertEquals(2, c.count)
        }
        rawDb.close()
        context.deleteDatabase(dbName)
    }
}
