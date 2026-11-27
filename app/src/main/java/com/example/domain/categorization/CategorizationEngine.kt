package com.example.domain.categorization

import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.CategoryEntity
import com.example.data.entities.MerchantEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.models.CategoryType
import com.example.domain.models.MatchRule
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus

data class CategorySuggestionResult(
    val primaryCategory: CategoryEntity,
    val quickActionCategories: List<CategoryEntity>,
    val confidence: Float,
    val matchedRule: MerchantEntity? = null
)

class CategorizationEngine {

    private val keywordRules: List<Pair<List<String>, String>> = listOf(
        listOf("zomato", "swiggy", "restaurant", "cafe", "coffee", "starbucks", "dominos", "pizza", "burger", "biryani", "bakery", "chai", "dhaba", "kitchen", "eats", "food") to DefaultCategorySeeder.CAT_FOOD,
        listOf("bigbasket", "blinkit", "zepto", "instamart", "dmart", "reliance fresh", "more supermarket", "grocery", "kirana", "supermarket", "vegetables", "dairy", "milk") to DefaultCategorySeeder.CAT_GROCERIES,
        listOf("indian oil", "iocl", "hpcl", "bpcl", "bharat petroleum", "petrol", "diesel", "fuel", "shell", "uber", "ola", "rapido", "metro", "fastag", "toll", "auto", "cab", "parking") to DefaultCategorySeeder.CAT_FUEL_TRANSPORT,
        listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "tatacliq", "croma", "decathlon", "ikea", "mall", "store") to DefaultCategorySeeder.CAT_SHOPPING,
        listOf("airtel", "jio", "vi ", "vodafone", "bsnl", "electricity", "bescom", "msedcl", "tata power", "adani electricity", "water bill", "gas bill", "indane", "bharatgas", "broadband", "act fibernet", "recharge", "dth", "tata play", "utility") to DefaultCategorySeeder.CAT_BILLS_UTILITIES,
        listOf("rent", "nobroker", "landlord", "house rent", "flat rent", "pg rent") to DefaultCategorySeeder.CAT_RENT,
        listOf("emi", "loan", "bajaj finserv", "hdfc loan", "icici loan", "sbi loan", "credit card bill", "cred", "repayment") to DefaultCategorySeeder.CAT_EMI_LOANS,
        listOf("insurance", "lic", "hdfc life", "icici lombard", "acko", "policybazaar", "star health", "premium") to DefaultCategorySeeder.CAT_INSURANCE,
        listOf("pharmacy", "medical", "hospital", "clinic", "apollo", "1mg", "pharmeasy", "netmeds", "medplus", "doctor", "diagnostic", "lab", "health") to DefaultCategorySeeder.CAT_MEDICAL,
        listOf("bookmyshow", "pvr", "inox", "cinema", "movie", "gaming", "playstation", "steam", "concert", "event") to DefaultCategorySeeder.CAT_ENTERTAINMENT,
        listOf("irctc", "makemytrip", "goibibo", "indigo", "air india", "vistara", "akasa", "hotel", "oyo", "redbus", "train", "flight", "travel") to DefaultCategorySeeder.CAT_TRAVEL,
        listOf("salon", "barber", "spa", "grooming", "urban company", "cosmetics", "skincare") to DefaultCategorySeeder.CAT_PERSONAL_CARE,
        listOf("school", "college", "tuition", "udemy", "coursera", "byjus", "unacademy", "books", "stationery", "exam", "university") to DefaultCategorySeeder.CAT_EDUCATION,
        listOf("netflix", "spotify", "youtube", "prime video", "hotstar", "apple", "google one", "icloud", "chatgpt", "subscription") to DefaultCategorySeeder.CAT_SUBSCRIPTIONS
    )

    fun suggest(
        merchantName: String,
        direction: TransactionDirection,
        status: TransactionStatus,
        categories: List<CategoryEntity>,
        learnedMerchants: List<MerchantEntity>
    ): CategorySuggestionResult {
        val activeCategories = categories.filter { it.isActive }
        val byId = activeCategories.associateBy { it.id }

        if (status == TransactionStatus.REFUNDED || status == TransactionStatus.REVERSED) {
            val refundCat = byId[DefaultCategorySeeder.CAT_INC_REFUND]
                ?: activeCategories.firstOrNull { it.type == CategoryType.INCOME }
                ?: fallbackUncategorised(activeCategories)
            val quick = buildQuickActions(refundCat, activeCategories, CategoryType.INCOME)
            return CategorySuggestionResult(refundCat, quick, 0.95f)
        }

        if (direction == TransactionDirection.CREDIT) {
            val normalized = ExpenseRepository.normalizeMerchantName(merchantName)
            val learned = matchMerchantRule(normalized, learnedMerchants)
            val learnedCat = learned?.preferredCategoryId?.let { byId[it] }
                ?.takeIf { it.type == CategoryType.INCOME }
            val primary = learnedCat ?: when {
                normalized.contains("salary") || normalized.contains("payroll") ->
                    byId[DefaultCategorySeeder.CAT_INC_SALARY]
                normalized.contains("refund") || normalized.contains("cashback") ->
                    byId[DefaultCategorySeeder.CAT_INC_REFUND]
                else -> byId[DefaultCategorySeeder.CAT_INC_TRANSFER]
            } ?: activeCategories.firstOrNull { it.type == CategoryType.INCOME }
                ?: fallbackUncategorised(activeCategories)

            return CategorySuggestionResult(
                primaryCategory = primary,
                quickActionCategories = buildQuickActions(primary, activeCategories, CategoryType.INCOME),
                confidence = if (learnedCat != null) 0.92f else 0.70f,
                matchedRule = learned
            )
        }

        // Expense suggestion pipeline:
        // 1. Learned merchant preferences (prioritized by correctionCount)
        val normalized = ExpenseRepository.normalizeMerchantName(merchantName)
        val learnedRule = matchMerchantRule(normalized, learnedMerchants)
        val learnedCategory = learnedRule?.preferredCategoryId?.let { byId[it] }
            ?.takeIf { it.type == CategoryType.EXPENSE }
        if (learnedCategory != null) {
            return CategorySuggestionResult(
                primaryCategory = learnedCategory,
                quickActionCategories = buildQuickActions(learnedCategory, activeCategories, CategoryType.EXPENSE),
                confidence = if (learnedRule.correctionCount > 0) 0.96f else 0.88f,
                matchedRule = learnedRule
            )
        }

        // 2. Offline keyword heuristics
        val lowerMerchant = merchantName.lowercase()
        for ((keywords, catId) in keywordRules) {
            if (keywords.any { lowerMerchant.contains(it) }) {
                val cat = byId[catId]
                if (cat != null) {
                    return CategorySuggestionResult(
                        primaryCategory = cat,
                        quickActionCategories = buildQuickActions(cat, activeCategories, CategoryType.EXPENSE),
                        confidence = 0.82f
                    )
                }
            }
        }

        // 3. Context heuristic: looks like a person's name (2-3 plain words without business terms) -> Personal Transfer
        val words = normalized.split(" ").filter { it.isNotBlank() }
        val businessTerms = setOf("store", "mart", "enterprises", "traders", "ltd", "pvt", "services", "foods", "hotel", "shop", "center", "centre", "india", "pay")
        val looksLikePerson = words.size in 1..3 &&
            words.none { it in businessTerms } &&
            normalized.isNotBlank() &&
            !merchantName.contains("UPI", ignoreCase = true)

        val fallback = if (looksLikePerson) {
            byId[DefaultCategorySeeder.CAT_PERSONAL_TRANSFER]
        } else {
            null
        } ?: byId[DefaultCategorySeeder.CAT_OTHER] ?: fallbackUncategorised(activeCategories)

        return CategorySuggestionResult(
            primaryCategory = fallback,
            quickActionCategories = buildQuickActions(fallback, activeCategories, CategoryType.EXPENSE),
            confidence = 0.50f
        )
    }

    private fun matchMerchantRule(normalizedMerchant: String, rules: List<MerchantEntity>): MerchantEntity? {
        if (normalizedMerchant.isBlank()) return null
        val sorted = rules.sortedWith(
            compareByDescending<MerchantEntity> { it.correctionCount }
                .thenByDescending { it.normalizedName.length }
        )
        // Exact first
        sorted.firstOrNull { it.normalizedName == normalizedMerchant }?.let { return it }
        // Rule-based match
        return sorted.firstOrNull { rule ->
            val target = rule.normalizedName
            if (target.length < 2) return@firstOrNull false
            when (rule.matchRule) {
                MatchRule.EXACT -> normalizedMerchant == target
                MatchRule.PREFIX -> normalizedMerchant.startsWith(target)
                MatchRule.CONTAINS -> normalizedMerchant.contains(target) || target.contains(normalizedMerchant)
            }
        }
    }

    private fun buildQuickActions(
        primary: CategoryEntity,
        allActive: List<CategoryEntity>,
        type: CategoryType
    ): List<CategoryEntity> {
        val pool = allActive.filter { it.type == type }
        val result = mutableListOf(primary)
        val secondaryDefaults = if (type == CategoryType.EXPENSE) {
            listOf(
                DefaultCategorySeeder.CAT_FOOD,
                DefaultCategorySeeder.CAT_GROCERIES,
                DefaultCategorySeeder.CAT_SHOPPING,
                DefaultCategorySeeder.CAT_PERSONAL_TRANSFER,
                DefaultCategorySeeder.CAT_OTHER
            )
        } else {
            listOf(
                DefaultCategorySeeder.CAT_INC_TRANSFER,
                DefaultCategorySeeder.CAT_INC_REFUND,
                DefaultCategorySeeder.CAT_INC_OTHER
            )
        }
        for (id in secondaryDefaults) {
            if (result.size >= 2) break
            val candidate = pool.firstOrNull { it.id == id && it.id != primary.id }
            if (candidate != null) result.add(candidate)
        }
        if (result.size < 2) {
            pool.firstOrNull { it.id != primary.id }?.let { result.add(it) }
        }
        return result.take(2)
    }

    private fun fallbackUncategorised(activeCategories: List<CategoryEntity>): CategoryEntity {
        return activeCategories.firstOrNull { it.id == DefaultCategorySeeder.CAT_UNCATEGORISED }
            ?: activeCategories.firstOrNull()
            ?: CategoryEntity(
                id = DefaultCategorySeeder.CAT_UNCATEGORISED,
                name = "Uncategorised",
                type = CategoryType.EXPENSE,
                icon = "help_outline",
                colour = 0xFF94A3B8,
                isDefault = true,
                isActive = true,
                sortOrder = 99,
                createdAt = System.currentTimeMillis()
            )
    }
}
