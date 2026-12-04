package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.LocalVaultDatabase
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.TransactionType
import com.example.data.remote.BakiKhataRepository
import com.example.messaging.MessageChannel
import com.example.report.PdfReportGenerator
import com.example.ui.BakiKhataViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.AddEditCustomerDialog
import com.example.ui.components.AddTransactionDialog
import com.example.ui.components.DueMessageBottomSheet
import com.example.ui.components.EditTransactionDialog
import com.example.ui.screens.BackupAndSettingsScreen
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.security.PinLockScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.TaqwaBakiKhataTheme
import com.example.util.BackupNotificationHelper
import com.example.util.SecurityPreferences
import com.example.worker.AutoBackupWorker
import com.example.worker.AutoSmsReminderWorker
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        BackupNotificationHelper.ensureChannels(this)
        setContent {
            TaqwaBakiKhataTheme {
                TaqwaAppRoot()
            }
        }
    }
}

private enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "ড্যাশবোর্ড", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    CUSTOMERS("customers", "কাস্টমার", Icons.Rounded.People, Icons.Outlined.People),
    REPORTS("reports", "রিপোর্ট", Icons.Rounded.Assessment, Icons.Outlined.Assessment),
    BACKUP("backup", "ব্যাকআপ", Icons.Rounded.Backup, Icons.Outlined.Backup)
}

@Composable
private fun TaqwaAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedBakiKhataApp(currentUser = user)
        }
    }
}

