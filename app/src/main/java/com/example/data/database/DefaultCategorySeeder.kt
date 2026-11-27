package com.example.data.database

import com.example.data.entities.CategoryEntity
import com.example.data.entities.MerchantEntity
import com.example.domain.models.BudgetBucket
import com.example.domain.models.CategoryType
import com.example.domain.models.MatchRule

object DefaultCategorySeeder {

    const val CAT_FOOD = "cat_food_restaurants"
    const val CAT_GROCERIES = "cat_groceries"
    const val CAT_FUEL_TRANSPORT = "cat_fuel_transport"
    const val CAT_SHOPPING = "cat_shopping"
    const val CAT_BILLS_UTILITIES = "cat_bills_utilities"
    const val CAT_RENT = "cat_rent"
    const val CAT_EMI_LOANS = "cat_emi_loans"
    const val CAT_INSURANCE = "cat_insurance"
    const val CAT_MEDICAL = "cat_medical_healthcare"
    const val CAT_ENTERTAINMENT = "cat_entertainment"
    const val CAT_TRAVEL = "cat_travel"
    const val CAT_PERSONAL_CARE = "cat_personal_care"
    const val CAT_EDUCATION = "cat_education"
    const val CAT_PERSONAL_TRANSFER = "cat_personal_transfer"
    const val CAT_SUBSCRIPTIONS = "cat_subscriptions"
    const val CAT_OTHER = "cat_other"
    const val CAT_UNCATEGORISED = "cat_uncategorised"

    const val CAT_INC_SALARY = "cat_inc_salary"
    const val CAT_INC_REFUND = "cat_inc_refund"
    const val CAT_INC_TRANSFER = "cat_inc_personal_transfer"
    const val CAT_INC_OTHER = "cat_inc_other"

    fun defaultCategories(now: Long = System.currentTimeMillis()): List<CategoryEntity> = listOf(
        CategoryEntity(CAT_FOOD, "Food & Restaurants", CategoryType.EXPENSE, "restaurant", 0xFFEA580C, true, true, 1, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_GROCERIES, "Groceries", CategoryType.EXPENSE, "shopping_basket", 0xFF16A34A, true, true, 2, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_FUEL_TRANSPORT, "Fuel & Transport", CategoryType.EXPENSE, "local_gas_station", 0xFF0284C7, true, true, 3, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_SHOPPING, "Shopping", CategoryType.EXPENSE, "shopping_bag", 0xFF9333EA, true, true, 4, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_BILLS_UTILITIES, "Bills & Utilities", CategoryType.EXPENSE, "receipt_long", 0xFFD97706, true, true, 5, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_RENT, "Rent", CategoryType.EXPENSE, "home", 0xFF4F46E5, true, true, 6, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_EMI_LOANS, "EMI & Loans", CategoryType.EXPENSE, "account_balance", 0xFFDC2626, true, true, 7, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_INSURANCE, "Insurance", CategoryType.EXPENSE, "verified_user", 0xFF0D9488, true, true, 8, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_MEDICAL, "Medical & Healthcare", CategoryType.EXPENSE, "medical_services", 0xFFE11D48, true, true, 9, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_ENTERTAINMENT, "Entertainment", CategoryType.EXPENSE, "movie", 0xFFDB2777, true, true, 10, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_TRAVEL, "Travel", CategoryType.EXPENSE, "flight", 0xFF2563EB, true, true, 11, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_PERSONAL_CARE, "Personal Care", CategoryType.EXPENSE, "spa", 0xFF7C3AED, true, true, 12, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_EDUCATION, "Education", CategoryType.EXPENSE, "school", 0xFF0891B2, true, true, 13, now, BudgetBucket.NEEDS),
        CategoryEntity(CAT_PERSONAL_TRANSFER, "Personal Transfer", CategoryType.EXPENSE, "swap_horiz", 0xFF475569, true, true, 14, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_SUBSCRIPTIONS, "Subscriptions", CategoryType.EXPENSE, "autorenew", 0xFF6366F1, true, true, 15, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_OTHER, "Other", CategoryType.EXPENSE, "category", 0xFF64748B, true, true, 16, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_UNCATEGORISED, "Uncategorised", CategoryType.EXPENSE, "help_outline", 0xFF94A3B8, true, true, 17, now, BudgetBucket.WANTS),

        // Income Categories
        CategoryEntity(CAT_INC_SALARY, "Salary", CategoryType.INCOME, "payments", 0xFF059669, true, true, 101, now, BudgetBucket.SAVINGS_INVESTING),
        CategoryEntity(CAT_INC_REFUND, "Refund", CategoryType.INCOME, "replay", 0xFF0D9488, true, true, 102, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_INC_TRANSFER, "Personal Transfer Received", CategoryType.INCOME, "call_received", 0xFF10B981, true, true, 103, now, BudgetBucket.WANTS),
        CategoryEntity(CAT_INC_OTHER, "Other Income", CategoryType.INCOME, "trending_up", 0xFF16A34A, true, true, 104, now, BudgetBucket.SAVINGS_INVESTING)
    )

    fun starterMerchantRules(now: Long = System.currentTimeMillis()): List<MerchantEntity> = listOf(
        MerchantEntity("rule_zomato", "zomato", "Zomato", CAT_FOOD, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_swiggy", "swiggy", "Swiggy", CAT_FOOD, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_bigbasket", "bigbasket", "BigBasket", CAT_GROCERIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_blinkit", "blinkit", "Blinkit", CAT_GROCERIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_zepto", "zepto", "Zepto", CAT_GROCERIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_dmart", "dmart", "DMart", CAT_GROCERIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_indianoil", "indian oil", "Indian Oil", CAT_FUEL_TRANSPORT, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_hpcl", "hpcl", "HPCL", CAT_FUEL_TRANSPORT, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_uber", "uber", "Uber", CAT_FUEL_TRANSPORT, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_ola", "ola", "Ola", CAT_FUEL_TRANSPORT, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_amazon", "amazon", "Amazon", CAT_SHOPPING, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_flipkart", "flipkart", "Flipkart", CAT_SHOPPING, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_airtel", "airtel", "Airtel", CAT_BILLS_UTILITIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_jio", "jio", "Jio", CAT_BILLS_UTILITIES, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_netflix", "netflix", "Netflix", CAT_SUBSCRIPTIONS, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_spotify", "spotify", "Spotify", CAT_SUBSCRIPTIONS, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_apollo", "apollo", "Apollo Pharmacy", CAT_MEDICAL, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_1mg", "1mg", "Tata 1mg", CAT_MEDICAL, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_bookmyshow", "bookmyshow", "BookMyShow", CAT_ENTERTAINMENT, null, MatchRule.CONTAINS, 0, now, now),
        MerchantEntity("rule_irctc", "irctc", "IRCTC", CAT_TRAVEL, null, MatchRule.CONTAINS, 0, now, now)
    )
}
