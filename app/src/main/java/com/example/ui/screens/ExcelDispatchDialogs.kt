package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.TeamMember
import com.example.data.sync.DispatchedSyncItem
import com.example.data.sync.ExcelImportStagingState
import com.example.data.sync.ExcelMasterParser
import com.example.data.sync.PushDispatchSummary
import com.example.ui.theme.Amber500
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.MonoLabelStyle

@Composable
internal fun ProcessDispatchedExcelDialog(
    staging: ExcelImportStagingState,
    members: List<TeamMember>,
    isMutating: Boolean,
    onUpdateStaging: (ExcelImportStagingState) -> Unit,
    onConfirmPush: (onlyDispatched: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var onlyDispatched by remember(staging.fileName, staging.onlyDispatchedDefault) {
        mutableStateOf(staging.onlyDispatchedDefault)
    }

    val isDispatchedCandidate: (DispatchedSyncItem) -> Boolean = { item ->
        item.targetStatus == ProblemDispatchStatus.DISPATCHED ||
            item.targetStatus == ProblemDispatchStatus.ON_SITE ||
            item.matchedMember != null ||
            item.flmDisplayName.isNotBlank()
    }

    val dispatchedTotalCount = remember(staging.items) {
        staging.items.count(isDispatchedCandidate)
    }

    val visibleIndexedItems = remember(staging.items, onlyDispatched) {
        staging.items.mapIndexedNotNull { idx, item ->
            if (!onlyDispatched || isDispatchedCandidate(item)) idx to item else null
        }
    }

    val readyToPushCount = remember(visibleIndexedItems) {
        visibleIndexedItems.count { (_, item) -> item.includeInPush }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.TableView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Olah Data Excel & Push FLM")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = staging.fileName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sheetInfo = if (staging.sheetName.isNotBlank()) " • Sheet: ${staging.sheetName}" else ""
                        val skipInfo = if (staging.skippedCount > 0) " • ${staging.skippedCount} baris non-tiket dilewati" else ""
                        Text(
                            text = "${staging.sourceFormatLabel}$sheetInfo • ${staging.items.size} tiket terbaca$skipInfo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fokus Baris Sudah Dispatch ($dispatchedTotalCount)",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (onlyDispatched) {
                                    "Hanya mengolah & push baris yang sudah ada FLM/status dispatch."
                                } else {
                                    "Mengolah semua baris termasuk antrean Open."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = onlyDispatched,
                            onCheckedChange = { onlyDispatched = it },
                            modifier = Modifier.testTag("staging_only_dispatched_switch"),
                        )
                    }
                }

                if (visibleIndexedItems.isEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Tidak ada baris berstatus Dispatch/FLM di file ini. Matikan filter di atas untuk tetap mengimpor antrean Open.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(
                            items = visibleIndexedItems,
                            key = { _, (origIdx, item) -> "${origIdx}_${item.draft.ticketCode}" },
                        ) { _, (originalIndex, item) ->
                            StagedExcelProblemRow(
                                item = item,
                                members = members,
                                onToggleInclude = { checked ->
                                    val mutable = staging.items.toMutableList()
                                    mutable[originalIndex] = item.copy(includeInPush = checked)
                                    onUpdateStaging(staging.copy(items = mutable))
                                },
                                onAssignFlm = { selectedMember ->
                                    val mutable = staging.items.toMutableList()
                                    val nextStatus = when {
                                        selectedMember != null && item.targetStatus == ProblemDispatchStatus.OPEN ->
                                            ProblemDispatchStatus.DISPATCHED
                                        selectedMember == null && item.draft.excelFlmName.isBlank() ->
                                            ProblemDispatchStatus.OPEN
                                        else -> item.targetStatus
                                    }
                                    mutable[originalIndex] = item.copy(
                                        matchedMember = selectedMember,
                                        flmDisplayName = selectedMember?.displayName ?: item.draft.excelFlmName,
                                        targetStatus = nextStatus,
                                    )
                                    onUpdateStaging(staging.copy(items = mutable))
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPush(onlyDispatched) },
                enabled = readyToPushCount > 0 && !isMutating,
                modifier = Modifier.testTag("confirm_push_excel_flm_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isMutating) "Mengirim..." else "Push ke FLM ($readyToPushCount)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isMutating) {
                Text("Batal")
            }
        },
    )
}

@Composable
private fun StagedExcelProblemRow(
    item: DispatchedSyncItem,
    members: List<TeamMember>,
    onToggleInclude: (Boolean) -> Unit,
    onAssignFlm: (TeamMember?) -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val statusAccent = when (item.targetStatus) {
        ProblemDispatchStatus.ON_SITE -> Emerald500
        ProblemDispatchStatus.DISPATCHED -> Cyan400
        else -> Amber500
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Checkbox(
                    checked = item.includeInPush,
                    onCheckedChange = onToggleInclude,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.draft.ticketCode} • ${item.draft.terminalId}",
                        style = MonoLabelStyle,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.draft.locationName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = statusAccent.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = item.targetStatus.labelId,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            Text(
                text = item.draft.problemSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Box {
                OutlinedButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val label = when {
                        item.matchedMember != null ->
                            "FLM Cocok: ${item.matchedMember.displayName}"
                        item.flmDisplayName.isNotBlank() ->
                            "Excel FLM: ${item.flmDisplayName} (Pilih Anggota)"
                        else -> "Pilih Engineer FLM Tujuan"
                    }
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Pilih engineer FLM")
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (item.draft.excelFlmName.isNotBlank()) {
                                    "Gunakan Nama Excel (${item.draft.excelFlmName})"
                                } else {
                                    "Biarkan Antrean Open"
                                },
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAssignFlm(null)
                        },
                    )
                    members.forEach { member ->
                        DropdownMenuItem(
                            text = { Text("${member.displayName} (${member.roleTitle})") },
                            onClick = {
                                menuExpanded = false
                                onAssignFlm(member)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PushDispatchSuccessDialog(
    teamName: String,
    summary: PushDispatchSummary,
    onCopyMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current

    val dispatchMessage = remember(teamName, summary) {
        ExcelMasterParser.buildFlmDispatchPushMessage(
            teamName = teamName,
            sourceLabel = summary.sourceLabel,
            problems = summary.pushedTickets,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Emerald500)
                Text("Push ke Tim FLM Berhasil")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Sumber: ${summary.sourceLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${summary.pushedDispatchedCount} tiket aktif ter-dispatch • ${summary.importedOpenCount} antrean Open • ${summary.updatedExistingCount} tiket diperbarui • ${summary.skippedCount} dilewati",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (summary.pushedTickets.isNotEmpty()) {
                    Text(
                        text = "Ringkasan Broadcast Grup FLM (WhatsApp / Telegram):",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = dispatchMessage,
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Dispatch FLM", dispatchMessage))
                                onCopyMessage("Daftar dispatch FLM disalin ke papan klip.")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_flm_dispatch_button"),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Salin")
                        }
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Dispatch Problem FLM - $teamName")
                                    putExtra(Intent.EXTRA_TEXT, dispatchMessage)
                                }
                                context.startActivity(
                                    Intent.createChooser(sendIntent, "Kirim Daftar Dispatch ke Tim FLM")
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_flm_dispatch_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Kirim FLM")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_push_summary_button"),
            ) {
                Text("Selesai")
            }
        },
    )
}
