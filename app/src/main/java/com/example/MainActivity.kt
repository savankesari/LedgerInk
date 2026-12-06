package com.example

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.LedgerViewModel
import com.example.ui.screens.BudgetsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LedgerFeedScreen
import com.example.ui.screens.OnboardingDisclosureScreen
import com.example.ui.screens.SettingsAndOemScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.util.SystemPermissionHelper

enum class LedgerTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW("overview", "Overview", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    LEDGER("ledger", "Ledger", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    BUDGETS("budgets", "Budgets", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val appContainer = (applicationContext as LedgerInkApp).container

        setContent {
            val viewModel: LedgerViewModel = viewModel(
                factory = LedgerViewModel.provideFactory(appContainer)
            )
            val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()

            MyApplicationTheme(themeMode = preferences.themeMode) {
                LedgerInkRootApp(
                    activity = this@MainActivity,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
fun LedgerInkRootApp(
    activity: FragmentActivity,
    viewModel: LedgerViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()
    val analytics by viewModel.dashboardAnalytics.collectAsStateWithLifecycle()
    val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val merchantRules by viewModel.merchantRules.collectAsStateWithLifecycle()
    val merchantMemoryPrompt by viewModel.merchantMemoryPrompt.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.statusBannerMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(LedgerTab.OVERVIEW) }
    var forceShowDisclosure by remember { mutableStateOf(false) }
    var openManualDialogOnLedger by remember { mutableStateOf(false) }
    var isBiometricAuthenticated by remember { mutableStateOf(false) }

    var isListenerEnabled by remember {
        mutableStateOf(SystemPermissionHelper.isNotificationListenerEnabled(context))
    }
    var isBatteryOptimizationIgnored by remember {
        mutableStateOf(SystemPermissionHelper.isIgnoringBatteryOptimizations(context))
    }

    // Refresh permission status whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerEnabled = SystemPermissionHelper.isNotificationListenerEnabled(context)
                isBatteryOptimizationIgnored = SystemPermissionHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Biometric App Lock Gate
    if (preferences.biometricLockEnabled && !isBiometricAuthenticated) {
        LaunchedEffect(preferences.biometricLockEnabled) {
            triggerBiometricPrompt(
                activity = activity,
                onAuthenticated = { isBiometricAuthenticated = true }
            )
        }
        BiometricLockGateScreen(
            onUnlockClick = {
                triggerBiometricPrompt(
                    activity = activity,
                    onAuthenticated = { isBiometricAuthenticated = true }
                )
            }
        )
        return
    }

    // Prominent In-App Disclosure Screen before NotificationListener Settings
    if (!preferences.hasCompletedOnboarding || forceShowDisclosure) {
        BackHandler(enabled = forceShowDisclosure) {
            forceShowDisclosure = false
        }
        OnboardingDisclosureScreen(
            onGrantNotificationAccess = {
                viewModel.completeOnboarding()
                forceShowDisclosure = false
                SystemPermissionHelper.openNotificationListenerSettings(context)
            },
            onSkipToManualOrSimulator = {
                viewModel.completeOnboarding()
                forceShowDisclosure = false
            }
        )
        return
    }

    // BackHandler on secondary tabs returns to Overview tab
    BackHandler(enabled = currentTab != LedgerTab.OVERVIEW) {
        currentTab = LedgerTab.OVERVIEW
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                LedgerTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        modifier = Modifier.testTag("nav_tab_${tab.route}"),
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        androidx.compose.animation.AnimatedContent(
            targetState = currentTab,
            label = "tab_transition"
        ) { activeTab ->
            when (activeTab) {
                LedgerTab.OVERVIEW -> {
                    DashboardScreen(
                        analytics = analytics,
                        filterState = filterState,
                        isListenerEnabled = isListenerEnabled,
                        onSelectTimeRange = viewModel::selectChartTimeRange,
                        onSelectLineChartMode = viewModel::selectLineChartMode,
                        onSelectCategoryFilter = viewModel::selectCategoryFilter,
                        onSelectPaymentModeFilter = viewModel::selectPaymentModeFilter,
                        onClearFilters = viewModel::clearAllFilters,
                        onOpenManualEntry = {
                            openManualDialogOnLedger = true
                            currentTab = LedgerTab.LEDGER
                        },
                        onOpenNotificationAccess = {
                            SystemPermissionHelper.openNotificationListenerSettings(context)
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                LedgerTab.LEDGER -> {
                    LedgerFeedScreen(
                        transactions = filteredTransactions,
                        filterState = filterState,
                        merchantMemoryPrompt = merchantMemoryPrompt,
                        showAddManualDialogInitially = openManualDialogOnLedger,
                        onDismissInitialManualDialog = { openManualDialogOnLedger = false },
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onSelectCategoryFilter = viewModel::selectCategoryFilter,
                        onSelectPaymentModeFilter = viewModel::selectPaymentModeFilter,
                        onSelectTransactionTypeFilter = viewModel::selectTransactionTypeFilter,
                        onClearFilters = viewModel::clearAllFilters,
                        onRecategorizeTransaction = viewModel::recategorizeSingleTransaction,
                        onConfirmMerchantMemoryPrompt = viewModel::confirmMerchantMemoryPrompt,
                        onDismissMerchantMemoryPrompt = viewModel::dismissMerchantMemoryPrompt,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onAddManualTransaction = viewModel::addManualTransaction,
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                LedgerTab.BUDGETS -> {
                    BudgetsScreen(
                        analytics = analytics,
                        merchantRules = merchantRules,
                        onSaveBudgetLimit = viewModel::saveBudgetLimit,
                        onDeleteMerchantRule = viewModel::deleteMerchantRule,
                        modifier = Modifier.padding(innerPadding)
                    )
                }

                LedgerTab.SETTINGS -> {
                    SettingsAndOemScreen(
                        preferences = preferences,
                        isListenerEnabled = isListenerEnabled,
                        isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                        onOpenNotificationListenerSettings = {
                            SystemPermissionHelper.openNotificationListenerSettings(context)
                        },
                        onOpenBatteryOptimizationSettings = {
                            SystemPermissionHelper.openBatteryOptimizationSettings(context)
                        },
                        onToggleBankSmsBannerMode = viewModel::setBankSmsBannerMode,
                        onToggleBiometricLock = { enabled ->
                            if (enabled) isBiometricAuthenticated = true
                            viewModel.setBiometricLock(enabled)
                        },
                        onSelectThemeMode = viewModel::setThemeMode,
                        onExportCsv = {
                            viewModel.exportLedger(asJson = false) { chooserIntent ->
                                context.startActivity(chooserIntent)
                            }
                        },
                        onExportJson = {
                            viewModel.exportLedger(asJson = true) { chooserIntent ->
                                context.startActivity(chooserIntent)
                            }
                        },
                        onReopenDisclosure = { forceShowDisclosure = true },
                        onClearAllData = viewModel::clearAllTransactions,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
private fun BiometricLockGateScreen(
    onUnlockClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "Ledger Locked",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "LedgerInk is Locked",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Authenticate with your device biometrics or screen lock credential to access your offline financial ledger.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onUnlockClick,
                modifier = Modifier.testTag("biometric_unlock_button")
            ) {
                Text("Unlock Ledger")
            }
        }
    }
}

private fun triggerBiometricPrompt(
    activity: FragmentActivity,
    onAuthenticated: () -> Unit
) {
    val biometricManager = BiometricManager.from(activity)
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
        // Fallback when emulator has no enrolled fingerprint/PIN
        onAuthenticated()
        return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onAuthenticated()
            }
        }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock LedgerInk")
        .setSubtitle("Verify your identity to view your offline expense ledger")
        .setAllowedAuthenticators(authenticators)
        .build()

    runCatching {
        prompt.authenticate(promptInfo)
    }.onFailure {
        onAuthenticated()
    }
}
