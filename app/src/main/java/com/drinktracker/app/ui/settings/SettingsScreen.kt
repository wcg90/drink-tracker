package com.drinktracker.app.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drinktracker.app.data.healthconnect.HealthConnectStatus
import com.drinktracker.app.data.healthconnect.HealthConnectSyncManager
import com.drinktracker.app.data.preferences.WeekStartDay
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisPreset
import com.drinktracker.app.domain.GeminiAnalysisRange
import com.drinktracker.app.domain.GeminiAnalysisSummary
import com.drinktracker.app.domain.LogicalClock
import com.drinktracker.app.notifications.NotificationHelper
import com.drinktracker.app.ui.share.GeminiAnalysisControls
import com.drinktracker.app.ui.share.GeminiPreviewDialog
import com.drinktracker.app.ui.share.GeminiShareLauncher
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val timeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

private class CreatePersistableJsonDocumentContract : ActivityResultContract<String, Uri?>() {
    override fun createIntent(context: Context, input: String): Intent {
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, input)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}

private class OpenPersistableJsonDocumentContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/json", "text/plain", "application/octet-stream"),
            )
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}

private fun formatEpochMillis(timestamp: Long): String {
    return Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(dateTimeFormatter)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val hcStatus by viewModel.healthConnectStatus.collectAsStateWithLifecycle()
    val recoverySyncState by viewModel.recoverySyncState.collectAsStateWithLifecycle()
    val bulkSyncState by viewModel.bulkSyncState.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val geminiOptions by viewModel.geminiAnalysisOptions.collectAsStateWithLifecycle()
    val geminiSummary by viewModel.geminiAnalysisSummary.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var showTimePicker by remember { mutableStateOf(false) }
    var showAutoBackupTimePicker by remember { mutableStateOf(false) }
    var showGeminiPreview by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = NotificationHelper.hasNotificationPermission(context)
                viewModel.refreshHealthConnectStatus()
                viewModel.refreshDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) {
            viewModel.setReminderEnabled(true)
        }
    }

    val healthConnectPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshHealthConnectStatus()
        if (granted) {
            viewModel.setHealthConnectSyncEnabled(true)
        }
    }

    val recoveryPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.refreshHealthConnectStatus()
        if (results.values.any { it }) {
            viewModel.setHealthConnectRecoverySyncEnabled(true)
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let(viewModel::exportBackup)
    }

    val selectAutoBackupFileLauncher = rememberLauncherForActivityResult(
        contract = CreatePersistableJsonDocumentContract(),
    ) { uri ->
        uri?.let(viewModel::onAutoBackupTargetSelected)
    }

    val linkExistingAutoBackupFileLauncher = rememberLauncherForActivityResult(
        contract = OpenPersistableJsonDocumentContract(),
    ) { uri ->
        uri?.let(viewModel::onAutoBackupTargetSelected)
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let(viewModel::prepareImport)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Week Start Day",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Choose which day starts each weekly plan and summary.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val options = listOf(
                        WeekStartDay.MONDAY to "Monday",
                        WeekStartDay.SUNDAY to "Sunday",
                    )
                    options.forEachIndexed { index, (day, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = options.size,
                            ),
                            onClick = { viewModel.setWeekStartDay(day) },
                            selected = prefs.weekStartDay == day,
                        ) {
                            Text(text = label)
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Late-Night Day Cutoff",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Drinks logged after midnight and before this time count toward the previous day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val cutoffOptions = LogicalClock.SUPPORTED_CUTOFF_HOURS.map { hour ->
                    hour to if (hour == 0) "Off" else "${hour}a"
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    cutoffOptions.forEachIndexed { index, (hour, label) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = cutoffOptions.size,
                            ),
                            onClick = { viewModel.setDayCutoffHour(hour) },
                            selected = prefs.dayCutoffHour == hour,
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Check-In Reminder",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Local reminder if today is not yet logged.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.reminderEnabled,
                        onCheckedChange = { checked ->
                            if (checked &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !NotificationHelper.hasNotificationPermission(context)
                            ) {
                                viewModel.setReminderEnabled(true)
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setReminderEnabled(checked)
                            }
                        },
                    )
                }

                HorizontalDivider()

                val formattedTime = LocalTime.of(prefs.reminderHour, prefs.reminderMinute)
                    .format(timeFormatter)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = prefs.reminderEnabled) { showTimePicker = true }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Reminder Time",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (prefs.reminderEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (prefs.reminderEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                if (prefs.reminderEnabled &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !hasPermission
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Notification permission is off. Enable it to receive reminders.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                            ) {
                                Text("Allow")
                            }
                        }
                    }
                }
            }
        }

        HealthConnectCard(
            status = hcStatus,
            syncEnabled = prefs.healthConnectSyncEnabled,
            bulkSyncState = bulkSyncState,
            recoverySyncEnabled = prefs.healthConnectRecoverySyncEnabled,
            lastRecoverySyncAt = prefs.lastRecoverySyncAt,
            recoverySyncState = recoverySyncState,
            onToggleSync = { checked ->
                if (checked && hcStatus == HealthConnectStatus.NOT_CONNECTED) {
                    healthConnectPermissionLauncher.launch(
                        HealthConnectSyncManager.WRITE_ALCOHOL_CONSUMPTION_PERMISSION,
                    )
                } else {
                    viewModel.setHealthConnectSyncEnabled(checked)
                }
            },
            onGrantPermission = {
                healthConnectPermissionLauncher.launch(
                    HealthConnectSyncManager.WRITE_ALCOHOL_CONSUMPTION_PERMISSION,
                )
            },
            onSyncAllPastData = { viewModel.syncAllPastData() },
            onToggleRecoverySync = { checked ->
                if (checked && !recoverySyncState.hasAnyPermission) {
                    recoveryPermissionLauncher.launch(
                        HealthConnectSyncManager.ALL_RECOVERY_READ_PERMISSIONS,
                    )
                } else {
                    viewModel.setHealthConnectRecoverySyncEnabled(checked)
                }
            },
            onGrantRecoveryPermissions = {
                recoveryPermissionLauncher.launch(
                    HealthConnectSyncManager.ALL_RECOVERY_READ_PERMISSIONS,
                )
            },
            onSyncPastRecovery = { viewModel.syncPastRecovery() },
            onManagePermissions = {
                runCatching {
                    context.startActivity(viewModel.createManageHealthConnectIntent())
                }
            },
        )

        AiInsightsCard(
            summary = geminiSummary,
            options = geminiOptions,
            onSelectRange = viewModel::setGeminiRange,
            onSelectPreset = viewModel::setGeminiPreset,
            onToggleIncludeRecovery = viewModel::setGeminiIncludeRecovery,
            onAnalyzeClick = { GeminiShareLauncher.launchOrToast(context, geminiSummary) },
            onPreviewClick = { showGeminiPreview = true },
            onCopyClick = { GeminiShareLauncher.copyOrToast(context, geminiSummary) },
        )

        BackupRestoreCard(
            backupState = backupState,
            autoBackupEnabled = prefs.autoBackupEnabled,
            autoBackupDisplayName = prefs.autoBackupDisplayName,
            autoBackupHasTarget = !prefs.autoBackupUri.isNullOrBlank(),
            autoBackupHour = prefs.autoBackupHour,
            autoBackupMinute = prefs.autoBackupMinute,
            lastAutoBackupAt = prefs.lastAutoBackupAt,
            lastAutoBackupError = prefs.lastAutoBackupError,
            onExportClick = {
                createBackupLauncher.launch(viewModel.defaultBackupFilename())
            },
            onImportClick = {
                openBackupLauncher.launch(
                    arrayOf("application/json", "text/plain", "application/octet-stream"),
                )
            },
            onToggleAutoBackup = { checked ->
                if (checked && prefs.autoBackupUri.isNullOrBlank()) {
                    selectAutoBackupFileLauncher.launch(viewModel.defaultAutoBackupFilename())
                } else {
                    viewModel.setAutoBackupEnabled(checked)
                }
            },
            onSelectAutoBackupFile = {
                selectAutoBackupFileLauncher.launch(viewModel.defaultAutoBackupFilename())
            },
            onLinkExistingAutoBackupFile = {
                linkExistingAutoBackupFileLauncher.launch(Unit)
            },
            onAutoBackupTimeClick = { showAutoBackupTimePicker = true },
            onRunAutoBackupNow = { viewModel.runAutoBackupNow() },
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                FeedbackSupportContent(showHeaderTitle = true)
            }
        }
    }

    if (showGeminiPreview) {
        GeminiPreviewDialog(
            summary = geminiSummary,
            onDismiss = { showGeminiPreview = false },
            onCopyClick = { GeminiShareLauncher.copyOrToast(context, geminiSummary) },
            onOpenInGeminiClick = {
                showGeminiPreview = false
                GeminiShareLauncher.launchOrToast(context, geminiSummary)
            },
        )
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = prefs.reminderHour,
            initialMinute = prefs.reminderMinute,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Reminder Time") },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setReminderTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAutoBackupTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = prefs.autoBackupHour,
            initialMinute = prefs.autoBackupMinute,
        )
        AlertDialog(
            onDismissRequest = { showAutoBackupTimePicker = false },
            title = { Text("Select Daily Backup Time") },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setAutoBackupTime(timePickerState.hour, timePickerState.minute)
                        showAutoBackupTimePicker = false
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAutoBackupTimePicker = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    backupState.pendingRestore?.let { payload ->
        val recordCount = payload.dailyRecords.size
        val recordWord = if (recordCount == 1) "daily record" else "daily records"
        val recoveryCount = payload.overnightRecovery.size
        val recoverySummary = if (recoveryCount > 0) {
            val nightWord = if (recoveryCount == 1) "recovery night" else "recovery nights"
            " and $recoveryCount $nightWord"
        } else {
            ""
        }
        AlertDialog(
            onDismissRequest = { viewModel.dismissRestoreDialog() },
            title = { Text("Restore Backup?") },
            text = {
                Text(
                    "Found $recordCount $recordWord$recoverySummary in this backup. Matching dates will be updated and your week start and reminder preferences will be restored.",
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmRestore() }) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRestoreDialog() }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HealthConnectCard(
    status: HealthConnectStatus,
    syncEnabled: Boolean,
    bulkSyncState: BulkSyncUiState,
    recoverySyncEnabled: Boolean,
    lastRecoverySyncAt: Long?,
    recoverySyncState: RecoverySyncUiState,
    onToggleSync: (Boolean) -> Unit,
    onGrantPermission: () -> Unit,
    onSyncAllPastData: () -> Unit,
    onToggleRecoverySync: (Boolean) -> Unit,
    onGrantRecoveryPermissions: () -> Unit,
    onSyncPastRecovery: () -> Unit,
    onManagePermissions: () -> Unit,
) {
    val (statusLabel, badgeContainer, badgeContent) = when (status) {
        HealthConnectStatus.CONNECTED -> Triple(
            "Connected",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        HealthConnectStatus.NOT_CONNECTED -> Triple(
            "Not Connected",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        HealthConnectStatus.UNAVAILABLE -> Triple(
            "Unavailable",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Health Connect",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = badgeContainer,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sync Drinks to Health Connect",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "Writes logged drinks as local alcohol consumption records.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = syncEnabled && status == HealthConnectStatus.CONNECTED,
                    enabled = status != HealthConnectStatus.UNAVAILABLE,
                    onCheckedChange = onToggleSync,
                )
            }

            when (status) {
                HealthConnectStatus.NOT_CONNECTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onGrantPermission,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Grant Permission")
                        }
                        TextButton(onClick = onManagePermissions) {
                            Text("Open Health Connect")
                        }
                    }
                }
                HealthConnectStatus.CONNECTED -> {
                    FilledTonalButton(
                        onClick = onSyncAllPastData,
                        enabled = syncEnabled && !bulkSyncState.isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (bulkSyncState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Syncing...")
                        } else {
                            Text("Sync All Past Data")
                        }
                    }

                    bulkSyncState.statusMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedButton(
                        onClick = onManagePermissions,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Manage Permissions")
                    }
                }
                HealthConnectStatus.UNAVAILABLE -> {
                    Text(
                        text = "Requires Android 17 (API 37) with Health Connect.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (recoverySyncState.available) {
                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import Overnight Recovery",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "Reads sleep stages, sleeping HR, RHR, and HRV to correlate with drinking days.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = recoverySyncEnabled && recoverySyncState.hasAnyPermission,
                        onCheckedChange = onToggleRecoverySync,
                    )
                }

                if (!recoverySyncState.hasAnyPermission || !recoverySyncState.hasAllCorePermissions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onGrantRecoveryPermissions,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                if (recoverySyncState.hasAnyPermission) {
                                    "Grant Missing Permissions"
                                } else {
                                    "Grant Recovery Permissions"
                                },
                            )
                        }
                        TextButton(onClick = onManagePermissions) {
                            Text("Open Health Connect")
                        }
                    }
                }

                if (recoverySyncState.hasAnyPermission) {
                    FilledTonalButton(
                        onClick = onSyncPastRecovery,
                        enabled = !recoverySyncState.isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (recoverySyncState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Syncing Recovery...")
                        } else {
                            Text("Sync Past Recovery")
                        }
                    }
                }

                recoverySyncState.statusMessage?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (recoverySyncEnabled &&
                    recoverySyncState.hasAnyPermission &&
                    !recoverySyncState.hasBackgroundPermission
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Background Health Connect access is off — overnight metrics refresh when you open the app, but daily auto-backup won't pull new sleep data in the background.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onGrantRecoveryPermissions) {
                                Text("Grant")
                            }
                        }
                    }
                }

                lastRecoverySyncAt?.let { syncedAt ->
                    Text(
                        text = "Last recovery sync: ${formatEpochMillis(syncedAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiInsightsCard(
    summary: GeminiAnalysisSummary,
    options: GeminiAnalysisOptions,
    onSelectRange: (GeminiAnalysisRange) -> Unit,
    onSelectPreset: (GeminiAnalysisPreset) -> Unit,
    onToggleIncludeRecovery: (Boolean) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onCopyClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "AI Insights (Gemini)",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Send a compact CSV of your drink log to Gemini for pattern, plan, and recovery insights.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            GeminiAnalysisControls(
                summary = summary,
                options = options,
                onSelectRange = onSelectRange,
                onSelectPreset = onSelectPreset,
                onToggleIncludeRecovery = onToggleIncludeRecovery,
                onAnalyzeClick = onAnalyzeClick,
                onPreviewClick = onPreviewClick,
                onCopyClick = onCopyClick,
            )
        }
    }
}

