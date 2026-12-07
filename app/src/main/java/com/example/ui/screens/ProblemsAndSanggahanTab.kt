package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemResolutionCode
import com.example.data.model.ProblemSeverity
import com.example.data.model.ProblemSyncSource
import com.example.data.model.SanggahanStatus
import com.example.data.model.TeamMember
import com.example.data.sync.ExcelImportStagingState
import com.example.data.sync.ExcelMasterParser
import com.example.data.sync.MasterRecapFormatter
import com.example.data.sync.PushDispatchSummary
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.Amber500
import com.example.ui.theme.Coral500
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.Violet500
import com.example.ui.viewmodel.MasterSyncEndpointConfig
import com.example.ui.viewmodel.TeamWorkspaceSnapshot

private enum class FlmSubView(val label: String) {
    QUEUE("Antrean & Dispatch"),
    RECAP("Rekap Sanggahan"),
}

@Composable
fun ProblemsAndSanggahanTab(
    snapshot: TeamWorkspaceSnapshot,
    isMutating: Boolean,
    initialSyncConfig: MasterSyncEndpointConfig,
    excelStaging: ExcelImportStagingState?,
    lastPushSummary: PushDispatchSummary?,
    onSaveSyncConfig: (MasterSyncEndpointConfig) -> Unit,
    onSyncMasterApi: (endpointUrl: String, webhookPushUrl: String, bearerToken: String, onDone: (Boolean) -> Unit) -> Unit,
    onSyncRawPayload: (rawPayload: String, source: ProblemSyncSource, label: String, onDone: (Boolean) -> Unit) -> Unit,
    onPickMasterFile: (uri: Uri, fileName: String, onDone: (Boolean) -> Unit) -> Unit,
    onUpdateExcelStaging: (ExcelImportStagingState) -> Unit,
    onDismissExcelStaging: () -> Unit,
    onConfirmPushExcelStaging: (ExcelImportStagingState, Boolean) -> Unit,
    onDismissPushSummary: () -> Unit,
    onCreateManualProblem: (
        ticketCode: String,
        terminalId: String,
        locationName: String,
        category: String,
        severity: ProblemSeverity,
        summary: String,
        slaTargetMinutes: Int,
        onDone: (Boolean) -> Unit,
    ) -> Unit,
    onDispatchProblem: (MasterProblem, TeamMember) -> Unit,
    onMarkOnSite: (MasterProblem) -> Unit,
    onCloseProblem: (
        problem: MasterProblem,
        resolutionCode: ProblemResolutionCode,
        resolutionNotes: String,
        sanggahanEligible: Boolean,
        sanggahanReason: String,
        evidenceRef: String,
        elapsedMinutesOverride: Int?,
        onDone: (Boolean) -> Unit,
    ) -> Unit,
    onUpdateSanggahan: (MasterProblem, SanggahanStatus, String, String, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteProblem: (MasterProblem) -> Unit,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val team = snapshot.activeTeam ?: return
    val context = LocalContext.current

    var subView by rememberSaveable { mutableStateOf(FlmSubView.QUEUE) }
    var statusFilter by rememberSaveable { mutableStateOf<ProblemDispatchStatus?>(null) }
    var sanggahanFilter by rememberSaveable { mutableStateOf<SanggahanStatus?>(null) }

    var showSyncDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var showWebConsoleDialog by remember { mutableStateOf(false) }
    var problemToDispatch by remember { mutableStateOf<MasterProblem?>(null) }
    var problemToClose by remember { mutableStateOf<MasterProblem?>(null) }
    var problemForSanggahan by remember { mutableStateOf<MasterProblem?>(null) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val csv = MasterRecapFormatter.buildSanggahanCsv(team.name, snapshot.problems)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
            }
            onNotifyMessage("Rekap sanggahan CSV berhasil diekspor.")
        } catch (e: Exception) {
            onNotifyMessage(e.localizedMessage ?: "Gagal mengekspor berkas CSV.")
        }
    }

    val filteredProblems = remember(snapshot.problems, statusFilter) {
        if (statusFilter == null) snapshot.problems
        else snapshot.problems.filter { it.parsedDispatchStatus == statusFilter }
    }

    val sanggahanItems = remember(snapshot.problems, sanggahanFilter) {
        val eligible = snapshot.problems.filter {
            it.sanggahanEligible || it.parsedSanggahanStatus != SanggahanStatus.NONE
        }
        if (sanggahanFilter == null) eligible
        else eligible.filter { it.parsedSanggahanStatus == sanggahanFilter }
    }

    val dispatchedProblems = remember(snapshot.problems) {
        snapshot.problems.filter {
            it.parsedDispatchStatus == ProblemDispatchStatus.DISPATCHED ||
                it.parsedDispatchStatus == ProblemDispatchStatus.ON_SITE
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Master Sync Telemetry Header + Actions
        item {
            MasterSyncBannerCard(
                snapshot = snapshot,
                dispatchedCount = dispatchedProblems.size,
                isMutating = isMutating,
                onOpenSync = { showSyncDialog = true },
                onOpenManual = { showManualDialog = true },
                onOpenWebConsole = { showWebConsoleDialog = true },
                onBroadcastDispatchedFlm = {
                    val text = ExcelMasterParser.buildFlmDispatchPushMessage(
                        teamName = team.name,
                        sourceLabel = "Antrean FLM Aktif",
                        problems = dispatchedProblems,
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Daftar Problem Ter-dispatch FLM - ${team.name}")
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Push Daftar Dispatch ke Tim FLM"))
                },
            )
        }

        // 2. Segmented Mode Toggle: Antrean & Dispatch | Rekap Sanggahan
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlmSubView.entries.forEachIndexed { index, option ->
                    val selected = subView == option
                    SegmentedButton(
                        selected = selected,
                        onClick = { subView = option },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = FlmSubView.entries.size),
                        modifier = Modifier.testTag("flm_subview_${option.name.lowercase()}"),
                    ) {
                        val badgeCount = if (option == FlmSubView.QUEUE) {
                            snapshot.problems.count { it.parsedDispatchStatus != ProblemDispatchStatus.CLOSED }
                        } else {
                            snapshot.sanggahanRecap.sanggahanEligibleCount
                        }
                        Text("${option.label} ($badgeCount)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        if (subView == FlmSubView.QUEUE) {
            // Queue status filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Semua (${snapshot.problems.size})") },
                    )
                    ProblemDispatchStatus.entries.forEach { st ->
                        val count = snapshot.problems.count { it.parsedDispatchStatus == st }
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text("${st.labelId} ($count)") },
                            modifier = Modifier.testTag("filter_problem_${st.name.lowercase()}"),
                        )
                    }
                }
            }

            if (filteredProblems.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Engineering,
                        title = stringResource(R.string.empty_problems_title),
                        description = stringResource(R.string.empty_problems_desc),
                        actionContent = if (snapshot.isManager) {
                            {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { showSyncDialog = true }) {
                                        Text(stringResource(R.string.action_sync_master))
                                    }
                                    OutlinedButton(onClick = { showManualDialog = true }) {
                                        Text(stringResource(R.string.action_add_problem))
                                    }
                                }
                            }
                        } else null,
                    )
                }
            } else {
                items(filteredProblems, key = { it.id }) { problem ->
                    MasterProblemCard(
                        problem = problem,
                        isManager = snapshot.isManager,
                        currentUserId = snapshot.currentUserId,
                        isMutating = isMutating,
                        onDispatchClick = { problemToDispatch = problem },
                        onMarkOnSiteClick = { onMarkOnSite(problem) },
                        onCloseClick = { problemToClose = problem },
                        onManageSanggahanClick = { problemForSanggahan = problem },
                        onDeleteClick = { onDeleteProblem(problem) },
                    )
                }
            }
        } else {
            // Rekap Data Sanggahan & SLA Section
            item {
                SanggahanRecapSummaryCard(
                    snapshot = snapshot,
                    onExportCsv = {
                        val safeTeam = team.name.lowercase().replace(Regex("[^a-z0-9]+"), "_")
                        csvExportLauncher.launch("rekap_sanggahan_${safeTeam}.csv")
                    },
                    onShareReport = {
                        val report = MasterRecapFormatter.buildSanggahanShareReport(
                            teamName = team.name,
                            summary = snapshot.sanggahanRecap,
                            problems = snapshot.problems,
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Rekap Data Sanggahan FLM - ${team.name}")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Bagikan Rekap Sanggahan"))
                    },
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = sanggahanFilter == null,
                        onClick = { sanggahanFilter = null },
                        label = { Text("Semua Layak (${snapshot.sanggahanRecap.sanggahanEligibleCount})") },
                    )
                    listOf(
                        SanggahanStatus.DRAFT,
                        SanggahanStatus.SUBMITTED,
                        SanggahanStatus.APPROVED,
                        SanggahanStatus.REJECTED,
                    ).forEach { st ->
                        val count = snapshot.problems.count {
                            it.sanggahanEligible && it.parsedSanggahanStatus == st
                        }
                        FilterChip(
                            selected = sanggahanFilter == st,
                            onClick = { sanggahanFilter = if (sanggahanFilter == st) null else st },
                            label = { Text("${st.labelId} ($count)") },
                        )
                    }
                }
            }

            if (sanggahanItems.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Gavel,
                        title = stringResource(R.string.empty_sanggahan_title),
                        description = stringResource(R.string.empty_sanggahan_desc),
                    )
                }
            } else {
                items(sanggahanItems, key = { "sang_${it.id}" }) { problem ->
                    SanggahanRecapItemCard(
                        problem = problem,
                        isManager = snapshot.isManager,
                        onEditSanggahan = { problemForSanggahan = problem },
                    )
                }
            }
        }
    }

    if (showSyncDialog) {
        MasterSyncDialog(
            initialConfig = initialSyncConfig,
            syncLogs = snapshot.syncLogs,
            isMutating = isMutating,
            onDismiss = { showSyncDialog = false },
            onSaveConfigOnly = { cfg ->
                onSaveSyncConfig(cfg)
                onNotifyMessage("Konfigurasi endpoint master disimpan secara lokal.")
            },
            onSyncApi = { url, webhook, token ->
                onSyncMasterApi(url, webhook, token) { ok ->
                    if (ok) showSyncDialog = false
                }
            },
            onSyncRawPayload = { payload, source, label ->
                onSyncRawPayload(payload, source, label) { ok ->
                    if (ok) showSyncDialog = false
                }
            },
            onPickMasterFile = { uri, fileName ->
                onPickMasterFile(uri, fileName) { ok ->
                    if (ok) showSyncDialog = false
                }
            },
        )
    }

    excelStaging?.let { staging ->
        ProcessDispatchedExcelDialog(
            staging = staging,
            members = snapshot.members,
            isMutating = isMutating,
            onUpdateStaging = onUpdateExcelStaging,
            onConfirmPush = { onlyDispatched ->
                onConfirmPushExcelStaging(staging, onlyDispatched)
            },
            onDismiss = onDismissExcelStaging,
        )
    }

    lastPushSummary?.let { pushSummary ->
        PushDispatchSuccessDialog(
            teamName = team.name,
            summary = pushSummary,
            onCopyMessage = onNotifyMessage,
            onDismiss = onDismissPushSummary,
        )
    }

    if (showWebConsoleDialog) {
        WebConsolePreviewDialog(
            onDismiss = { showWebConsoleDialog = false },
            onNotifyMessage = onNotifyMessage,
        )
    }

    if (showManualDialog) {
        CreateManualProblemDialog(
            isMutating = isMutating,
            onDismiss = { showManualDialog = false },
            onCreate = { ticket, terminal, location, category, severity, summary, sla ->
                onCreateManualProblem(ticket, terminal, location, category, severity, summary, sla) { ok ->
                    if (ok) showManualDialog = false
                }
            },
        )
    }

    problemToDispatch?.let { problem ->
        DispatchFlmDialog(
            problem = problem,
            members = snapshot.members,
            isMutating = isMutating,
            onDismiss = { problemToDispatch = null },
            onDispatch = { flm ->
                onDispatchProblem(problem, flm)
                problemToDispatch = null
            },
        )
    }

    problemToClose?.let { problem ->
        CloseProblemDialog(
            problem = problem,
            isMutating = isMutating,
            onDismiss = { problemToClose = null },
            onCloseProblem = { code, notes, eligible, reason, evidence, elapsedOverride ->
                onCloseProblem(problem, code, notes, eligible, reason, evidence, elapsedOverride) { ok ->
                    if (ok) problemToClose = null
                }
            },
        )
    }

    problemForSanggahan?.let { problem ->
        UpdateSanggahanDialog(
            problem = problem,
            isMutating = isMutating,
            onDismiss = { problemForSanggahan = null },
            onSave = { status, reason, evidence ->
                onUpdateSanggahan(problem, status, reason, evidence) { ok ->
                    if (ok) problemForSanggahan = null
                }
            },
        )
    }
}

