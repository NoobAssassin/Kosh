package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector

object CategoryIconMapper {
    val availableIcons: List<Pair<String, String>> = listOf(
        "restaurant" to "Food",
        "shopping_basket" to "Groceries",
        "local_gas_station" to "Fuel",
        "shopping_bag" to "Shopping",
        "receipt_long" to "Bills",
        "home" to "Rent",
        "account_balance" to "Bank / EMI",
        "verified_user" to "Insurance",
        "medical_services" to "Medical",
        "movie" to "Entertainment",
        "flight" to "Travel",
        "spa" to "Personal Care",
        "school" to "Education",
        "swap_horiz" to "Transfer",
        "autorenew" to "Subscriptions",
        "payments" to "Salary",
        "replay" to "Refund",
        "trending_up" to "Income",
        "category" to "Other"
    )

    fun iconForKey(key: String?): ImageVector = when (key) {
        "restaurant" -> Icons.Filled.Restaurant
        "shopping_basket" -> Icons.Filled.ShoppingBasket
        "local_gas_station" -> Icons.Filled.LocalGasStation
        "shopping_bag" -> Icons.Filled.ShoppingBag
        "receipt_long" -> Icons.AutoMirrored.Filled.ReceiptLong
        "home" -> Icons.Filled.Home
        "account_balance" -> Icons.Filled.AccountBalance
        "verified_user" -> Icons.Filled.VerifiedUser
        "medical_services" -> Icons.Filled.MedicalServices
        "movie" -> Icons.Filled.Movie
        "flight" -> Icons.Filled.Flight
        "spa" -> Icons.Filled.Spa
        "school" -> Icons.Filled.School
        "swap_horiz" -> Icons.Filled.SwapHoriz
        "autorenew" -> Icons.Filled.Autorenew
        "payments" -> Icons.Filled.Payments
        "replay" -> Icons.Filled.Replay
        "call_received" -> Icons.AutoMirrored.Filled.CallReceived
        "trending_up" -> Icons.AutoMirrored.Filled.TrendingUp
        "help_outline" -> Icons.AutoMirrored.Filled.HelpOutline
        else -> Icons.Filled.Category
    }
}
