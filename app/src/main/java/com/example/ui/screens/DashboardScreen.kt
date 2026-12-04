package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BakiTransaction
import com.example.data.model.TransactionType
import com.example.ui.DailyChartPoint
import com.example.ui.LedgerUiState
import com.example.ui.theme.AdaiGreen
import com.example.ui.theme.AdaiGreenBg
import com.example.ui.theme.AdaiGreenBorder
import com.example.ui.theme.BakiRed
import com.example.ui.theme.BakiRedBg
import com.example.ui.theme.BakiRedBorder
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.util.BengaliFormatter

@Composable
fun DashboardScreen(
    state: LedgerUiState,
    pinEnabled: Boolean,
    onQuickAddBaki: () -> Unit,
    onQuickCollectPayment: () -> Unit,
    onOpenCustomers: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBackup: () -> Unit,
    onTransactionClick: (BakiTransaction) -> Unit,
    onLockAppNow: () -> Unit
) {
    var showTodayOnly by remember { mutableStateOf(false) }
    val displayedTransactions = if (showTodayOnly) state.todayTransactions else state.recentTransactions

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Shop Ledger Summary Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(listOf(EmeraldDeep, EmeraldPrimary, EmeraldBright))
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.shopProfile.shopName.ifBlank { "Taqwa Store" },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "স্মার্ট বাকি খাতা • ${BengaliFormatter.formatDateOnly(System.currentTimeMillis())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldContainer
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable(onClick = onOpenBackup)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = "ব্যাকআপ অবস্থা",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "সুরক্ষিত",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            if (pinEnabled) {
                                IconButton(
                                    onClick = onLockAppNow,
                                    modifier = Modifier.testTag("lock_app_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "অ্যাপ লক করুন",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Total Due Display
                    Column {
                        Text(
                            text = "মোট পাওনা টাকা",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldContainer
                        )
                        Text(
                            text = BengaliFormatter.formatTaka(state.totalDue),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("dashboard_total_due")
                        )
                    }

                    // Mini Metrics Row inside Hero
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroPillStat(
                            icon = Icons.Rounded.Group,
                            label = "মোট কাস্টমার",
                            value = "${BengaliFormatter.formatInt(state.totalCustomers)} জন",
                            onClick = onOpenCustomers,
                            modifier = Modifier.weight(1f)
                        )
                        HeroPillStat(
                            icon = Icons.Rounded.ReceiptLong,
                            label = "আজকের লেনদেন",
                            value = "${BengaliFormatter.formatInt(state.todayTransactions.size)} টি",
                            onClick = onOpenReports,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. Quick Action Buttons (+ New Baki & + Collect Payment)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onQuickAddBaki,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BakiRed,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("quick_add_baki_button")
                ) {
                    Icon(Icons.Rounded.AddCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("নতুন বাকি যোগ", style = MaterialTheme.typography.titleSmall)
                }

                Button(
                    onClick = onQuickCollectPayment,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AdaiGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .testTag("quick_collect_payment_button")
                ) {
                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("টাকা জমা নিন", style = MaterialTheme.typography.titleSmall)
                }
            }
        }

        // 3. Today's Baki & Collection Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TodaySummaryCard(
                    title = "আজকের মোট বাকি",
                    amount = state.todayBaki,
                    accentColor = BakiRed,
                    bgColor = BakiRedBg,
                    borderColor = BakiRedBorder,
                    icon = Icons.Rounded.ArrowUpward,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_baki_card")
                )
                TodaySummaryCard(
                    title = "আজকের মোট আদায়",
                    amount = state.todayCollection,
                    accentColor = AdaiGreen,
                    bgColor = AdaiGreenBg,
                    borderColor = AdaiGreenBorder,
                    icon = Icons.Rounded.ArrowDownward,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_collection_card")
                )
            }
        }

        // 4. Daily Sales/Baki & Collection 7-Day Mini Report Card
        item {
            DailySummaryChartCard(
                points = state.daily7DayStats,
                onViewFullReport = onOpenReports
            )
        }

        // 5. Today / Recent Transactions Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showTodayOnly) "আজকের লেনদেন" else "সাম্প্রতিক লেনদেন",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleChip(
                        label = "সাম্প্রতিক",
                        selected = !showTodayOnly,
                        onClick = { showTodayOnly = false }
                    )
                    ToggleChip(
                        label = "আজকের (${BengaliFormatter.formatInt(state.todayTransactions.size)})",
                        selected = showTodayOnly,
                        onClick = { showTodayOnly = true }
                    )
                }
            }
        }

        if (displayedTransactions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, BorderHairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = EmeraldPrimary.copy(alpha = 0.6f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (showTodayOnly) "আজ এখনো কোনো লেনদেন হয়নি" else "এখনো কোনো লেনদেন যুক্ত হয়নি",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "উপরের বাটন থেকে দ্রুত নতুন বাকি যোগ বা টাকা জমা নিন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(displayedTransactions, key = { it.id }) { tx ->
                TransactionRowCard(
                    transaction = tx,
                    onClick = { onTransactionClick(tx) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroPillStat(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = EmeraldContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelSmall, color = EmeraldContainer)
                Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White)
            }
        }
    }
}

