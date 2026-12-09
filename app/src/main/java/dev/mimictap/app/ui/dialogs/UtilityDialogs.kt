package dev.mimictap.app.ui.dialogs

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.mimictap.app.BuildConfig
import dev.mimictap.app.R
import dev.mimictap.app.data.RestoreMode
import dev.mimictap.app.model.NfcCard
import dev.mimictap.app.nci.DiagnosticProbeReport
import dev.mimictap.app.nci.NciConstants
import dev.mimictap.app.nci.NciTransport
import dev.mimictap.app.nci.NfcReflector
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsDialog(
    transport: NciTransport,
    onCopyText: (label: String, text: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val adapter = remember { transport.getAdapter() }
    val caps = remember { NfcReflector.inspectCapabilities(adapter) }
    val hasPerm = remember { transport.hasWriteSecureSettings() }
    val adbCmd = "adb shell pm grant ${BuildConfig.APPLICATION_ID} android.permission.WRITE_SECURE_SETTINGS"

    var isProbing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<DiagnosticProbeReport?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diag_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CapabilityChip("WRITE_SECURE_SETTINGS", hasPerm)
                    CapabilityChip("OemExtension", caps.hasNfcOemExtension)
                    CapabilityChip("pause/resume", caps.hasPauseResumePolling)
                    CapabilityChip("sendVendorNci", caps.hasSendVendorNciMessage)
                    CapabilityChip("NciCallback", caps.hasVendorNciCallback)
                    CapabilityChip("Pixel emulateA", caps.hasPixelEmulateTypeATag)
                }

                if (!hasPerm) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = adbCmd,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    OutlinedButton(onClick = { onCopyText("ADB", adbCmd) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.diag_copy_adb))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isProbing,
                        onClick = {
                            scope.launch {
                                isProbing = true
                                report = transport.runReadOnlyDiagnosticProbe()
                                isProbing = false
                            }
                        },
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.diag_probing))
                        } else {
                            Text(stringResource(R.string.diag_run_probe))
                        }
                    }

                    if (report != null) {
                        OutlinedButton(onClick = { onCopyText("NCI", report!!.toPlainText()) }) {
                            Text(stringResource(R.string.action_copy))
                        }
                    }
                }

                report?.let { r ->
                    HorizontalDivider()
                    if (r.error != null) {
                        Text(r.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    r.response?.let { rsp ->
                        Text(
                            text = "${NciConstants.statusName(rsp.status)} • ${r.latencyMs ?: 0} ms",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        rsp.params.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${p.idHex} ${NciConstants.paramName(p.id)}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    p.valueHex,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@Composable
private fun CapabilityChip(label: String, ok: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
            Icon(
                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(14.dp),
            )
        },
    )
}

@Composable
fun ReorderCardsDialog(
    cards: List<NfcCard>,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_reorder)) },
        text = {
            if (cards.isEmpty()) {
                Text(stringResource(R.string.reorder_empty))
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    cards.forEachIndexed { index, card ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(card.name, fontWeight = FontWeight.Medium)
                                Text(
                                    card.uidHex,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row {
                                IconButton(
                                    enabled = index > 0,
                                    onClick = { onMove(index, index - 1) },
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = stringResource(R.string.move_up))
                                }
                                IconButton(
                                    enabled = index < cards.lastIndex,
                                    onClick = { onMove(index, index + 1) },
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = stringResource(R.string.move_down))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupRestoreDialog(
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onShareCsv: () -> Unit,
    onShareJson: () -> Unit,
    onImportFile: (RestoreMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var restoreMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var replaceConfirmed by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_backup_restore)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.backup_export), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = onExportCsv) { Text(stringResource(R.string.backup_export_csv)) }
                    OutlinedButton(onClick = onExportJson) { Text(stringResource(R.string.backup_export_json)) }
                    OutlinedButton(onClick = onShareCsv) { Text(stringResource(R.string.backup_share_csv)) }
                    OutlinedButton(onClick = onShareJson) { Text(stringResource(R.string.backup_share_json)) }
                }

                HorizontalDivider()

                Text(stringResource(R.string.backup_import), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = restoreMode == RestoreMode.MERGE,
                        onClick = { restoreMode = RestoreMode.MERGE },
                        label = { Text(stringResource(R.string.backup_merge)) },
                    )
                    FilterChip(
                        selected = restoreMode == RestoreMode.REPLACE,
                        onClick = { restoreMode = RestoreMode.REPLACE },
                        label = { Text(stringResource(R.string.backup_replace)) },
                    )
                }

                if (restoreMode == RestoreMode.REPLACE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = replaceConfirmed, onCheckedChange = { replaceConfirmed = it })
                        Text(
                            text = stringResource(R.string.backup_replace_confirm),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Button(
                    enabled = restoreMode == RestoreMode.MERGE || replaceConfirmed,
                    onClick = { onImportFile(restoreMode) },
                ) {
                    Text(stringResource(R.string.backup_select_file))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    darkMode: Int,
    autoRestoreSec: Int,
    backendMode: Int,
    onDarkModeChange: (Int) -> Unit,
    onAutoRestoreChange: (Int) -> Unit,
    onBackendModeChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_settings)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.settings_dark_mode), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0 to R.string.settings_dark_system,
                            1 to R.string.settings_dark_on,
                            2 to R.string.settings_dark_off,
                        ).forEach { (code, labelRes) ->
                            FilterChip(
                                selected = darkMode == code,
                                onClick = { onDarkModeChange(code) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.settings_auto_restore), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = stringResource(R.string.settings_auto_restore_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0 to stringResource(R.string.settings_off),
                            15 to "15s",
                            30 to "30s",
                            60 to "60s",
                        ).forEach { (sec, label) ->
                            FilterChip(
                                selected = autoRestoreSec == sec,
                                onClick = { onAutoRestoreChange(sec) },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.settings_backend), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = stringResource(R.string.settings_backend_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            0 to R.string.settings_backend_auto,
                            1 to R.string.settings_backend_raw,
                            2 to R.string.settings_backend_pixel,
                        ).forEach { (code, labelRes) ->
                            FilterChip(
                                selected = backendMode == code,
                                onClick = { onBackendModeChange(code) },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        },
    )
}
