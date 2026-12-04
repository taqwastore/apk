package com.example.messaging

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import com.example.util.BengaliFormatter

enum class MessageChannel(val labelBn: String) {
    SMS("SMS"),
    WHATSAPP("WhatsApp"),
    IMO("imo")
}

object DueMessageHelper {

    fun buildDueMessage(
        customerName: String,
        dueAmount: Double,
        shopName: String
    ): String {
        val safeShop = shopName.trim().ifBlank { "Taqwa Store" }
        val safeCustomer = customerName.trim().ifBlank { "গ্রাহক" }
        val amountText = BengaliFormatter.formatTakaPlain(dueAmount.coerceAtLeast(0.0))
        return buildString {
            appendLine("আসসালামু আলাইকুম।")
            appendLine()
            appendLine("প্রিয় $safeCustomer,")
            appendLine()
            appendLine("আপনার $safeShop-এ বর্তমান বাকি রয়েছে $amountText টাকা।")
            appendLine()
            appendLine("অনুগ্রহ করে সুবিধামতো বকেয়া টাকা পরিশোধ করবেন।")
            appendLine()
            appendLine("ধন্যবাদান্তে,")
            append(safeShop)
        }
    }

    fun sendDirectSms(context: Context, rawPhone: String, message: String): Result<Unit> {
        return try {
            val phone = BengaliFormatter.cleanPhoneNumber(rawPhone)
            require(phone.length >= 5) { "কাস্টমারের সঠিক মোবাইল নম্বর নেই।" }
            val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
                    ?: throw IllegalStateException("এই ডিভাইসে সরাসরি SMS সাপোর্ট নেই।")
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phone, null, message, null, null)
            }
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("SMS পাঠানোর অনুমতি দেওয়া হয়নি।"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openSmsComposer(context: Context, rawPhone: String, message: String): Result<Unit> {
        return try {
            val phone = BengaliFormatter.cleanPhoneNumber(rawPhone)
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:$phone")
                putExtra("sms_body", message)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("SMS অ্যাপ খোলা যায়নি।"))
        }
    }

    fun openWhatsApp(context: Context, rawPhone: String, message: String): Result<Unit> {
        return try {
            val formattedPhone = BengaliFormatter.normalizeBdPhoneForWhatsApp(rawPhone)
            val encodedText = Uri.encode(message)
            val waUri = Uri.parse("https://wa.me/$formattedPhone?text=$encodedText")
            val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            // Prefer installed WhatsApp or WhatsApp Business directly when available
            val pm = context.packageManager
            val whatsappPkg = when {
                isPackageInstalled(context, "com.whatsapp") -> "com.whatsapp"
                isPackageInstalled(context, "com.whatsapp.w4b") -> "com.whatsapp.w4b"
                else -> null
            }
            if (whatsappPkg != null) {
                waIntent.setPackage(whatsappPkg)
            }

            if (waIntent.resolveActivity(pm) != null) {
                context.startActivity(waIntent)
                Result.success(Unit)
            } else {
                // Fallback to browser / share sheet
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(shareIntent, "WhatsApp-এ পাঠান").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("WhatsApp খোলা যায়নি: ${e.localizedMessage ?: ""}"))
        }
    }

    fun openImoOrShare(context: Context, rawPhone: String, message: String): Result<String> {
        return try {
            val phone = BengaliFormatter.cleanPhoneNumber(rawPhone)
            // Copy phone number to clipboard so shopkeeper can locate contact in imo in 1 tap
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Customer Phone", phone))

            val imoPkg = "com.imo.android.imoim"
            if (isPackageInstalled(context, imoPkg)) {
                val imoIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(imoPkg)
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(imoIntent)
                Result.success("imo খোলা হয়েছে (নম্বর $phone কপি করা হয়েছে)।")
            } else {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(shareIntent, "imo বা অন্য অ্যাপে শেয়ার করুন").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                Result.success("শেয়ার মেনু খোলা হয়েছে (নম্বর $phone কপি করা হয়েছে)।")
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("imo-তে শেয়ার করা যায়নি।"))
        }
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