@Composable
private fun TodaySummaryCard(
    title: String,
    amount: Double,
    accentColor: Color,
    bgColor: Color,
    borderColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = BengaliFormatter.formatTaka(amount),
                style = MaterialTheme.typography.titleLarge,
                color = accentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DailySummaryChartCard(
    points: List<DailyChartPoint>,
    onViewFullReport: () -> Unit
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "গত ৭ দিনের বাকি ও আদায়",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "দৈনিক বিক্রয় ও বকেয়া আদায়ের সংক্ষিপ্ত চিত্র",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "বিস্তারিত →",
                    style = MaterialTheme.typography.labelLarge,
                    color = EmeraldPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onViewFullReport)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(color = BakiRed, label = "বাকি বিক্রয়")
                LegendDot(color = AdaiGreen, label = "নগদ আদায়")
            }

            val maxVal = (points.maxOfOrNull { maxOf(it.bakiAmount, it.paidAmount) } ?: 0.0)
                .coerceAtLeast(100.0)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                if (points.isEmpty()) return@Canvas
                val slotWidth = size.width / points.size
                val barWidth = (slotWidth * 0.28f).coerceAtMost(24f)
                val gap = 4f
                val chartHeight = size.height - 8f

                // Baseline
                drawLine(
                    color = Color(0xFFD9EAE1),
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 2f
                )

                points.forEachIndexed { index, pt ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val bakiH = ((pt.bakiAmount / maxVal).toFloat() * (chartHeight - 10f))
                        .coerceAtLeast(if (pt.bakiAmount > 0) 6f else 2f)
                    val paidH = ((pt.paidAmount / maxVal).toFloat() * (chartHeight - 10f))
                        .coerceAtLeast(if (pt.paidAmount > 0) 6f else 2f)

                    drawRoundRect(
                        color = BakiRed.copy(alpha = if (pt.bakiAmount > 0) 0.88f else 0.18f),
                        topLeft = Offset(centerX - barWidth - gap / 2f, chartHeight - bakiH),
                        size = Size(barWidth, bakiH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = AdaiGreen.copy(alpha = if (pt.paidAmount > 0) 0.90f else 0.18f),
                        topLeft = Offset(centerX + gap / 2f, chartHeight - paidH),
                        size = Size(barWidth, paidH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                points.forEach { pt ->
                    Text(
                        text = pt.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun TransactionRowCard(
    transaction: BakiTransaction,
    onClick: () -> Unit
) {
    val isBaki = transaction.transactionType == TransactionType.BAKI
    val accent = if (isBaki) BakiRed else AdaiGreen
    val badgeBg = if (isBaki) BakiRedBg else AdaiGreenBg

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("tx_item_${transaction.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeBg,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isBaki) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = if (isBaki) "বাকি" else "আদায়",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.customerName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!transaction.note.isNullOrBlank()) {
                    Text(
                        text = transaction.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${BengaliFormatter.formatRelativeDateTime(transaction.transactionAt)} • জের: ${BengaliFormatter.formatTaka(transaction.balanceBefore)} → ${BengaliFormatter.formatTaka(transaction.balanceAfter)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isBaki) "+ " else "- ") + BengaliFormatter.formatTaka(transaction.amount),
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isBaki) "বাকি" else "আদায়",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }
    }
}
