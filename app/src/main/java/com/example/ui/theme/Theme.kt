package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.models.ThemeMode

data class FinancialColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val pending: Color,
    val pendingContainer: Color,
    val investment: Color = InvestmentVioletLight,
    val investmentContainer: Color = InvestmentVioletContainerLight,
    val savings: Color = SavingsTealLight,
    val savingsContainer: Color = SavingsTealContainerLight,
    val transfer: Color = TransferBlueLight,
    val transferContainer: Color = TransferBlueContainerLight
)

val LocalFinancialColors = staticCompositionLocalOf {
    FinancialColors(
        income = IncomeGreenLight,
        incomeContainer = IncomeGreenContainerLight,
        expense = ExpenseRedLight,
        expenseContainer = ExpenseRedContainerLight,
        pending = PendingAmberLight,
        pendingContainer = PendingAmberContainerLight,
        investment = InvestmentVioletLight,
        investmentContainer = InvestmentVioletContainerLight,
        savings = SavingsTealLight,
        savingsContainer = SavingsTealContainerLight,
        transfer = TransferBlueLight,
        transferContainer = TransferBlueContainerLight
    )
}

private val AppLightColorScheme = lightColorScheme(
    primary = KoshInkPrimary,
    onPrimary = Color.White,
    primaryContainer = KoshInkContainer,
    onPrimaryContainer = KoshOnInkContainer,
    secondary = IncomeGreenLight,
    onSecondary = Color.White,
    secondaryContainer = IncomeGreenContainerLight,
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = PendingAmberLight,
    onTertiary = Color.White,
    tertiaryContainer = PendingAmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    error = ExpenseRedLight,
    onError = Color.White,
    errorContainer = ExpenseRedContainerLight,
    onErrorContainer = Color(0xFF881337),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutline
)

private val AppDarkColorScheme = darkColorScheme(
    primary = KoshDarkPrimary,
    onPrimary = KoshDarkOnPrimary,
    primaryContainer = KoshDarkContainer,
    onPrimaryContainer = KoshDarkOnContainer,
    secondary = IncomeGreenDark,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = IncomeGreenContainerDark,
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = PendingAmberDark,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = PendingAmberContainerDark,
    onTertiaryContainer = Color(0xFFFEF3C7),
    error = ExpenseRedDark,
    onError = Color(0xFF4C0519),
    errorContainer = ExpenseRedContainerDark,
    onErrorContainer = Color(0xFFFFE4E6),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutline
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun UpiExpenseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> AppDarkColorScheme
        else -> AppLightColorScheme
    }

    val financialColors = if (isDark) {
        FinancialColors(
            income = IncomeGreenDark,
            incomeContainer = IncomeGreenContainerDark,
            expense = ExpenseRedDark,
            expenseContainer = ExpenseRedContainerDark,
            pending = PendingAmberDark,
            pendingContainer = PendingAmberContainerDark,
            investment = InvestmentVioletDark,
            investmentContainer = InvestmentVioletContainerDark,
            savings = SavingsTealDark,
            savingsContainer = SavingsTealContainerDark,
            transfer = TransferBlueDark,
            transferContainer = TransferBlueContainerDark
        )
    } else {
        FinancialColors(
            income = IncomeGreenLight,
            incomeContainer = IncomeGreenContainerLight,
            expense = ExpenseRedLight,
            expenseContainer = ExpenseRedContainerLight,
            pending = PendingAmberLight,
            pendingContainer = PendingAmberContainerLight,
            investment = InvestmentVioletLight,
            investmentContainer = InvestmentVioletContainerLight,
            savings = SavingsTealLight,
            savingsContainer = SavingsTealContainerLight,
            transfer = TransferBlueLight,
            transferContainer = TransferBlueContainerLight
        )
    }

    CompositionLocalProvider(LocalFinancialColors provides financialColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
