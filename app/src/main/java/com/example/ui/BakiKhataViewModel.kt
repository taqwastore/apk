package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalBackupVaultEntity
import com.example.data.model.BackupSource
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.EncryptedBackupRecord
import com.example.data.model.ShopProfile
import com.example.data.model.TransactionType
import com.example.data.remote.BakiKhataRepository
import com.example.data.remote.TelegramBackupService
import com.example.util.BengaliFormatter
import com.example.util.SecurityPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DailyChartPoint(
    val dayLabel: String,
    val bakiAmount: Double,
    val paidAmount: Double
)

data class LedgerUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val shopProfile: ShopProfile = ShopProfile(),
    val customers: List<Customer> = emptyList(),
    val transactions: List<BakiTransaction> = emptyList(),
    val cloudBackups: List<EncryptedBackupRecord> = emptyList(),
    val localVaultSnapshots: List<LocalBackupVaultEntity> = emptyList(),
    val totalCustomers: Int = 0,
    val dueCustomerCount: Int = 0,
    val totalDue: Double = 0.0,
    val todayBaki: Double = 0.0,
    val todayCollection: Double = 0.0,
    val todayTransactions: List<BakiTransaction> = emptyList(),
    val recentTransactions: List<BakiTransaction> = emptyList(),
    val daily7DayStats: List<DailyChartPoint> = emptyList(),
    val lastBackupAt: Long = 0L,
    val lastBackupStatus: String = "NEVER"
)

