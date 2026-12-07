package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActivityActionType
import com.example.data.model.ActivityLog
import com.example.data.model.Team
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.viewmodel.TeamWorkspaceSnapshot

@Composable
fun ActivityTab(
    snapshot: TeamWorkspaceSnapshot,
    isMutating: Boolean,
    onUpdateTeamSettings: (Team, String, String, Int) -> Unit,
    onOpenWorkspaceModal: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val team = snapshot.activeTeam ?: return
    var showTeamSettingsDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Workspace & Account Control Card
        item {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = team.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${team.department} • Target ${team.targetProductivity}% • Kode ${team.joinCode}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (snapshot.isManager) {
                            OutlinedButton(
                                onClick = { showTeamSettingsDialog = true },
                                modifier = Modifier.testTag("edit_team_settings_button"),
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Atur")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenWorkspaceModal,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("switch_or_create_team_button"),
                        ) {
                            Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buat / Gabung Tim")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_sign_out))
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Aliran Aktivitas Real-Time (${snapshot.activityLogs.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (snapshot.activityLogs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.History,
                    title = stringResource(R.string.empty_activity_title),
                    description = stringResource(R.string.empty_activity_desc),
                )
            }
        } else {
            items(snapshot.activityLogs, key = { it.id }) { log ->
                ActivityEventRow(log = log)
            }
        }
    }

    if (showTeamSettingsDialog) {
        EditTeamSettingsDialog(
            team = team,
            isMutating = isMutating,
            onDismiss = { showTeamSettingsDialog = false },
            onSave = { name, dept, target ->
                onUpdateTeamSettings(team, name, dept, target)
                showTeamSettingsDialog = false
            },
        )
    }
}

@Composable
private fun ActivityEventRow(log: ActivityLog) {
    val actionType = log.parsedActionType
    val icon: ImageVector = when (actionType) {
        ActivityActionType.TASK_COMPLETED, ActivityActionType.PROBLEM_CLOSED -> Icons.Filled.CheckCircle
        ActivityActionType.CHECK_IN -> Icons.Filled.Bolt
        ActivityActionType.MEMBER_JOINED -> Icons.Filled.GroupAdd
        ActivityActionType.TASK_PROGRESS, ActivityActionType.TASK_CREATED -> Icons.AutoMirrored.Filled.TrendingUp
        ActivityActionType.PROBLEM_SYNCED -> Icons.Filled.CloudSync
        ActivityActionType.PROBLEM_DISPATCHED -> Icons.Filled.Engineering
        ActivityActionType.SANGGAHAN_UPDATED -> Icons.Filled.Gavel
        ActivityActionType.STATUS_CHANGE -> Icons.Filled.History
    }
    val tint = when (actionType) {
        ActivityActionType.TASK_COMPLETED, ActivityActionType.PROBLEM_CLOSED -> MaterialTheme.colorScheme.primary
        ActivityActionType.CHECK_IN, ActivityActionType.SANGGAHAN_UPDATED -> MaterialTheme.colorScheme.tertiary
        ActivityActionType.PROBLEM_SYNCED, ActivityActionType.PROBLEM_DISPATCHED -> MaterialTheme.colorScheme.secondary
        ActivityActionType.MEMBER_JOINED -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.secondary
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = actionType.labelId,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = log.memberName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = log.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatRelativeTime(log.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }

            if (log.impactPoints > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "+${log.impactPoints} pts",
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EditTeamSettingsDialog(
    team: Team,
    isMutating: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Int) -> Unit,
) {
    var name by remember(team.id) { mutableStateOf(team.name) }
    var department by remember(team.id) { mutableStateOf(team.department) }
    var target by remember(team.id) { mutableFloatStateOf(team.targetProductivity.toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pengaturan Tim") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Nama Tim") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = department,
                    onValueChange = { if (it.length <= 40) department = it },
                    label = { Text("Departemen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Target Produktivitas", style = MaterialTheme.typography.labelLarge)
                    Text("${target.toInt()}%", style = MonoLabelStyle)
                }
                Slider(
                    value = target,
                    onValueChange = { target = it },
                    valueRange = 50f..100f,
                )
            }
        },
        confirmButton = {
            val valid = name.trim().length >= 2 && department.trim().length >= 2
            Button(
                onClick = { onSave(name.trim(), department.trim(), target.toInt()) },
                enabled = valid && !isMutating,
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
