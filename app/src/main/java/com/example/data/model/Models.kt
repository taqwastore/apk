package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

enum class TransactionType(val wireValue: String) {
    BAKI("BAKI"),
    PAYMENT("PAYMENT");

    companion object {
        fun fromWire(raw: String?): TransactionType =
            entries.firstOrNull { it.wireValue == raw } ?: BAKI
    }
}

enum class BackupSource(val wireValue: String) {
    CLOUD("CLOUD"),
    TELEGRAM("TELEGRAM"),
    MANUAL("MANUAL");

    companion object {
        fun fromWire(raw: String?): BackupSource =
            entries.firstOrNull { it.wireValue == raw } ?: CLOUD
    }
}

enum class BackupStatus(val wireValue: String) {
    SUCCESS("SUCCESS"),
    FAILED("FAILED"),
    PENDING("PENDING"),
    NEVER("NEVER");

    companion object {
        fun fromWire(raw: String?): BackupStatus =
            entries.firstOrNull { it.wireValue == raw } ?: NEVER
    }
}

@Keep
@IgnoreExtraProperties
data class ShopProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val shopName: String = "Taqwa Store",
    val ownerName: String? = null,
    val shopPhone: String? = null,
    val shopAddress: String? = null,
    val autoSmsReminderEnabled: Boolean = false,
    val reminderIntervalDays: Long = 7L,
    val telegramAutoBackupEnabled: Boolean = true,
    val lastBackupAt: Long = 0L,
    val lastBackupStatus: String = BackupStatus.NEVER.wireValue,
    val lastBackupHash: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String? = null,
    val currentDue: Double = 0.0,
    val totalBaki: Double = 0.0,
    val totalPaid: Double = 0.0,
    val lastTransactionAt: Long = 0L,
    val lastReminderSentAt: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BakiTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val type: String = TransactionType.BAKI.wireValue,
    val amount: Double = 0.0,
    val note: String? = null,
    val balanceBefore: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val transactionAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val transactionType: TransactionType
        get() = TransactionType.fromWire(type)
}

@Keep
@IgnoreExtraProperties
data class EncryptedBackupRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val source: String = BackupSource.CLOUD.wireValue,
    val checksum: String = "",
    val customerCount: Long = 0L,
    val transactionCount: Long = 0L,
    val encryptedPayload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class BackupArchiveData(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val shopName: String,
    val ownerName: String?,
    val shopPhone: String?,
    val shopAddress: String?,
    val customers: List<Customer>,
    val transactions: List<BakiTransaction>
)

object BackupArchiveSerializer {

    fun toJson(archive: BackupArchiveData): String {
        val root = JSONObject()
        root.put("schemaVersion", archive.schemaVersion)
        root.put("exportedAt", archive.exportedAt)
        root.put("shopName", archive.shopName)
        if (!archive.ownerName.isNullOrBlank()) root.put("ownerName", archive.ownerName)
        if (!archive.shopPhone.isNullOrBlank()) root.put("shopPhone", archive.shopPhone)
        if (!archive.shopAddress.isNullOrBlank()) root.put("shopAddress", archive.shopAddress)

        val customersArray = JSONArray()
        for (c in archive.customers.sortedBy { it.id }) {
            customersArray.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("phone", c.phone)
                    if (!c.address.isNullOrBlank()) put("address", c.address)
                    put("currentDue", c.currentDue)
                    put("totalBaki", c.totalBaki)
                    put("totalPaid", c.totalPaid)
                    put("lastTransactionAt", c.lastTransactionAt)
                    c.lastReminderSentAt?.let { put("lastReminderSentAt", it) }
                }
            )
        }
        root.put("customers", customersArray)

        val txArray = JSONArray()
        for (t in archive.transactions.sortedBy { it.id }) {
            txArray.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("customerId", t.customerId)
                    put("customerName", t.customerName)
                    if (!t.customerPhone.isNullOrBlank()) put("customerPhone", t.customerPhone)
                    put("type", t.type)
                    put("amount", t.amount)
                    if (!t.note.isNullOrBlank()) put("note", t.note)
                    put("balanceBefore", t.balanceBefore)
                    put("balanceAfter", t.balanceAfter)
                    put("transactionAt", t.transactionAt)
                }
            )
        }
        root.put("transactions", txArray)
        return root.toString()
    }

    /**
     * Canonical content string (excluding exportedAt) used for SHA-256 deduplication so
     * identical shop data does not generate redundant backups every 15 minutes.
     */
    fun toCanonicalHashInput(archive: BackupArchiveData): String {
        val canonical = archive.copy(exportedAt = 0L)
        return toJson(canonical)
    }

    fun fromJson(json: String): BackupArchiveData {
        val root = JSONObject(json)
        val schemaVersion = root.optInt("schemaVersion", 1)
        val exportedAt = root.optLong("exportedAt", System.currentTimeMillis())
        val shopName = root.optString("shopName", "Taqwa Store").ifBlank { "Taqwa Store" }
        val ownerName = root.optString("ownerName", "").takeIf { it.isNotBlank() }
        val shopPhone = root.optString("shopPhone", "").takeIf { it.isNotBlank() }
        val shopAddress = root.optString("shopAddress", "").takeIf { it.isNotBlank() }

        val customers = mutableListOf<Customer>()
        val customersArray = root.optJSONArray("customers") ?: JSONArray()
        for (i in 0 until customersArray.length()) {
            val obj = customersArray.getJSONObject(i)
            customers.add(
                Customer(
                    id = obj.optString("id", ""),
                    name = obj.optString("name", ""),
                    phone = obj.optString("phone", ""),
                    address = obj.optString("address", "").takeIf { it.isNotBlank() },
                    currentDue = obj.optDouble("currentDue", 0.0),
                    totalBaki = obj.optDouble("totalBaki", 0.0),
                    totalPaid = obj.optDouble("totalPaid", 0.0),
                    lastTransactionAt = obj.optLong("lastTransactionAt", 0L),
                    lastReminderSentAt = if (obj.has("lastReminderSentAt")) obj.optLong("lastReminderSentAt") else null
                )
            )
        }

        val transactions = mutableListOf<BakiTransaction>()
        val txArray = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArray.length()) {
            val obj = txArray.getJSONObject(i)
            transactions.add(
                BakiTransaction(
                    id = obj.optString("id", ""),
                    customerId = obj.optString("customerId", ""),
                    customerName = obj.optString("customerName", ""),
                    customerPhone = obj.optString("customerPhone", "").takeIf { it.isNotBlank() },
                    type = TransactionType.fromWire(obj.optString("type", "BAKI")).wireValue,
                    amount = obj.optDouble("amount", 0.0),
                    note = obj.optString("note", "").takeIf { it.isNotBlank() },
                    balanceBefore = obj.optDouble("balanceBefore", 0.0),
                    balanceAfter = obj.optDouble("balanceAfter", 0.0),
                    transactionAt = obj.optLong("transactionAt", System.currentTimeMillis())
                )
            )
        }

        return BackupArchiveData(
            schemaVersion = schemaVersion,
            exportedAt = exportedAt,
            shopName = shopName,
            ownerName = ownerName,
            shopPhone = shopPhone,
            shopAddress = shopAddress,
            customers = customers,
            transactions = transactions
        )
    }
}
