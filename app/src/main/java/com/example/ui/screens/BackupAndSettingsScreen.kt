package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.BackupStatus
import com.example.ui.BakiKhataViewModel
import com.example.ui.LedgerUiState
import com.example.ui.security.SetPinDialog
import com.example.ui.theme.AdaiGreen
import com.example.ui.theme.AdaiGreenBg
import com.example.ui.theme.BakiRed
import com.example.ui.theme.BakiRedBg
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBg
import com.example.util.BackupNotificationHelper
import com.example.util.BengaliFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupAndSettingsScreen(
    state: LedgerUiState,
    viewModel: BakiKhataViewModel,
    pinEnabled: Boolean,
    isBusy: Boolean,
    telegramChatId: String,
    telegramProxyUrl: String,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var shopName by remember(state.shopProfile.shopName) { mutableStateOf(state.shopProfile.shopName) }
    var ownerName by remember(state.shopProfile.ownerName) { mutableStateOf(state.shopProfile.ownerName ?: "") }
    var shopPhone by remember(state.shopProfile.shopPhone) { mutableStateOf(state.shopProfile.shopPhone ?: "") }
    var shopAddress by remember(state.shopProfile.shopAddress) { mutableStateOf(state.shopProfile.shopAddress ?: "") }
    var telegramAutoBackup by remember(state.shopProfile.telegramAutoBackupEnabled) {
        mutableStateOf(state.shopProfile.telegramAutoBackupEnabled)
    }
    var autoSmsReminder by remember(state.shopProfile.autoSmsReminderEnabled) {
        mutableStateOf(state.shopProfile.autoSmsReminderEnabled)
    }
    var reminderDays by remember(state.shopProfile.reminderIntervalDays) {
        mutableIntStateOf(state.shopProfile.reminderIntervalDays.toInt().coerceIn(1, 90))
    }

    var chatIdInput by remember(telegramChatId) { mutableStateOf(telegramChatId) }
    var proxyUrlInput by remember(telegramProxyUrl) { mutableStateOf(telegramProxyUrl) }
    var passphraseInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.shopProfile) {
        shopName = state.shopProfile.shopName
        ownerName = state.shopProfile.ownerName ?: ""
        shopPhone = state.shopProfile.shopPhone ?: ""
        shopAddress = state.shopProfile.shopAddress ?: ""
    }

    // Notification permission launcher (Android 13+)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* proceeds regardless */ }

    // SMS permission launcher for Automatic SMS Reminders
    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            autoSmsReminder = true
            viewModel.saveShopSettings(
                shopName, ownerName, shopPhone, shopAddress,
                autoSmsReminderEnabled = true,
                reminderIntervalDays = reminderDays,
                telegramAutoBackupEnabled = telegramAutoBackup
            )
            viewModel.notifyMessage("অটোমেটিক SMS রিমাইন্ডার চালু হয়েছে।")
        } else {
            autoSmsReminder = false
            viewModel.notifyMessage("অটোমেটিক SMS-এর জন্য SMS অনুমতি প্রয়োজন।")
        }
    }

    // Zero-permission SAF Export Encrypted Backup File (.taqwa.enc)
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val payloadResult = viewModel.buildEncryptedExportText()
                payloadResult.fold(
                    onSuccess = { encrypted ->
                        runCatching {
                            withContext(Dispatchers.IO) {
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(encrypted.toByteArray(Charsets.UTF_8))
                                }
                            }
                        }.onSuccess {
                            viewModel.notifyMessage("এনক্রিপ্টেড ব্যাকআপ ফাইল (.taqwa.enc) সংরক্ষিত হয়েছে।")
                        }.onFailure {
                            viewModel.notifyMessage("ফাইল সংরক্ষণ করা যায়নি।")
                        }
                    },
                    onFailure = {
                        viewModel.notifyMessage("ব্যাকআপ তৈরি করতে সমস্যা হয়েছে।")
                    }
                )
            }
        }
    }

    // Zero-permission SAF Import/Restore Encrypted Backup File (.taqwa.enc)
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val content = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }
                }.getOrNull()
                if (!content.isNullOrBlank()) {
                    viewModel.restoreFromEncryptedPayload(content, passphraseInput.takeIf { it.isNotBlank() })
                } else {
                    viewModel.notifyMessage("ব্যাকআপ ফাইলটি পড়া যায়নি।")
                }
            }
        }
    }

    if (showPinDialog) {
        SetPinDialog(
            isUpdateMode = pinEnabled,
            onDismiss = { showPinDialog = false },
            onSavePin = { pin ->
                viewModel.setPin(pin)
                showPinDialog = false
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ব্যাকআপ, নিরাপত্তা ও সেটিংস", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "AES-256 এনক্রিপ্টেড ক্লাউড, টেলিগ্রাম ও লোকাল ভল্ট সুরক্ষা",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Cloud & Telegram Automatic Backup Card
        item {
            SettingsCard(
                icon = Icons.Rounded.Backup,
                title = "টেলিগ্রাম ও ক্লাউড অটো ব্যাকআপ"
            ) {
                val statusEnum = BackupStatus.fromWire(state.lastBackupStatus)
                val statusColor = when (statusEnum) {
                    BackupStatus.SUCCESS -> AdaiGreen
                    BackupStatus.FAILED -> BakiRed
                    else -> GoldAccent
                }
                val statusBg = when (statusEnum) {
                    BackupStatus.SUCCESS -> AdaiGreenBg
                    BackupStatus.FAILED -> BakiRedBg
                    else -> GoldBg
                }
                val statusText = when (statusEnum) {
                    BackupStatus.SUCCESS -> "সফল"
                    BackupStatus.FAILED -> "ব্যর্থ"
                    BackupStatus.PENDING -> "চলমান"
                    BackupStatus.NEVER -> "ব্যাকআপ হয়নি"
                }

                // Last Backup Status Banner
                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("সর্বশেষ ব্যাকআপের সময়", style = MaterialTheme.typography.labelSmall, color = statusColor)
                            Text(
                                text = BengaliFormatter.formatDateTime(state.lastBackupAt),
                                style = MaterialTheme.typography.titleSmall,
                                color = statusColor
                            )
                        }
                        Surface(
                            color = statusColor,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // 15-Minute Periodic Backup Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("প্রতি ১৫ মিনিটে স্বয়ংক্রিয় ব্যাকআপ", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "নতুন লেনদেনের পর ও ইন্টারনেট চালু হলেই ডুপ্লিকেট এড়িয়ে এনক্রিপ্টেড ব্যাকআপ হবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = telegramAutoBackup,
                        onCheckedChange = { enabled ->
                            telegramAutoBackup = enabled
                            viewModel.saveShopSettings(
                                shopName, ownerName, shopPhone, shopAddress,
                                autoSmsReminder, reminderDays, enabled
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary),
                        modifier = Modifier.testTag("toggle_auto_backup_switch")
                    )
                }

                // Manual Backup Button
                Button(
                    enabled = !isBusy,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.runManualBackup { ok, msg ->
                            BackupNotificationHelper.showBackupNotification(context, ok, msg)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("manual_backup_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("এনক্রিপ্ট ও ব্যাকআপ হচ্ছে...")
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("এখনই ম্যানুয়াল ব্যাকআপ করুন")
                    }
                }

                HorizontalDivider(color = BorderHairline)

                // Restore Options (Cloud, Telegram, Local Encrypted SQLite Vault, File)
                Text("হিসাব রিস্টোর (Restore Backup)", style = MaterialTheme.typography.titleSmall)

                val latestCloudBackup = state.cloudBackups.firstOrNull()
                val latestVaultBackup = state.localVaultSnapshots.firstOrNull()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !isBusy && latestCloudBackup != null,
                        onClick = {
                            latestCloudBackup?.let {
                                viewModel.restoreFromEncryptedPayload(
                                    it.encryptedPayload,
                                    passphraseInput.takeIf { p -> p.isNotBlank() }
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("restore_cloud_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ক্লাউড রিস্টোর", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            viewModel.restoreFromTelegram(passphraseInput.takeIf { it.isNotBlank() })
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("restore_telegram_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("টেলিগ্রাম রিস্টোর", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (latestVaultBackup != null) {
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = {
                            viewModel.restoreFromEncryptedPayload(
                                latestVaultBackup.encryptedPayload,
                                passphraseInput.takeIf { it.isNotBlank() }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("restore_local_vault_button")
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "লোকাল এনক্রিপ্টেড ভল্ট রিস্টোর (${BengaliFormatter.formatInt(latestVaultBackup.customerCount)} কাস্টমার)",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val fileName = "Taqwa_Backup_${BengaliFormatter.formatIsoDate(System.currentTimeMillis())}.taqwa.enc"
                            exportBackupLauncher.launch(fileName)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_file_backup_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ফাইল এক্সপোর্ট", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            importBackupLauncher.launch(arrayOf("*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_file_backup_button")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ফাইল রিস্টোর", style = MaterialTheme.typography.labelMedium)
                    }
                }

                HorizontalDivider(color = BorderHairline)

                // Telegram & Encryption Non-Secret Settings
                Text("টেলিগ্রাম ও এনক্রিপশন সেটআপ", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = if (viewModel.isTelegramConfigured) {
                        if (viewModel.isUsingSecureProxy) "✓ সিকিউর সার্ভার প্রক্সি সংযুক্ত আছে (বট টোকেন সার্ভারে সুরক্ষিত)।"
                        else "✓ টেলিগ্রাম ব্যাকআপ সংযুক্ত আছে (সুরক্ষিত বিল্ড কনফিগ)।"
                    } else {
                        "নিরাপত্তার জন্য Telegram Bot Token অ্যাপে হার্ডকোড করা নেই। AI Studio Secrets-এ TELEGRAM_BACKUP_PROXY_URL বা TELEGRAM_BOT_TOKEN সেট করে নিচে আপনার Chat ID দিন।"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = chatIdInput,
                    onValueChange = { chatIdInput = it },
                    label = { Text("Telegram Chat / Channel ID") },
                    placeholder = { Text("যেমন: -1001234567890") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telegram_chat_id_input")
                )

                OutlinedTextField(
                    value = proxyUrlInput,
                    onValueChange = { proxyUrlInput = it },
                    label = { Text("সিকিউর সার্ভার প্রক্সি URL (ঐচ্ছিক HTTPS)") },
                    placeholder = { Text("https://your-backend.example.com/backup") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = passphraseInput,
                    onValueChange = { passphraseInput = it },
                    label = { Text("কাস্টম AES-256 ব্যাকআপ পাসওয়ার্ড (ঐচ্ছিক)") },
                    placeholder = { Text("খালি রাখলে অ্যাকাউন্ট কী ব্যবহৃত হবে") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        viewModel.saveTelegramConfig(chatIdInput, proxyUrlInput, passphraseInput)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_telegram_config_button")
                ) {
                    Text("টেলিগ্রাম কনফিগ সংরক্ষণ করুন")
                }
            }
        }

        // 2. Automatic SMS Reminder Card
        item {
            SettingsCard(
                icon = Icons.Rounded.NotificationsActive,
                title = "অটোমেটিক SMS রিমাইন্ডার"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("স্বয়ংক্রিয় বকেয়া SMS রিমাইন্ডার", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "নির্দিষ্ট দিন পার হলে বাকি কাস্টমারদের স্বয়ংক্রিয় রিমাইন্ডার SMS পাঠাবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSmsReminder,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.SEND_SMS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    autoSmsReminder = true
                                    viewModel.saveShopSettings(
                                        shopName, ownerName, shopPhone, shopAddress,
                                        true, reminderDays, telegramAutoBackup
                                    )
                                } else {
                                    smsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
                                }
                            } else {
                                autoSmsReminder = false
                                viewModel.saveShopSettings(
                                    shopName, ownerName, shopPhone, shopAddress,
                                    false, reminderDays, telegramAutoBackup
                                )
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary),
                        modifier = Modifier.testTag("toggle_auto_sms_switch")
                    )
                }

                Text("রিমাইন্ডার ব্যবধান (দিন)", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 7, 15, 30).forEach { days ->
                        val selected = reminderDays == days
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    reminderDays = days
                                    viewModel.saveShopSettings(
                                        shopName, ownerName, shopPhone, shopAddress,
                                        autoSmsReminder, days, telegramAutoBackup
                                    )
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${BengaliFormatter.formatInt(days)} দিন",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. App Security (PIN Lock)
        item {
            SettingsCard(
                icon = Icons.Rounded.Lock,
                title = "অ্যাপ নিরাপত্তা (PIN লক)"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("৪ সংখ্যার PIN লক", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (pinEnabled) "সক্রিয় আছে — অ্যাপ খোলার সময় PIN লাগবে।" else "বন্ধ আছে — সুরক্ষার জন্য PIN চালু করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = pinEnabled,
                        onCheckedChange = { enable ->
                            if (enable) {
                                showPinDialog = true
                            } else {
                                viewModel.disablePin()
                            }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldPrimary),
                        modifier = Modifier.testTag("toggle_pin_lock_switch")
                    )
                }

                if (pinEnabled) {
                    OutlinedButton(
                        onClick = { showPinDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("change_pin_button")
                    ) {
                        Text("PIN পরিবর্তন করুন")
                    }
                }
            }
        }

        // 4. Shop Profile Information
        item {
            SettingsCard(
                icon = Icons.Rounded.Storefront,
                title = "দোকানের তথ্য (মেসেজ ও PDF-এ ব্যবহৃত)"
            ) {
                OutlinedTextField(
                    value = shopName,
                    onValueChange = { shopName = it },
                    label = { Text("দোকানের নাম") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shop_name_input")
                )
                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("মালিকের নাম (ঐচ্ছিক)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shopPhone,
                    onValueChange = { shopPhone = it },
                    label = { Text("দোকানের মোবাইল নম্বর (ঐচ্ছিক)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shopAddress,
                    onValueChange = { shopAddress = it },
                    label = { Text("দোকানের ঠিকানা (ঐচ্ছিক)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        viewModel.saveShopSettings(
                            shopName = shopName,
                            ownerName = ownerName,
                            shopPhone = shopPhone,
                            shopAddress = shopAddress,
                            autoSmsReminderEnabled = autoSmsReminder,
                            reminderIntervalDays = reminderDays,
                            telegramAutoBackupEnabled = telegramAutoBackup
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_shop_profile_button")
                ) {
                    Text("দোকানের তথ্য সংরক্ষণ করুন")
                }
            }
        }

        // 5. Google Account & Sign Out
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("সংযুক্ত Google অ্যাকাউন্ট", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = userEmail ?: "গুগল অ্যাকাউন্ট সংযুক্ত",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BakiRed),
                        border = BorderStroke(1.dp, BakiRed.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("সাইন আউট")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = title, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}
