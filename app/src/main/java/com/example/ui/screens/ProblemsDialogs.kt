package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MasterProblem
import com.example.data.model.ProblemResolutionCode
import com.example.data.model.ProblemSeverity
import com.example.data.model.ProblemSyncSource
import com.example.data.model.SanggahanStatus
import com.example.data.model.SyncLog
import com.example.data.model.TeamMember
import com.example.ui.components.MemberAvatar
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.MasterSyncEndpointConfig
import kotlin.math.roundToInt

private enum class SyncDialogMode(val label: String) {
    FILE("Tarik File Excel"),
    PASTE("Tempel Tabel/CSV"),
    API("API Read-Only"),
    HISTORY("Riwayat"),
}

@Composable
internal fun MasterSyncDialog(
    initialConfig: MasterSyncEndpointConfig,
    syncLogs: List<SyncLog>,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSaveConfigOnly: (MasterSyncEndpointConfig) -> Unit,
    onSyncApi: (endpointUrl: String, webhookPushUrl: String, bearerToken: String) -> Unit,
    onSyncRawPayload: (rawPayload: String, source: ProblemSyncSource, label: String) -> Unit,
    onPickMasterFile: (uri: Uri, fileName: String) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    var mode by remember { mutableStateOf(SyncDialogMode.FILE) }
    var endpointUrl by remember(initialConfig) { mutableStateOf(initialConfig.endpointUrl) }
    var webhookPushUrl by remember(initialConfig) { mutableStateOf(initialConfig.webhookPushUrl) }
    var bearerToken by remember(initialConfig) { mutableStateOf(initialConfig.bearerToken) }
    var rawFeedText by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val displayName = resolveDocumentDisplayName(context, uri)
        onPickMasterFile(uri, displayName)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Sinkron Data Master Aman")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SyncDialogMode.entries.forEach { tab ->
                        FilterChip(
                            selected = mode == tab,
                            onClick = { mode = tab },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("sync_mode_${tab.name.lowercase()}"),
                        )
                    }
                }

                when (mode) {
                    SyncDialogMode.FILE -> {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Security,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Mode Read-Only Tanpa Ganggu Aplikasi Pihak Pertama",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    text = "1. Ekspor / unduh data problem dari aplikasi pihak pertama menjadi file Excel (.xlsx, .xls, atau .csv).\n2. Pilih file di sini — aplikasi hanya membaca salinan file lokal (zero API load).\n3. Saring & olah baris yang sudah berstatus Dispatch, lalu push ke tim FLM.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Header Excel / CSV otomatis dikenali:",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "No Tiket, TID/Terminal, Lokasi/Cabang, Kategori, Priority, Kendala, SLA, Status Dispatch, Nama FLM/Teknisi",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Button(
                            onClick = {
                                filePickerLauncher.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/vnd.ms-excel",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "text/tab-separated-values",
                                        "application/json",
                                        "text/plain",
                                        "*/*",
                                    )
                                )
                            },
                            enabled = !isMutating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_master_file_button"),
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isMutating) "Membaca File..." else "Pilih File Excel (.xlsx / .xls / .csv)")
                        }
                    }

                    SyncDialogMode.API -> {
                        Text(
                            text = "Opsional: tarik data dari endpoint replica/view read-only aplikasi master agar database produksi pihak pertama tidak terbebani.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = endpointUrl,
                            onValueChange = { endpointUrl = it },
                            label = { Text("Endpoint GET Masalah Master") },
                            placeholder = { Text("https://master.perusahaan.id/api/problems") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_endpoint_input"),
                        )
                        OutlinedTextField(
                            value = webhookPushUrl,
                            onValueChange = { webhookPushUrl = it },
                            label = { Text("Webhook POST Close Problem (Opsional)") },
                            placeholder = { Text("https://master.perusahaan.id/api/problems/close") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_webhook_input"),
                        )
                        OutlinedTextField(
                            value = bearerToken,
                            onValueChange = { bearerToken = it },
                            label = { Text("Bearer Token API (Disimpan Lokal)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("master_token_input"),
                        )
                        OutlinedButton(
                            onClick = {
                                onSaveConfigOnly(
                                    MasterSyncEndpointConfig(
                                        endpointUrl = endpointUrl,
                                        webhookPushUrl = webhookPushUrl,
                                        bearerToken = bearerToken,
                                    )
                                )
                            },
                            enabled = !isMutating,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Simpan Konfigurasi Saja")
                        }
                    }

                    SyncDialogMode.PASTE -> {
                        Text(
                            text = "Tempel payload JSON atau baris CSV langsung dari log ekspor master monitoring.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Format CSV: KodeTiket,TerminalID,Lokasi,Kategori,Severity,Ringkasan,TargetSLAMenit",
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = rawFeedText,
                            onValueChange = { rawFeedText = it },
                            label = { Text("Data JSON atau CSV Master") },
                            minLines = 5,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_master_feed_input"),
                        )
                    }

                    SyncDialogMode.HISTORY -> {
                        if (syncLogs.isEmpty()) {
                            Text(
                                text = "Belum ada riwayat sinkronisasi master untuk tim ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            syncLogs.take(12).forEach { log ->
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${log.parsedSyncSource.labelId} • ${log.sourceLabel}",
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${log.importedCount} masuk, ${log.skippedCount} dilewati • ${formatRelativeTime(log.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (mode) {
                SyncDialogMode.API -> {
                    val validUrl = endpointUrl.trim().startsWith("http://") || endpointUrl.trim().startsWith("https://")
                    Button(
                        onClick = { onSyncApi(endpointUrl, webhookPushUrl, bearerToken) },
                        enabled = validUrl && !isMutating,
                        modifier = Modifier.testTag("confirm_api_sync_button"),
                    ) {
                        Text(if (isMutating) "Menyinkronkan..." else "Tarik Data API")
                    }
                }
                SyncDialogMode.PASTE -> {
                    Button(
                        onClick = {
                            onSyncRawPayload(rawFeedText, ProblemSyncSource.PASTE_FEED, "Tempel Manual")
                        },
                        enabled = rawFeedText.trim().length >= 5 && !isMutating,
                        modifier = Modifier.testTag("confirm_paste_sync_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Proses Data")
                    }
                }
                else -> {
                    TextButton(onClick = onDismiss) {
                        Text("Tutup")
                    }
                }
            }
        },
        dismissButton = {
            if (mode == SyncDialogMode.API || mode == SyncDialogMode.PASTE) {
                TextButton(onClick = onDismiss) {
                    Text("Batal")
                }
            }
        },
    )
}

@Composable
internal fun CreateManualProblemDialog(
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onCreate: (
        ticketCode: String,
        terminalId: String,
        locationName: String,
        category: String,
        severity: ProblemSeverity,
        summary: String,
        slaTargetMinutes: Int,
    ) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var ticketCode by remember { mutableStateOf("") }
    var terminalId by remember { mutableStateOf("") }
    var locationName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Perangkat / Jaringan") }
    var severity by remember { mutableStateOf(ProblemSeverity.HIGH) }
    var summary by remember { mutableStateOf("") }
    var slaMinutes by remember { mutableFloatStateOf(120f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Tiket Problem Master") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = ticketCode,
                    onValueChange = { if (it.length <= 40) ticketCode = it },
                    label = { Text("Kode Tiket Master") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_ticket_input"),
                )
                OutlinedTextField(
                    value = terminalId,
                    onValueChange = { if (it.length <= 40) terminalId = it },
                    label = { Text("ID Terminal / Perangkat") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_terminal_input"),
                )
                OutlinedTextField(
                    value = locationName,
                    onValueChange = { if (it.length <= 100) locationName = it },
                    label = { Text("Lokasi / Cabang") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_location_input"),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { if (it.length <= 50) category = it },
                    label = { Text("Kategori Gangguan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Prioritas / Severity", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProblemSeverity.entries.forEach { level ->
                        FilterChip(
                            selected = severity == level,
                            onClick = { severity = level },
                            label = { Text(level.labelId) },
                        )
                    }
                }
                OutlinedTextField(
                    value = summary,
                    onValueChange = { if (it.length <= 280) summary = it },
                    label = { Text("Ringkasan Kendala") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_summary_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Target SLA", style = MaterialTheme.typography.labelLarge)
                    Text("${slaMinutes.roundToInt()} menit", style = MonoLabelStyle)
                }
                Slider(
                    value = slaMinutes,
                    onValueChange = { slaMinutes = it },
                    valueRange = 30f..480f,
                )
            }
        },
        confirmButton = {
            val valid = ticketCode.trim().length >= 2 &&
                terminalId.trim().length >= 2 &&
                locationName.trim().length >= 2 &&
                summary.trim().length >= 2
            Button(
                onClick = {
                    onCreate(
                        ticketCode,
                        terminalId,
                        locationName,
                        category,
                        severity,
                        summary,
                        slaMinutes.roundToInt(),
                    )
                },
                enabled = valid && !isMutating,
                modifier = Modifier.testTag("confirm_manual_problem_button"),
            ) {
                Text("Simpan Tiket")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
internal fun DispatchFlmDialog(
    problem: MasterProblem,
    members: List<TeamMember>,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onDispatch: (TeamMember) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var selectedMemberId by remember(problem.id) {
        mutableStateOf(
            problem.assignedFlmId.takeIf { id -> members.any { it.id == id } }
                ?: members.firstOrNull()?.id.orEmpty()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dispatch ke Engineer FLM") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "${problem.ticketCode} • ${problem.terminalId}",
                            style = MonoLabelStyle,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${problem.locationName} (${problem.problemSummary})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (members.isEmpty()) {
                    Text(
                        text = "Belum ada anggota FLM di tim ini. Tambahkan anggota terlebih dahulu pada tab Anggota.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text("Pilih Engineer FLM Bertugas", style = MaterialTheme.typography.labelLarge)
                    members.forEach { member ->
                        val selected = selectedMemberId == member.id
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMemberId = member.id }
                                .testTag("dispatch_pick_member_${member.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { selectedMemberId = member.id },
                                )
                                MemberAvatar(
                                    name = member.displayName,
                                    colorIndex = member.avatarColorIndex.toInt(),
                                    status = member.parsedStatus,
                                    size = 36.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = member.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${member.roleTitle} • Tugas aktif: ${member.tasksAssignedCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val targetMember = members.firstOrNull { it.id == selectedMemberId }
            Button(
                onClick = { if (targetMember != null) onDispatch(targetMember) },
                enabled = targetMember != null && !isMutating,
                modifier = Modifier.testTag("confirm_dispatch_flm_button"),
            ) {
                Text("Kirim Dispatch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
internal fun CloseProblemDialog(
    problem: MasterProblem,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onCloseProblem: (
        resolutionCode: ProblemResolutionCode,
        resolutionNotes: String,
        sanggahanEligible: Boolean,
        sanggahanReason: String,
        evidenceRef: String,
        elapsedMinutesOverride: Int?,
    ) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val selectableCodes = remember { ProblemResolutionCode.entries.filter { it != ProblemResolutionCode.NONE } }
    var resolutionCode by remember(problem.id) { mutableStateOf(ProblemResolutionCode.RESOLVED_FLM) }
    var resolutionNotes by remember(problem.id) { mutableStateOf("") }
    var sanggahanEligible by remember(problem.id) { mutableStateOf(false) }
    var sanggahanReason by remember(problem.id) { mutableStateOf("") }
    var evidenceRef by remember(problem.id) { mutableStateOf("") }
    var elapsedInput by remember(problem.id) {
        mutableStateOf(problem.currentElapsedMinutes().coerceAtLeast(1L).toString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Close Problem ${problem.ticketCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${problem.terminalId} • ${problem.locationName} (SLA ${problem.slaTargetMinutes} mnt)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("Kode Penyelesaian", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    selectableCodes.forEach { code ->
                        val selected = resolutionCode == code
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    resolutionCode = code
                                    sanggahanEligible = code.defaultSanggahanEligible
                                    if (code.defaultSanggahanEligible && sanggahanReason.isBlank()) {
                                        sanggahanReason = code.defaultSanggahanNarrative
                                    }
                                }
                                .testTag("close_code_${code.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = {
                                        resolutionCode = code
                                        sanggahanEligible = code.defaultSanggahanEligible
                                        if (code.defaultSanggahanEligible && sanggahanReason.isBlank()) {
                                            sanggahanReason = code.defaultSanggahanNarrative
                                        }
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(code.labelId, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    if (code.defaultSanggahanEligible) {
                                        Text(
                                            text = "Otomatis layak sanggahan SLA",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = elapsedInput,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 5) elapsedInput = raw },
                    label = { Text("Durasi Penanganan Aktual (Menit)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = resolutionNotes,
                    onValueChange = { if (it.length <= 400) resolutionNotes = it },
                    label = { Text("Catatan Tindakan Engineer FLM") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("close_notes_input"),
                )

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Masukkan ke Rekap Sanggahan", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Tandai tiket agar dikecualikan dari penalti SLA",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = sanggahanEligible,
                            onCheckedChange = { sanggahanEligible = it },
                            modifier = Modifier.testTag("close_sanggahan_switch"),
                        )
                    }
                }

                if (sanggahanEligible) {
                    OutlinedTextField(
                        value = sanggahanReason,
                        onValueChange = { if (it.length <= 400) sanggahanReason = it },
                        label = { Text("Alasan / Justifikasi Sanggahan") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_sanggahan_reason_input"),
                    )
                }

                OutlinedTextField(
                    value = evidenceRef,
                    onValueChange = { if (it.length <= 200) evidenceRef = it },
                    label = { Text("Referensi Bukti / Berita Acara / Link Foto") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("close_evidence_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCloseProblem(
                        resolutionCode,
                        resolutionNotes,
                        sanggahanEligible,
                        sanggahanReason,
                        evidenceRef,
                        elapsedInput.toIntOrNull(),
                    )
                },
                enabled = !isMutating,
                modifier = Modifier.testTag("confirm_close_problem_button"),
            ) {
                Text("Tutup Problem")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
internal fun UpdateSanggahanDialog(
    problem: MasterProblem,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (SanggahanStatus, String, String) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    var selectedStatus by remember(problem.id) {
        mutableStateOf(
            problem.parsedSanggahanStatus.takeIf { it != SanggahanStatus.NONE } ?: SanggahanStatus.DRAFT
        )
    }
    var reason by remember(problem.id) { mutableStateOf(problem.sanggahanReason) }
    var evidenceRef by remember(problem.id) { mutableStateOf(problem.evidenceRef) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kelola Sanggahan ${problem.ticketCode}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "${problem.terminalId} • ${problem.locationName}\nKode: ${problem.parsedResolutionCode.labelId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("Status Pengajuan Sanggahan", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SanggahanStatus.entries.forEach { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status.labelId) },
                            modifier = Modifier.testTag("sanggahan_status_pick_${status.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 400) reason = it },
                    label = { Text("Alasan Sanggahan SLA") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = evidenceRef,
                    onValueChange = { if (it.length <= 200) evidenceRef = it },
                    label = { Text("Referensi Bukti / Lampiran") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStatus, reason, evidenceRef) },
                enabled = !isMutating,
                modifier = Modifier.testTag("confirm_sanggahan_update_button"),
            ) {
                Text("Simpan Sanggahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

private fun resolveDocumentDisplayName(context: android.content.Context, uri: Uri): String {
    val queriedName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
    return queriedName?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.take(80)
        ?: "Master_Excel.xlsx"
}