@Composable
private fun MasterSyncBannerCard(
    snapshot: TeamWorkspaceSnapshot,
    dispatchedCount: Int,
    isMutating: Boolean,
    onOpenSync: () -> Unit,
    onOpenManual: () -> Unit,
    onOpenWebConsole: () -> Unit,
    onBroadcastDispatchedFlm: () -> Unit,
) {
    val lastSync = snapshot.syncLogs.firstOrNull()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dispatch FLM & Master Data",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (lastSync != null) {
                            "Sinkron terakhir: ${lastSync.parsedSyncSource.labelId} • ${lastSync.sourceLabel} (${lastSync.importedCount} tiket, ${formatRelativeTime(lastSync.createdAt)})"
                        } else {
                            "Tarik ekspor Excel (.xlsx/.xls/.csv) secara read-only tanpa mengganggu sistem pihak pertama"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (snapshot.isManager) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenSync,
                        enabled = !isMutating,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_master_sync_button"),
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_sync_master))
                    }
                    OutlinedButton(
                        onClick = onOpenManual,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("add_manual_problem_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_add_problem))
                    }
                }
                if (dispatchedCount > 0) {
                    FilledTonalButton(
                        onClick = onBroadcastDispatchedFlm,
                        enabled = !isMutating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("broadcast_dispatched_flm_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kirim Daftar Ter-dispatch ke Tim FLM ($dispatchedCount)")
                    }
                }
                OutlinedButton(
                    onClick = onOpenWebConsole,
                    enabled = !isMutating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_web_console_preview_button"),
                ) {
                    Icon(Icons.Filled.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Versi Web PC Manager (Auto-Sync 10m)")
                }
            }
        }
    }
}

