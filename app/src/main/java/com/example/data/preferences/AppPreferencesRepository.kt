package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.detection.paymentparsers.SupportedAppsRegistry
import com.example.domain.models.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "upi_expense_prefs")

@Serializable
data class AppSettingsState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboardingCompleted: Boolean = false,
    val selectedPaymentApps: Set<String> = SupportedAppsRegistry.defaultUpiPackageNames(),
    val selectedSmsApps: Set<String> = SupportedAppsRegistry.defaultSmsPackageNames(),
    val smsDetectionEnabled: Boolean = true,
    val merchantLearningEnabled: Boolean = true,
    val categorizationNotificationsEnabled: Boolean = true,
    val budgetWarningNotificationsEnabled: Boolean = true,
    val recurringReminderNotificationsEnabled: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val connectedGoogleEmail: String? = null,
    val autoBackupEnabled: Boolean = false,
    val wifiOnlyBackup: Boolean = true,
    val lastSuccessfulDetectionTimestamp: Long? = null,
    val lastBackupTimestamp: Long? = null,
    val googleOAuthWebClientId: String = "",
    val expectedMonthlyIncomePaise: Long = 0L,
    val useDynamicColor: Boolean = true,
    val investmentTargetsJson: String = ""
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SELECTED_PAYMENT_APPS = stringSetPreferencesKey("selected_payment_apps")
        val SELECTED_SMS_APPS = stringSetPreferencesKey("selected_sms_apps")
        val SMS_DETECTION_ENABLED = booleanPreferencesKey("sms_detection_enabled")
        val MERCHANT_LEARNING_ENABLED = booleanPreferencesKey("merchant_learning_enabled")
        val CATEGORIZATION_NOTIFS_ENABLED = booleanPreferencesKey("categorization_notifs_enabled")
        val BUDGET_WARNING_NOTIFS_ENABLED = booleanPreferencesKey("budget_warning_notifs_enabled")
        val RECURRING_REMINDERS_ENABLED = booleanPreferencesKey("recurring_reminders_enabled")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val CONNECTED_GOOGLE_EMAIL = stringPreferencesKey("connected_google_email")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val WIFI_ONLY_BACKUP = booleanPreferencesKey("wifi_only_backup")
        val LAST_DETECTION_TS = longPreferencesKey("last_detection_ts")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_ts")
        val GOOGLE_OAUTH_WEB_CLIENT_ID = stringPreferencesKey("google_oauth_web_client_id")
        val EXPECTED_MONTHLY_INCOME_PAISE = longPreferencesKey("expected_monthly_income_paise")
        val WHATSAPP_MIGRATED_V1 = booleanPreferencesKey("whatsapp_apps_migrated_v1")
        val FINTECH_MIGRATED_V2 = booleanPreferencesKey("fintech_apps_migrated_v2")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val INVESTMENT_TARGETS_JSON = stringPreferencesKey("investment_targets_json")
    }

    val settingsFlow: Flow<AppSettingsState> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        val buildClientId = runCatching {
            BuildConfig::class.java.getField("GOOGLE_OAUTH_WEB_CLIENT_ID").get(null) as? String
        }.getOrNull().orEmpty()
        val defaultWebClientId = runCatching {
            context.getString(com.example.R.string.default_web_client_id)
        }.getOrNull().orEmpty()
        val storedClientId = prefs[Keys.GOOGLE_OAUTH_WEB_CLIENT_ID].orEmpty()
        val whatsappMigrated = prefs[Keys.WHATSAPP_MIGRATED_V1] ?: false
        val baseSelectedPaymentApps = prefs[Keys.SELECTED_PAYMENT_APPS]
            ?: SupportedAppsRegistry.defaultUpiPackageNames()
        val effectivePaymentApps = if (whatsappMigrated) {
            baseSelectedPaymentApps
        } else {
            baseSelectedPaymentApps + setOf(
                SupportedAppsRegistry.PKG_WHATSAPP,
                SupportedAppsRegistry.PKG_WHATSAPP_BUSINESS
            )
        }

        val fintechMigrated = prefs[Keys.FINTECH_MIGRATED_V2] ?: false
        val effectiveWithFintech = if (fintechMigrated) {
            effectivePaymentApps
        } else {
            effectivePaymentApps + SupportedAppsRegistry.defaultUpiPackageNames()
        }

        AppSettingsState(
            themeMode = themeMode,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            selectedPaymentApps = effectiveWithFintech,
            selectedSmsApps = prefs[Keys.SELECTED_SMS_APPS]
                ?: SupportedAppsRegistry.defaultSmsPackageNames(),
            smsDetectionEnabled = prefs[Keys.SMS_DETECTION_ENABLED] ?: true,
            merchantLearningEnabled = prefs[Keys.MERCHANT_LEARNING_ENABLED] ?: true,
            categorizationNotificationsEnabled = prefs[Keys.CATEGORIZATION_NOTIFS_ENABLED] ?: true,
            budgetWarningNotificationsEnabled = prefs[Keys.BUDGET_WARNING_NOTIFS_ENABLED] ?: true,
            recurringReminderNotificationsEnabled = prefs[Keys.RECURRING_REMINDERS_ENABLED] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            connectedGoogleEmail = prefs[Keys.CONNECTED_GOOGLE_EMAIL]?.takeIf { it.isNotBlank() },
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
            wifiOnlyBackup = prefs[Keys.WIFI_ONLY_BACKUP] ?: true,
            lastSuccessfulDetectionTimestamp = prefs[Keys.LAST_DETECTION_TS],
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TS],
            googleOAuthWebClientId = storedClientId.ifBlank { defaultWebClientId.ifBlank { buildClientId } },
            expectedMonthlyIncomePaise = prefs[Keys.EXPECTED_MONTHLY_INCOME_PAISE] ?: 0L,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: true,
            investmentTargetsJson = prefs[Keys.INVESTMENT_TARGETS_JSON].orEmpty()
        )
    }

    suspend fun currentSettings(): AppSettingsState = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun togglePaymentApp(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val whatsappMigrated = prefs[Keys.WHATSAPP_MIGRATED_V1] ?: false
            val fintechMigrated = prefs[Keys.FINTECH_MIGRATED_V2] ?: false
            val seed = prefs[Keys.SELECTED_PAYMENT_APPS]
                ?: SupportedAppsRegistry.defaultUpiPackageNames()
            val current = if (whatsappMigrated && fintechMigrated) {
                seed.toMutableSet()
            } else {
                (seed + SupportedAppsRegistry.defaultUpiPackageNames()).toMutableSet()
            }
            if (enabled) current.add(packageName) else current.remove(packageName)
            prefs[Keys.SELECTED_PAYMENT_APPS] = current
            prefs[Keys.WHATSAPP_MIGRATED_V1] = true
            prefs[Keys.FINTECH_MIGRATED_V2] = true
        }
    }

    suspend fun toggleSmsApp(packageName: String, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.SELECTED_SMS_APPS]
                ?: SupportedAppsRegistry.defaultSmsPackageNames()).toMutableSet()
            if (enabled) current.add(packageName) else current.remove(packageName)
            prefs[Keys.SELECTED_SMS_APPS] = current
        }
    }

    suspend fun setSmsDetectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMS_DETECTION_ENABLED] = enabled }
    }

    suspend fun setMerchantLearningEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MERCHANT_LEARNING_ENABLED] = enabled }
    }

    suspend fun setCategorizationNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CATEGORIZATION_NOTIFS_ENABLED] = enabled }
    }

    suspend fun setBudgetWarningNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BUDGET_WARNING_NOTIFS_ENABLED] = enabled }
    }

    suspend fun setRecurringReminderNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RECURRING_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setConnectedGoogleEmail(email: String?) {
        context.dataStore.edit { prefs ->
            if (email.isNullOrBlank()) {
                prefs.remove(Keys.CONNECTED_GOOGLE_EMAIL)
            } else {
                prefs[Keys.CONNECTED_GOOGLE_EMAIL] = email.trim()
            }
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun setWifiOnlyBackup(wifiOnly: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY_BACKUP] = wifiOnly }
    }

    suspend fun updateLastSuccessfulDetection(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_DETECTION_TS] = timestamp }
    }

    suspend fun updateLastBackupTimestamp(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_BACKUP_TS] = timestamp }
    }

    suspend fun setGoogleOAuthWebClientId(clientId: String) {
        context.dataStore.edit { it[Keys.GOOGLE_OAUTH_WEB_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setExpectedMonthlyIncomePaise(paise: Long) {
        context.dataStore.edit { it[Keys.EXPECTED_MONTHLY_INCOME_PAISE] = paise.coerceAtLeast(0L) }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setInvestmentTargetsJson(json: String) {
        context.dataStore.edit { it[Keys.INVESTMENT_TARGETS_JSON] = json }
    }

    suspend fun restorePreferences(snapshot: AppSettingsState) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = snapshot.themeMode.name
            prefs[Keys.SMS_DETECTION_ENABLED] = snapshot.smsDetectionEnabled
            prefs[Keys.MERCHANT_LEARNING_ENABLED] = snapshot.merchantLearningEnabled
            prefs[Keys.CATEGORIZATION_NOTIFS_ENABLED] = snapshot.categorizationNotificationsEnabled
            prefs[Keys.BUDGET_WARNING_NOTIFS_ENABLED] = snapshot.budgetWarningNotificationsEnabled
            prefs[Keys.RECURRING_REMINDERS_ENABLED] = snapshot.recurringReminderNotificationsEnabled
            prefs[Keys.WIFI_ONLY_BACKUP] = snapshot.wifiOnlyBackup
            prefs[Keys.EXPECTED_MONTHLY_INCOME_PAISE] = snapshot.expectedMonthlyIncomePaise
            prefs[Keys.USE_DYNAMIC_COLOR] = snapshot.useDynamicColor
            if (snapshot.investmentTargetsJson.isNotBlank()) {
                prefs[Keys.INVESTMENT_TARGETS_JSON] = snapshot.investmentTargetsJson
            }
            if (snapshot.selectedPaymentApps.isNotEmpty()) {
                prefs[Keys.SELECTED_PAYMENT_APPS] = snapshot.selectedPaymentApps
            }
            if (snapshot.selectedSmsApps.isNotEmpty()) {
                prefs[Keys.SELECTED_SMS_APPS] = snapshot.selectedSmsApps
            }
        }
    }
}
