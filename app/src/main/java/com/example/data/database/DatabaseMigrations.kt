package com.example.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    /**
     * Schema migration v1 -> v2:
     * Adds warningThresholdPercent to budgets and checksum verification field to backup_metadata.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE budgets ADD COLUMN warningThresholdPercent INTEGER NOT NULL DEFAULT 80"
            )
            db.execSQL(
                "ALTER TABLE backup_metadata ADD COLUMN checksum TEXT"
            )
        }
    }

    /**
     * Schema migration v2 -> v3:
     * Adds bank account balance/type fields, transaction accountId/toAccountId links,
     * ideal_expense_caps, investments, and savings_goals tables.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN accountId TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN toAccountId TEXT")

            db.execSQL("ALTER TABLE account_aliases ADD COLUMN accountType TEXT NOT NULL DEFAULT 'SAVINGS'")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN currentBalancePaise INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN colorHex INTEGER NOT NULL DEFAULT 4281794723")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS ideal_expense_caps (" +
                    "categoryId TEXT NOT NULL PRIMARY KEY, " +
                    "targetPercent REAL NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS investments (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "name TEXT NOT NULL, " +
                    "type TEXT NOT NULL, " +
                    "investedPaise INTEGER NOT NULL, " +
                    "currentValuePaise INTEGER NOT NULL, " +
                    "installmentPaise INTEGER NOT NULL DEFAULT 0, " +
                    "frequency TEXT NOT NULL DEFAULT 'MONTHLY', " +
                    "nextDueDate INTEGER, " +
                    "accountId TEXT, " +
                    "folioOrPolicyNumber TEXT, " +
                    "notes TEXT, " +
                    "isActive INTEGER NOT NULL DEFAULT 1, " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_investments_type ON investments(type)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_investments_nextDueDate ON investments(nextDueDate)")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS savings_goals (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "name TEXT NOT NULL, " +
                    "categoryLabel TEXT NOT NULL DEFAULT 'General', " +
                    "targetPaise INTEGER NOT NULL, " +
                    "savedPaise INTEGER NOT NULL DEFAULT 0, " +
                    "monthlyTargetPaise INTEGER NOT NULL DEFAULT 0, " +
                    "targetDateMillis INTEGER, " +
                    "linkedAccountId TEXT, " +
                    "colorHex INTEGER NOT NULL DEFAULT 4279079048, " +
                    "notes TEXT, " +
                    "isCompleted INTEGER NOT NULL DEFAULT 0, " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_savings_goals_isCompleted ON savings_goals(isCompleted)")
        }
    }

    /**
     * Schema migration v3 -> v4:
     * Adds transaction tags/receipts, category 50/30/20 buckets, credit card billing/limit fields,
     * loan_liabilities, and split_records tables.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE transactions ADD COLUMN tagsCsv TEXT")
            db.execSQL("ALTER TABLE transactions ADD COLUMN receiptUri TEXT")

            db.execSQL("ALTER TABLE categories ADD COLUMN bucket TEXT NOT NULL DEFAULT 'WANTS'")

            db.execSQL("ALTER TABLE account_aliases ADD COLUMN creditLimitPaise INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN billingDayOfMonth INTEGER")
            db.execSQL("ALTER TABLE account_aliases ADD COLUMN dueDayOfMonth INTEGER")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS loan_liabilities (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "name TEXT NOT NULL, " +
                    "lenderName TEXT NOT NULL, " +
                    "type TEXT NOT NULL DEFAULT 'PERSONAL_LOAN', " +
                    "principalPaise INTEGER NOT NULL, " +
                    "outstandingPaise INTEGER NOT NULL, " +
                    "emiPaise INTEGER NOT NULL DEFAULT 0, " +
                    "interestRatePercent REAL NOT NULL DEFAULT 0, " +
                    "nextDueDate INTEGER, " +
                    "linkedAccountId TEXT, " +
                    "notes TEXT, " +
                    "isActive INTEGER NOT NULL DEFAULT 1, " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_loan_liabilities_isActive ON loan_liabilities(isActive)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_loan_liabilities_nextDueDate ON loan_liabilities(nextDueDate)")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS split_records (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "transactionId TEXT, " +
                    "personName TEXT NOT NULL, " +
                    "direction TEXT NOT NULL DEFAULT 'LENT', " +
                    "totalAmountPaise INTEGER NOT NULL, " +
                    "settledAmountPaise INTEGER NOT NULL DEFAULT 0, " +
                    "accountId TEXT, " +
                    "notes TEXT, " +
                    "isSettled INTEGER NOT NULL DEFAULT 0, " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_split_records_isSettled ON split_records(isSettled)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_split_records_transactionId ON split_records(transactionId)")
        }
    }
}