@Composable
private fun BackupRestoreCard(
    backupState: BackupUiState,
    autoBackupEnabled: Boolean,
    autoBackupDisplayName: String?,
    autoBackupHasTarget: Boolean,
    autoBackupHour: Int,
    autoBackupMinute: Int,
    lastAutoBackupAt: Long?,
    lastAutoBackupError: String?,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onSelectAutoBackupFile: () -> Unit,
    onLinkExistingAutoBackupFile: () -> Unit,
    onAutoBackupTimeClick: () -> Unit,
    onRunAutoBackupNow: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Backup & Restore",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Export or restore your drink records, overnight recovery, and preferences as JSON.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onExportClick,
                    enabled = !backupState.isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Export Backup")
                }
                OutlinedButton(
                    onClick = onImportClick,
                    enabled = !backupState.isBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Import Backup")
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily Auto-Backup (Google Drive)",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "Pick a file in Google Drive once — Drink Tracker updates it daily and Drive keeps 30-day version history.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoBackupEnabled && autoBackupHasTarget,
                    onCheckedChange = onToggleAutoBackup,
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Backup File",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = autoBackupDisplayName ?: "Not selected",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = onSelectAutoBackupFile,
                        enabled = !backupState.isBusy,
                    ) {
                        Text(if (autoBackupHasTarget) "New File" else "Create New File")
                    }
                    TextButton(
                        onClick = onLinkExistingAutoBackupFile,
                        enabled = !backupState.isBusy,
                    ) {
                        Text("Link Existing")
                    }
                }
            }

            val formattedAutoBackupTime = LocalTime.of(autoBackupHour, autoBackupMinute)
                .format(timeFormatter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = autoBackupEnabled && autoBackupHasTarget) {
                        onAutoBackupTimeClick()
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Backup Time",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (autoBackupEnabled && autoBackupHasTarget) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = formattedAutoBackupTime,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (autoBackupEnabled && autoBackupHasTarget) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            if (autoBackupHasTarget) {
                OutlinedButton(
                    onClick = onRunAutoBackupNow,
                    enabled = !backupState.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Back Up Now")
                }
            }

            lastAutoBackupError?.let { errorMsg ->
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } ?: lastAutoBackupAt?.let { backedUpAt ->
                Text(
                    text = "Last auto-backup: ${formatEpochMillis(backedUpAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (backupState.isBusy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Working...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            backupState.statusMessage?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (backupState.isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}
