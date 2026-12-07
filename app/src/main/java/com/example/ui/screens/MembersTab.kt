package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.data.model.WorkStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.formatFocusDuration
import com.example.ui.components.workStatusColor
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.TeamWorkspaceSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersTab(
    snapshot: TeamWorkspaceSnapshot,
    selectedMemberForDetail: TeamMember?,
    onSelectMemberForDetail: (TeamMember?) -> Unit,
    isMutating: Boolean,
    onAddMember: (
        name: String,
        role: String,
        department: String,
        status: WorkStatus,
        currentTask: String,
        colorIndex: Int,
    ) -> Unit,
    onUpdateMemberStatus: (
        member: TeamMember,
        newStatus: WorkStatus,
        newTask: String,
        focusMinutesToAdd: Int,
        newScore: Int?,
        newSla: Int?,
    ) -> Unit,
    onDeleteMember: (TeamMember) -> Unit,
    modifier: Modifier = Modifier,
) {
    val team = snapshot.activeTeam ?: return
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<WorkStatus?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredMembers = remember(snapshot.members, searchQuery, statusFilter) {
        snapshot.members.filter { member ->
            val matchesQuery = searchQuery.isBlank() ||
                member.displayName.contains(searchQuery, ignoreCase = true) ||
                member.roleTitle.contains(searchQuery, ignoreCase = true) ||
                member.department.contains(searchQuery, ignoreCase = true)
            val matchesStatus = statusFilter == null || member.parsedStatus == statusFilter
            matchesQuery && matchesStatus
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (snapshot.isManager) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_add_member)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_member_fab"),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari nama, jabatan, atau divisi...") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = "Cari anggota")
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_members_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("Semua (${snapshot.members.size})") },
                    )
                    WorkStatus.entries.forEach { status ->
                        val count = snapshot.members.count { it.parsedStatus == status }
                        FilterChip(
                            selected = statusFilter == status,
                            onClick = { statusFilter = if (statusFilter == status) null else status },
                            label = { Text("${status.labelId} ($count)") },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(workStatusColor(status)),
                                )
                            },
                        )
                    }
                }
            }

            if (filteredMembers.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.Groups,
                        title = stringResource(R.string.empty_members_title),
                        description = stringResource(R.string.empty_members_desc),
                        actionContent = if (snapshot.isManager) {
                            {
                                Button(onClick = { showAddDialog = true }) {
                                    Text(stringResource(R.string.action_add_member))
                                }
                            }
                        } else null,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filteredMembers, key = { it.id }) { member ->
                        MemberTelemetryCard(
                            member = member,
                            onClick = { onSelectMemberForDetail(member) },
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemberDialog(
            defaultDepartment = team.department,
            nextColorIndex = snapshot.members.size % 8,
            isMutating = isMutating,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, role, dept, status, task, colorIdx ->
                onAddMember(name, role, dept, status, task, colorIdx)
                showAddDialog = false
            },
        )
    }

    if (selectedMemberForDetail != null) {
        BackHandler { onSelectMemberForDetail(null) }
        val liveMember = snapshot.members.firstOrNull { it.id == selectedMemberForDetail.id }
            ?: selectedMemberForDetail
        val canEdit = snapshot.isManager || liveMember.linkedUid == snapshot.currentUserId
        MemberDetailBottomSheet(
            team = team,
            member = liveMember,
            isManager = snapshot.isManager,
            canEdit = canEdit,
            isMutating = isMutating,
            onDismiss = { onSelectMemberForDetail(null) },
            onSave = { status, task, focusDelta, score, sla ->
                onUpdateMemberStatus(liveMember, status, task, focusDelta, score, sla)
            },
            onDelete = {
                onDeleteMember(liveMember)
                onSelectMemberForDetail(null)
            },
        )
    }
}

@Composable
private fun MemberTelemetryCard(
    member: TeamMember,
    onClick: () -> Unit,
) {
    val status = member.parsedStatus
    val statusColor = workStatusColor(status)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("member_card_${member.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MemberAvatar(
                    name = member.displayName,
                    colorIndex = member.avatarColorIndex.toInt(),
                    status = status,
                    size = 48.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${member.roleTitle} • ${member.department}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = status.labelId,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (member.currentTaskTitle.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Fokus saat ini: ${member.currentTaskTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MemberMiniMetric(label = "Produktivitas", value = "${member.productivityScore}%")
                MemberMiniMetric(label = "Fokus", value = formatFocusDuration(member.focusMinutesToday.toInt()))
                MemberMiniMetric(label = "Selesai", value = "${member.tasksCompletedToday}/${member.tasksAssignedCount}")
                MemberMiniMetric(label = "SLA", value = "${member.slaOnTimeRate}%")
            }
        }
    }
}

