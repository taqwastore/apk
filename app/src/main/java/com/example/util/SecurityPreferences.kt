package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig

/**
 * Local security & app preferences store (salted PBKDF2 PIN hash, non-secret Telegram Chat ID,
 * custom backup passphrase, and last sync telemetry).
 */
class SecurityPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinEnabled(): Boolean = prefs.getBoolean(KEY_PIN_ENABLED, false) &&
        !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(pin: String) {
        val (hash, salt) = CryptoManager.hashPin(pin)
        prefs.edit()
            .putString(KEY_PIN_HASH, hash)
            .putString(KEY_PIN_SALT, salt)
            .putBoolean(KEY_PIN_ENABLED, true)
            .apply()
    }

    fun disablePin() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .putBoolean(KEY_PIN_ENABLED, false)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val hash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        return CryptoManager.verifyPin(pin, hash, salt)
    }

    fun getTelegramChatId(): String {
        val saved = prefs.getString(KEY_TELEGRAM_CHAT_ID, "")?.trim().orEmpty()
        if (saved.isNotBlank()) return saved
        val fromBuild = BuildConfig.TELEGRAM_CHAT_ID.trim()
        return if (fromBuild.isNotBlank() && fromBuild != "YOUR_TELEGRAM_CHAT_ID") fromBuild else ""
    }

    fun setTelegramChatId(chatId: String) {
        prefs.edit().putString(KEY_TELEGRAM_CHAT_ID, chatId.trim()).apply()
    }

    fun getTelegramProxyUrl(): String {
        val saved = prefs.getString(KEY_TELEGRAM_PROXY_URL, "")?.trim().orEmpty()
        if (saved.isNotBlank()) return saved
        val fromBuild = BuildConfig.TELEGRAM_BACKUP_PROXY_URL.trim()
        return if (fromBuild.isNotBlank() && fromBuild != "YOUR_SECURE_BACKUP_PROXY_URL") fromBuild else ""
    }

    fun setTelegramProxyUrl(url: String) {
        prefs.edit().putString(KEY_TELEGRAM_PROXY_URL, url.trim()).apply()
    }

    fun getTelegramLastFileId(): String =
        prefs.getString(KEY_TELEGRAM_LAST_FILE_ID, "")?.trim().orEmpty()

    fun setTelegramLastFileId(fileId: String) {
        prefs.edit().putString(KEY_TELEGRAM_LAST_FILE_ID, fileId.trim()).apply()
    }

    fun getLastBackupHash(): String =
        prefs.getString(KEY_LAST_BACKUP_HASH, "")?.trim().orEmpty()

    fun setLastBackupMeta(timestampMillis: Long, status: String, checksum: String) {
        prefs.edit()
            .putLong(KEY_LAST_BACKUP_AT, timestampMillis)
            .putString(KEY_LAST_BACKUP_STATUS, status)
            .putString(KEY_LAST_BACKUP_HASH, checksum)
            .apply()
    }

    fun getLastBackupAt(): Long = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)

    fun getLastBackupStatus(): String = prefs.getString(KEY_LAST_BACKUP_STATUS, "NEVER") ?: "NEVER"

    fun getBackupPassphrase(userId: String): String {
        val custom = prefs.getString(KEY_CUSTOM_PASSPHRASE, "")?.trim().orEmpty()
        return if (custom.isNotBlank()) custom else "taqwa-baki-v1-$userId"
    }

    fun hasCustomBackupPassphrase(): Boolean =
        !prefs.getString(KEY_CUSTOM_PASSPHRASE, "").isNullOrBlank()

    fun setCustomBackupPassphrase(passphrase: String) {
        prefs.edit().putString(KEY_CUSTOM_PASSPHRASE, passphrase.trim()).apply()
    }

    fun isTelegramAutoBackupEnabled(): Boolean =
        prefs.getBoolean(KEY_TELEGRAM_AUTO_BACKUP, true)

    fun setTelegramAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TELEGRAM_AUTO_BACKUP, enabled).apply()
    }

    fun isAutoSmsReminderEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_SMS_REMINDER, false)

    fun setAutoSmsReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SMS_REMINDER, enabled).apply()
    }

    fun getReminderIntervalDays(): Int =
        prefs.getInt(KEY_REMINDER_INTERVAL_DAYS, 7).coerceIn(1, 90)

    fun setReminderIntervalDays(days: Int) {
        prefs.edit().putInt(KEY_REMINDER_INTERVAL_DAYS, days.coerceIn(1, 90)).apply()
    }

    companion object {
        private const val PREFS_NAME = "taqwa_baki_security_prefs"
        private const val KEY_PIN_ENABLED = "pin_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_TELEGRAM_CHAT_ID = "telegram_chat_id"
        private const val KEY_TELEGRAM_PROXY_URL = "telegram_proxy_url"
        private const val KEY_TELEGRAM_LAST_FILE_ID = "telegram_last_file_id"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at"
        private const val KEY_LAST_BACKUP_STATUS = "last_backup_status"
        private const val KEY_LAST_BACKUP_HASH = "last_backup_hash"
        private const val KEY_CUSTOM_PASSPHRASE = "custom_backup_passphrase"
        private const val KEY_TELEGRAM_AUTO_BACKUP = "telegram_auto_backup"
        private const val KEY_AUTO_SMS_REMINDER = "auto_sms_reminder"
        private const val KEY_REMINDER_INTERVAL_DAYS = "reminder_interval_days"
    }
}
