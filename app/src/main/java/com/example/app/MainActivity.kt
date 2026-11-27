package com.example.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.app.navigation.AppRoute
import com.example.notifications.CategorizationNotificationManager
import com.example.ui.accounts.AccountsScreen
import com.example.ui.accounts.AccountsViewModel
import com.example.ui.analytics.InsightsScreen
import com.example.ui.analytics.InsightsViewModel
import com.example.ui.backup.BackupRestoreScreen
import com.example.ui.backup.BackupViewModel
import com.example.ui.budgets.BudgetsScreen
import com.example.ui.budgets.BudgetsViewModel
import com.example.ui.categories.CategoriesMerchantsViewModel
import com.example.ui.categories.CategoriesScreen
import com.example.ui.categories.MerchantsScreen
import com.example.ui.components.BiometricLockHelper
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.investments.InvestmentsScreen
import com.example.ui.investments.InvestmentsViewModel
import com.example.ui.recurring.RecurringExpensesScreen
import com.example.ui.recurring.RecurringViewModel
import com.example.ui.savings.SavingsScreen
import com.example.ui.savings.SavingsViewModel
import com.example.ui.settings.DetectionSettingsScreen
import com.example.ui.settings.OnboardingScreen
import com.example.ui.settings.PrivacyPolicyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.splits.SplitsScreen
import com.example.ui.splits.SplitsViewModel
import com.example.ui.theme.UpiExpenseTheme
import com.example.ui.transactions.AddEditTransactionScreen
import com.example.ui.transactions.StatementImportScreen
import com.example.ui.transactions.StatementImportViewModel
import com.example.ui.transactions.TransactionDetailScreen
import com.example.ui.transactions.TransactionsScreen
import com.example.ui.transactions.TransactionsViewModel
import com.example.widget.KoshSummaryWidgetProvider

class MainActivity : FragmentActivity() {

    private val deepLinkTransactionId = mutableStateOf<String?>(null)
    private val openAddSignal = mutableStateOf(0)
    private val sharedTextState = mutableStateOf<String?>(null)
    private val sharedImageUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)

        val appContainer = (application as UpiExpenseApplication).container

        setContent {
            val settings by appContainer.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = com.example.data.preferences.AppSettingsState()
            )
            var isUnlocked by remember { mutableStateOf(false) }

            UpiExpenseTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.useDynamicColor
            ) {
                if (settings.biometricLockEnabled && !isUnlocked) {
                    BiometricLockGate(
                        onUnlock = {
                            BiometricLockHelper.authenticate(
                                activity = this@MainActivity,
                                onSuccess = { isUnlocked = true },
                                onError = { }
                            )
                        }
                    )
                    LaunchedEffect(Unit) {
                        if (BiometricLockHelper.isBiometricOrDeviceCredentialAvailable(this@MainActivity)) {
                            BiometricLockHelper.authenticate(
                                activity = this@MainActivity,
                                onSuccess = { isUnlocked = true },
                                onError = { }
                            )
                        } else {
                            isUnlocked = true
                        }
                    }
                } else {
                    UpiExpenseRootApp(
                        container = appContainer,
                        deepLinkTransactionId = deepLinkTransactionId.value,
                        onDeepLinkConsumed = { deepLinkTransactionId.value = null },
                        openAddSignal = openAddSignal.value,
                        sharedText = sharedTextState.value,
                        sharedImageUri = sharedImageUriState.value,
                        onShareConsumed = {
                            sharedTextState.value = null
                            sharedImageUriState.value = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        if (intent == null) return
        val txId = intent.getStringExtra(CategorizationNotificationManager.EXTRA_TRANSACTION_ID)
        if (!txId.isNullOrBlank()) {
            deepLinkTransactionId.value = txId
            return
        }
        if (intent.getBooleanExtra(KoshSummaryWidgetProvider.EXTRA_OPEN_ADD_TX, false)) {
            sharedTextState.value = null
            sharedImageUriState.value = null
            openAddSignal.value += 1
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            val streamUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            if (text != null || streamUri != null) {
                sharedTextState.value = text
                sharedImageUriState.value = streamUri
                openAddSignal.value += 1
            }
        }
    }
}

@Composable
private fun BiometricLockGate(onUnlock: () -> Unit) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "App Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text("Kosh Locked", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Authenticate with biometrics or device PIN to view your expense ledger.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = onUnlock) {
                Text("Unlock")
            }
        }
    }
}

