package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.TaskPriority
import com.example.data.model.TaskWorkflowStatus
import com.example.data.model.TeamMember
import com.example.data.model.TeamTask
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.priorityColor
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.TeamWorkspaceSnapshot

@Composable
fun TasksTab(
    snapshot: TeamWorkspaceSnapshot,
    isMutating: Boolean,
    onCreateTask: (
        assignee: TeamMember,
        title: String,
        description: String,
        priority: TaskPriority,
        estimatedMinutes: Int,
    ) -> Unit,
    onUpdateTaskProgress: (
        task: TeamTask,
        newStatus: TaskWorkflowStatus,
        newProgress: Int,
        assignee: TeamMember?,
    ) -> Unit,
    onDeleteTask: (TeamTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    var statusFilter by remember { mutableStateOf<TaskWorkflowStatus?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedTask by remember { mutableStateOf<TeamTask?>(null) }

    val filteredTasks = remember(snapshot.tasks, statusFilter) {
        snapshot.tasks.filter { statusFilter == null || it.parsedStatus == statusFilter }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (snapshot.members.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_add_task)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_task_fab"),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("Semua (${snapshot.tasks.size})") },
                )
                TaskWorkflowStatus.entries.forEach { wf ->
                    val count = snapshot.tasks.count { it.parsedStatus == wf }
                    FilterChip(
                        selected = statusFilter == wf,
                        onClick = { statusFilter = if (statusFilter == wf) null else wf },
                        label = { Text("${wf.labelId} ($count)") },
                    )
                }
            }

            if (filteredTasks.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.Assignment,
                        title = stringResource(R.string.empty_tasks_title),
                        description = stringResource(R.string.empty_tasks_desc),
                        actionContent = if (snapshot.members.isNotEmpty()) {
                            {
                                Button(onClick = { showCreateDialog = true }) {
                                    Text(stringResource(R.string.action_add_task))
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
                    items(filteredTasks, key = { it.id }) { task ->
                        val assignee = snapshot.members.firstOrNull { it.id == task.assigneeMemberId }
                        val canModify = task.parsedStatus != TaskWorkflowStatus.DONE || snapshot.isManager
                        TaskTelemetryCard(
                            task = task,
                            canModify = canModify,
                            isMutating = isMutating,
                            onClick = { if (canModify) selectedTask = task },
                            onQuickAdvance = {
                                val nextStatus = when (task.parsedStatus) {
                                    TaskWorkflowStatus.TODO -> TaskWorkflowStatus.IN_PROGRESS
                                    TaskWorkflowStatus.IN_PROGRESS -> TaskWorkflowStatus.REVIEW
                                    TaskWorkflowStatus.REVIEW -> TaskWorkflowStatus.DONE
                                    TaskWorkflowStatus.DONE -> TaskWorkflowStatus.DONE
                                }
                                val nextProgress = when (nextStatus) {
                                    TaskWorkflowStatus.IN_PROGRESS -> 50
                                    TaskWorkflowStatus.REVIEW -> 85
                                    TaskWorkflowStatus.DONE -> 100
                                    TaskWorkflowStatus.TODO -> 0
                                }
                                onUpdateTaskProgress(task, nextStatus, nextProgress, assignee)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog && snapshot.members.isNotEmpty()) {
        BackHandler { showCreateDialog = false }
        CreateTaskDialog(
            members = snapshot.members,
            isMutating = isMutating,
            onDismiss = { showCreateDialog = false },
            onConfirm = { assignee, title, desc, priority, mins ->
                onCreateTask(assignee, title, desc, priority, mins)
                showCreateDialog = false
            },
        )
    }

    val activeTask = selectedTask
    if (activeTask != null) {
        BackHandler { selectedTask = null }
        val assignee = snapshot.members.firstOrNull { it.id == activeTask.assigneeMemberId }
        TaskProgressDialog(
            task = activeTask,
            isManager = snapshot.isManager,
            isMutating = isMutating,
            onDismiss = { selectedTask = null },
            onUpdate = { status, progress ->
                onUpdateTaskProgress(activeTask, status, progress, assignee)
                selectedTask = null
            },
            onDelete = {
                onDeleteTask(activeTask)
                selectedTask = null
            },
        )
    }
}

@Composable
private fun TaskTelemetryCard(
    task: TeamTask,
    canModify: Boolean,
    isMutating: Boolean,
    onClick: () -> Unit,
    onQuickAdvance: () -> Unit,
) {
    val prioColor = priorityColor(task.priority)
    val animatedProgress by animateFloatAsState(
        targetValue = (task.progressPercent.toFloat() / 100f).coerceIn(0f, 1f),
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "task_progress_${task.id}",
    )
    val isDone = task.parsedStatus == TaskWorkflowStatus.DONE

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canModify, onClick = onClick)
            .testTag("task_card_${task.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = prioColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = task.parsedPriority.labelId,
                        style = MaterialTheme.typography.labelMedium,
                        color = prioColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${task.estimatedMinutes}m",
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isDone) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = task.parsedStatus.labelId,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDone) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Penanggung jawab: ${task.assigneeName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${task.progressPercent}%",
                        style = MonoLabelStyle,
                        color = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape),
                    color = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            if (!isDone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FilledTonalButton(
                        onClick = onQuickAdvance,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("advance_task_${task.id}"),
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when (task.parsedStatus) {
                                TaskWorkflowStatus.TODO -> "Mulai Kerjakan"
                                TaskWorkflowStatus.IN_PROGRESS -> "Kirim Tinjauan"
                                TaskWorkflowStatus.REVIEW -> "Tandai Selesai"
                                TaskWorkflowStatus.DONE -> "Selesai"
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateTaskDialog(
    members: List<TeamMember>,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (TeamMember, String, String, TaskPriority, Int) -> Unit,
) {
    var selectedMember by remember { mutableStateOf(members.first()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var estMinutes by remember { mutableFloatStateOf(60f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat Tugas Tim") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded },
                ) {
                    OutlinedTextField(
                        value = selectedMember.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tugaskan ke") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                    ) {
                        members.forEach { member ->
                            DropdownMenuItem(
                                text = { Text("${member.displayName} (${member.roleTitle})") },
                                onClick = {
                                    selectedMember = member
                                    dropdownExpanded = false
                                },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 120) title = it },
                    label = { Text("Judul Tugas") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_title_input"),
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 400) description = it },
                    label = { Text("Catatan / Target Output") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Prioritas", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TaskPriority.entries.forEach { prio ->
                        FilterChip(
                            selected = priority == prio,
                            onClick = { priority = prio },
                            label = { Text(prio.labelId) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Estimasi Durasi", style = MaterialTheme.typography.labelLarge)
                    Text("${estMinutes.toInt()} menit", style = MonoLabelStyle)
                }
                Slider(
                    value = estMinutes,
                    onValueChange = { estMinutes = it },
                    valueRange = 15f..360f,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedMember, title.trim(), description.trim(), priority, estMinutes.toInt())
                },
                enabled = title.trim().length >= 2 && !isMutating,
                modifier = Modifier.testTag("confirm_create_task_button"),
            ) {
                Text("Tugaskan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun TaskProgressDialog(
    task: TeamTask,
    isManager: Boolean,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onUpdate: (TaskWorkflowStatus, Int) -> Unit,
    onDelete: () -> Unit,
) {
    var selectedStatus by remember(task.id) { mutableStateOf(task.parsedStatus) }
    var progress by remember(task.id) { mutableIntStateOf(task.progressPercent.toInt()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Perbarui Progres",
                    modifier = Modifier.weight(1f),
                )
                if (isManager) {
                    IconButton(
                        onClick = onDelete,
                        enabled = !isMutating,
                        modifier = Modifier.testTag("delete_task_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus tugas",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskWorkflowStatus.entries.forEach { wf ->
                        FilterChip(
                            selected = selectedStatus == wf,
                            onClick = {
                                selectedStatus = wf
                                progress = when (wf) {
                                    TaskWorkflowStatus.TODO -> 0
                                    TaskWorkflowStatus.IN_PROGRESS -> if (progress < 25) 50 else progress
                                    TaskWorkflowStatus.REVIEW -> if (progress < 75) 85 else progress
                                    TaskWorkflowStatus.DONE -> 100
                                }
                            },
                            label = { Text(wf.labelId) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Persentase Progres", style = MaterialTheme.typography.labelLarge)
                    Text("$progress%", style = MonoLabelStyle)
                }
                Slider(
                    value = progress.toFloat(),
                    onValueChange = {
                        progress = it.toInt()
                        if (progress == 100) selectedStatus = TaskWorkflowStatus.DONE
                        else if (progress > 0 && selectedStatus == TaskWorkflowStatus.TODO) {
                            selectedStatus = TaskWorkflowStatus.IN_PROGRESS
                        }
                    },
                    valueRange = 0f..100f,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onUpdate(selectedStatus, progress) },
                enabled = !isMutating,
                modifier = Modifier.testTag("confirm_update_task_button"),
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