@Composable
private fun MemberMiniMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MonoLabelStyle,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberDetailBottomSheet(
    team: Team,
    member: TeamMember,
    isManager: Boolean,
    canEdit: Boolean,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (WorkStatus, String, Int, Int?, Int?) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember(member.id, member.workStatus) { mutableStateOf(member.parsedStatus) }
    var currentTask by remember(member.id, member.currentTaskTitle) { mutableStateOf(member.currentTaskTitle) }
    var scoreSlider by remember(member.id, member.productivityScore) { mutableFloatStateOf(member.productivityScore.toFloat()) }
    var slaSlider by remember(member.id, member.slaOnTimeRate) { mutableFloatStateOf(member.slaOnTimeRate.toFloat()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MemberAvatar(
                    name = member.displayName,
                    colorIndex = member.avatarColorIndex.toInt(),
                    status = selectedStatus,
                    size = 54.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = member.displayName,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "${member.roleTitle} • ${member.department} (${team.name})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isManager && member.linkedUid != team.managerUid) {
                    IconButton(
                        onClick = onDelete,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("delete_member_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus anggota",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            Text(
                text = "Status Kerja Langsung",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WorkStatus.entries.forEach { status ->
                    FilterChip(
                        selected = selectedStatus == status,
                        onClick = { if (canEdit) selectedStatus = status },
                        enabled = canEdit,
                        label = { Text(status.labelId) },
                    )
                }
            }

            OutlinedTextField(
                value = currentTask,
                onValueChange = { if (it.length <= 120) currentTask = it },
                label = { Text("Aktivitas / Tugas Saat Ini") },
                enabled = canEdit,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (canEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Skor Produktivitas", style = MaterialTheme.typography.labelLarge)
                        Text("${scoreSlider.toInt()}%", style = MonoLabelStyle)
                    }
                    Slider(
                        value = scoreSlider,
                        onValueChange = { scoreSlider = it },
                        valueRange = 0f..100f,
                    )
                }
            }

            if (isManager) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Kepatuhan SLA", style = MaterialTheme.typography.labelLarge)
                        Text("${slaSlider.toInt()}%", style = MonoLabelStyle)
                    }
                    Slider(
                        value = slaSlider,
                        onValueChange = { slaSlider = it },
                        valueRange = 0f..100f,
                    )
                }
            }

            if (canEdit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            onSave(
                                WorkStatus.FOCUS,
                                currentTask,
                                25,
                                scoreSlider.toInt(),
                                if (isManager) slaSlider.toInt() else null,
                            )
                            onDismiss()
                        },
                        enabled = !isMutating,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+25m Fokus")
                    }
                    Button(
                        onClick = {
                            onSave(
                                selectedStatus,
                                currentTask,
                                0,
                                scoreSlider.toInt(),
                                if (isManager) slaSlider.toInt() else null,
                            )
                            onDismiss()
                        },
                        enabled = !isMutating,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_member_status_button"),
                    ) {
                        Text("Simpan Update")
                    }
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }
    }
}

@Composable
private fun AddMemberDialog(
    defaultDepartment: String,
    nextColorIndex: Int,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, WorkStatus, String, Int) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("") }
    var department by remember { mutableStateOf(defaultDepartment) }
    var status by remember { mutableStateOf(WorkStatus.ONLINE) }
    var currentTask by remember { mutableStateOf("") }
    var colorIdx by remember { mutableIntStateOf(nextColorIndex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Anggota Tim") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_name_input"),
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { if (it.length <= 60) role = it },
                    label = { Text("Jabatan / Peran") },
                    placeholder = { Text("Contoh: QA Engineer") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_role_input"),
                )
                OutlinedTextField(
                    value = department,
                    onValueChange = { if (it.length <= 40) department = it },
                    label = { Text("Departemen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = currentTask,
                    onValueChange = { if (it.length <= 120) currentTask = it },
                    label = { Text("Fokus Tugas Awal (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(WorkStatus.FOCUS, WorkStatus.ONLINE, WorkStatus.MEETING, WorkStatus.BREAK).forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s.labelId) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            val valid = name.trim().length >= 2 && role.trim().length >= 2 && department.trim().length >= 2
            Button(
                onClick = {
                    onConfirm(name.trim(), role.trim(), department.trim(), status, currentTask.trim(), colorIdx)
                },
                enabled = valid && !isMutating,
                modifier = Modifier.testTag("confirm_add_member_button"),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
