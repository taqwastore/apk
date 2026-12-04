package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BakiTransaction
import com.example.data.model.TransactionType
import com.example.report.PdfReportGenerator
import com.example.ui.LedgerUiState
import com.example.ui.theme.AdaiGreen
import com.example.ui.theme.AdaiGreenBg
import com.example.ui.theme.BakiRed
import com.example.ui.theme.BakiRedBg
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.util.BengaliFormatter
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class ReportPeriod(val label: String) {
    TODAY("আজ"),
    LAST_7_DAYS("গত ৭ দিন"),
    THIS_MONTH("এই মাস"),
    ALL_TIME("সব সময়"),
    CUSTOM("তারিখ রেঞ্জ")
}

private enum class TxTypeFilter(val label: String) {
    ALL("সব"),
    BAKI("শুধু বাকি"),
    PAYMENT("শুধু আদায়")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: LedgerUiState,
    onTransactionClick: (BakiTransaction) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedPeriod by remember { mutableStateOf(ReportPeriod.THIS_MONTH) }
    var customStartMillis by remember { mutableStateOf<Long?>(null) }
    var customEndMillis by remember { mutableStateOf<Long?>(null) }
    var showDateRangePicker by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(TxTypeFilter.ALL) }
    var isExportingPdf by remember { mutableStateOf(false) }

    val (rangeStart, rangeEnd, periodLabel) = remember(selectedPeriod, customStartMillis, customEndMillis) {
        val now = System.currentTimeMillis()
        val todayStart = BengaliFormatter.startOfDayMillis(now)
        val todayEnd = BengaliFormatter.endOfDayMillis(now)
        when (selectedPeriod) {
            ReportPeriod.TODAY -> Triple(todayStart, todayEnd, "আজ (${BengaliFormatter.formatDateOnly(now)})")
            ReportPeriod.LAST_7_DAYS -> Triple(todayStart - 6 * 86_400_000L, todayEnd, "গত ৭ দিন")
            ReportPeriod.THIS_MONTH -> {
                val cal = Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                Triple(cal.timeInMillis, todayEnd, "চলতি মাস")
            }
            ReportPeriod.ALL_TIME -> Triple(0L, Long.MAX_VALUE, "সম্পূর্ণ সময়কাল")
            ReportPeriod.CUSTOM -> {
                val s = customStartMillis?.let { BengaliFormatter.startOfDayMillis(it) } ?: todayStart
                val e = customEndMillis?.let { BengaliFormatter.endOfDayMillis(it) } ?: todayEnd
                Triple(s, e, "${BengaliFormatter.formatDateOnly(s)} - ${BengaliFormatter.formatDateOnly(e)}")
            }
        }
    }

    val filteredTransactions = remember(state.transactions, rangeStart, rangeEnd, searchQuery, typeFilter) {
        val q = searchQuery.trim()
        val asciiQ = BengaliFormatter.toAsciiDigits(q)
        state.transactions.filter { tx ->
            val inRange = tx.transactionAt in rangeStart..rangeEnd
            val matchesType = when (typeFilter) {
                TxTypeFilter.ALL -> true
                TxTypeFilter.BAKI -> tx.transactionType == TransactionType.BAKI
                TxTypeFilter.PAYMENT -> tx.transactionType == TransactionType.PAYMENT
            }
            val matchesSearch = q.isEmpty() ||
                tx.customerName.contains(q, ignoreCase = true) ||
                (tx.customerPhone?.contains(asciiQ, ignoreCase = true) == true) ||
                (tx.note?.contains(q, ignoreCase = true) == true)
            inRange && matchesType && matchesSearch
        }
    }

    val periodBaki = remember(filteredTransactions) {
        filteredTransactions.filter { it.transactionType == TransactionType.BAKI }.sumOf { it.amount }
    }
    val periodPaid = remember(filteredTransactions) {
        filteredTransactions.filter { it.transactionType == TransactionType.PAYMENT }.sumOf { it.amount }
    }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = customStartMillis,
            initialSelectedEndDateMillis = customEndMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        customStartMillis = pickerState.selectedStartDateMillis
                        customEndMillis = pickerState.selectedEndDateMillis ?: pickerState.selectedStartDateMillis
                        selectedPeriod = ReportPeriod.CUSTOM
                        showDateRangePicker = false
                    }
                ) {
                    Text("নির্বাচন করুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("বাতিল")
                }
            }
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        text = "রিপোর্টের তারিখ রেঞ্জ নির্বাচন করুন",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                modifier = Modifier.height(460.dp)
            )
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("রিপোর্ট ও হিসাব অনুসন্ধান", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "সময়কাল: $periodLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Period Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportPeriod.entries.forEach { period ->
                    val selected = selectedPeriod == period
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                if (period == ReportPeriod.CUSTOM) {
                                    showDateRangePicker = true
                                } else {
                                    selectedPeriod = period
                                }
                            }
                            .testTag("report_period_${period.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (period == ReportPeriod.CUSTOM) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else EmeraldPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = period.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Summary KPI Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportStatCard(
                    title = "মোট বাকি",
                    value = BengaliFormatter.formatTaka(periodBaki),
                    accent = BakiRed,
                    bg = BakiRedBg,
                    modifier = Modifier.weight(1f)
                )
                ReportStatCard(
                    title = "মোট আদায়",
                    value = BengaliFormatter.formatTaka(periodPaid),
                    accent = AdaiGreen,
                    bg = AdaiGreenBg,
                    modifier = Modifier.weight(1f)
                )
                ReportStatCard(
                    title = "মোট পাওনা",
                    value = BengaliFormatter.formatTaka(state.totalDue),
                    accent = EmeraldDeep,
                    bg = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // PDF & Share Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    enabled = !isExportingPdf,
                    onClick = {
                        scope.launch {
                            isExportingPdf = true
                            val result = PdfReportGenerator.generateShopReportPdf(
                                context = context,
                                shopName = state.shopProfile.shopName,
                                periodLabel = periodLabel,
                                customers = state.customers,
                                transactions = filteredTransactions
                            )
                            isExportingPdf = false
                            result.fold(
                                onSuccess = { file ->
                                    PdfReportGenerator.sharePdfFile(context, file).onFailure {
                                        onShowMessage("PDF শেয়ার করা যায়নি।")
                                    }
                                },
                                onFailure = {
                                    onShowMessage("PDF রিপোর্ট তৈরি ব্যর্থ হয়েছে।")
                                }
                            )
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("export_pdf_report_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isExportingPdf) "তৈরি হচ্ছে..." else "PDF রিপোর্ট")
                }

                OutlinedButton(
                    onClick = {
                        val summaryText = buildString {
                            appendLine("📊 ${state.shopProfile.shopName} — হিসাব রিপোর্ট")
                            appendLine("সময়কাল: $periodLabel")
                            appendLine("-------------------------")
                            appendLine("মোট বাকি: ${BengaliFormatter.formatTaka(periodBaki)}")
                            appendLine("মোট আদায়: ${BengaliFormatter.formatTaka(periodPaid)}")
                            appendLine("দোকানের মোট পাওনা: ${BengaliFormatter.formatTaka(state.totalDue)}")
                            appendLine("মোট কাস্টমার: ${BengaliFormatter.formatInt(state.totalCustomers)} জন")
                            appendLine("মোট লেনদেন: ${BengaliFormatter.formatInt(filteredTransactions.size)} টি")
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, summaryText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "হিসাব শেয়ার করুন"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("share_summary_text_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("হিসাব শেয়ার")
                }
            }
        }

        // Search & Type Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("পুরোনো হিসাব খুঁজুন (নাম, নম্বর বা বিবরণ)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "মুছুন")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_search_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TxTypeFilter.entries.forEach { tf ->
                        val selected = typeFilter == tf
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { typeFilter = tf }
                        ) {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "লেনদেনের তালিকা (${BengaliFormatter.formatInt(filteredTransactions.size)} টি) • সংশোধনের জন্য ট্যাপ করুন",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (filteredTransactions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "এই সময়কালে কোনো লেনদেন পাওয়া যায়নি।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(filteredTransactions, key = { it.id }) { tx ->
                TransactionRowCard(
                    transaction = tx,
                    onClick = { onTransactionClick(tx) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ReportStatCard(
    title: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(value, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}