private data class NavTabItem(
    val route: AppRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpiExpenseRootApp(
    container: AppContainer,
    deepLinkTransactionId: String?,
    onDeepLinkConsumed: () -> Unit,
    openAddSignal: Int = 0,
    sharedText: String? = null,
    sharedImageUri: Uri? = null,
    onShareConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val settingsState by container.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.preferences.AppSettingsState()
    )

    var activeShareText by remember { mutableStateOf<String?>(null) }
    var activeShareImageUri by remember { mutableStateOf<Uri?>(null) }

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(container.repository, container.preferencesRepository)
    )
    val transactionsViewModel: TransactionsViewModel = viewModel(
        factory = TransactionsViewModel.Factory(
            container.repository,
            container.preferencesRepository,
            container.koshAiService
        )
    )
    val investmentsViewModel: InvestmentsViewModel = viewModel(
        factory = InvestmentsViewModel.Factory(container.repository, container.preferencesRepository)
    )
    val savingsViewModel: SavingsViewModel = viewModel(
        factory = SavingsViewModel.Factory(container.repository, container.preferencesRepository)
    )
    val accountsViewModel: AccountsViewModel = viewModel(
        factory = AccountsViewModel.Factory(container.repository)
    )
    val insightsViewModel: InsightsViewModel = viewModel(
        factory = InsightsViewModel.Factory(
            container.repository,
            container.preferencesRepository,
            container.koshAiService
        )
    )
    val categoriesMerchantsViewModel: CategoriesMerchantsViewModel = viewModel(
        factory = CategoriesMerchantsViewModel.Factory(container.repository)
    )
    val budgetsViewModel: BudgetsViewModel = viewModel(
        factory = BudgetsViewModel.Factory(container.repository, container.preferencesRepository)
    )
    val recurringViewModel: RecurringViewModel = viewModel(
        factory = RecurringViewModel.Factory(container.repository)
    )
    val splitsViewModel: SplitsViewModel = viewModel(
        factory = SplitsViewModel.Factory(container.repository)
    )
    val statementImportViewModel: StatementImportViewModel = viewModel(
        factory = StatementImportViewModel.Factory(container.repository, container.statementImporter)
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(container.repository, container.preferencesRepository)
    )
    val backupViewModel: BackupViewModel = viewModel(
        factory = BackupViewModel.Factory(
            appContext = navController.context.applicationContext,
            repository = container.repository,
            preferencesRepository = container.preferencesRepository,
            authManager = container.googleAuthManager,
            driveClient = container.googleDriveClient,
            restoreManager = container.restoreManager,
            keystoreManager = container.keystoreManager,
            firestoreSyncRepository = container.firestoreSyncRepository
        )
    )

    LaunchedEffect(deepLinkTransactionId) {
        if (!deepLinkTransactionId.isNullOrBlank()) {
            navController.navigate(AppRoute.TransactionDetail(deepLinkTransactionId))
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(openAddSignal) {
        if (openAddSignal > 0) {
            activeShareText = sharedText
            activeShareImageUri = sharedImageUri
            onShareConsumed()
            navController.navigate(AppRoute.AddEditTransaction(null)) {
                launchSingleTop = true
            }
        }
    }

    val bottomTabs = remember {
        listOf(
            NavTabItem(AppRoute.Home, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            NavTabItem(
                AppRoute.Transactions,
                "Txns",
                Icons.AutoMirrored.Filled.ReceiptLong,
                Icons.AutoMirrored.Outlined.ReceiptLong,
                "nav_transactions"
            ),
            NavTabItem(
                AppRoute.Investments,
                "Invest",
                Icons.AutoMirrored.Filled.TrendingUp,
                Icons.AutoMirrored.Filled.TrendingUp,
                "nav_investments"
            ),
            NavTabItem(AppRoute.Savings, "Save", Icons.Filled.Savings, Icons.Outlined.Savings, "nav_savings"),
            NavTabItem(AppRoute.Insights, "Insights", Icons.Filled.Insights, Icons.Outlined.Insights, "nav_insights")
        )
    }

    val railTabs = remember {
        bottomTabs + listOf(
            NavTabItem(
                AppRoute.Accounts,
                "Accounts",
                Icons.Filled.AccountBalance,
                Icons.Outlined.AccountBalance,
                "nav_accounts"
            ),
            NavTabItem(
                AppRoute.Settings,
                "Settings",
                Icons.Filled.Settings,
                Icons.Outlined.Settings,
                "nav_settings"
            )
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isPhoneTopLevel = bottomTabs.any { currentDest?.hasRoute(it.route::class) == true } ||
        currentDest?.hasRoute(AppRoute.Settings::class) == true
    val isRailTopLevel = railTabs.any { currentDest?.hasRoute(it.route::class) == true }

    val navigateTopLevel: (AppRoute) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (isPhoneTopLevel && !useNavRail) {
                    val isSettingsSelected = currentDest?.hasRoute(AppRoute.Settings::class) == true
                    TopAppBar(
                        title = {
                            Text(
                                text = "Kosh",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { navController.navigate(AppRoute.Accounts) { launchSingleTop = true } },
                                modifier = Modifier.testTag("nav_accounts")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountBalance,
                                    contentDescription = "Bank Accounts"
                                )
                            }
                            IconButton(
                                onClick = { navigateTopLevel(AppRoute.Settings) },
                                modifier = Modifier.testTag("nav_settings")
                            ) {
                                Icon(
                                    imageVector = if (isSettingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    tint = if (isSettingsSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            },
            bottomBar = {
                if (isPhoneTopLevel && !useNavRail) {
                    NavigationBar {
                        bottomTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (isRailTopLevel && useNavRail) {
                    NavigationRail(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        railTabs.forEach { tab ->
                            val selected = currentDest?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = if (settingsState.onboardingCompleted) AppRoute.Home else AppRoute.Onboarding
                    ) {
                        composable<AppRoute.Onboarding> {
                            OnboardingScreen(
                                onComplete = {
                                    settingsViewModel.setOnboardingCompleted(true)
                                    navController.navigate(AppRoute.Home) {
                                        popUpTo(AppRoute.Onboarding) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable<AppRoute.Home> {
                            DashboardScreen(
                                viewModel = dashboardViewModel,
                                onAddTransaction = { navController.navigate(AppRoute.AddEditTransaction(null)) },
                                onOpenTransaction = { id -> navController.navigate(AppRoute.TransactionDetail(id)) },
                                onOpenAllTransactions = { navigateTopLevel(AppRoute.Transactions) },
                                onOpenAccounts = { navController.navigate(AppRoute.Accounts) { launchSingleTop = true } },
                                onOpenBudgets = { navController.navigate(AppRoute.Budgets) { launchSingleTop = true } },
                                onOpenCategories = { navController.navigate(AppRoute.Categories) { launchSingleTop = true } },
                                onOpenRecurring = { navController.navigate(AppRoute.RecurringExpenses) { launchSingleTop = true } },
                                onOpenDetectionSetup = { navController.navigate(AppRoute.DetectionSettings) { launchSingleTop = true } },
                                onOpenSplits = { navController.navigate(AppRoute.Splits) { launchSingleTop = true } },
                                onOpenStatementImport = { navController.navigate(AppRoute.StatementImport) { launchSingleTop = true } }
                            )
                        }
                        composable<AppRoute.Transactions> {
                            TransactionsScreen(
                                viewModel = transactionsViewModel,
                                onAddTransaction = { navController.navigate(AppRoute.AddEditTransaction(null)) },
                                onOpenTransaction = { id -> navController.navigate(AppRoute.TransactionDetail(id)) },
                                onOpenStatementImport = { navController.navigate(AppRoute.StatementImport) { launchSingleTop = true } }
                            )
                        }
                        composable<AppRoute.Investments> {
                            InvestmentsScreen(viewModel = investmentsViewModel)
                        }
                        composable<AppRoute.Savings> {
                            SavingsScreen(viewModel = savingsViewModel)
                        }
                        composable<AppRoute.Insights> {
                            InsightsScreen(viewModel = insightsViewModel)
                        }
                        composable<AppRoute.Accounts> {
                            AccountsScreen(
                                viewModel = accountsViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenTransaction = { id -> navController.navigate(AppRoute.TransactionDetail(id)) }
                            )
                        }
                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                viewModel = settingsViewModel,
                                onOpenDetectionSettings = { navController.navigate(AppRoute.DetectionSettings) },
                                onOpenMerchants = { navController.navigate(AppRoute.Merchants) },
                                onOpenBackupRestore = { navController.navigate(AppRoute.BackupRestore) },
                                onOpenPrivacyPolicy = { navController.navigate(AppRoute.PrivacyPolicy) },
                                onOpenOnboarding = { navController.navigate(AppRoute.Onboarding) },
                                onOpenAccounts = { navController.navigate(AppRoute.Accounts) },
                                onOpenBudgets = { navController.navigate(AppRoute.Budgets) },
                                onOpenSplits = { navController.navigate(AppRoute.Splits) },
                                onOpenStatementImport = { navController.navigate(AppRoute.StatementImport) }
                            )
                        }
                        composable<AppRoute.TransactionDetail> { entry ->
                            val route = entry.toRoute<AppRoute.TransactionDetail>()
                            TransactionDetailScreen(
                                transactionId = route.transactionId,
                                viewModel = transactionsViewModel,
                                onBack = { navController.popBackStack() },
                                onEdit = { id -> navController.navigate(AppRoute.AddEditTransaction(id)) }
                            )
                        }
                        composable<AppRoute.AddEditTransaction> { entry ->
                            val route = entry.toRoute<AppRoute.AddEditTransaction>()
                            AddEditTransactionScreen(
                                transactionId = route.transactionId,
                                viewModel = transactionsViewModel,
                                onBack = {
                                    activeShareText = null
                                    activeShareImageUri = null
                                    navController.popBackStack()
                                },
                                initialSharedText = if (route.transactionId == null) activeShareText else null,
                                initialSharedImageUri = if (route.transactionId == null) activeShareImageUri else null
                            )
                        }
                        composable<AppRoute.Categories> {
                            CategoriesScreen(
                                viewModel = categoriesMerchantsViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenMerchants = { navController.navigate(AppRoute.Merchants) }
                            )
                        }
                        composable<AppRoute.Merchants> {
                            MerchantsScreen(
                                viewModel = categoriesMerchantsViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.Budgets> {
                            BudgetsScreen(
                                viewModel = budgetsViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.RecurringExpenses> {
                            RecurringExpensesScreen(
                                viewModel = recurringViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.Splits> {
                            SplitsScreen(
                                viewModel = splitsViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.StatementImport> {
                            StatementImportScreen(
                                viewModel = statementImportViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.BackupRestore> {
                            BackupRestoreScreen(
                                viewModel = backupViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.DetectionSettings> {
                            DetectionSettingsScreen(
                                viewModel = settingsViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.PrivacyPolicy> {
                            PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
