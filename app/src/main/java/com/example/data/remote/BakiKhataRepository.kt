package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.LocalBackupVaultDao
import com.example.data.local.LocalBackupVaultEntity
import com.example.data.local.LocalVaultDatabase
import com.example.data.model.BackupArchiveData
import com.example.data.model.BackupArchiveSerializer
import com.example.data.model.BackupSource
import com.example.data.model.BackupStatus
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.EncryptedBackupRecord
import com.example.data.model.ShopProfile
import com.example.data.model.TransactionType
import com.example.util.CryptoManager
import com.example.util.SecurityPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class BackupExecutionResult(
    val success: Boolean,
    val deduplicated: Boolean = false,
    val cloudSaved: Boolean = false,
    val localVaultSaved: Boolean = false,
    val telegramUploaded: Boolean = false,
    val summaryMessage: String
)

class BakiKhataRepository(
    private val db: FirebaseFirestore,
    private val vaultDao: LocalBackupVaultDao,
    private val securityPrefs: SecurityPreferences,
    private val telegramService: TelegramBackupService = TelegramBackupService(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = getConfiguredFirestore(context.applicationContext),
        vaultDao = LocalVaultDatabase.getInstance(context.applicationContext).backupVaultDao(),
        securityPrefs = SecurityPreferences(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("লগইন করা নেই। অনুগ্রহ করে গুগল অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun customersCol(uid: String) = userDoc(uid).collection("customers")
    private fun transactionsCol(uid: String) = userDoc(uid).collection("transactions")
    private fun backupsCol(uid: String) = userDoc(uid).collection("backups")

    // --- Realtime Observation Streams ---

    fun observeShopProfile(userId: String): Flow<ShopProfile> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ShopProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: ShopProfile(id = userId, userId = userId)
                    } else {
                        ShopProfile(id = userId, userId = userId)
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeCustomers(userId: String): Flow<List<Customer>> = flow {
        val path = "users/$userId/customers"
        emitAll(
            customersCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Customer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Customer> { it.currentDue }
                            .thenByDescending { it.lastTransactionAt }
                            .thenBy { it.name }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<BakiTransaction>> = flow {
        val path = "users/$userId/transactions"
        emitAll(
            transactionsCol(userId)
                .orderBy("transactionAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BakiTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeCloudBackups(userId: String): Flow<List<EncryptedBackupRecord>> = flow {
        val path = "users/$userId/backups"
        emitAll(
            backupsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EncryptedBackupRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeLocalVaultSnapshots(userId: String): Flow<List<LocalBackupVaultEntity>> =
        vaultDao.observeSnapshots(userId)

    private fun logStreamErrorIfActive(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- Shop Profile Setup & Update ---

    suspend fun ensureShopProfile(
        defaultOwnerName: String?
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "shopName" to "Taqwa Store",
                    "ownerName" to defaultOwnerName?.take(80)?.takeIf { it.isNotBlank() },
                    "autoSmsReminderEnabled" to securityPrefs.isAutoSmsReminderEnabled(),
                    "reminderIntervalDays" to securityPrefs.getReminderIntervalDays().toLong(),
                    "telegramAutoBackupEnabled" to securityPrefs.isTelegramAutoBackupEnabled(),
                    "lastBackupAt" to securityPrefs.getLastBackupAt(),
                    "lastBackupStatus" to securityPrefs.getLastBackupStatus(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShopProfile(
        shopName: String,
        ownerName: String?,
        shopPhone: String?,
        shopAddress: String?,
        autoSmsReminderEnabled: Boolean,
        reminderIntervalDays: Int,
        telegramAutoBackupEnabled: Boolean
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val cleanShopName = shopName.trim().ifBlank { "Taqwa Store" }.take(80)
            val safeDays = reminderIntervalDays.coerceIn(1, 90).toLong()
            val ref = userDoc(uid)
            path = ref.path

            securityPrefs.setAutoSmsReminderEnabled(autoSmsReminderEnabled)
            securityPrefs.setReminderIntervalDays(safeDays.toInt())
            securityPrefs.setTelegramAutoBackupEnabled(telegramAutoBackupEnabled)

            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "shopName" to cleanShopName,
                    "ownerName" to ownerName?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                    "shopPhone" to shopPhone?.trim()?.take(25)?.takeIf { it.isNotBlank() },
                    "shopAddress" to shopAddress?.trim()?.take(200)?.takeIf { it.isNotBlank() },
                    "autoSmsReminderEnabled" to autoSmsReminderEnabled,
                    "reminderIntervalDays" to safeDays,
                    "telegramAutoBackupEnabled" to telegramAutoBackupEnabled,
                    "lastBackupAt" to securityPrefs.getLastBackupAt(),
                    "lastBackupStatus" to securityPrefs.getLastBackupStatus(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any?>(
                    "shopName" to cleanShopName,
                    "ownerName" to ownerName?.trim()?.take(80)?.takeIf { it.isNotBlank() },
                    "shopPhone" to shopPhone?.trim()?.take(25)?.takeIf { it.isNotBlank() },
                    "shopAddress" to shopAddress?.trim()?.take(200)?.takeIf { it.isNotBlank() },
                    "autoSmsReminderEnabled" to autoSmsReminderEnabled,
                    "reminderIntervalDays" to safeDays,
                    "telegramAutoBackupEnabled" to telegramAutoBackupEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Customer CRUD ---

    suspend fun addCustomer(
        name: String,
        phone: String,
        address: String?,
        openingDue: Double = 0.0
    ): Result<String> {
        var path = "users/unknown/customers"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanPhone = phone.trim().take(25)
            val cleanAddress = address?.trim()?.take(200)?.takeIf { it.isNotBlank() }
            require(cleanName.isNotEmpty()) { "কাস্টমারের নাম লিখুন।" }
            require(cleanPhone.length >= 5) { "সঠিক মোবাইল নম্বর লিখুন।" }
            require(openingDue >= 0.0 && openingDue <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }

            val now = System.currentTimeMillis()
            val customerRef = customersCol(uid).document()
            path = customerRef.path

            val batch = db.batch()
            val customerPayload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "phone" to cleanPhone,
                "address" to cleanAddress,
                "currentDue" to openingDue,
                "totalBaki" to openingDue,
                "totalPaid" to 0.0,
                "lastTransactionAt" to if (openingDue > 0.0) now else 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(customerRef, customerPayload)

            if (openingDue > 0.0) {
                val txRef = transactionsCol(uid).document()
                val txPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "customerId" to customerRef.id,
                    "customerName" to cleanName,
                    "customerPhone" to cleanPhone,
                    "type" to TransactionType.BAKI.wireValue,
                    "amount" to openingDue,
                    "note" to "পূর্বের বাকি (জের)",
                    "balanceBefore" to 0.0,
                    "balanceAfter" to openingDue,
                    "transactionAt" to now,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(txRef, txPayload)
            }

            batch.commit().await()
            Result.success(customerRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomer(
        customerId: String,
        name: String,
        phone: String,
        address: String?
    ): Result<Unit> {
        var path = "users/unknown/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "কাস্টমার আইডি সঠিক নয়।" }
            val cleanName = name.trim().take(100)
            val cleanPhone = phone.trim().take(25)
            val cleanAddress = address?.trim()?.take(200)?.takeIf { it.isNotBlank() }
            require(cleanName.isNotEmpty()) { "কাস্টমারের নাম লিখুন।" }
            require(cleanPhone.length >= 5) { "সঠিক মোবাইল নম্বর লিখুন।" }

            val customerRef = customersCol(uid).document(customerId)
            path = customerRef.path

            val relatedTxs = transactionsCol(uid)
                .whereEqualTo("customerId", customerId)
                .get()
                .await()

            val batch = db.batch()
            batch.update(
                customerRef,
                mapOf<String, Any?>(
                    "name" to cleanName,
                    "phone" to cleanPhone,
                    "address" to cleanAddress,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Keep denormalized customer name/phone synced across transaction history
            for (doc in relatedTxs.documents) {
                batch.update(
                    doc.reference,
                    mapOf<String, Any?>(
                        "customerName" to cleanName,
                        "customerPhone" to cleanPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        var path = "users/unknown/customers/$customerId"
        return try {
            val uid = requireUserId()
            require(customerId.isNotBlank()) { "কাস্টমার আইডি সঠিক নয়।" }
            val customerRef = customersCol(uid).document(customerId)
            path = customerRef.path

            val relatedTxs = transactionsCol(uid)
                .whereEqualTo("customerId", customerId)
                .get()
                .await()

            val docsToDelete = relatedTxs.documents.map { it.reference } + customerRef
            for (chunk in docsToDelete.chunked(400)) {
                val batch = db.batch()
                for (ref in chunk) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markReminderSent(customerId: String): Result<Unit> {
        var path = "users/unknown/customers/$customerId"
        return try {
            val uid = requireUserId()
            val ref = customersCol(uid).document(customerId)
            path = ref.path
            ref.update(
                mapOf(
                    "lastReminderSentAt" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Baki & Payment Transactions (with exact balanceBefore/balanceAfter recalculation) ---

    suspend fun addTransaction(
        customer: Customer,
        type: TransactionType,
        amount: Double,
        note: String?,
        transactionAt: Long = System.currentTimeMillis()
    ): Result<String> {
        var path = "users/unknown/transactions"
        return try {
            val uid = requireUserId()
            require(customer.id.isNotBlank()) { "কাস্টমার নির্বাচন করুন।" }
            require(amount > 0.0 && amount <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
            val cleanNote = note?.trim()?.take(300)?.takeIf { it.isNotBlank() }

            val customerRef = customersCol(uid).document(customer.id)
            val txRef = transactionsCol(uid).document()
            path = txRef.path

            val latestCustomerSnap = customerRef.get().await()
            val latestCustomer = latestCustomerSnap.toObject(
                Customer::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: customer

            val balanceBefore = latestCustomer.currentDue
            val balanceAfter = when (type) {
                TransactionType.BAKI -> balanceBefore + amount
                TransactionType.PAYMENT -> balanceBefore - amount
            }
            val newTotalBaki = when (type) {
                TransactionType.BAKI -> latestCustomer.totalBaki + amount
                TransactionType.PAYMENT -> latestCustomer.totalBaki
            }
            val newTotalPaid = when (type) {
                TransactionType.BAKI -> latestCustomer.totalPaid
                TransactionType.PAYMENT -> latestCustomer.totalPaid + amount
            }

            val batch = db.batch()
            val txPayload = mapOf<String, Any?>(
                "userId" to uid,
                "customerId" to latestCustomer.id,
                "customerName" to latestCustomer.name,
                "customerPhone" to latestCustomer.phone.takeIf { it.isNotBlank() },
                "type" to type.wireValue,
                "amount" to amount,
                "note" to cleanNote,
                "balanceBefore" to balanceBefore,
                "balanceAfter" to balanceAfter,
                "transactionAt" to transactionAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            batch.set(txRef, txPayload)
            batch.update(
                customerRef,
                mapOf(
                    "currentDue" to balanceAfter,
                    "totalBaki" to newTotalBaki,
                    "totalPaid" to newTotalPaid,
                    "lastTransactionAt" to maxOf(latestCustomer.lastTransactionAt, transactionAt),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(txRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Updates an existing transaction and atomically recalculates every transaction's
     * balanceBefore/balanceAfter and customer totals so accounting never drifts.
     */
    suspend fun updateTransaction(
        transaction: BakiTransaction,
        newType: TransactionType,
        newAmount: Double,
        newNote: String?
    ): Result<Unit> {
        var path = "users/unknown/transactions/${transaction.id}"
        return try {
            val uid = requireUserId()
            require(transaction.id.isNotBlank()) { "লেনদেন আইডি সঠিক নয়।" }
            require(newAmount > 0.0 && newAmount <= 100_000_000.0) { "সঠিক টাকার পরিমাণ লিখুন।" }
            val cleanNote = newNote?.trim()?.take(300)?.takeIf { it.isNotBlank() }

            path = "users/$uid/transactions/${transaction.id}"
            val allCustomerTxs = transactionsCol(uid)
                .whereEqualTo("customerId", transaction.customerId)
                .get()
                .await()
                .toObjects(BakiTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .map { existing ->
                    if (existing.id == transaction.id) {
                        existing.copy(
                            type = newType.wireValue,
                            amount = newAmount,
                            note = cleanNote
                        )
                    } else {
                        existing
                    }
                }
                .sortedWith(compareBy<BakiTransaction> { it.transactionAt }.thenBy { it.id })

            recalculateAndCommitCustomerLedger(uid, transaction.customerId, allCustomerTxs, deleteTxId = null)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes a transaction and atomically recalculates the customer's chronological balances.
     */
    suspend fun deleteTransaction(transaction: BakiTransaction): Result<Unit> {
        var path = "users/unknown/transactions/${transaction.id}"
        return try {
            val uid = requireUserId()
            require(transaction.id.isNotBlank()) { "লেনদেন আইডি সঠিক নয়।" }
            path = "users/$uid/transactions/${transaction.id}"

            val remainingTxs = transactionsCol(uid)
                .whereEqualTo("customerId", transaction.customerId)
                .get()
                .await()
                .toObjects(BakiTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.id != transaction.id }
                .sortedWith(compareBy<BakiTransaction> { it.transactionAt }.thenBy { it.id })

            recalculateAndCommitCustomerLedger(uid, transaction.customerId, remainingTxs, deleteTxId = transaction.id)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private suspend fun recalculateAndCommitCustomerLedger(
        uid: String,
        customerId: String,
        orderedTxs: List<BakiTransaction>,
        deleteTxId: String?
    ) {
        var runningBalance = 0.0
        var totalBaki = 0.0
        var totalPaid = 0.0
        var lastTxAt = 0L

        val batch = db.batch()
        if (deleteTxId != null) {
            batch.delete(transactionsCol(uid).document(deleteTxId))
        }

        for (tx in orderedTxs) {
            val before = runningBalance
            val after = when (tx.transactionType) {
                TransactionType.BAKI -> {
                    totalBaki += tx.amount
                    before + tx.amount
                }
                TransactionType.PAYMENT -> {
                    totalPaid += tx.amount
                    before - tx.amount
                }
            }
            runningBalance = after
            if (tx.transactionAt > lastTxAt) lastTxAt = tx.transactionAt

            batch.update(
                transactionsCol(uid).document(tx.id),
                mapOf<String, Any?>(
                    "type" to tx.type,
                    "amount" to tx.amount,
                    "note" to tx.note,
                    "balanceBefore" to before,
                    "balanceAfter" to after,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.update(
            customersCol(uid).document(customerId),
            mapOf(
                "currentDue" to runningBalance,
                "totalBaki" to totalBaki,
                "totalPaid" to totalPaid,
                "lastTransactionAt" to lastTxAt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    // --- Encrypted Backup (Cloud + Local SQLite Vault + Telegram Bot API) ---

    suspend fun performEncryptedBackup(
        source: BackupSource,
        forceEvenIfUnchanged: Boolean = false
    ): Result<BackupExecutionResult> {
        var path = "users/unknown/backups"
        return try {
            val uid = requireUserId()
            path = "users/$uid/backups"

            val profileSnap = userDoc(uid).get().await()
            val profile = profileSnap.toObject(
                ShopProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: ShopProfile(id = uid, userId = uid)

            val customers = customersCol(uid).get().await()
                .toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val transactions = transactionsCol(uid).get().await()
                .toObjects(BakiTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val now = System.currentTimeMillis()
            val archive = BackupArchiveData(
                exportedAt = now,
                shopName = profile.shopName,
                ownerName = profile.ownerName,
                shopPhone = profile.shopPhone,
                shopAddress = profile.shopAddress,
                customers = customers,
                transactions = transactions
            )

            val checksum = CryptoManager.sha256Hex(BackupArchiveSerializer.toCanonicalHashInput(archive))
            val previousHash = securityPrefs.getLastBackupHash().ifBlank { profile.lastBackupHash.orEmpty() }

            if (!forceEvenIfUnchanged && checksum == previousHash && previousHash.isNotBlank()) {
                return Result.success(
                    BackupExecutionResult(
                        success = true,
                        deduplicated = true,
                        summaryMessage = "সর্বশেষ ব্যাকআপের পর কোনো নতুন পরিবর্তন হয়নি (ডুপ্লিকেট ব্যাকআপ এড়ানো হয়েছে)।"
                    )
                )
            }

            val jsonPlain = BackupArchiveSerializer.toJson(archive)
            val passphrase = securityPrefs.getBackupPassphrase(uid)
            val encryptedPayload = CryptoManager.encryptAesGcm(jsonPlain, passphrase)

            // 1. Save to Local Encrypted Room SQLite Vault
            vaultDao.insertSnapshot(
                LocalBackupVaultEntity(
                    userId = uid,
                    checksum = checksum,
                    source = source.wireValue,
                    customerCount = customers.size,
                    transactionCount = transactions.size,
                    encryptedPayload = encryptedPayload,
                    createdAtMillis = now
                )
            )
            vaultDao.pruneOldSnapshots(uid)

            // 2. Save to Firebase Cloud Encrypted Backup (safe deduplicated update on 'latest_snapshot' + dated snapshot)
            var cloudSaved = false
            if (encryptedPayload.length <= 500_000) {
                val latestRef = backupsCol(uid).document("latest_snapshot")
                val latestSnap = latestRef.get().await()
                if (latestSnap.exists()) {
                    latestRef.update(
                        mapOf(
                            "source" to source.wireValue,
                            "checksum" to checksum,
                            "customerCount" to customers.size.toLong(),
                            "transactionCount" to transactions.size.toLong(),
                            "encryptedPayload" to encryptedPayload,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    latestRef.set(
                        mapOf(
                            "userId" to uid,
                            "source" to source.wireValue,
                            "checksum" to checksum,
                            "customerCount" to customers.size.toLong(),
                            "transactionCount" to transactions.size.toLong(),
                            "encryptedPayload" to encryptedPayload,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                cloudSaved = true
            }

            // 3. Upload to Telegram Bot API or Secure Backend Proxy (when configured)
            val totalDue = customers.sumOf { it.currentDue.coerceAtLeast(0.0) }
            val telegramResult = telegramService.uploadEncryptedBackup(
                encryptedPayload = encryptedPayload,
                checksum = checksum,
                shopName = profile.shopName,
                customerCount = customers.size,
                transactionCount = transactions.size,
                totalDue = totalDue,
                chatId = securityPrefs.getTelegramChatId(),
                proxyUrl = securityPrefs.getTelegramProxyUrl()
            )
            if (telegramResult.fileId != null) {
                securityPrefs.setTelegramLastFileId(telegramResult.fileId)
            }

            val finalStatus = if (cloudSaved || telegramResult.uploaded) {
                BackupStatus.SUCCESS.wireValue
            } else {
                BackupStatus.FAILED.wireValue
            }
            securityPrefs.setLastBackupMeta(now, finalStatus, checksum)

            // Update profile last backup timestamp
            runCatching {
                val pSnap = userDoc(uid).get().await()
                if (pSnap.exists()) {
                    userDoc(uid).update(
                        mapOf(
                            "lastBackupAt" to now,
                            "lastBackupStatus" to finalStatus,
                            "lastBackupHash" to checksum,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val summary = when {
                telegramResult.uploaded && cloudSaved ->
                    "টেলিগ্রাম, ক্লাউড ও লোকাল এনক্রিপ্টেড ভল্টে ব্যাকআপ সফল হয়েছে।"
                telegramResult.uploaded ->
                    "টেলিগ্রাম ও লোকাল ভল্টে ব্যাকআপ সফল হয়েছে।"
                cloudSaved && telegramResult.skippedBecauseUnconfigured ->
                    "ক্লাউড ও লোকাল এনক্রিপ্টেড ভল্টে ব্যাকআপ সফল হয়েছে। (টেলিগ্রাম সেটআপ ঐচ্ছিক)"
                cloudSaved ->
                    "ক্লাউড ও লোকাল ভল্টে ব্যাকআপ সফল, তবে টেলিগ্রামে সমস্যা: ${telegramResult.message}"
                else -> telegramResult.message
            }

            Result.success(
                BackupExecutionResult(
                    success = cloudSaved || telegramResult.uploaded,
                    cloudSaved = cloudSaved,
                    localVaultSaved = true,
                    telegramUploaded = telegramResult.uploaded,
                    summaryMessage = summary
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun exportEncryptedBackupPayload(): Result<String> {
        return try {
            val uid = requireUserId()
            val profile = userDoc(uid).get().await().toObject(
                ShopProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: ShopProfile(id = uid, userId = uid)
            val customers = customersCol(uid).get().await()
                .toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val transactions = transactionsCol(uid).get().await()
                .toObjects(BakiTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val archive = BackupArchiveData(
                exportedAt = System.currentTimeMillis(),
                shopName = profile.shopName,
                ownerName = profile.ownerName,
                shopPhone = profile.shopPhone,
                shopAddress = profile.shopAddress,
                customers = customers,
                transactions = transactions
            )
            val encrypted = CryptoManager.encryptAesGcm(
                BackupArchiveSerializer.toJson(archive),
                securityPrefs.getBackupPassphrase(uid)
            )
            Result.success(encrypted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/${auth.currentUser?.uid}/export")
            Result.failure(e)
        }
    }

    suspend fun restoreFromTelegram(customPassphrase: String? = null): Result<Pair<Int, Int>> {
        val download = telegramService.downloadLatestEncryptedBackup(
            savedFileId = securityPrefs.getTelegramLastFileId(),
            chatId = securityPrefs.getTelegramChatId()
        )
        return download.fold(
            onSuccess = { encrypted -> restoreFromEncryptedPayload(encrypted, customPassphrase) },
            onFailure = { Result.failure(it) }
        )
    }

    /**
     * Decrypts an AES-256-GCM backup archive and restores customers & transactions into Firestore
     * in strict dependency order (customers first, then transactions) so security rules validate.
     */
    suspend fun restoreFromEncryptedPayload(
        encryptedPayload: String,
        customPassphrase: String? = null
    ): Result<Pair<Int, Int>> {
        var path = "users/unknown/restore"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val secret = customPassphrase?.trim()?.takeIf { it.isNotBlank() }
                ?: securityPrefs.getBackupPassphrase(uid)

            val plainJson = try {
                CryptoManager.decryptAesGcm(encryptedPayload, secret)
            } catch (_: Exception) {
                // Fallback to default UID-derived key if user changed passphrase after backup
                CryptoManager.decryptAesGcm(encryptedPayload, "taqwa-baki-v1-$uid")
            }

            val archive = BackupArchiveSerializer.fromJson(plainJson)

            // 1. Ensure/update shop profile
            ensureShopProfile(archive.ownerName)
            updateShopProfile(
                shopName = archive.shopName,
                ownerName = archive.ownerName,
                shopPhone = archive.shopPhone,
                shopAddress = archive.shopAddress,
                autoSmsReminderEnabled = securityPrefs.isAutoSmsReminderEnabled(),
                reminderIntervalDays = securityPrefs.getReminderIntervalDays(),
                telegramAutoBackupEnabled = securityPrefs.isTelegramAutoBackupEnabled()
            )

            // 2. Restore customers first (required by existsAfter rule on transactions)
            val existingCustomerIds = customersCol(uid).get().await().documents.map { it.id }.toSet()
            val customerIdMap = mutableMapOf<String, String>()
            for (chunk in archive.customers.chunked(350)) {
                val batch = db.batch()
                for (c in chunk) {
                    val safeId = sanitizeDocId(c.id)
                    customerIdMap[c.id] = safeId
                    val ref = customersCol(uid).document(safeId)
                    val cleanName = c.name.trim().ifBlank { "অজ্ঞাত কাস্টমার" }.take(100)
                    val cleanPhone = c.phone.trim().ifBlank { "00000" }.take(25)
                    val cleanAddr = c.address?.trim()?.take(200)?.takeIf { it.isNotBlank() }
                    val safeDue = c.currentDue.coerceIn(-100_000_000.0, 100_000_000.0)
                    val safeBaki = c.totalBaki.coerceIn(0.0, 100_000_000.0)
                    val safePaid = c.totalPaid.coerceIn(0.0, 100_000_000.0)
                    val safeLastTx = c.lastTransactionAt.coerceAtLeast(0L)
                    val safeLastRem = c.lastReminderSentAt?.coerceAtLeast(0L)

                    if (safeId in existingCustomerIds) {
                        batch.update(
                            ref,
                            mapOf<String, Any?>(
                                "name" to cleanName,
                                "phone" to cleanPhone,
                                "address" to cleanAddr,
                                "currentDue" to safeDue,
                                "totalBaki" to safeBaki,
                                "totalPaid" to safePaid,
                                "lastTransactionAt" to safeLastTx,
                                "lastReminderSentAt" to safeLastRem,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        val payload = mapOf<String, Any?>(
                            "userId" to uid,
                            "name" to cleanName,
                            "phone" to cleanPhone,
                            "address" to cleanAddr,
                            "currentDue" to safeDue,
                            "totalBaki" to safeBaki,
                            "totalPaid" to safePaid,
                            "lastTransactionAt" to safeLastTx,
                            "lastReminderSentAt" to safeLastRem,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(ref, payload)
                    }
                }
                batch.commit().await()
            }

            // 3. Restore transactions referencing restored customer IDs
            val existingTxIds = transactionsCol(uid).get().await().documents.map { it.id }.toSet()
            var restoredTxCount = 0
            for (chunk in archive.transactions.chunked(350)) {
                val batch = db.batch()
                var hasWrites = false
                for (t in chunk) {
                    val mappedCustomerId = customerIdMap[t.customerId] ?: continue
                    if (t.amount <= 0.0) continue
                    val safeTxId = sanitizeDocId(t.id)
                    val ref = transactionsCol(uid).document(safeTxId)
                    val cleanName = t.customerName.trim().ifBlank { "কাস্টমার" }.take(100)
                    val cleanPhone = t.customerPhone?.trim()?.take(25)?.takeIf { it.isNotBlank() }
                    val safeType = TransactionType.fromWire(t.type).wireValue
                    val safeAmt = t.amount.coerceIn(0.01, 100_000_000.0)
                    val cleanNote = t.note?.trim()?.take(300)?.takeIf { it.isNotBlank() }
                    val safeBefore = t.balanceBefore.coerceIn(-100_000_000.0, 100_000_000.0)
                    val safeAfter = t.balanceAfter.coerceIn(-100_000_000.0, 100_000_000.0)
                    val safeTxAt = t.transactionAt.coerceAtLeast(1L)

                    if (safeTxId in existingTxIds) {
                        batch.update(
                            ref,
                            mapOf<String, Any?>(
                                "customerName" to cleanName,
                                "customerPhone" to cleanPhone,
                                "type" to safeType,
                                "amount" to safeAmt,
                                "note" to cleanNote,
                                "balanceBefore" to safeBefore,
                                "balanceAfter" to safeAfter,
                                "transactionAt" to safeTxAt,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        val payload = mapOf<String, Any?>(
                            "userId" to uid,
                            "customerId" to mappedCustomerId,
                            "customerName" to cleanName,
                            "customerPhone" to cleanPhone,
                            "type" to safeType,
                            "amount" to safeAmt,
                            "note" to cleanNote,
                            "balanceBefore" to safeBefore,
                            "balanceAfter" to safeAfter,
                            "transactionAt" to safeTxAt,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        batch.set(ref, payload)
                    }
                    hasWrites = true
                    restoredTxCount++
                }
                if (hasWrites) {
                    batch.commit().await()
                }
            }

            Result.success(Pair(archive.customers.size, restoredTxCount))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun getCustomersOnce(): Result<List<Customer>> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Signed out"))
        return try {
            val list = customersCol(uid).get().await()
                .toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users/$uid/customers")
            Result.failure(e)
        }
    }

    suspend fun getShopProfileOnce(): ShopProfile {
        val uid = auth.currentUser?.uid ?: return ShopProfile()
        return try {
            userDoc(uid).get().await().toObject(
                ShopProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: ShopProfile(id = uid, userId = uid)
        } catch (_: Exception) {
            ShopProfile(id = uid, userId = uid)
        }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(100)
        return cleaned.ifBlank { "rec_${System.nanoTime()}" }
    }

    companion object {
        @Volatile
        private var configuredDb: FirebaseFirestore? = null

        fun getConfiguredFirestore(context: Context): FirebaseFirestore {
            return configuredDb ?: synchronized(this) {
                configuredDb ?: run {
                    val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
                    val instance = FirebaseFirestore.getInstance(databaseId)
                    runCatching {
                        instance.firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(
                                persistentCacheSettings {
                                    setSizeBytes(100L * 1024L * 1024L) // 100 MB offline-first cache
                                }
                            )
                        }
                    }
                    instance
                }.also { configuredDb = it }
            }
        }
    }
}
