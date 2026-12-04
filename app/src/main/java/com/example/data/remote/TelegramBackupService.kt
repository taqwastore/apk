package com.example.data.remote

import com.example.BuildConfig
import com.example.util.BengaliFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class TelegramUploadResult(
    val uploaded: Boolean,
    val skippedBecauseUnconfigured: Boolean = false,
    val fileId: String? = null,
    val message: String
)

/**
 * Handles encrypted backup upload & restore with Telegram Bot API or a configured HTTPS server-side
 * relay proxy (recommended so the bot token remains strictly on the server).
 */
class TelegramBackupService {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun isConfigured(chatId: String, proxyUrl: String): Boolean {
        if (isValidHttpsProxyUrl(proxyUrl)) return true
        return hasValidBotToken() && chatId.isNotBlank()
    }

    fun isUsingSecureProxy(proxyUrl: String): Boolean = isValidHttpsProxyUrl(proxyUrl)

    private fun hasValidBotToken(): Boolean {
        val token = BuildConfig.TELEGRAM_BOT_TOKEN.trim()
        return token.isNotBlank() && token != "YOUR_TELEGRAM_BOT_TOKEN" && token.contains(":")
    }

    private fun isValidHttpsProxyUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank() || trimmed == "YOUR_SECURE_BACKUP_PROXY_URL") return false
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            val host = uri.host?.lowercase() ?: return false
            if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "169.254.169.254") {
                return false
            }
            if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("172.16.")) {
                return false
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun uploadEncryptedBackup(
        encryptedPayload: String,
        checksum: String,
        shopName: String,
        customerCount: Int,
        transactionCount: Int,
        totalDue: Double,
        chatId: String,
        proxyUrl: String
    ): TelegramUploadResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fileName = "taqwa_baki_backup_${BengaliFormatter.formatIsoDate(now)}.taqwa.enc"
        val caption = buildString {
            append("🔐 $shopName — এনক্রিপ্টেড ব্যাকআপ\n")
            append("কাস্টমার: ${BengaliFormatter.formatInt(customerCount)} জন | লেনদেন: ${BengaliFormatter.formatInt(transactionCount)} টি\n")
            append("মোট পাওনা: ${BengaliFormatter.formatTaka(totalDue)}\n")
            append("সময়: ${BengaliFormatter.formatDateTime(now)}\n")
            append("SHA256: ${checksum.take(12)}")
        }

        // Priority 1: Secure Server-Side Proxy (Bot Token stays exclusively on backend)
        if (isValidHttpsProxyUrl(proxyUrl)) {
            return@withContext try {
                val host = URI(proxyUrl.trim()).host
                val addr = InetAddress.getByName(host)
                if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress) {
                    return@withContext TelegramUploadResult(
                        uploaded = false,
                        message = "নিরাপত্তা কারণে লোকাল প্রক্সি URL অনুমোদিত নয়।"
                    )
                }

                val jsonBody = JSONObject().apply {
                    put("fileName", fileName)
                    put("caption", caption)
                    put("checksum", checksum)
                    put("chatId", chatId)
                    put("encryptedPayload", encryptedPayload)
                }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

                val request = Request.Builder()
                    .url(proxyUrl.trim())
                    .post(jsonBody)
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val fileId = runCatching { JSONObject(bodyStr).optString("file_id", "") }
                            .getOrNull()?.takeIf { it.isNotBlank() }
                        TelegramUploadResult(
                            uploaded = true,
                            fileId = fileId,
                            message = "সিকিউর সার্ভারের মাধ্যমে টেলিগ্রাম ব্যাকআপ সম্পন্ন হয়েছে।"
                        )
                    } else {
                        TelegramUploadResult(
                            uploaded = false,
                            message = "সার্ভার ব্যাকআপ ব্যর্থ হয়েছে (HTTP ${response.code})"
                        )
                    }
                }
            } catch (e: Exception) {
                TelegramUploadResult(
                    uploaded = false,
                    message = "সার্ভার সংযোগ ব্যর্থ: ${e.localizedMessage ?: "নেটওয়ার্ক সমস্যা"}"
                )
            }
        }

        // Priority 2: Direct Telegram Bot API via BuildConfig Secret (Prototype / Private Shop Build)
        if (hasValidBotToken() && chatId.isNotBlank()) {
            return@withContext try {
                val token = BuildConfig.TELEGRAM_BOT_TOKEN.trim()
                val fileBody = encryptedPayload.toByteArray(Charsets.UTF_8)
                    .toRequestBody("application/octet-stream".toMediaType())

                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("chat_id", chatId.trim())
                    .addFormDataPart("caption", caption)
                    .addFormDataPart("document", fileName, fileBody)
                    .build()

                val request = Request.Builder()
                    .url("https://api.telegram.org/bot$token/sendDocument")
                    .post(multipart)
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                        val ok = json?.optBoolean("ok", false) == true
                        val fileId = json?.optJSONObject("result")
                            ?.optJSONObject("document")
                            ?.optString("file_id", "")
                            ?.takeIf { it.isNotBlank() }
                        if (ok) {
                            TelegramUploadResult(
                                uploaded = true,
                                fileId = fileId,
                                message = "টেলিগ্রামে এনক্রিপ্টেড ব্যাকআপ সফলভাবে সংরক্ষিত হয়েছে।"
                            )
                        } else {
                            TelegramUploadResult(
                                uploaded = false,
                                message = "টেলিগ্রাম ব্যাকআপ ব্যর্থ: ${json?.optString("description") ?: "অজানা ত্রুটি"}"
                            )
                        }
                    } else {
                        TelegramUploadResult(
                            uploaded = false,
                            message = "টেলিগ্রাম API ত্রুটি (HTTP ${response.code})"
                        )
                    }
                }
            } catch (e: Exception) {
                TelegramUploadResult(
                    uploaded = false,
                    message = "টেলিগ্রাম নেটওয়ার্ক ত্রুটি: ${e.localizedMessage ?: "ইন্টারনেট যাচাই করুন"}"
                )
            }
        }

        TelegramUploadResult(
            uploaded = false,
            skippedBecauseUnconfigured = true,
            message = "টেলিগ্রাম কনফিগার করা হয়নি — ক্লাউড ও লোকাল এনক্রিপ্টেড ভল্টে ব্যাকআপ সংরক্ষিত হয়েছে।"
        )
    }

    /**
     * Downloads the latest encrypted `.taqwa.enc` document from Telegram using saved file_id or
     * recent bot updates.
     */
    suspend fun downloadLatestEncryptedBackup(
        savedFileId: String,
        chatId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasValidBotToken()) {
            return@withContext Result.failure(
                IllegalStateException("টেলিগ্রাম বট টোকেন কনফিগার করা হয়নি। AI Studio Secrets-এ TELEGRAM_BOT_TOKEN সেট করুন অথবা ক্লাউড/ফাইল থেকে রিস্টোর করুন।")
            )
        }
        val token = BuildConfig.TELEGRAM_BOT_TOKEN.trim()
        try {
            var targetFileId = savedFileId.trim()

            if (targetFileId.isBlank()) {
                val updatesReq = Request.Builder()
                    .url("https://api.telegram.org/bot$token/getUpdates?limit=30")
                    .get()
                    .build()
                client.newCall(updatesReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("টেলিগ্রাম আপডেট আনা যায়নি (HTTP ${resp.code})"))
                    }
                    val results = JSONObject(body).optJSONArray("result")
                    if (results != null) {
                        for (i in results.length() - 1 downTo 0) {
                            val item = results.optJSONObject(i) ?: continue
                            val msg = item.optJSONObject("message")
                                ?: item.optJSONObject("channel_post")
                                ?: continue
                            val msgChatId = msg.optJSONObject("chat")?.optLong("id")?.toString()
                            if (chatId.isNotBlank() && msgChatId != null && msgChatId != chatId.trim()) {
                                continue
                            }
                            val doc = msg.optJSONObject("document") ?: continue
                            val name = doc.optString("file_name", "")
                            if (name.endsWith(".taqwa.enc")) {
                                targetFileId = doc.optString("file_id", "")
                                break
                            }
                        }
                    }
                }
            }

            if (targetFileId.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("টেলিগ্রামে কোনো .taqwa.enc ব্যাকআপ ফাইল পাওয়া যায়নি।")
                )
            }

            val fileMetaReq = Request.Builder()
                .url("https://api.telegram.org/bot$token/getFile?file_id=$targetFileId")
                .get()
                .build()
            val filePath = client.newCall(fileMetaReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("টেলিগ্রাম ফাইল তথ্য আনা যায়নি।"))
                }
                JSONObject(body).optJSONObject("result")?.optString("file_path", "").orEmpty()
            }

            if (filePath.isBlank()) {
                return@withContext Result.failure(IllegalStateException("টেলিগ্রাম ফাইল পাথ পাওয়া যায়নি।"))
            }

            val downloadReq = Request.Builder()
                .url("https://api.telegram.org/file/bot$token/$filePath")
                .get()
                .build()
            client.newCall(downloadReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("টেলিগ্রাম থেকে ব্যাকআপ ডাউনলোড ব্যর্থ।"))
                }
                val payload = resp.body?.string()?.trim().orEmpty()
                if (payload.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("ব্যাকআপ ফাইলটি খালি।"))
                }
                Result.success(payload)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