class BakiKhataViewModel(
    private val repository: BakiKhataRepository,
    val securityPrefs: SecurityPreferences,
    val currentUserId: String,
    private val defaultOwnerName: String?,
    private val onTriggerImmediateBackup: () -> Unit,
    private val onSyncPeriodicBackup: (Boolean) -> Unit,
    private val onSyncSmsReminder: (Boolean) -> Unit
) : ViewModel() {

    private val telegramService = TelegramBackupService()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage = _toastMessage.asSharedFlow()

    private val _pinEnabled = MutableStateFlow(securityPrefs.isPinEnabled())
    val pinEnabled: StateFlow<Boolean> = _pinEnabled.asStateFlow()

    private val _telegramChatId = MutableStateFlow(securityPrefs.getTelegramChatId())
    val telegramChatId: StateFlow<String> = _telegramChatId.asStateFlow()

    private val _telegramProxyUrl = MutableStateFlow(securityPrefs.getTelegramProxyUrl())
    val telegramProxyUrl: StateFlow<String> = _telegramProxyUrl.asStateFlow()

    val isTelegramConfigured: Boolean
        get() = telegramService.isConfigured(_telegramChatId.value, _telegramProxyUrl.value)

    val isUsingSecureProxy: Boolean
        get() = telegramService.isUsingSecureProxy(_telegramProxyUrl.value)

    init {
        viewModelScope.launch {
            repository.ensureShopProfile(defaultOwnerName)
        }
        onSyncPeriodicBackup(securityPrefs.isTelegramAutoBackupEnabled())
        onSyncSmsReminder(securityPrefs.isAutoSmsReminderEnabled())
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        repository.observeShopProfile(currentUserId),
        repository.observeCustomers(currentUserId),
        repository.observeTransactions(currentUserId),
        repository.observeCloudBackups(currentUserId),
        repository.observeLocalVaultSnapshots(currentUserId)
    ) { profile, customers, transactions, cloudBackups, localSnapshots ->
        val todayStart = BengaliFormatter.startOfDayMillis(System.currentTimeMillis())
        val todayTxs = transactions.filter { it.transactionAt >= todayStart }
        val todayBaki = todayTxs
            .filter { it.transactionType == TransactionType.BAKI }
            .sumOf { it.amount }
        val todayCollection = todayTxs
            .filter { it.transactionType == TransactionType.PAYMENT }
            .sumOf { it.amount }

        val totalDue = customers.sumOf { it.currentDue.coerceAtLeast(0.0) }
        val dueCustomerCount = customers.count { it.currentDue > 0.0 }

        // Build 7-day chart points (oldest -> today)
        val dayPoints = (6 downTo 0).map { offset ->
            val start = todayStart - offset * 86_400_000L
            val end = start + 86_400_000L - 1L
            val dayTxs = transactions.filter { it.transactionAt in start..end }
            DailyChartPoint(
                dayLabel = if (offset == 0) "আজ" else BengaliFormatter.formatShortDay(start),
                bakiAmount = dayTxs.filter { it.transactionType == TransactionType.BAKI }.sumOf { it.amount },
                paidAmount = dayTxs.filter { it.transactionType == TransactionType.PAYMENT }.sumOf { it.amount }
            )
        }

        val effectiveLastBackupAt = maxOf(profile.lastBackupAt, securityPrefs.getLastBackupAt())
        val effectiveStatus = if (profile.lastBackupAt >= securityPrefs.getLastBackupAt()) {
            profile.lastBackupStatus
        } else {
            securityPrefs.getLastBackupStatus()
        }

        LedgerUiState(
            isLoading = false,
            errorMessage = null,
            shopProfile = profile,
            customers = customers,
            transactions = transactions,
            cloudBackups = cloudBackups,
            localVaultSnapshots = localSnapshots,
            totalCustomers = customers.size,
            dueCustomerCount = dueCustomerCount,
            totalDue = totalDue,
            todayBaki = todayBaki,
            todayCollection = todayCollection,
            todayTransactions = todayTxs,
            recentTransactions = transactions.take(15),
            daily7DayStats = dayPoints,
            lastBackupAt = effectiveLastBackupAt,
            lastBackupStatus = effectiveStatus
        )
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing ledger streams", rootError)
            emit(
                LedgerUiState(
                    isLoading = false,
                    errorMessage = rootError.localizedMessage ?: "ডেটা লোড করতে সমস্যা হয়েছে।"
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = LedgerUiState(isLoading = true)
        )

    fun notifyMessage(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    // --- Customer Operations ---

    fun addCustomer(
        name: String,
        phone: String,
        address: String?,
        openingDue: Double,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addCustomer(name, phone, address, openingDue)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    notifyMessage("নতুন কাস্টমার \"$name\" যুক্ত হয়েছে।")
                    onTriggerImmediateBackup()
                    onComplete(true)
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "কাস্টমার যুক্ত করা যায়নি।")
                    onComplete(false)
                }
            )
        }
    }

    fun updateCustomer(
        customerId: String,
        name: String,
        phone: String,
        address: String?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateCustomer(customerId, name, phone, address)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    notifyMessage("কাস্টমারের তথ্য হালনাগাদ হয়েছে।")
                    onTriggerImmediateBackup()
                    onComplete(true)
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "তথ্য হালনাগাদ করা যায়নি।")
                    onComplete(false)
                }
            )
        }
    }

    fun deleteCustomer(customer: Customer, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteCustomer(customer.id)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    notifyMessage("\"${customer.name}\"-এর হিসাব মুছে ফেলা হয়েছে।")
                    onTriggerImmediateBackup()
                    onDeleted()
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "কাস্টমার মুছে ফেলা যায়নি।")
                }
            )
        }
    }

    fun markReminderSent(customerId: String) {
        viewModelScope.launch {
            repository.markReminderSent(customerId)
        }
    }

    // --- Transaction Operations ---

    fun addTransaction(
        customer: Customer,
        type: TransactionType,
        amount: Double,
        note: String?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addTransaction(customer, type, amount, note)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    val label = if (type == TransactionType.BAKI) "বাকি যোগ" else "টাকা জমা"
                    notifyMessage("${customer.name}: ${BengaliFormatter.formatTaka(amount)} $label হয়েছে।")
                    onTriggerImmediateBackup()
                    onComplete(true)
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "লেনদেন সংরক্ষণ করা যায়নি।")
                    onComplete(false)
                }
            )
        }
    }

    fun updateTransaction(
        transaction: BakiTransaction,
        newType: TransactionType,
        newAmount: Double,
        newNote: String?,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateTransaction(transaction, newType, newAmount, newNote)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    notifyMessage("লেনদেন সংশোধন ও জের হালনাগাদ হয়েছে।")
                    onTriggerImmediateBackup()
                    onComplete(true)
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "লেনদেন সংশোধন করা যায়নি।")
                    onComplete(false)
                }
            )
        }
    }

    fun deleteTransaction(transaction: BakiTransaction) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteTransaction(transaction)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    notifyMessage("লেনদেন মুছে ফেলা ও ব্যালেন্স পুনর্গণনা হয়েছে।")
                    onTriggerImmediateBackup()
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "লেনদেন মুছে ফেলা যায়নি।")
                }
            )
        }
    }

    // --- Shop Profile, Backup & Security ---

    fun saveShopSettings(
        shopName: String,
        ownerName: String?,
        shopPhone: String?,
        shopAddress: String?,
        autoSmsReminderEnabled: Boolean,
        reminderIntervalDays: Int,
        telegramAutoBackupEnabled: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateShopProfile(
                shopName = shopName,
                ownerName = ownerName,
                shopPhone = shopPhone,
                shopAddress = shopAddress,
                autoSmsReminderEnabled = autoSmsReminderEnabled,
                reminderIntervalDays = reminderIntervalDays,
                telegramAutoBackupEnabled = telegramAutoBackupEnabled
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    onSyncPeriodicBackup(telegramAutoBackupEnabled)
                    onSyncSmsReminder(autoSmsReminderEnabled)
                    notifyMessage("দোকান ও সেটিংস সংরক্ষিত হয়েছে।")
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "সেটিংস সংরক্ষণ করা যায়নি।")
                }
            )
        }
    }

    fun saveTelegramConfig(chatId: String, proxyUrl: String, passphrase: String) {
        securityPrefs.setTelegramChatId(chatId)
        securityPrefs.setTelegramProxyUrl(proxyUrl)
        if (passphrase.isNotBlank()) {
            securityPrefs.setCustomBackupPassphrase(passphrase)
        }
        _telegramChatId.value = securityPrefs.getTelegramChatId()
        _telegramProxyUrl.value = securityPrefs.getTelegramProxyUrl()
        notifyMessage("টেলিগ্রাম ও এনক্রিপশন কনফিগারেশন সংরক্ষিত হয়েছে।")
    }

    fun runManualBackup(onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.performEncryptedBackup(
                source = BackupSource.MANUAL,
                forceEvenIfUnchanged = true
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { outcome ->
                    notifyMessage(outcome.summaryMessage)
                    onResult(outcome.success, outcome.summaryMessage)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "ব্যাকআপ সম্পন্ন করা যায়নি।"
                    notifyMessage(msg)
                    onResult(false, msg)
                }
            )
        }
    }

    fun restoreFromEncryptedPayload(payload: String, customPassphrase: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.restoreFromEncryptedPayload(payload, customPassphrase)
            _isBusy.value = false
            result.fold(
                onSuccess = { (custCount, txCount) ->
                    notifyMessage(
                        "রিস্টোর সফল! ${BengaliFormatter.formatInt(custCount)} জন কাস্টমার ও ${BengaliFormatter.formatInt(txCount)} টি লেনদেন ফিরে এসেছে।"
                    )
                },
                onFailure = { err ->
                    notifyMessage("রিস্টোর ব্যর্থ: ${err.localizedMessage ?: "ভুল পাসফ্রেজ বা ত্রুটিপূর্ণ ফাইল"}")
                }
            )
        }
    }

    fun restoreFromTelegram(customPassphrase: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.restoreFromTelegram(customPassphrase)
            _isBusy.value = false
            result.fold(
                onSuccess = { (custCount, txCount) ->
                    notifyMessage(
                        "টেলিগ্রাম রিস্টোর সফল! ${BengaliFormatter.formatInt(custCount)} জন কাস্টমার ও ${BengaliFormatter.formatInt(txCount)} টি লেনদেন ফিরে এসেছে।"
                    )
                },
                onFailure = { err ->
                    notifyMessage(err.localizedMessage ?: "টেলিগ্রাম থেকে রিস্টোর করা যায়নি।")
                }
            )
        }
    }

    suspend fun buildEncryptedExportText(): Result<String> = repository.exportEncryptedBackupPayload()

    fun setPin(pin: String) {
        securityPrefs.setPin(pin)
        _pinEnabled.value = true
        notifyMessage("৪ সংখ্যার PIN লক সক্রিয় করা হয়েছে।")
    }

    fun disablePin() {
        securityPrefs.disablePin()
        _pinEnabled.value = false
        notifyMessage("PIN লক বন্ধ করা হয়েছে।")
    }

    companion object {
        private const val TAG = "BakiKhataVM"
    }
}
