package com.example

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.auth.authStateFlow
import com.example.data.auth.signOutUser
import com.example.data.model.TeamMember
import com.example.data.repository.TeamMonitoringRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.screens.ActivityTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardTab
import com.example.ui.screens.MembersTab
import com.example.ui.screens.ProblemsAndSanggahanTab
import com.example.ui.screens.TasksTab
import com.example.ui.screens.TeamOnboardingScreen
import com.example.ui.theme.PantauTimTheme
import com.example.ui.viewmodel.TeamMonitoringViewModel
import com.example.ui.viewmodel.TeamWorkspaceSnapshot
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AppBootstrap(
    val auth: FirebaseAuth,
    val firestore: FirebaseFirestore,
    val syncPrefs: SharedPreferences,
    val credentialManager: CredentialManager,
    val brandEmblem: ImageBitmap?,
)

private enum class MonitoringTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    DASHBOARD(R.string.tab_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    MEMBERS(R.string.tab_members, Icons.Filled.Groups, Icons.Outlined.Groups, "nav_members"),
    FLM(R.string.tab_flm, Icons.Filled.Engineering, Icons.Outlined.Engineering, "nav_flm"),
    TASKS(R.string.tab_tasks, Icons.AutoMirrored.Filled.Assignment, Icons.AutoMirrored.Outlined.Assignment, "nav_tasks"),
    ACTIVITY(R.string.tab_activity, Icons.Filled.History, Icons.Outlined.History, "nav_activity"),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PantauTimTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current.applicationContext
    val activityContext = LocalContext.current
    val bootstrap by produceState<AppBootstrap?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            val auth = Firebase.auth
            val databaseId = context.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(databaseId)
            val prefs = context.getSharedPreferences("pantautim_sync_prefs", Context.MODE_PRIVATE)
            val cm = CredentialManager.create(activityContext)
            val emblem = runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeResource(context.resources, R.drawable.img_ssi_emblem, opts)
                    ?.asImageBitmap()
            }.getOrNull()
            AppBootstrap(
                auth = auth,
                firestore = firestore,
                syncPrefs = prefs,
                credentialManager = cm,
                brandEmblem = emblem,
            )
        }
    }

    val ready = bootstrap
    if (ready == null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val currentUser by ready.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = ready.auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(
            onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ }
        )
    } else {
        key(user.uid) {
            AuthenticatedWorkspace(user = user, bootstrap = ready)
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    user: FirebaseUser,
    bootstrap: AppBootstrap,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: TeamMonitoringViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Manajer Tim"
                TeamMonitoringViewModel(
                    repository = TeamMonitoringRepository(bootstrap.firestore, bootstrap.auth),
                    currentUserId = user.uid,
                    currentUserDisplayName = displayName,
                    firebaseUser = user,
                    syncPrefs = bootstrap.syncPrefs,
                )
            }
        },
    )

    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    var showCreateOrJoinModal by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val performSignOut: () -> Unit = {
        signOutUser(
            credentialManager = bootstrap.credentialManager,
            scope = scope,
        )
    }

    when (val state = workspaceState) {
        is UiState.Loading -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Menghubungkan telemetry tim...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        is UiState.Error -> {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateCard(
                        icon = Icons.Filled.History,
                        title = "Sinkronisasi Terganggu",
                        description = state.message,
                        actionContent = {
                            Button(onClick = performSignOut) {
                                Text(stringResource(R.string.action_sign_out))
                            }
                        },
                    )
                }
            }
        }

        is UiState.Success -> {
            val snapshot = state.data
            if (snapshot.activeTeam == null || showCreateOrJoinModal) {
                if (showCreateOrJoinModal && snapshot.activeTeam != null) {
                    BackHandler { showCreateOrJoinModal = false }
                }
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        TeamOnboardingScreen(
                            userName = viewModel.currentUserDisplayName,
                            isMutating = isMutating,
                            onCreateTeam = { name, dept, target ->
                                viewModel.createTeam(name, dept, target) { ok ->
                                    if (ok) showCreateOrJoinModal = false
                                }
                            },
                            onJoinTeam = { code, role, dept ->
                                viewModel.joinTeamByCode(code, role, dept) { ok ->
                                    if (ok) showCreateOrJoinModal = false
                                }
                            },
                            onSignOut = {
                                if (showCreateOrJoinModal && snapshot.activeTeam != null) {
                                    showCreateOrJoinModal = false
                                } else {
                                    performSignOut()
                                }
                            },
                        )
                    }
                }
            } else {
                MonitoringShell(
                    snapshot = snapshot,
                    brandEmblem = bootstrap.brandEmblem,
                    isMutating = isMutating,
                    snackbarHostState = snackbarHostState,
                    viewModel = viewModel,
                    onOpenCreateOrJoin = { showCreateOrJoinModal = true },
                    onSignOut = performSignOut,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonitoringShell(
    snapshot: TeamWorkspaceSnapshot,
    brandEmblem: ImageBitmap?,
    isMutating: Boolean,
    snackbarHostState: SnackbarHostState,
    viewModel: TeamMonitoringViewModel,
    onOpenCreateOrJoin: () -> Unit,
    onSignOut: () -> Unit,
) {
    val activeTeam = snapshot.activeTeam ?: return
    val appContext = LocalContext.current.applicationContext
    val excelStaging by viewModel.excelStaging.collectAsStateWithLifecycle()
    val lastPushSummary by viewModel.lastPushSummary.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(MonitoringTab.DASHBOARD) }
    var selectedMemberForDetail by remember { mutableStateOf<TeamMember?>(null) }
    var teamMenuExpanded by remember { mutableStateOf(false) }

    if (activeTab != MonitoringTab.DASHBOARD && selectedMemberForDetail == null) {
        BackHandler { activeTab = MonitoringTab.DASHBOARD }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (brandEmblem != null) {
                                Image(
                                    bitmap = brandEmblem,
                                    contentDescription = "Logo SSI AiAssistMonCouLsw",
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Box {
                                TextButton(
                                    onClick = { teamMenuExpanded = true },
                                    modifier = Modifier.testTag("team_switcher_button"),
                                ) {
                                    Column {
                                        Text(
                                            text = activeTeam.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "AiAssistMonCouLsw • ${activeTeam.department}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.ArrowDropDown,
                                        contentDescription = "Pilih tim",
                                    )
                                }
                                DropdownMenu(
                                    expanded = teamMenuExpanded,
                                    onDismissRequest = { teamMenuExpanded = false },
                                ) {
                                    snapshot.teams.forEach { team ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = team.name,
                                                    fontWeight = if (team.id == activeTeam.id) FontWeight.Bold else FontWeight.Normal,
                                                )
                                            },
                                            onClick = {
                                                teamMenuExpanded = false
                                                viewModel.selectTeam(team.id)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("+ Buat atau Gabung Tim Lain") },
                                        onClick = {
                                            teamMenuExpanded = false
                                            onOpenCreateOrJoin()
                                        },
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        LivePulseBadge(
                            label = if (snapshot.isManager) "MANAJER" else "ANGGOTA",
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    },
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        MonitoringTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.weight(0.1f))
                        MonitoringTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxSize()) {
                        when (activeTab) {
                            MonitoringTab.DASHBOARD -> DashboardTab(
                                snapshot = snapshot,
                                isMutating = isMutating,
                                onCopyJoinCode = { msg -> viewModel.notifyMessage(msg) },
                                onQuickSelfStatusChange = { member, newStatus, focusDelta ->
                                    viewModel.updateMemberStatusAndFocus(
                                        team = activeTeam,
                                        member = member,
                                        newStatus = newStatus,
                                        newTaskTitle = member.currentTaskTitle,
                                        focusMinutesToAdd = focusDelta,
                                    )
                                },
                                onOpenMemberDetail = { member ->
                                    selectedMemberForDetail = member
                                    activeTab = MonitoringTab.MEMBERS
                                },
                                onNavigateToMembers = { activeTab = MonitoringTab.MEMBERS },
                                onNavigateToTasks = { activeTab = MonitoringTab.TASKS },
                                onNavigateToFlm = { activeTab = MonitoringTab.FLM },
                            )

                            MonitoringTab.FLM -> ProblemsAndSanggahanTab(
                                snapshot = snapshot,
                                isMutating = isMutating,
                                initialSyncConfig = remember(activeTeam.id) {
                                    viewModel.getMasterSyncConfig(activeTeam.id)
                                },
                                excelStaging = excelStaging,
                                lastPushSummary = lastPushSummary,
                                onSaveSyncConfig = { cfg ->
                                    viewModel.saveMasterSyncConfig(activeTeam.id, cfg)
                                },
                                onSyncMasterApi = { url, webhook, token, onDone ->
                                    viewModel.syncFromMasterApi(activeTeam, url, webhook, token, onDone)
                                },
                                onSyncRawPayload = { raw, source, label, onDone ->
                                    viewModel.syncFromRawPayload(activeTeam, raw, source, label, onDone)
                                },
                                onPickMasterFile = { uri, fileName, onDone ->
                                    viewModel.loadMasterFileFromUri(
                                        contentResolver = appContext.contentResolver,
                                        uri = uri,
                                        fileName = fileName,
                                        members = snapshot.members,
                                        onReady = onDone,
                                    )
                                },
                                onUpdateExcelStaging = { updated ->
                                    viewModel.updateExcelStaging(updated)
                                },
                                onDismissExcelStaging = {
                                    viewModel.clearExcelStaging()
                                },
                                onConfirmPushExcelStaging = { stagingState, onlyDispatched ->
                                    viewModel.processAndPushExcelStaging(
                                        team = activeTeam,
                                        staging = stagingState,
                                        onlyDispatched = onlyDispatched,
                                    )
                                },
                                onDismissPushSummary = {
                                    viewModel.clearLastPushSummary()
                                },
                                onCreateManualProblem = { ticket, terminal, location, category, severity, summary, sla, onDone ->
                                    viewModel.createManualProblem(
                                        team = activeTeam,
                                        ticketCode = ticket,
                                        terminalId = terminal,
                                        locationName = location,
                                        category = category,
                                        severity = severity,
                                        summary = summary,
                                        slaTargetMinutes = sla,
                                        onComplete = onDone,
                                    )
                                },
                                onDispatchProblem = { problem, flm ->
                                    viewModel.dispatchProblem(activeTeam, problem, flm)
                                },
                                onMarkOnSite = { problem ->
                                    viewModel.markProblemOnSite(activeTeam, problem)
                                },
                                onCloseProblem = { problem, code, notes, eligible, reason, evidence, elapsedOverride, onDone ->
                                    val assigneeMember = snapshot.members.firstOrNull {
                                        it.id == problem.assignedFlmId
                                    }
                                    viewModel.closeProblem(
                                        team = activeTeam,
                                        problem = problem,
                                        assigneeMember = assigneeMember,
                                        resolutionCode = code,
                                        resolutionNotes = notes,
                                        sanggahanEligible = eligible,
                                        sanggahanReason = reason,
                                        evidenceRef = evidence,
                                        elapsedMinutesOverride = elapsedOverride,
                                        onComplete = onDone,
                                    )
                                },
                                onUpdateSanggahan = { problem, status, reason, evidence, onDone ->
                                    viewModel.updateSanggahan(activeTeam, problem, status, reason, evidence, onDone)
                                },
                                onDeleteProblem = { problem ->
                                    viewModel.deleteProblem(activeTeam.id, problem)
                                },
                                onNotifyMessage = { msg -> viewModel.notifyMessage(msg) },
                            )

                            MonitoringTab.MEMBERS -> MembersTab(
                                snapshot = snapshot,
                                selectedMemberForDetail = selectedMemberForDetail,
                                onSelectMemberForDetail = { selectedMemberForDetail = it },
                                isMutating = isMutating,
                                onAddMember = { name, role, dept, status, task, colorIdx ->
                                    viewModel.addTeamMember(
                                        team = activeTeam,
                                        displayName = name,
                                        roleTitle = role,
                                        department = dept,
                                        initialStatus = status,
                                        currentTaskTitle = task,
                                        avatarColorIndex = colorIdx,
                                    )
                                },
                                onUpdateMemberStatus = { member, newStatus, newTask, focusDelta, score, sla ->
                                    viewModel.updateMemberStatusAndFocus(
                                        team = activeTeam,
                                        member = member,
                                        newStatus = newStatus,
                                        newTaskTitle = newTask,
                                        focusMinutesToAdd = focusDelta,
                                        newProductivityScore = score,
                                        newSlaRate = sla,
                                    )
                                },
                                onDeleteMember = { member ->
                                    viewModel.deleteTeamMember(activeTeam.id, member)
                                },
                            )

                            MonitoringTab.TASKS -> TasksTab(
                                snapshot = snapshot,
                                isMutating = isMutating,
                                onCreateTask = { assignee, title, desc, priority, mins ->
                                    viewModel.createTask(
                                        team = activeTeam,
                                        assignee = assignee,
                                        title = title,
                                        description = desc,
                                        priority = priority,
                                        estimatedMinutes = mins,
                                    )
                                },
                                onUpdateTaskProgress = { task, status, progress, assignee ->
                                    viewModel.updateTaskProgress(
                                        team = activeTeam,
                                        task = task,
                                        newStatus = status,
                                        newProgressPercent = progress,
                                        assignee = assignee,
                                    )
                                },
                                onDeleteTask = { task ->
                                    viewModel.deleteTask(activeTeam.id, task)
                                },
                            )

                            MonitoringTab.ACTIVITY -> ActivityTab(
                                snapshot = snapshot,
                                isMutating = isMutating,
                                onUpdateTeamSettings = { team, name, dept, target ->
                                    viewModel.updateTeamSettings(team, name, dept, target)
                                },
                                onOpenWorkspaceModal = onOpenCreateOrJoin,
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }
}
