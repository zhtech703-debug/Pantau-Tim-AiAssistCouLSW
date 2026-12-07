package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.TeamMember
import com.example.data.model.WorkStatus
import com.example.ui.components.DepartmentProductivityChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.MemberAvatar
import com.example.ui.components.ProductivityGaugeCanvas
import com.example.ui.components.StatusDistributionBar
import com.example.ui.components.formatFocusDuration
import com.example.ui.components.workStatusColor
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.viewmodel.TeamWorkspaceSnapshot

@Composable
fun DashboardTab(
    snapshot: TeamWorkspaceSnapshot,
    isMutating: Boolean,
    onCopyJoinCode: (String) -> Unit,
    onQuickSelfStatusChange: (TeamMember, WorkStatus, Int) -> Unit,
    onOpenMemberDetail: (TeamMember) -> Unit,
    onNavigateToMembers: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToFlm: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val team = snapshot.activeTeam ?: return
    val metrics = snapshot.metrics
    val clipboard = LocalClipboardManager.current
    val copyNotice = stringResource(R.string.copy_code_success)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Hero Telemetry Card: Live Productivity Gauge + Team Invite Code
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceContainer,
                                )
                            )
                        )
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "SSI • AiAssistMonCouLsw",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                                LivePulseBadge()
                            }
                            AssistChip(
                                onClick = {
                                    clipboard.setText(AnnotatedString(team.joinCode))
                                    onCopyJoinCode(copyNotice)
                                },
                                label = {
                                    Text(
                                        text = "Kode: ${team.joinCode}",
                                        style = MonoLabelStyle,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Salin kode tim",
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                modifier = Modifier.testTag("copy_join_code_chip"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            ProductivityGaugeCanvas(
                                score = metrics.averageProductivity,
                                target = metrics.targetProductivity,
                                size = 148.dp,
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Indeks Produktivitas",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (metrics.averageProductivity >= metrics.targetProductivity) {
                                        "Melampaui target ${metrics.targetProductivity}% dengan ${metrics.activeNowCount} anggota aktif."
                                    } else {
                                        "${metrics.activeNowCount} dari ${snapshot.members.size} anggota sedang aktif bekerja."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(
                                    onClick = onNavigateToTasks,
                                    modifier = Modifier.testTag("dashboard_view_tasks_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Assignment,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pantau Tugas")
                                }
                            }
                        }

                        StatusDistributionBar(metrics = metrics)
                    }
                }
            }
        }

        // 2. 2x2 KPI Telemetry Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiStatTile(
                        icon = Icons.Filled.Groups,
                        label = "Aktif Sekarang",
                        value = "${metrics.activeNowCount}/${snapshot.members.size}",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    KpiStatTile(
                        icon = Icons.Filled.CheckCircle,
                        label = "Tugas Selesai",
                        value = "${metrics.doneTasksCount}/${metrics.totalTasksCount}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KpiStatTile(
                        icon = Icons.Filled.Timer,
                        label = "Fokus Hari Ini",
                        value = formatFocusDuration(metrics.totalFocusMinutes),
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                    KpiStatTile(
                        icon = Icons.Filled.Verified,
                        label = "Rata-rata SLA",
                        value = "${metrics.averageSlaRate}%",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2b. FLM Dispatch & Sanggahan Quick Card
        item {
            val activeProblemsCount = snapshot.problems.count { it.parsedDispatchStatus != ProblemDispatchStatus.CLOSED }
            val sanggahanCount = snapshot.sanggahanRecap.sanggahanEligibleCount
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Operasional FLM & Sanggahan",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$activeProblemsCount tiket aktif • $sanggahanCount layak sanggahan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = onNavigateToFlm,
                        modifier = Modifier.testTag("dashboard_open_flm_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Engineering,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kelola FLM")
                    }
                }
            }
        }

        // 3. Self Live Check-In Bar (if signed-in user has a linked member card)
        val selfMember = snapshot.currentUserMember
        if (selfMember != null) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Check-In Langsung Anda",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Status: ${selfMember.parsedStatus.labelId} • ${formatFocusDuration(selfMember.focusMinutesToday.toInt())} fokus",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = {
                                    onQuickSelfStatusChange(selfMember, WorkStatus.FOCUS, 15)
                                },
                                enabled = !isMutating,
                                modifier = Modifier.testTag("quick_focus_checkin_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+15m Fokus")
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WorkStatus.entries.forEach { status ->
                                val selected = selfMember.parsedStatus == status
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        if (!isMutating && !selected) {
                                            onQuickSelfStatusChange(selfMember, status, 0)
                                        }
                                    },
                                    label = { Text(status.labelId) },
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
                }
            }
        }

        // 4. Department Productivity Breakdown
        if (metrics.departmentScores.isNotEmpty()) {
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
                        Text(
                            text = "Produktivitas per Departemen",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        DepartmentProductivityChart(departments = metrics.departmentScores)
                    }
                }
            }
        }

        // 5. Live Team Spotlight & Attention Alerts
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sorotan Anggota Langsung",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                FilledTonalButton(
                    onClick = onNavigateToMembers,
                    modifier = Modifier.testTag("dashboard_all_members_button"),
                ) {
                    Text("Semua (${snapshot.members.size})")
                }
            }
        }

        if (snapshot.members.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.Groups,
                    title = stringResource(R.string.empty_members_title),
                    description = stringResource(R.string.empty_members_desc),
                    actionContent = {
                        Button(onClick = onNavigateToMembers) {
                            Text(stringResource(R.string.action_add_member))
                        }
                    },
                )
            }
        } else {
            val needAttention = snapshot.members.filter {
                it.productivityScore < 70 || it.parsedStatus == WorkStatus.OFFLINE
            }
            if (needAttention.isNotEmpty() && snapshot.isManager) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "Perlu perhatian",
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Text(
                                text = "${needAttention.size} anggota offline atau skor di bawah 70%. Ketuk anggota untuk cek beban kerja.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            items(snapshot.members.take(5).size) { index ->
                val member = snapshot.members[index]
                DashboardMemberPreviewCard(
                    member = member,
                    onClick = { onOpenMemberDetail(member) },
                )
            }
        }
    }
}

@Composable
private fun KpiStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                style = MonoMetricStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DashboardMemberPreviewCard(
    member: TeamMember,
    onClick: () -> Unit,
) {
    val status = member.parsedStatus
    val statusColor = workStatusColor(status)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("dashboard_member_card_${member.id}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MemberAvatar(
                name = member.displayName,
                colorIndex = member.avatarColorIndex.toInt(),
                status = status,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = member.currentTaskTitle.ifBlank { member.roleTitle },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${member.productivityScore}%",
                    style = MonoLabelStyle,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Surface(
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = status.labelId,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
