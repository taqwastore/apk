package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.BakiTransaction
import com.example.data.model.Customer
import com.example.data.model.TransactionType
import com.example.messaging.DueMessageHelper
import com.example.messaging.MessageChannel
import com.example.ui.theme.AdaiGreen
import com.example.ui.theme.AdaiGreenBg
import com.example.ui.theme.BakiRed
import com.example.ui.theme.BakiRedBg
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ImoTeal
import com.example.ui.theme.ImoTealBg
import com.example.ui.theme.SmsBlue
import com.example.ui.theme.SmsBlueBg
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenBg
import com.example.util.BengaliFormatter

@Composable
fun AddEditCustomerDialog(
    existingCustomer: Customer? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, address: String?, openingDue: Double) -> Unit
) {
    var name by remember(existingCustomer) { mutableStateOf(existingCustomer?.name ?: "") }
    var phone by remember(existingCustomer) { mutableStateOf(existingCustomer?.phone ?: "") }
    var address by remember(existingCustomer) { mutableStateOf(existingCustomer?.address ?: "") }
    var openingDueText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingCustomer == null) "নতুন কাস্টমার যোগ করুন" else "কাস্টমারের তথ্য এডিট করুন",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("কাস্টমারের নাম *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it; errorText = null },
                    label = { Text("মোবাইল নম্বর *") },
                    placeholder = { Text("01XXXXXXXXX") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_phone_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("ঠিকানা (ঐচ্ছিক)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_address_input")
                )
                if (existingCustomer == null) {
                    OutlinedTextField(
                        value = openingDueText,
                        onValueChange = { openingDueText = it; errorText = null },
                        label = { Text("পূর্বের বাকি টাকা (ঐচ্ছিক)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customer_opening_due_input")
                    )
                }
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BakiRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanPhone = BengaliFormatter.cleanPhoneNumber(phone)
                    val due = if (openingDueText.isBlank()) 0.0 else BengaliFormatter.parseAmount(openingDueText)
                    when {
                        cleanName.isEmpty() -> errorText = "কাস্টমারের নাম লিখুন।"
                        cleanPhone.length < 5 -> errorText = "সঠিক মোবাইল নম্বর লিখুন।"
                        due == null || due < 0.0 -> errorText = "সঠিক টাকার পরিমাণ লিখুন।"
                        else -> onSave(cleanName, cleanPhone, address.trim().ifBlank { null }, due)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("save_customer_button")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun AddTransactionDialog(
    customers: List<Customer>,
    initialCustomer: Customer?,
    initialType: TransactionType,
    onDismiss: () -> Unit,
    onCreateCustomerShortcut: () -> Unit,
    onConfirm: (customer: Customer, type: TransactionType, amount: Double, note: String?) -> Unit
) {
    var selectedCustomer by remember(initialCustomer, customers) {
        mutableStateOf(initialCustomer ?: customers.firstOrNull())
    }
    var customerSearch by remember { mutableStateOf("") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var type by remember(initialType) { mutableStateOf(initialType) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedAmount = BengaliFormatter.parseAmount(amountText) ?: 0.0
    val currentDue = selectedCustomer?.currentDue ?: 0.0
    val projectedDue = when (type) {
        TransactionType.BAKI -> currentDue + parsedAmount
        TransactionType.PAYMENT -> currentDue - parsedAmount
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (type == TransactionType.BAKI) "নতুন বাকি যোগ করুন" else "টাকা জমা নিন",
                style = MaterialTheme.typography.titleLarge,
                color = if (type == TransactionType.BAKI) BakiRed else AdaiGreen
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Transaction Type Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TypeChoiceChip(
                        label = "বাকি যোগ (+)",
                        selected = type == TransactionType.BAKI,
                        activeColor = BakiRed,
                        activeBg = BakiRedBg,
                        onClick = { type = TransactionType.BAKI },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_type_baki")
                    )
                    TypeChoiceChip(
                        label = "টাকা জমা (-)",
                        selected = type == TransactionType.PAYMENT,
                        activeColor = AdaiGreen,
                        activeBg = AdaiGreenBg,
                        onClick = { type = TransactionType.PAYMENT },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tx_type_payment")
                    )
                }

                // Customer Selector
                if (customers.isEmpty()) {
                    Surface(
                        color = EmeraldContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "এখনও কোনো কাস্টমার যোগ করা হয়নি।",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onCreateCustomerShortcut()
                                }
                            ) {
                                Text("+ নতুন কাস্টমার যোগ করুন")
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, BorderHairline),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = initialCustomer == null) {
                                showCustomerPicker = !showCustomerPicker
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "কাস্টমার",
                                tint = EmeraldPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = selectedCustomer?.name ?: "কাস্টমার নির্বাচন করুন",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "বর্তমান বাকি: ${BengaliFormatter.formatTaka(currentDue)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (initialCustomer == null) {
                                Text(
                                    text = if (showCustomerPicker) "বন্ধ" else "পরিবর্তন",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }

                    if (showCustomerPicker && initialCustomer == null) {
                        OutlinedTextField(
                            value = customerSearch,
                            onValueChange = { customerSearch = it },
                            placeholder = { Text("কাস্টমার খুঁজুন...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val filtered = customers.filter {
                            customerSearch.isBlank() ||
                                it.name.contains(customerSearch, ignoreCase = true) ||
                                it.phone.contains(customerSearch, ignoreCase = true)
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .border(1.dp, BorderHairline, RoundedCornerShape(10.dp))
                        ) {
                            items(filtered, key = { it.id }) { cust ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedCustomer = cust
                                            showCustomerPicker = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(cust.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        text = BengaliFormatter.formatTaka(cust.currentDue),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (cust.currentDue > 0) BakiRed else AdaiGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                HorizontalDivider(color = BorderHairline)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text("টাকার পরিমাণ (৳) *") },
                    placeholder = { Text("যেমন: 500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_amount_input")
                )

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("বিবরণ / পণ্যের নাম (ঐচ্ছিক)") },
                    placeholder = { Text("যেমন: চাল ৫ কেজি, সয়াবিন তেল") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_note_input")
                )

                // Live Before -> After Balance Preview
                if (selectedCustomer != null && parsedAmount > 0.0) {
                    Surface(
                        color = if (type == TransactionType.BAKI) BakiRedBg else AdaiGreenBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("আগের বাকি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BengaliFormatter.formatTaka(currentDue), style = MaterialTheme.typography.titleSmall)
                            }
                            Text("→", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Column(horizontalAlignment = Alignment.End) {
                                Text("পরের বাকি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = BengaliFormatter.formatTaka(projectedDue),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (projectedDue > 0) BakiRed else AdaiGreen
                                )
                            }
                        }
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BakiRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedCustomer != null,
                onClick = {
                    val cust = selectedCustomer
                    val amount = BengaliFormatter.parseAmount(amountText)
                    when {
                        cust == null -> errorText = "কাস্টমার নির্বাচন করুন।"
                        amount == null || amount <= 0.0 -> errorText = "সঠিক টাকার পরিমাণ লিখুন।"
                        else -> onConfirm(cust, type, amount, note.trim().ifBlank { null })
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (type == TransactionType.BAKI) BakiRed else AdaiGreen
                ),
                modifier = Modifier.testTag("save_transaction_button")
            ) {
                Text("সংরক্ষণ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
fun EditTransactionDialog(
    transaction: BakiTransaction,
    onDismiss: () -> Unit,
    onUpdate: (newType: TransactionType, newAmount: Double, newNote: String?) -> Unit,
    onDelete: () -> Unit
) {
    var type by remember(transaction) { mutableStateOf(transaction.transactionType) }
    var amountText by remember(transaction) {
        mutableStateOf(
            if (transaction.amount % 1.0 == 0.0) transaction.amount.toLong().toString()
            else transaction.amount.toString()
        )
    }
    var note by remember(transaction) { mutableStateOf(transaction.note ?: "") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("লেনদেনটি মুছে ফেলবেন?") },
            text = {
                Text("এই লেনদেনটি মুছে ফেললে \"${transaction.customerName}\"-এর বর্তমান বাকি স্বয়ংক্রিয়ভাবে পুনর্গণনা হবে।")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BakiRed),
                    modifier = Modifier.testTag("confirm_delete_tx_button")
                ) {
                    Text("হ্যাঁ, মুছুন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("না")
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("লেনদেন সংশোধন করুন") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${transaction.customerName} • ${BengaliFormatter.formatDateTime(transaction.transactionAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TypeChoiceChip(
                        label = "বাকি",
                        selected = type == TransactionType.BAKI,
                        activeColor = BakiRed,
                        activeBg = BakiRedBg,
                        onClick = { type = TransactionType.BAKI },
                        modifier = Modifier.weight(1f)
                    )
                    TypeChoiceChip(
                        label = "টাকা জমা",
                        selected = type == TransactionType.PAYMENT,
                        activeColor = AdaiGreen,
                        activeBg = AdaiGreenBg,
                        onClick = { type = TransactionType.PAYMENT },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text("টাকার পরিমাণ (৳)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_tx_amount_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("বিবরণ") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "আগের জের: ${BengaliFormatter.formatTaka(transaction.balanceBefore)} → পরের জের: ${BengaliFormatter.formatTaka(transaction.balanceAfter)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BakiRed),
                    border = BorderStroke(1.dp, BakiRed.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_tx_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("এই লেনদেনটি মুছে ফেলুন")
                }
                if (errorText != null) {
                    Text(errorText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = BakiRed)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = BengaliFormatter.parseAmount(amountText)
                    if (amount == null || amount <= 0.0) {
                        errorText = "সঠিক টাকার পরিমাণ লিখুন।"
                    } else {
                        onUpdate(type, amount, note.trim().ifBlank { null })
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("update_tx_button")
            ) {
                Text("সংশোধন সংরক্ষণ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল")
            }
        }
    )
}

@Composable
private fun TypeChoiceChip(
    label: String,
    selected: Boolean,
    activeColor: Color,
    activeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.5.dp, if (selected) activeColor else BorderHairline),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DueMessageBottomSheet(
    customer: Customer,
    shopName: String,
    initialChannel: MessageChannel,
    onDismiss: () -> Unit,
    onReminderSent: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedChannel by remember(initialChannel) { mutableStateOf(initialChannel) }
    var messageText by remember(customer, shopName) {
        mutableStateOf(
            DueMessageHelper.buildDueMessage(
                customerName = customer.name,
                dueAmount = customer.currentDue,
                shopName = shopName
            )
        )
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val result = DueMessageHelper.sendDirectSms(context, customer.phone, messageText)
            result.fold(
                onSuccess = {
                    onReminderSent("${customer.name}-কে সরাসরি SMS পাঠানো হয়েছে।")
                    onDismiss()
                },
                onFailure = { err ->
                    onReminderSent(err.localizedMessage ?: "সরাসরি SMS পাঠানো যায়নি।")
                }
            )
        } else {
            // Graceful fallback to system SMS app if user declined direct SEND_SMS
            DueMessageHelper.openSmsComposer(context, customer.phone, messageText)
            onReminderSent("SMS অনুমতি না থাকায় SMS অ্যাপে মেসেজ প্রস্তুত করা হয়েছে।")
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "বকেয়া তাগাদা মেসেজ",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${customer.name} • ${BengaliFormatter.toBengaliDigits(customer.phone)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = BakiRedBg,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = BengaliFormatter.formatTaka(customer.currentDue),
                        style = MaterialTheme.typography.titleSmall,
                        color = BakiRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Channel Selector Pills: SMS / WhatsApp / imo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelPill(
                    label = "SMS",
                    icon = Icons.Rounded.Sms,
                    selected = selectedChannel == MessageChannel.SMS,
                    color = SmsBlue,
                    bgColor = SmsBlueBg,
                    onClick = { selectedChannel = MessageChannel.SMS },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("msg_channel_sms")
                )
                ChannelPill(
                    label = "WhatsApp",
                    icon = Icons.Rounded.Chat,
                    selected = selectedChannel == MessageChannel.WHATSAPP,
                    color = WhatsAppGreen,
                    bgColor = WhatsAppGreenBg,
                    onClick = { selectedChannel = MessageChannel.WHATSAPP },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("msg_channel_whatsapp")
                )
                ChannelPill(
                    label = "imo",
                    icon = Icons.Rounded.Forum,
                    selected = selectedChannel == MessageChannel.IMO,
                    color = ImoTeal,
                    bgColor = ImoTealBg,
                    onClick = { selectedChannel = MessageChannel.IMO },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("msg_channel_imo")
                )
            }

            // Editable Message Field
            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("পাঠানোর আগে মেসেজ এডিট করুন") },
                minLines = 6,
                maxLines = 10,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("due_message_editor")
            )

            // Action Buttons per selected channel
            when (selectedChannel) {
                MessageChannel.SMS -> {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.SEND_SMS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                DueMessageHelper.sendDirectSms(context, customer.phone, messageText).fold(
                                    onSuccess = {
                                        onReminderSent("${customer.name}-কে সরাসরি SMS পাঠানো হয়েছে।")
                                        onDismiss()
                                    },
                                    onFailure = { err ->
                                        onReminderSent(err.localizedMessage ?: "সরাসরি SMS পাঠানো যায়নি।")
                                    }
                                )
                            } else {
                                smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SmsBlue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_direct_sms_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("সরাসরি SMS পাঠান", style = MaterialTheme.typography.titleSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            DueMessageHelper.openSmsComposer(context, customer.phone, messageText).fold(
                                onSuccess = {
                                    onReminderSent("SMS অ্যাপে মেসেজ প্রস্তুত করা হয়েছে।")
                                    onDismiss()
                                },
                                onFailure = { err ->
                                    onReminderSent(err.localizedMessage ?: "SMS অ্যাপ খোলা যায়নি।")
                                }
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_sms_app_button")
                    ) {
                        Text("ডিফল্ট SMS অ্যাপে খুলুন")
                    }
                }

                MessageChannel.WHATSAPP -> {
                    Button(
                        onClick = {
                            DueMessageHelper.openWhatsApp(context, customer.phone, messageText).fold(
                                onSuccess = {
                                    onReminderSent("${customer.name}-এর জন্য WhatsApp খোলা হয়েছে।")
                                    onDismiss()
                                },
                                onFailure = { err ->
                                    onReminderSent(err.localizedMessage ?: "WhatsApp খোলা যায়নি।")
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_whatsapp_button")
                    ) {
                        Icon(Icons.Rounded.Chat, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("WhatsApp-এ মেসেজ পাঠান", style = MaterialTheme.typography.titleSmall)
                    }
                }

                MessageChannel.IMO -> {
                    Button(
                        onClick = {
                            DueMessageHelper.openImoOrShare(context, customer.phone, messageText).fold(
                                onSuccess = { info ->
                                    onReminderSent(info)
                                    onDismiss()
                                },
                                onFailure = { err ->
                                    onReminderSent(err.localizedMessage ?: "imo-তে শেয়ার করা যায়নি।")
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ImoTeal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("send_imo_button")
                    ) {
                        Icon(Icons.Rounded.Forum, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("imo-তে মেসেজ পাঠান", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ChannelPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    color: Color,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) bgColor else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.5.dp, if (selected) color else BorderHairline),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