@Composable
private fun MasterProblemCard(
    problem: MasterProblem,
    isManager: Boolean,
    currentUserId: String,
    isMutating: Boolean,
    onDispatchClick: () -> Unit,
    onMarkOnSiteClick: () -> Unit,
    onCloseClick: () -> Unit,
    onManageSanggahanClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val dispatchStatus = problem.parsedDispatchStatus
    val severity = problem.parsedSeverity
    val severityColor = severityAccentColor(severity)
    val statusColor = dispatchStatusColor(dispatchStatus)
    val elapsed = problem.currentElapsedMinutes()
    val slaBreached = elapsed > problem.slaTargetMinutes
    val isAssignedFlm = problem.assignedFlmUid.isNotBlank() && problem.assignedFlmUid == currentUserId
    val canOperateTicket = isManager || isAssignedFlm

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("problem_card_${problem.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header pills row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = severityColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "${problem.ticketCode} • ${severity.labelId}",
                            style = MonoLabelStyle,
                            fontWeight = FontWeight.Bold,
                            color = severityColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusColor.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = dispatchStatus.labelId,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (isManager && dispatchStatus != ProblemDispatchStatus.CLOSED) {
                    IconButton(
                        onClick = onDeleteClick,
                        enabled = !isMutating,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus tiket",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Terminal & Summary
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${problem.terminalId} — ${problem.locationName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = problem.problemSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Telemetry Meta Row (SLA + FLM + Source)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        tint = if (slaBreached) Coral500 else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${elapsed}m / SLA ${problem.slaTargetMinutes}m",
                        style = MonoLabelStyle,
                        color = if (slaBreached) Coral500 else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Text(
                    text = if (problem.assignedFlmName.isNotBlank()) {
                        "FLM: ${problem.assignedFlmName}"
                    } else {
                        "Sumber: ${problem.parsedSyncSource.labelId}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Closure Summary if CLOSED
            if (dispatchStatus == ProblemDispatchStatus.CLOSED) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = problem.parsedResolutionCode.labelId,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (problem.sanggahanEligible) {
                                Surface(
                                    shape = CircleShape,
                                    color = sanggahanStatusColor(problem.parsedSanggahanStatus).copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = problem.parsedSanggahanStatus.labelId,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = sanggahanStatusColor(problem.parsedSanggahanStatus),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        if (problem.resolutionNotes.isNotBlank()) {
                            Text(
                                text = problem.resolutionNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Contextual Action Buttons
            if (canOperateTicket) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (dispatchStatus) {
                        ProblemDispatchStatus.OPEN -> {
                            if (isManager) {
                                Button(
                                    onClick = onDispatchClick,
                                    enabled = !isMutating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("dispatch_problem_${problem.id}"),
                                ) {
                                    Icon(Icons.Filled.Engineering, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dispatch FLM")
                                }
                            }
                        }

                        ProblemDispatchStatus.DISPATCHED -> {
                            FilledTonalButton(
                                onClick = onMarkOnSiteClick,
                                enabled = !isMutating,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onsite_problem_${problem.id}"),
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("On-Site")
                            }
                            Button(
                                onClick = onCloseClick,
                                enabled = !isMutating,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_problem_${problem.id}"),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Close Problem")
                            }
                        }

                        ProblemDispatchStatus.ON_SITE -> {
                            if (isManager) {
                                OutlinedButton(
                                    onClick = onDispatchClick,
                                    enabled = !isMutating,
                                ) {
                                    Text("Ganti FLM")
                                }
                            }
                            Button(
                                onClick = onCloseClick,
                                enabled = !isMutating,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("close_problem_${problem.id}"),
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Close Problem")
                            }
                        }

                        ProblemDispatchStatus.CLOSED -> {
                            if (isManager) {
                                OutlinedButton(
                                    onClick = onManageSanggahanClick,
                                    enabled = !isMutating,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("manage_sanggahan_${problem.id}"),
                                ) {
                                    Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Kelola Sanggahan")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SanggahanRecapSummaryCard(
    snapshot: TeamWorkspaceSnapshot,
    onExportCsv: () -> Unit,
    onShareReport: () -> Unit,
) {
    val recap = snapshot.sanggahanRecap
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Rekap SLA & Kebutuhan Sanggahan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RecapMetricPill(
                    label = "Ditutup",
                    value = "${recap.closedCount}/${recap.totalProblems}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                RecapMetricPill(
                    label = "Lewat SLA",
                    value = "${recap.closedBreachedSlaCount}",
                    accent = Coral500,
                    modifier = Modifier.weight(1f),
                )
                RecapMetricPill(
                    label = "Sanggahan",
                    value = "${recap.sanggahanEligibleCount}",
                    accent = Amber500,
                    modifier = Modifier.weight(1f),
                )
                RecapMetricPill(
                    label = "Disetujui",
                    value = "${recap.approvedCount}",
                    accent = Emerald500,
                    modifier = Modifier.weight(1f),
                )
            }

            if (recap.resolutionBreakdown.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Distribusi Penyelesaian Problem",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recap.resolutionBreakdown.entries
                        .sortedByDescending { it.value }
                        .forEach { (code, count) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (code.defaultSanggahanEligible) Amber500 else Emerald500
                                            ),
                                    )
                                    Text(
                                        text = code.labelId,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "$count tiket",
                                    style = MonoLabelStyle,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onExportCsv,
                    enabled = snapshot.problems.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_sanggahan_csv_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekspor CSV")
                }
                OutlinedButton(
                    onClick = onShareReport,
                    enabled = snapshot.problems.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("share_sanggahan_report_button"),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan")
                }
            }
        }
    }
}

@Composable
private fun RecapMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MonoMetricStyle,
                color = accent,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SanggahanRecapItemCard(
    problem: MasterProblem,
    isManager: Boolean,
    onEditSanggahan: () -> Unit,
) {
    val stColor = sanggahanStatusColor(problem.parsedSanggahanStatus)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sanggahan_item_${problem.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${problem.ticketCode} • ${problem.terminalId}",
                    style = MonoLabelStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = CircleShape,
                    color = stColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = problem.parsedSanggahanStatus.labelId,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = stColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Text(
                text = "${problem.locationName} • ${problem.parsedResolutionCode.labelId}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = "FLM: ${problem.assignedFlmName.ifBlank { "-" }} • Durasi ${problem.currentElapsedMinutes()}m / SLA ${problem.slaTargetMinutes}m",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )

            if (problem.sanggahanReason.isNotBlank()) {
                Text(
                    text = problem.sanggahanReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (problem.evidenceRef.isNotBlank()) {
                Text(
                    text = "Bukti: ${problem.evidenceRef}",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (isManager) {
                OutlinedButton(
                    onClick = onEditSanggahan,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Perbarui Status Sanggahan")
                }
            }
        }
    }
}

private fun severityAccentColor(severity: ProblemSeverity): Color = when (severity) {
    ProblemSeverity.CRITICAL -> Coral500
    ProblemSeverity.HIGH -> Amber500
    ProblemSeverity.MEDIUM -> Cyan400
    ProblemSeverity.LOW -> Emerald500
}

private fun dispatchStatusColor(status: ProblemDispatchStatus): Color = when (status) {
    ProblemDispatchStatus.OPEN -> Amber500
    ProblemDispatchStatus.DISPATCHED -> Cyan400
    ProblemDispatchStatus.ON_SITE -> Violet500
    ProblemDispatchStatus.CLOSED -> Emerald500
}

private fun sanggahanStatusColor(status: SanggahanStatus): Color = when (status) {
    SanggahanStatus.NONE -> Color.Gray
    SanggahanStatus.DRAFT -> Amber500
    SanggahanStatus.SUBMITTED -> Cyan400
    SanggahanStatus.APPROVED -> Emerald500
    SanggahanStatus.REJECTED -> Coral500
}
