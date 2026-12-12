package com.drinktracker.app.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.drinktracker.app.domain.GeminiAnalysisOptions
import com.drinktracker.app.domain.GeminiAnalysisPreset
import com.drinktracker.app.domain.GeminiAnalysisRange
import com.drinktracker.app.domain.GeminiAnalysisSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
private val fullDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

fun formatGeminiSummaryLine(summary: GeminiAnalysisSummary): String {
    if (!summary.isLoaded) {
        return "Loading drink logs..."
    }
    if (summary.loggedDaysCount == 0) {
        return summary.range.emptyMessage
    }
    val dayWord = if (summary.loggedDaysCount == 1) "day" else "days"
    val span = formatDateSpan(summary.startDate, summary.endDate)
    val base = if (span != null) {
        "${summary.loggedDaysCount} logged $dayWord · $span"
    } else {
        "${summary.loggedDaysCount} logged $dayWord"
    }
    return if (summary.recoveryNightsIncluded > 0) {
        val nightWord = if (summary.recoveryNightsIncluded == 1) "night" else "nights"
        "$base · ${summary.recoveryNightsIncluded} recovery $nightWord"
    } else {
        base
    }
}

private fun formatDateSpan(startDate: LocalDate?, endDate: LocalDate?): String? {
    if (startDate == null || endDate == null) return null
    return if (startDate == endDate) {
        endDate.format(fullDateFormatter)
    } else if (startDate.year == endDate.year) {
        "${startDate.format(shortDateFormatter)}–${endDate.format(fullDateFormatter)}"
    } else {
        "${startDate.format(fullDateFormatter)}–${endDate.format(fullDateFormatter)}"
    }
}

private fun formatPayloadSize(payload: String): String {
    val lines = payload.lineSequence().count()
    return "${payload.length} chars · $lines lines"
}

@Composable
fun GeminiAnalysisControls(
    summary: GeminiAnalysisSummary,
    options: GeminiAnalysisOptions,
    onSelectRange: (GeminiAnalysisRange) -> Unit,
    onSelectPreset: (GeminiAnalysisPreset) -> Unit,
    onToggleIncludeRecovery: (Boolean) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onCopyClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val ranges = GeminiAnalysisRange.entries
            ranges.forEachIndexed { index, range ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ranges.size,
                    ),
                    onClick = { onSelectRange(range) },
                    selected = options.range == range,
                ) {
                    Text(text = range.shortLabel, maxLines = 1)
                }
            }
        }

        val recoveryEnabledForRange =
            summary.recoveryNightsAvailable > 0 && options.includeRecoveryMetrics
        val availablePresets = if (recoveryEnabledForRange) {
            GeminiAnalysisPreset.entries
        } else {
            listOf(GeminiAnalysisPreset.OVERVIEW, GeminiAnalysisPreset.PLAN_COACHING)
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            availablePresets.forEachIndexed { index, preset ->
                SegmentedButton(
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = availablePresets.size,
                    ),
                    onClick = { onSelectPreset(preset) },
                    selected = summary.effectivePreset == preset,
                ) {
                    Text(text = preset.shortLabel, maxLines = 1)
                }
            }
        }

        Text(
            text = summary.effectivePreset.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (summary.recoveryNightsAvailable > 0) {
            val nightWord = if (summary.recoveryNightsAvailable == 1) "night" else "nights"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include overnight recovery",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "Sleep, HR, and HRV (${summary.recoveryNightsAvailable} $nightWord)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = options.includeRecoveryMetrics,
                    onCheckedChange = onToggleIncludeRecovery,
                )
            }
        }

        Text(
            text = formatGeminiSummaryLine(summary),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FilledTonalButton(
            onClick = onAnalyzeClick,
            enabled = enabled && summary.isLoaded,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analyze in Gemini")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onPreviewClick,
                enabled = enabled && summary.payload != null,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Preview", maxLines = 1)
            }
            OutlinedButton(
                onClick = onCopyClick,
                enabled = enabled && summary.payload != null,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy", maxLines = 1)
            }
        }
    }
}

@Composable
fun GeminiPreviewDialog(
    summary: GeminiAnalysisSummary,
    onDismiss: () -> Unit,
    onCopyClick: () -> Unit,
    onOpenInGeminiClick: () -> Unit,
) {
    val payload = summary.payload ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Prompt & CSV Preview") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${formatGeminiSummaryLine(summary)} · ${formatPayloadSize(payload)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = payload,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                            ),
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = onOpenInGeminiClick) {
                Text("Open in Gemini")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onCopyClick) {
                    Text("Copy")
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeminiAnalysisBottomSheet(
    summary: GeminiAnalysisSummary,
    options: GeminiAnalysisOptions,
    onDismiss: () -> Unit,
    onSelectRange: (GeminiAnalysisRange) -> Unit,
    onSelectPreset: (GeminiAnalysisPreset) -> Unit,
    onToggleIncludeRecovery: (Boolean) -> Unit,
    onAnalyzeClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onCopyClick: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Analyze in Gemini",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Customize what gets sent to Gemini as a compact CSV.",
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
