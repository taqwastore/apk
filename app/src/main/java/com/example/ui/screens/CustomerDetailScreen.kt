package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.TransactionType
import com.example.messaging.MessageChannel
import com.example.ui.theme.AdaiGreen
import com.example.ui.theme.AdaiGreenBg
import com.example.ui.theme.BakiRed
import com.example.ui.theme.BakiRedBg
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ImoTeal
import com.example.ui.theme.ImoTealBg
import com.example.ui.theme.SmsBlue
import com.example.ui.theme.SmsBlueBg
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenBg
import com.example.util.BengaliFormatter

private enum class HistoryTab(val label: String) {
    ALL("সব লেনদেন"),
    BAKI("বাকি"),
    PAYMENT("পেমেন্ট হিস্ট্রি")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerDetailScreen(
    customer: Customer,
    transactions: List<BakiTransaction>,
    onBack: () -> Unit,
    onEditCustomer: () -> Unit,
    onDeleteCustomer: () -> Unit,
    onAddBaki: () -> Unit,
    onCollectPayment: () -> Unit,
    onSendDueMessage: (MessageChannel) -> Unit,
    onTransactionClick: (BakiTransaction) -> Unit,
    onExportStatementPdf: () -> Unit
) {
    BackHandler(onBack = onBack)

    var showDeleteDialog by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(HistoryTab.ALL) }

    val filteredHistory = remember(transactions, activeTab) {
        when (activeTab) {
            HistoryTab.ALL -> transactions
            HistoryTab.BAKI -> transactions.filter { it.transactionType == TransactionType.BAKI }
            HistoryTab.PAYMENT -> transactions.filter { it.transactionType == TransactionType.PAYMENT }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("কাস্টমার মুছে ফেলবেন?") },
            text = {
                Text("\"${customer.name}\" এবং তাঁর সমস্ত লেনদেনের ইতিহাস স্থায়ীভাবে মুছে যাবে। (ব্যাকআপ থেকে পরে রিস্টোর করা যাবে।)")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteCustomer()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BakiRed),
                    modifier = Modifier.testTag("confirm_delete_customer_button")
                ) {
                    Text("হ্যাঁ, মুছে ফেলুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(customer.name, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        text = BengaliFormatter.toBengaliDigits(customer.phone),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "পেছনে যান",
                        tint = Color.White
                    )
                }
            },
            actions = {
                IconButton(onClick = onExportStatementPdf, modifier = Modifier.testTag("customer_pdf_button")) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF বিবরণী", tint = Color.White)
                }
                IconButton(onClick = onEditCustomer, modifier = Modifier.testTag("edit_customer_button")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "এডিট করুন", tint = Color.White)
                }
                IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.testTag("delete_customer_button")) {
                    Icon(Icons.Rounded.Delete, contentDescription = "মুছে ফেলুন", tint = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = EmeraldPrimary)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Balance Summary Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!customer.address.isNullOrBlank()) {
                            Text(
                                text = "ঠিকানা: ${customer.address}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailMetricBox(
                                label = "বর্তমান বাকি",
                                value = BengaliFormatter.formatTaka(customer.currentDue),
                                valueColor = if (customer.currentDue > 0) BakiRed else AdaiGreen,
                                bgColor = if (customer.currentDue > 0) BakiRedBg else AdaiGreenBg,
                                modifier = Modifier.weight(1f)
                            )
                            DetailMetricBox(
                                label = "মোট কেনাকাটা",
                                value = BengaliFormatter.formatTaka(customer.totalBaki),
                                valueColor = EmeraldDeep,
                                bgColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            DetailMetricBox(
                                label = "মোট পরিশোধ",
                                value = BengaliFormatter.formatTaka(customer.totalPaid),
                                valueColor = AdaiGreen,
                                bgColor = AdaiGreenBg,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // SMS / WhatsApp / imo Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickMessageButton(
                                label = "SMS",
                                icon = Icons.Rounded.Sms,
                                color = SmsBlue,
                                bgColor = SmsBlueBg,
                                onClick = { onSendDueMessage(MessageChannel.SMS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_sms_button")
                            )
                            QuickMessageButton(
                                label = "WhatsApp",
                                icon = Icons.Rounded.Chat,
                                color = WhatsAppGreen,
                                bgColor = WhatsAppGreenBg,
                                onClick = { onSendDueMessage(MessageChannel.WHATSAPP) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_whatsapp_button")
                            )
                            QuickMessageButton(
                                label = "imo",
                                icon = Icons.Rounded.Forum,
                                color = ImoTeal,
                                bgColor = ImoTealBg,
                                onClick = { onSendDueMessage(MessageChannel.IMO) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_imo_button")
                            )
                        }
                    }
                }
            }

            // Quick Add Baki / Collect Payment for this customer
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onAddBaki,
                        colors = ButtonDefaults.buttonColors(containerColor = BakiRed),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("detail_add_baki_button")
                    ) {
                        Icon(Icons.Rounded.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("বাকি যোগ")
                    }
                    Button(
                        onClick = onCollectPayment,
                        colors = ButtonDefaults.buttonColors(containerColor = AdaiGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("detail_collect_payment_button")
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("টাকা জমা")
                    }
                }
            }

            // History Filter Tabs (All / Baki / Payment History)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { activeTab = tab }
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (filteredHistory.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier.padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "কোনো লেনদেনের ইতিহাস পাওয়া যায়নি।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredHistory, key = { it.id }) { tx ->
                    TransactionRowCard(
                        transaction = tx,
                        onClick = { onTransactionClick(tx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailMetricBox(
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor, fontWeight = FontWeight.Bold)
        }
    }
}
