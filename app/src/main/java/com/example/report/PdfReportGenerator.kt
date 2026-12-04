package com.example.report

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.TransactionType
import com.example.util.BengaliFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN

    suspend fun generateShopReportPdf(
        context: Context,
        shopName: String,
        periodLabel: String,
        customers: List<Customer>,
        transactions: List<BakiTransaction>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri) ?: Typeface.DEFAULT
            val pdf = PdfDocument()
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas

            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B6E4F") }
            val lightBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F8F5") }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D4E7DE")
                strokeWidth = 1f
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.WHITE
                textSize = 20f
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#D1FAE5")
                textSize = 11f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#0B6E4F")
                textSize = 13f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#1A2E25")
                textSize = 10.5f
            }
            val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#1A2E25")
                textSize = 10.5f
            }
            val bakiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#C62828")
                textSize = 10.5f
            }
            val paidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#0E8A58")
                textSize = 10.5f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#5C7368")
                textSize = 9.5f
            }

            fun startNextPage(): Float {
                drawFooter(canvas, mutedPaint, pageNumber)
                pdf.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                return MARGIN + 12f
            }

            // Emerald Header Banner
            canvas.drawRoundRect(
                RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 78f),
                10f, 10f, headerBgPaint
            )
            canvas.drawText(shopName, MARGIN + 16f, MARGIN + 30f, titlePaint)
            canvas.drawText("বাকি ও আদায় রিপোর্ট — $periodLabel", MARGIN + 16f, MARGIN + 50f, subtitlePaint)
            canvas.drawText(
                "তৈরির সময়: ${BengaliFormatter.formatDateTime(System.currentTimeMillis())}",
                MARGIN + 16f, MARGIN + 66f, subtitlePaint
            )

            var y = MARGIN + 98f

            // Summary KPI Row
            val periodBaki = transactions.filter { it.transactionType == TransactionType.BAKI }.sumOf { it.amount }
            val periodPaid = transactions.filter { it.transactionType == TransactionType.PAYMENT }.sumOf { it.amount }
            val totalShopDue = customers.sumOf { it.currentDue.coerceAtLeast(0.0) }

            val boxWidth = (CONTENT_WIDTH - 24f) / 3f
            drawKpiBox(canvas, MARGIN, y, boxWidth, "সময়কালের বাকি", BengaliFormatter.formatTaka(periodBaki), lightBgPaint, mutedPaint, bakiPaint)
            drawKpiBox(canvas, MARGIN + boxWidth + 12f, y, boxWidth, "সময়কালের আদায়", BengaliFormatter.formatTaka(periodPaid), lightBgPaint, mutedPaint, paidPaint)
            drawKpiBox(canvas, MARGIN + (boxWidth + 12f) * 2, y, boxWidth, "মোট পাওনা (${BengaliFormatter.formatInt(customers.size)} জন)", BengaliFormatter.formatTaka(totalShopDue), lightBgPaint, mutedPaint, sectionPaint)

            y += 66f

            // Section 1: Customer Due Summary
            val dueCustomers = customers.filter { it.currentDue > 0.0 }.sortedByDescending { it.currentDue }
            canvas.drawText("বকেয়া কাস্টমার তালিকা (${BengaliFormatter.formatInt(dueCustomers.size)} জন)", MARGIN, y, sectionPaint)
            y += 12f
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, lightBgPaint)
            canvas.drawText("কাস্টমারের নাম", MARGIN + 6f, y + 15f, boldBodyPaint)
            canvas.drawText("মোবাইল", MARGIN + 200f, y + 15f, boldBodyPaint)
            canvas.drawText("মোট বাকি", MARGIN + 315f, y + 15f, boldBodyPaint)
            canvas.drawText("বর্তমান পাওনা", MARGIN + 425f, y + 15f, boldBodyPaint)
            y += 28f

            if (dueCustomers.isEmpty()) {
                canvas.drawText("কোনো বকেয়া কাস্টমার নেই।", MARGIN + 6f, y + 8f, mutedPaint)
                y += 24f
            } else {
                for (c in dueCustomers) {
                    if (y > PAGE_HEIGHT - 70f) y = startNextPage()
                    canvas.drawText(c.name.take(26), MARGIN + 6f, y + 10f, bodyPaint)
                    canvas.drawText(BengaliFormatter.toBengaliDigits(c.phone.take(15)), MARGIN + 200f, y + 10f, bodyPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(c.totalBaki), MARGIN + 315f, y + 10f, bodyPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(c.currentDue), MARGIN + 425f, y + 10f, bakiPaint)
                    y += 18f
                    canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
                    y += 4f
                }
            }

            y += 18f
            if (y > PAGE_HEIGHT - 120f) y = startNextPage()

            // Section 2: Transactions Ledger
            canvas.drawText("লেনদেনের বিবরণ (${BengaliFormatter.formatInt(transactions.size)} টি)", MARGIN, y, sectionPaint)
            y += 12f
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, lightBgPaint)
            canvas.drawText("তারিখ", MARGIN + 6f, y + 15f, boldBodyPaint)
            canvas.drawText("কাস্টমার ও বিবরণ", MARGIN + 105f, y + 15f, boldBodyPaint)
            canvas.drawText("ধরন", MARGIN + 320f, y + 15f, boldBodyPaint)
            canvas.drawText("টাকা", MARGIN + 385f, y + 15f, boldBodyPaint)
            canvas.drawText("পরের জের", MARGIN + 455f, y + 15f, boldBodyPaint)
            y += 28f

            if (transactions.isEmpty()) {
                canvas.drawText("এই সময়কালে কোনো লেনদেন পাওয়া যায়নি।", MARGIN + 6f, y + 8f, mutedPaint)
            } else {
                for (tx in transactions) {
                    if (y > PAGE_HEIGHT - 70f) y = startNextPage()
                    val isBaki = tx.transactionType == TransactionType.BAKI
                    val detail = if (!tx.note.isNullOrBlank()) "${tx.customerName} (${tx.note})" else tx.customerName
                    canvas.drawText(BengaliFormatter.formatShortDay(tx.transactionAt), MARGIN + 6f, y + 10f, bodyPaint)
                    canvas.drawText(detail.take(30), MARGIN + 105f, y + 10f, bodyPaint)
                    canvas.drawText(if (isBaki) "বাকি" else "আদায়", MARGIN + 320f, y + 10f, if (isBaki) bakiPaint else paidPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(tx.amount), MARGIN + 385f, y + 10f, if (isBaki) bakiPaint else paidPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(tx.balanceAfter), MARGIN + 455f, y + 10f, bodyPaint)
                    y += 18f
                    canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
                    y += 4f
                }
            }

            drawFooter(canvas, mutedPaint, pageNumber)
            pdf.finishPage(page)

            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val file = File(outDir, "Taqwa_Report_${BengaliFormatter.formatIsoDate(System.currentTimeMillis())}.pdf")
            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateCustomerStatementPdf(
        context: Context,
        shopName: String,
        customer: Customer,
        transactions: List<BakiTransaction>
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri) ?: Typeface.DEFAULT
            val pdf = PdfDocument()
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas

            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B6E4F") }
            val lightBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F8F5") }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D4E7DE")
                strokeWidth = 1f
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.WHITE
                textSize = 19f
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#D1FAE5")
                textSize = 11f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#0B6E4F")
                textSize = 13f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#1A2E25")
                textSize = 10.5f
            }
            val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#1A2E25")
                textSize = 10.5f
            }
            val bakiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#C62828")
                textSize = 10.5f
            }
            val paidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                color = Color.parseColor("#0E8A58")
                textSize = 10.5f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                color = Color.parseColor("#5C7368")
                textSize = 9.5f
            }

            fun startNextPage(): Float {
                drawFooter(canvas, mutedPaint, pageNumber)
                pdf.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                return MARGIN + 12f
            }

            canvas.drawRoundRect(
                RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 82f),
                10f, 10f, headerBgPaint
            )
            canvas.drawText(shopName, MARGIN + 16f, MARGIN + 28f, titlePaint)
            canvas.drawText("কাস্টমার হিসাব বিবরণী: ${customer.name}", MARGIN + 16f, MARGIN + 48f, subtitlePaint)
            val contactLine = buildString {
                append("মোবাইল: ${BengaliFormatter.toBengaliDigits(customer.phone)}")
                if (!customer.address.isNullOrBlank()) append(" | ঠিকানা: ${customer.address}")
            }
            canvas.drawText(contactLine.take(75), MARGIN + 16f, MARGIN + 66f, subtitlePaint)

            var y = MARGIN + 102f
            val boxWidth = (CONTENT_WIDTH - 24f) / 3f
            drawKpiBox(canvas, MARGIN, y, boxWidth, "বর্তমান বাকি", BengaliFormatter.formatTaka(customer.currentDue), lightBgPaint, mutedPaint, bakiPaint)
            drawKpiBox(canvas, MARGIN + boxWidth + 12f, y, boxWidth, "মোট কেনাকাটা", BengaliFormatter.formatTaka(customer.totalBaki), lightBgPaint, mutedPaint, boldBodyPaint)
            drawKpiBox(canvas, MARGIN + (boxWidth + 12f) * 2, y, boxWidth, "মোট পরিশোধ", BengaliFormatter.formatTaka(customer.totalPaid), lightBgPaint, mutedPaint, paidPaint)

            y += 66f
            canvas.drawText("সম্পূর্ণ লেনদেনের ইতিহাস (${BengaliFormatter.formatInt(transactions.size)} টি)", MARGIN, y, sectionPaint)
            y += 12f
            canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, lightBgPaint)
            canvas.drawText("তারিখ", MARGIN + 6f, y + 15f, boldBodyPaint)
            canvas.drawText("বিবরণ", MARGIN + 95f, y + 15f, boldBodyPaint)
            canvas.drawText("আগের জের", MARGIN + 260f, y + 15f, boldBodyPaint)
            canvas.drawText("বাকি/আদায়", MARGIN + 345f, y + 15f, boldBodyPaint)
            canvas.drawText("পরের জের", MARGIN + 440f, y + 15f, boldBodyPaint)
            y += 28f

            if (transactions.isEmpty()) {
                canvas.drawText("কোনো লেনদেনের ইতিহাস পাওয়া যায়নি।", MARGIN + 6f, y + 8f, mutedPaint)
            } else {
                for (tx in transactions) {
                    if (y > PAGE_HEIGHT - 70f) y = startNextPage()
                    val isBaki = tx.transactionType == TransactionType.BAKI
                    canvas.drawText(BengaliFormatter.formatShortDay(tx.transactionAt), MARGIN + 6f, y + 10f, bodyPaint)
                    canvas.drawText((tx.note ?: if (isBaki) "বাকি ক্রয়" else "নগদ জমা").take(24), MARGIN + 95f, y + 10f, bodyPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(tx.balanceBefore), MARGIN + 260f, y + 10f, bodyPaint)
                    val amtPrefix = if (isBaki) "+ " else "- "
                    canvas.drawText(amtPrefix + BengaliFormatter.formatTaka(tx.amount), MARGIN + 345f, y + 10f, if (isBaki) bakiPaint else paidPaint)
                    canvas.drawText(BengaliFormatter.formatTaka(tx.balanceAfter), MARGIN + 440f, y + 10f, boldBodyPaint)
                    y += 18f
                    canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
                    y += 4f
                }
            }

            drawFooter(canvas, mutedPaint, pageNumber)
            pdf.finishPage(page)

            val outDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = customer.name.replace(Regex("[^a-zA-Z0-9\\u0980-\\u09FF]"), "_").take(20)
            val file = File(outDir, "Statement_${safeName}_${BengaliFormatter.formatIsoDate(System.currentTimeMillis())}.pdf")
            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun drawKpiBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        label: String,
        value: String,
        bgPaint: Paint,
        labelPaint: Paint,
        valuePaint: Paint
    ) {
        canvas.drawRoundRect(RectF(x, y, x + width, y + 48f), 8f, 8f, bgPaint)
        canvas.drawText(label, x + 10f, y + 18f, labelPaint)
        canvas.drawText(value, x + 10f, y + 38f, valuePaint)
    }

    private fun drawFooter(canvas: Canvas, mutedPaint: Paint, pageNumber: Int) {
        canvas.drawText(
            "Taqwa Smart Baki Khata — পৃষ্ঠা ${BengaliFormatter.formatInt(pageNumber)}",
            MARGIN,
            PAGE_HEIGHT - 20f,
            mutedPaint
        )
    }

    fun sharePdfFile(context: Context, file: File): Result<Unit> {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Taqwa Smart Baki Khata রিপোর্ট")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "PDF রিপোর্ট শেয়ার করুন").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
