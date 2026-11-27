package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.app.UpiExpenseRootApp
import com.example.ui.theme.UpiExpenseTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiNavigationAndScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `onboarding transitions to dashboard and bottom tabs navigate cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = AppContainer(context)
        runBlocking {
            container.repository.ensureDefaultsSeeded()
            container.preferencesRepository.setOnboardingCompleted(false)
        }

        composeRule.setContent {
            UpiExpenseTheme {
                UpiExpenseRootApp(
                    container = container,
                    deepLinkTransactionId = null,
                    onDeepLinkConsumed = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Onboarding screen shows Notification Access explanation and Continue button
        composeRule.onNodeWithTag("onboarding_continue_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Dashboard empty state & summary card
        composeRule.onNodeWithTag("dashboard_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasText("No transactions recorded yet"))
        composeRule.onNodeWithText("No transactions recorded yet").assertIsDisplayed()

        // Navigate to Transactions tab
        composeRule.onNodeWithTag("nav_transactions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("transaction_search_input").assertIsDisplayed()

        // Navigate to Investments tab
        composeRule.onNodeWithTag("nav_investments").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("investments_list").assertIsDisplayed()

        // Navigate to Savings tab
        composeRule.onNodeWithTag("nav_savings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("savings_list").assertIsDisplayed()

        // Navigate to Insights tab
        composeRule.onNodeWithTag("nav_insights").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Insights & Reports").assertIsDisplayed()

        // Navigate to Settings tab
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("diagnostics_card"))
        composeRule.onNodeWithTag("diagnostics_card").assertIsDisplayed()

        // Navigate to Bank Accounts & Self-Transfers
        composeRule.onNodeWithTag("nav_accounts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("accounts_list").assertIsDisplayed()
    }
}