@Composable
private fun AuthenticatedBakiKhataApp(currentUser: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BakiKhataViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = BakiKhataRepository.getConfiguredFirestore(app)
                val vaultDao = LocalVaultDatabase.getInstance(app).backupVaultDao()
                val prefs = SecurityPreferences(app)
                val repository = BakiKhataRepository(db, vaultDao, prefs)
                BakiKhataViewModel(
                    repository = repository,
                    securityPrefs = prefs,
                    currentUserId = currentUser.uid,
                    defaultOwnerName = currentUser.displayName,
                    onTriggerImmediateBackup = { AutoBackupWorker.triggerImmediateBackup(app) },
                    onSyncPeriodicBackup = { enabled ->
                        if (enabled) AutoBackupWorker.schedulePeriodicBackup(app)
                        else AutoBackupWorker.cancelPeriodicBackup(app)
                    },
                    onSyncSmsReminder = { enabled ->
                        if (enabled) AutoSmsReminderWorker.scheduleDailyReminder(app)
                        else AutoSmsReminderWorker.cancelDailyReminder(app)
                    }
                )
            }
        }
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pinEnabled by viewModel.pinEnabled.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val telegramChatId by viewModel.telegramChatId.collectAsStateWithLifecycle()
    val telegramProxyUrl by viewModel.telegramProxyUrl.collectAsStateWithLifecycle()

    var isLocked by remember(currentUser.uid) { mutableStateOf(viewModel.securityPrefs.isPinEnabled()) }
    var activeTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }

    // Modal Dialog States
    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var quickTxRequest by remember { mutableStateOf<Pair<Customer?, TransactionType>?>(null) }
    var editingTransaction by remember { mutableStateOf<BakiTransaction?>(null) }
    var dueMessageRequest by remember { mutableStateOf<Pair<Customer, MessageChannel>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (isLocked && pinEnabled) {
        PinLockScreen(
            shopName = state.shopProfile.shopName,
            onVerifyPin = { pin -> viewModel.securityPrefs.verifyPin(pin) },
            onUnlocked = { isLocked = false }
        )
        return
    }

    val selectedCustomer = remember(selectedCustomerId, state.customers) {
        selectedCustomerId?.let { id -> state.customers.firstOrNull { it.id == id } }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier.fillMaxSize()) {
                if (state.isLoading && state.customers.isEmpty() && state.transactions.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EmeraldPrimary)
                    }
                } else if (selectedCustomer != null) {
                    val custTxs = remember(state.transactions, selectedCustomer.id) {
                        state.transactions.filter { it.customerId == selectedCustomer.id }
                    }
                    CustomerDetailScreen(
                        customer = selectedCustomer,
                        transactions = custTxs,
                        onBack = { selectedCustomerId = null },
                        onEditCustomer = { editingCustomer = selectedCustomer },
                        onDeleteCustomer = {
                            viewModel.deleteCustomer(selectedCustomer) {
                                selectedCustomerId = null
                            }
                        },
                        onAddBaki = { quickTxRequest = Pair(selectedCustomer, TransactionType.BAKI) },
                        onCollectPayment = { quickTxRequest = Pair(selectedCustomer, TransactionType.PAYMENT) },
                        onSendDueMessage = { channel -> dueMessageRequest = Pair(selectedCustomer, channel) },
                        onTransactionClick = { tx -> editingTransaction = tx },
                        onExportStatementPdf = {
                            scope.launch {
                                val res = PdfReportGenerator.generateCustomerStatementPdf(
                                    context = context,
                                    shopName = state.shopProfile.shopName,
                                    customer = selectedCustomer,
                                    transactions = custTxs
                                )
                                res.fold(
                                    onSuccess = { file -> PdfReportGenerator.sharePdfFile(context, file) },
                                    onFailure = { viewModel.notifyMessage("PDF বিবরণী তৈরি ব্যর্থ হয়েছে।") }
                                )
                            }
                        }
                    )
                } else {
                    when (activeTab) {
                        MainTab.DASHBOARD -> DashboardScreen(
                            state = state,
                            pinEnabled = pinEnabled,
                            onQuickAddBaki = { quickTxRequest = Pair(null, TransactionType.BAKI) },
                            onQuickCollectPayment = { quickTxRequest = Pair(null, TransactionType.PAYMENT) },
                            onOpenCustomers = { activeTab = MainTab.CUSTOMERS },
                            onOpenReports = { activeTab = MainTab.REPORTS },
                            onOpenBackup = { activeTab = MainTab.BACKUP },
                            onTransactionClick = { tx -> editingTransaction = tx },
                            onLockAppNow = { isLocked = true }
                        )

                        MainTab.CUSTOMERS -> CustomersScreen(
                            customers = state.customers,
                            onAddCustomer = { showAddCustomerDialog = true },
                            onSelectCustomer = { cust -> selectedCustomerId = cust.id },
                            onSendDueMessage = { cust, channel -> dueMessageRequest = Pair(cust, channel) }
                        )

                        MainTab.REPORTS -> ReportsScreen(
                            state = state,
                            onTransactionClick = { tx -> editingTransaction = tx },
                            onShowMessage = { viewModel.notifyMessage(it) }
                        )

                        MainTab.BACKUP -> BackupAndSettingsScreen(
                            state = state,
                            viewModel = viewModel,
                            pinEnabled = pinEnabled,
                            isBusy = isBusy,
                            telegramChatId = telegramChatId,
                            telegramProxyUrl = telegramProxyUrl,
                            userEmail = currentUser.email,
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (selectedCustomer == null) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = EmeraldPrimary,
                                        selectedTextColor = EmeraldPrimary,
                                        indicatorColor = EmeraldContainer
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (selectedCustomer == null) {
                        Surface(shadowElevation = 6.dp) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = EmeraldPrimary,
                                            selectedTextColor = EmeraldPrimary,
                                            indicatorColor = EmeraldContainer
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }

    // --- Dialogs & Bottom Sheets ---

    if (showAddCustomerDialog) {
        AddEditCustomerDialog(
            existingCustomer = null,
            onDismiss = { showAddCustomerDialog = false },
            onSave = { name, phone, address, openingDue ->
                viewModel.addCustomer(name, phone, address, openingDue) { ok ->
                    if (ok) showAddCustomerDialog = false
                }
            }
        )
    }

    editingCustomer?.let { cust ->
        AddEditCustomerDialog(
            existingCustomer = cust,
            onDismiss = { editingCustomer = null },
            onSave = { name, phone, address, _ ->
                viewModel.updateCustomer(cust.id, name, phone, address) { ok ->
                    if (ok) editingCustomer = null
                }
            }
        )
    }

    quickTxRequest?.let { (initialCust, initialType) ->
        AddTransactionDialog(
            customers = state.customers,
            initialCustomer = initialCust,
            initialType = initialType,
            onDismiss = { quickTxRequest = null },
            onCreateCustomerShortcut = { showAddCustomerDialog = true },
            onConfirm = { customer, type, amount, note ->
                viewModel.addTransaction(customer, type, amount, note) { ok ->
                    if (ok) quickTxRequest = null
                }
            }
        )
    }

    editingTransaction?.let { tx ->
        EditTransactionDialog(
            transaction = tx,
            onDismiss = { editingTransaction = null },
            onUpdate = { newType, newAmount, newNote ->
                viewModel.updateTransaction(tx, newType, newAmount, newNote) { ok ->
                    if (ok) editingTransaction = null
                }
            },
            onDelete = {
                viewModel.deleteTransaction(tx)
                editingTransaction = null
            }
        )
    }

    dueMessageRequest?.let { (customer, channel) ->
        DueMessageBottomSheet(
            customer = customer,
            shopName = state.shopProfile.shopName,
            initialChannel = channel,
            onDismiss = { dueMessageRequest = null },
            onReminderSent = { feedback ->
                viewModel.markReminderSent(customer.id)
                viewModel.notifyMessage(feedback)
            }
        )
    }
}
