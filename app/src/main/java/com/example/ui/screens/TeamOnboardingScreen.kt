package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MonoLabelStyle

@Composable
fun TeamOnboardingScreen(
    userName: String,
    isMutating: Boolean,
    onCreateTeam: (name: String, department: String, target: Int) -> Unit,
    onJoinTeam: (code: String, roleTitle: String, department: String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var modeIndex by remember { mutableIntStateOf(0) } // 0 = Create, 1 = Join

    var teamName by remember { mutableStateOf("") }
    var createDepartment by remember { mutableStateOf("Operasional") }
    var targetProductivity by remember { mutableFloatStateOf(85f) }

    var inviteCode by remember { mutableStateOf("") }
    var joinRole by remember { mutableStateOf("") }
    var joinDepartment by remember { mutableStateOf("Engineering") }

    val departmentPresets = listOf("Operasional", "Engineering", "Produk", "Desain", "Pemasaran")

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Halo, $userName",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("onboarding_sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.action_sign_out),
                    )
                }
            }

            Text(
                text = stringResource(R.string.onboarding_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = modeIndex == 0,
                    onClick = { modeIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.AddBusiness, contentDescription = null) },
                    modifier = Modifier.testTag("mode_create_team_tab"),
                ) {
                    Text(stringResource(R.string.action_create_team))
                }
                SegmentedButton(
                    selected = modeIndex == 1,
                    onClick = { modeIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.GroupAdd, contentDescription = null) },
                    modifier = Modifier.testTag("mode_join_team_tab"),
                ) {
                    Text(stringResource(R.string.action_join_team))
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (modeIndex == 0) {
                        OutlinedTextField(
                            value = teamName,
                            onValueChange = { if (it.length <= 60) teamName = it },
                            label = { Text("Nama Tim / Divisi") },
                            placeholder = { Text("Contoh: Tim Operasional Inti") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_team_name_input"),
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Departemen Utama",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                departmentPresets.take(3).forEach { dept ->
                                    FilterChip(
                                        selected = createDepartment == dept,
                                        onClick = { createDepartment = dept },
                                        label = { Text(dept) },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                departmentPresets.drop(3).forEach { dept ->
                                    FilterChip(
                                        selected = createDepartment == dept,
                                        onClick = { createDepartment = dept },
                                        label = { Text(dept) },
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Target Produktivitas Tim",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = "${targetProductivity.toInt()}%",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = targetProductivity,
                                onValueChange = { targetProductivity = it },
                                valueRange = 60f..100f,
                            )
                        }

                        val isCreateValid = teamName.trim().length >= 2 && createDepartment.trim().length >= 2
                        Button(
                            onClick = {
                                onCreateTeam(
                                    teamName.trim(),
                                    createDepartment.trim(),
                                    targetProductivity.toInt(),
                                )
                            },
                            enabled = isCreateValid && !isMutating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_create_team_button"),
                        ) {
                            if (isMutating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(
                                    text = "Bentuk Ruang Kerja Tim",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = inviteCode,
                            onValueChange = {
                                val filtered = it.uppercase().filter { ch -> ch.isLetterOrDigit() }
                                if (filtered.length <= 12) inviteCode = filtered
                            },
                            label = { Text("Kode Undangan Tim") },
                            placeholder = { Text("Contoh: PT7K9M") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_code_input"),
                        )

                        OutlinedTextField(
                            value = joinRole,
                            onValueChange = { if (it.length <= 60) joinRole = it },
                            label = { Text("Jabatan Anda") },
                            placeholder = { Text("Contoh: Frontend Engineer") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_role_input"),
                        )

                        OutlinedTextField(
                            value = joinDepartment,
                            onValueChange = { if (it.length <= 40) joinDepartment = it },
                            label = { Text("Departemen") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_department_input"),
                        )

                        val isJoinValid = inviteCode.length in 6..12 &&
                            joinRole.trim().length >= 2 &&
                            joinDepartment.trim().length >= 2
                        Button(
                            onClick = {
                                onJoinTeam(inviteCode, joinRole.trim(), joinDepartment.trim())
                            },
                            enabled = isJoinValid && !isMutating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_join_team_button"),
                        ) {
                            if (isMutating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(
                                    text = "Gabung Tim Sekarang",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
