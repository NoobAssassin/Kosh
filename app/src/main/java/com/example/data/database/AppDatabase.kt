package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.AccountAliasDao
import com.example.data.dao.BackupMetadataDao
import com.example.data.dao.BudgetDao
import com.example.data.dao.CategoryDao
import com.example.data.dao.DetectionEventDao
import com.example.data.dao.IdealExpenseCapDao
import com.example.data.dao.InvestmentDao
import com.example.data.dao.LoanLiabilityDao
import com.example.data.dao.MerchantDao
import com.example.data.dao.RecurringExpenseDao
import com.example.data.dao.SavingsGoalDao
import com.example.data.dao.SplitRecordDao
import com.example.data.dao.TransactionDao
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.BackupMetadataEntity
import com.example.data.entities.BudgetEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.DetectionEventEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.MerchantEntity
import com.example.data.entities.RecurringExpenseEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        MerchantEntity::class,
        DetectionEventEntity::class,
        AccountAliasEntity::class,
        BudgetEntity::class,
        RecurringExpenseEntity::class,
        BackupMetadataEntity::class,
        IdealExpenseCapEntity::class,
        InvestmentEntity::class,
        SavingsGoalEntity::class,
        LoanLiabilityEntity::class,
        SplitRecordEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(DatabaseConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun merchantDao(): MerchantDao
    abstract fun detectionEventDao(): DetectionEventDao
    abstract fun accountAliasDao(): AccountAliasDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringExpenseDao(): RecurringExpenseDao
    abstract fun backupMetadataDao(): BackupMetadataDao
    abstract fun idealExpenseCapDao(): IdealExpenseCapDao
    abstract fun investmentDao(): InvestmentDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun loanLiabilityDao(): LoanLiabilityDao
    abstract fun splitRecordDao(): SplitRecordDao

    companion object {
        const val DATABASE_NAME = "upi_expense_manager.db"

        fun build(context: Context): AppDatabase {
            lateinit var database: AppDatabase
            database = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(
                    DatabaseMigrations.MIGRATION_1_2,
                    DatabaseMigrations.MIGRATION_2_3,
                    DatabaseMigrations.MIGRATION_3_4
                )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            seedDefaults(database)
                        }
                    }
                })
                .build()
            return database
        }

        suspend fun seedDefaults(db: AppDatabase) {
            val now = System.currentTimeMillis()
            db.categoryDao().insertIgnoreAll(DefaultCategorySeeder.defaultCategories(now))
            db.merchantDao().insertIgnoreAll(DefaultCategorySeeder.starterMerchantRules(now))
        }
    }
}
