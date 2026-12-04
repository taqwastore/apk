package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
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

private enum class CustomerFilter(val label: String) {
    ALL("সবাই"),
    DUE_ONLY("বাকি আছে"),
    PAID("পরিশোধিত")
}

@Composable
fun CustomersScreen(
    customers: List<Customer>,
    onAddCustomer: () -> Unit,
    onSelectCustomer: (Customer) -> Unit,
    onSendDueMessage: (Customer, MessageChannel) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CustomerFilter.ALL) }

    val filteredCustomers = remember(customers, searchQuery, filter) {
        val q = searchQuery.trim()
        val asciiQ = BengaliFormatter.toAsciiDigits(q)
        customers.filter { c ->
            val matchesFilter = when (filter) {
                CustomerFilter.ALL -> true
                CustomerFilter.DUE_ONLY -> c.currentDue > 0.0
                CustomerFilter.PAID -> c.currentDue <= 0.0
            }
            val matchesQuery = q.isEmpty() ||
                c.name.contains(q, ignoreCase = true) ||
                c.phone.contains(q, ignoreCase = true) ||
                c.phone.contains(asciiQ, ignoreCase = true) ||
                (c.address?.contains(q, ignoreCase = true) == true)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header + Search + Filter Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "কাস্টমার তালিকা",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "মোট ${BengaliFormatter.formatInt(customers.size)} জন • বাকি আছে ${BengaliFormatter.formatInt(customers.count { it.currentDue > 0.0 })} জনের",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onAddCustomer,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_customer_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("নতুন কাস্টমার")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("নাম বা মোবাইল নম্বর দিয়ে খুঁজুন...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "খুঁজুন") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "মুছুন")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = BorderHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customer_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CustomerFilter.entries.forEach { option ->
                        val selected = filter == option
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { filter = option }
                                .testTag("customer_filter_${option.name.lowercase()}")
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        if (filteredCustomers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GroupAdd,
                        contentDescription = null,
                        tint = EmeraldPrimary.copy(alpha = 0.5f),
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = if (customers.isEmpty()) "কোনো কাস্টমার যুক্ত হয়নি" else "খোঁজা অনুযায়ী কাস্টমার পাওয়া যায়নি",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (customers.isEmpty()) "প্রথম কাস্টমার যোগ করে বাকি হিসাব শুরু করুন।" else "অন্য নাম বা মোবাইল নম্বর দিয়ে চেষ্টা করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredCustomers, key = { it.id }) { customer ->
                    CustomerLedgerCard(
                        customer = customer,
                        onClick = { onSelectCustomer(customer) },
                        onSmsClick = { onSendDueMessage(customer, MessageChannel.SMS) },
                        onWhatsAppClick = { onSendDueMessage(customer, MessageChannel.WHATSAPP) },
                        onImoClick = { onSendDueMessage(customer, MessageChannel.IMO) }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun CustomerLedgerCard(
    customer: Customer,
    onClick: () -> Unit,
    onSmsClick: () -> Unit,
    onWhatsAppClick: () -> Unit,
    onImoClick: () -> Unit
) {
    val hasDue = customer.currentDue > 0.0
    val dueColor = if (hasDue) BakiRed else AdaiGreen
    val dueBg = if (hasDue) BakiRedBg else AdaiGreenBg

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("customer_card_${customer.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = EmeraldContainer,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = customer.name.firstOrNull()?.uppercase() ?: "ক",
                            style = MaterialTheme.typography.titleLarge,
                            color = EmeraldPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(BengaliFormatter.toBengaliDigits(customer.phone))
                            if (!customer.address.isNullOrBlank()) {
                                append(" • ")
                                append(customer.address)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "মোট কেনা: ${BengaliFormatter.formatTaka(customer.totalBaki)} | জমা: ${BengaliFormatter.formatTaka(customer.totalPaid)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = dueBg,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = if (hasDue) "বাকি" else "পরিশোধ",
                            style = MaterialTheme.typography.labelSmall,
                            color = dueColor
                        )
                        Text(
                            text = BengaliFormatter.formatTaka(customer.currentDue),
                            style = MaterialTheme.typography.titleSmall,
                            color = dueColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = BorderHairline)
            Spacer(modifier = Modifier.height(8.dp))

            // Dedicated 3-Option Customer Due Message Row: SMS | WhatsApp | imo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickMessageButton(
                    label = "SMS",
                    icon = Icons.Rounded.Sms,
                    color = SmsBlue,
                    bgColor = SmsBlueBg,
                    onClick = onSmsClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_sms_${customer.id}")
                )
                QuickMessageButton(
                    label = "WhatsApp",
                    icon = Icons.Rounded.Chat,
                    color = WhatsAppGreen,
                    bgColor = WhatsAppGreenBg,
                    onClick = onWhatsAppClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_whatsapp_${customer.id}")
                )
                QuickMessageButton(
                    label = "imo",
                    icon = Icons.Rounded.Forum,
                    color = ImoTeal,
                    bgColor = ImoTealBg,
                    onClick = onImoClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_imo_${customer.id}")
                )
            }
        }
    }
}

@Composable
fun QuickMessageButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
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
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
