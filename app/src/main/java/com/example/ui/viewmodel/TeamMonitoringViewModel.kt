package com.example.ui.viewmodel

import android.content.ContentResolver
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreException
import com.example.data.model.ActivityLog
import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemResolutionCode
import com.example.data.model.ProblemSeverity
import com.example.data.model.ProblemSyncSource
import com.example.data.model.SanggahanStatus
import com.example.data.model.SyncLog
import com.example.data.model.TaskPriority
import com.example.data.model.TaskWorkflowStatus
import com.example.data.model.Team
import com.example.data.model.TeamMember
import com.example.data.model.TeamTask
import com.example.data.model.UserProfile
import com.example.data.model.WorkStatus
import com.example.data.repository.TeamMonitoringRepository
import com.example.data.sync.ExcelImportStagingState
import com.example.data.sync.ExcelMasterParser
import com.example.data.sync.ImportedProblemDraft
import com.example.data.sync.MasterDataSyncClient
import com.example.data.sync.MasterRecapFormatter
import com.example.data.sync.PushDispatchSummary
import com.example.data.sync.SanggahanRecapSummary
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DepartmentProductivity(
    val department: String,
    val averageScore: Int,
    val memberCount: Int,
)

data class DashboardMetrics(
    val averageProductivity: Int = 0,
    val targetProductivity: Int = 85,
    val activeNowCount: Int = 0,
    val focusCount: Int = 0,
    val onlineCount: Int = 0,
    val meetingCount: Int = 0,
    val breakCount: Int = 0,
    val offlineCount: Int = 0,
    val completedTasksToday: Int = 0,
    val totalTasksCount: Int = 0,
    val doneTasksCount: Int = 0,
    val totalFocusMinutes: Int = 0,
    val averageSlaRate: Int = 0,
    val departmentScores: List<DepartmentProductivity> = emptyList(),
)

data class MasterSyncEndpointConfig(
    val endpointUrl: String = "",
    val webhookPushUrl: String = "",
    val bearerToken: String = "",
)

data class TeamWorkspaceSnapshot(
    val currentUserId: String,
    val userProfile: UserProfile?,
    val teams: List<Team>,
    val activeTeam: Team?,
    val members: List<TeamMember>,
    val tasks: List<TeamTask>,
    val problems: List<MasterProblem>,
    val syncLogs: List<SyncLog>,
    val activityLogs: List<ActivityLog>,
    val metrics: DashboardMetrics,
    val sanggahanRecap: SanggahanRecapSummary,
    val currentUserMember: TeamMember?,
    val isManager: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TeamMonitoringViewModel(
    private val repository: TeamMonitoringRepository,
    val currentUserId: String,
    val currentUserDisplayName: String,
    firebaseUser: FirebaseUser?,
    private val syncPrefs: SharedPreferences? = null,
) : ViewModel() {

    private val _selectedTeamId = MutableStateFlow<String?>(null)
    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _excelStaging = MutableStateFlow<ExcelImportStagingState?>(null)
    val excelStaging: StateFlow<ExcelImportStagingState?> = _excelStaging.asStateFlow()

    private val _lastPushSummary = MutableStateFlow<PushDispatchSummary?>(null)
    val lastPushSummary: StateFlow<PushDispatchSummary?> = _lastPushSummary.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        if (firebaseUser != null) {
            viewModelScope.launch {
                repository.ensureUserProfile(firebaseUser)
            }
        }
    }

    private val profileFlow = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val root = unwrapFirestoreException(error) ?: throw error
            Log.w(TAG, "Error observing profile", root)
            emit(null)
        }

    private val teamsFlow: StateFlow<UiState<List<Team>>> = repository.observeTeams(currentUserId)
        .map<List<Team>, UiState<List<Team>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreException(error) ?: throw error
            Log.w(TAG, "Error observing teams", root)
            emit(UiState.Error(root.message ?: "Gagal memuat daftar tim."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    private val activeTeamFlow = combine(
        profileFlow,
        teamsFlow,
        _selectedTeamId,
    ) { profile, teamsState, manualTeamId ->
        when (teamsState) {
            is UiState.Loading -> null
            is UiState.Error -> null
            is UiState.Success -> {
                val list = teamsState.data
                val chosenId = manualTeamId ?: profile?.activeTeamId
                list.firstOrNull { it.id == chosenId } ?: list.firstOrNull()
            }
        }
    }

    val workspaceState: StateFlow<UiState<TeamWorkspaceSnapshot>> = combine(
        profileFlow,
        teamsFlow,
        activeTeamFlow,
    ) { profile, teamsState, activeTeam ->
        Triple(profile, teamsState, activeTeam)
    }.flatMapLatest { (profile, teamsState, activeTeam) ->
        when (teamsState) {
            is UiState.Loading -> flowOf(UiState.Loading)
            is UiState.Error -> flowOf(UiState.Error(teamsState.message))
            is UiState.Success -> {
                val teams = teamsState.data
                if (activeTeam == null) {
                    flowOf(
                        UiState.Success(
                            TeamWorkspaceSnapshot(
                                currentUserId = currentUserId,
                                userProfile = profile,
                                teams = teams,
                                activeTeam = null,
                                members = emptyList(),
                                tasks = emptyList(),
                                problems = emptyList(),
                                syncLogs = emptyList(),
                                activityLogs = emptyList(),
                                metrics = DashboardMetrics(),
                                sanggahanRecap = SanggahanRecapSummary(),
                                currentUserMember = null,
                                isManager = false,
                            )
                        )
                    )
                } else {
                    combine(
                        repository.observeTeamMembers(activeTeam.id, currentUserId),
                        repository.observeTeamTasks(activeTeam.id, currentUserId),
                        repository.observeMasterProblems(activeTeam.id, currentUserId),
                        repository.observeSyncLogs(activeTeam.id, currentUserId),
                        repository.observeActivityLogs(activeTeam.id, currentUserId),
                    ) { members, tasks, problems, syncLogs, logs ->
                        if (activeTeam.managerUid == currentUserId) {
                            val needsSync = members.any { !it.memberUids.containsAll(activeTeam.memberUids) } ||
                                tasks.any { !it.memberUids.containsAll(activeTeam.memberUids) } ||
                                problems.any { !it.memberUids.containsAll(activeTeam.memberUids) }
                            if (needsSync) {
                                viewModelScope.launch {
                                    repository.syncTeamMemberUids(activeTeam, members, tasks, problems)
                                }
                            }
                        }
                        val metrics = computeMetrics(activeTeam, members, tasks)
                        val recap = MasterRecapFormatter.computeSanggahanRecap(problems)
                        val selfMember = members.firstOrNull {
                            it.linkedUid == currentUserId || it.id == currentUserId
                        }
                        TeamWorkspaceSnapshot(
                            currentUserId = currentUserId,
                            userProfile = profile,
                            teams = teams,
                            activeTeam = activeTeam,
                            members = members,
                            tasks = tasks,
                            problems = problems,
                            syncLogs = syncLogs,
                            activityLogs = logs,
                            metrics = metrics,
                            sanggahanRecap = recap,
                            currentUserMember = selfMember,
                            isManager = activeTeam.managerUid == currentUserId,
                        )
                    }
                        .map<TeamWorkspaceSnapshot, UiState<TeamWorkspaceSnapshot>> { UiState.Success(it) }
                        .catch { error ->
                            val root = unwrapFirestoreException(error) ?: throw error
                            Log.w(TAG, "Error observing team workspace", root)
                            emit(UiState.Error(root.message ?: "Gagal memuat data tim secara real-time."))
                        }
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    private fun computeMetrics(
        team: Team,
        members: List<TeamMember>,
        tasks: List<TeamTask>,
    ): DashboardMetrics {
        if (members.isEmpty() && tasks.isEmpty()) {
            return DashboardMetrics(targetProductivity = team.targetProductivity.toInt())
        }
        val avgProd = if (members.isNotEmpty()) {
            members.map { it.productivityScore }.average().toInt()
        } else 0
        val avgSla = if (members.isNotEmpty()) {
            members.map { it.slaOnTimeRate }.average().toInt()
        } else 0
        val focusCount = members.count { it.parsedStatus == WorkStatus.FOCUS }
        val onlineCount = members.count { it.parsedStatus == WorkStatus.ONLINE }
        val meetingCount = members.count { it.parsedStatus == WorkStatus.MEETING }
        val breakCount = members.count { it.parsedStatus == WorkStatus.BREAK }
        val offlineCount = members.count { it.parsedStatus == WorkStatus.OFFLINE }
        val activeNowCount = focusCount + onlineCount + meetingCount

        val completedFromMembers = members.sumOf { it.tasksCompletedToday.toInt() }
        val doneTasks = tasks.count { it.parsedStatus == TaskWorkflowStatus.DONE }
        val totalFocus = members.sumOf { it.focusMinutesToday.toInt() }

        val deptScores = members
            .groupBy { it.department.ifBlank { "Umum" } }
            .map { (dept, list) ->
                DepartmentProductivity(
                    department = dept,
                    averageScore = list.map { it.productivityScore }.average().toInt(),
                    memberCount = list.size,
                )
            }
            .sortedByDescending { it.averageScore }

        return DashboardMetrics(
            averageProductivity = avgProd,
            targetProductivity = team.targetProductivity.toInt(),
            activeNowCount = activeNowCount,
            focusCount = focusCount,
            onlineCount = onlineCount,
            meetingCount = meetingCount,
            breakCount = breakCount,
            offlineCount = offlineCount,
            completedTasksToday = maxOf(completedFromMembers, doneTasks),
            totalTasksCount = tasks.size,
            doneTasksCount = doneTasks,
            totalFocusMinutes = totalFocus,
            averageSlaRate = avgSla,
            departmentScores = deptScores,
        )
    }

    fun getMasterSyncConfig(teamId: String): MasterSyncEndpointConfig {
        val prefs = syncPrefs ?: return MasterSyncEndpointConfig()
        return MasterSyncEndpointConfig(
            endpointUrl = prefs.getString("sync_url_$teamId", "").orEmpty(),
            webhookPushUrl = prefs.getString("sync_push_$teamId", "").orEmpty(),
            bearerToken = prefs.getString("sync_token_$teamId", "").orEmpty(),
        )
    }

    fun saveMasterSyncConfig(teamId: String, config: MasterSyncEndpointConfig) {
        syncPrefs?.edit()
            ?.putString("sync_url_$teamId", config.endpointUrl.trim())
            ?.putString("sync_push_$teamId", config.webhookPushUrl.trim())
            ?.putString("sync_token_$teamId", config.bearerToken.trim())
            ?.apply()
    }

    fun syncFromMasterApi(
        team: Team,
        endpointUrl: String,
        webhookPushUrl: String,
        bearerToken: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        saveMasterSyncConfig(
            team.id,
            MasterSyncEndpointConfig(endpointUrl, webhookPushUrl, bearerToken),
        )
        viewModelScope.launch {
            _isMutating.value = true
            val fetchResult = MasterDataSyncClient.fetchFromMasterEndpoint(endpointUrl, bearerToken)
            fetchResult.fold(
                onSuccess = { parsed ->
                    if (parsed.drafts.isEmpty()) {
                        _isMutating.value = false
                        _snackbarEvents.tryEmit("Tidak ada tiket valid ditemukan dari endpoint master.")
                        onComplete(false)
                        return@fold
                    }
                    val hostLabel = endpointUrl.trim()
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .substringBefore("/")
                        .ifBlank { "API Master" }
                    val saveResult = repository.syncMasterProblems(
                        team = team,
                        drafts = parsed.drafts,
                        syncSource = ProblemSyncSource.API_SYNC,
                        sourceLabel = hostLabel,
                        preSkippedCount = parsed.skippedCount,
                    )
                    _isMutating.value = false
                    saveResult.fold(
                        onSuccess = { (imported, skipped) ->
                            _snackbarEvents.tryEmit("Sinkron API selesai: $imported masuk, $skipped dilewati.")
                            onComplete(true)
                        },
                        onFailure = { e ->
                            _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menyimpan hasil sinkronisasi.")
                            onComplete(false)
                        }
                    )
                },
                onFailure = { e ->
                    _isMutating.value = false
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menghubungi aplikasi master monitoring.")
                    onComplete(false)
                }
            )
        }
    }

    fun syncFromRawPayload(
        team: Team,
        rawPayload: String,
        syncSource: ProblemSyncSource,
        sourceLabel: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val parsed = try {
                MasterDataSyncClient.parseMasterPayload(rawPayload)
            } catch (e: Exception) {
                _isMutating.value = false
                _snackbarEvents.tryEmit("Format JSON/CSV tidak valid: ${e.localizedMessage ?: "periksa struktur"}")
                onComplete(false)
                return@launch
            }
            if (parsed.drafts.isEmpty()) {
                _isMutating.value = false
                _snackbarEvents.tryEmit("Tidak ada tiket valid dalam data master (${parsed.skippedCount} baris dilewati).")
                onComplete(false)
                return@launch
            }
            val result = repository.syncMasterProblems(
                team = team,
                drafts = parsed.drafts,
                syncSource = syncSource,
                sourceLabel = sourceLabel,
                preSkippedCount = parsed.skippedCount,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = { (imported, skipped) ->
                    _snackbarEvents.tryEmit("Berhasil sinkron $imported problem ($skipped dilewati).")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menyinkronkan data problem.")
                    onComplete(false)
                }
            )
        }
    }

    fun loadMasterFileFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        fileName: String,
        members: List<TeamMember>,
        onReady: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val parseResult = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        ExcelMasterParser.parseInputStream(stream, fileName)
                    } ?: throw IllegalStateException("Tidak dapat membuka berkas yang dipilih.")
                }
            }
            _isMutating.value = false
            parseResult.fold(
                onSuccess = { batch ->
                    if (batch.drafts.isEmpty()) {
                        _snackbarEvents.tryEmit(
                            "Tidak ada baris tiket valid pada ${batch.sourceFormatLabel} (${batch.skippedCount} baris dilewati)."
                        )
                        onReady(false)
                    } else {
                        _excelStaging.value = ExcelMasterParser.stageWithFlmMatching(
                            fileName = fileName,
                            batch = batch,
                            members = members,
                        )
                        onReady(true)
                    }
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(
                        error.localizedMessage ?: "Gagal membaca file Excel / CSV."
                    )
                    onReady(false)
                }
            )
        }
    }

    fun updateExcelStaging(updated: ExcelImportStagingState) {
        _excelStaging.value = updated
    }

    fun clearExcelStaging() {
        _excelStaging.value = null
    }

    fun clearLastPushSummary() {
        _lastPushSummary.value = null
    }

    fun processAndPushExcelStaging(
        team: Team,
        staging: ExcelImportStagingState,
        onlyDispatched: Boolean,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val filteredItems = staging.items.filter { item ->
                if (!item.includeInPush) return@filter false
                if (!onlyDispatched) return@filter true
                item.targetStatus == ProblemDispatchStatus.DISPATCHED ||
                    item.targetStatus == ProblemDispatchStatus.ON_SITE ||
                    item.matchedMember != null ||
                    item.flmDisplayName.isNotBlank()
            }
            if (filteredItems.isEmpty()) {
                _snackbarEvents.tryEmit("Tidak ada baris ter-dispatch yang dipilih untuk di-push ke tim FLM.")
                onComplete(false)
                return@launch
            }
            _isMutating.value = true
            val result = repository.syncAndPushDispatchedProblems(
                team = team,
                items = filteredItems,
                syncSource = ProblemSyncSource.FILE_IMPORT,
                sourceLabel = staging.fileName,
                preSkippedCount = staging.skippedCount,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = { summary ->
                    _excelStaging.value = null
                    _lastPushSummary.value = summary
                    val msg = buildString {
                        append("Berhasil olah ${summary.totalProcessed} tiket: ")
                        append("${summary.pushedDispatchedCount} di-push ke tim FLM")
                        if (summary.importedOpenCount > 0) {
                            append(", ${summary.importedOpenCount} antrean Open")
                        }
                    }
                    _snackbarEvents.tryEmit(msg)
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal melakukan push dispatch ke tim FLM.")
                    onComplete(false)
                }
            )
        }
    }

    fun createManualProblem(
        team: Team,
        ticketCode: String,
        terminalId: String,
        locationName: String,
        category: String,
        severity: ProblemSeverity,
        summary: String,
        slaTargetMinutes: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val draft = ImportedProblemDraft(
                ticketCode = ticketCode.trim().uppercase(),
                terminalId = terminalId.trim().uppercase(),
                locationName = locationName.trim(),
                category = category.trim(),
                severity = severity,
                problemSummary = summary.trim(),
                slaTargetMinutes = slaTargetMinutes.coerceIn(15, 2880).toLong(),
                openedAtMillis = System.currentTimeMillis(),
            )
            val result = repository.syncMasterProblems(
                team = team,
                drafts = listOf(draft),
                syncSource = ProblemSyncSource.MANUAL,
                sourceLabel = "Input Manajer",
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Tiket ${draft.ticketCode} siap di-dispatch ke FLM.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal mencatat tiket problem.")
                    onComplete(false)
                }
            )
        }
    }

    fun dispatchProblem(
        team: Team,
        problem: MasterProblem,
        flmEngineer: TeamMember,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.dispatchProblemToFlm(team, problem, flmEngineer)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("${problem.ticketCode} di-dispatch ke FLM ${flmEngineer.displayName}.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal dispatch problem.")
                    onComplete(false)
                }
            )
        }
    }

    fun markProblemOnSite(
        team: Team,
        problem: MasterProblem,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.markProblemOnSite(team, problem)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Status ${problem.ticketCode} diperbarui: FLM On-Site.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal memperbarui status On-Site.")
                    onComplete(false)
                }
            )
        }
    }

    fun closeProblem(
        team: Team,
        problem: MasterProblem,
        assigneeMember: TeamMember?,
        resolutionCode: ProblemResolutionCode,
        resolutionNotes: String,
        sanggahanEligible: Boolean,
        sanggahanReason: String,
        evidenceRef: String,
        elapsedMinutesOverride: Int? = null,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.closeProblem(
                team = team,
                problem = problem,
                assigneeMember = assigneeMember,
                resolutionCode = resolutionCode,
                resolutionNotes = resolutionNotes,
                sanggahanEligible = sanggahanEligible,
                sanggahanReason = sanggahanReason,
                evidenceRef = evidenceRef,
                elapsedMinutesOverride = elapsedMinutesOverride,
            )
            val syncConfig = getMasterSyncConfig(team.id)
            result.fold(
                onSuccess = { closedProblem ->
                    var pushNote = ""
                    if (syncConfig.webhookPushUrl.isNotBlank()) {
                        val pushRes = MasterDataSyncClient.pushClosureWebhook(
                            webhookUrl = syncConfig.webhookPushUrl,
                            bearerToken = syncConfig.bearerToken,
                            problem = closedProblem,
                        )
                        pushNote = if (pushRes.isSuccess) " • Terkirim ke Master" else " • Webhook Master gagal"
                    }
                    _isMutating.value = false
                    val sanggahanInfo = if (sanggahanEligible) " & masuk Rekap Sanggahan" else ""
                    _snackbarEvents.tryEmit("Problem ${problem.ticketCode} ditutup$sanggahanInfo$pushNote.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _isMutating.value = false
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menutup problem.")
                    onComplete(false)
                }
            )
        }
    }

    fun updateSanggahan(
        team: Team,
        problem: MasterProblem,
        newStatus: SanggahanStatus,
        newReason: String,
        newEvidenceRef: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateSanggahan(team, problem, newStatus, newReason, newEvidenceRef)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Sanggahan ${problem.ticketCode}: ${newStatus.labelId}.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal memperbarui sanggahan.")
                    onComplete(false)
                }
            )
        }
    }

    fun deleteProblem(teamId: String, problem: MasterProblem, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteProblem(teamId, problem.id)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Tiket ${problem.ticketCode} dihapus.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menghapus tiket.")
                    onComplete(false)
                }
            )
        }
    }

    fun selectTeam(teamId: String) {
        _selectedTeamId.value = teamId
        viewModelScope.launch {
            repository.setActiveTeam(teamId)
        }
    }

    fun createTeam(
        name: String,
        department: String,
        targetProductivity: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.createTeam(
                name = name,
                department = department,
                targetProductivity = targetProductivity,
                creatorDisplayName = currentUserDisplayName,
                includeSelfAsMember = true,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = { newTeamId ->
                    _selectedTeamId.value = newTeamId
                    _snackbarEvents.tryEmit("Tim \"$name\" siap dipantau secara real-time.")
                    onComplete(true)
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Gagal membuat tim.")
                    onComplete(false)
                }
            )
        }
    }

    fun joinTeamByCode(
        code: String,
        roleTitle: String,
        department: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.joinTeamByCode(
                rawCode = code,
                displayName = currentUserDisplayName,
                roleTitle = roleTitle,
                department = department,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = { teamId ->
                    _selectedTeamId.value = teamId
                    _snackbarEvents.tryEmit("Berhasil bergabung ke tim.")
                    onComplete(true)
                },
                onFailure = { error ->
                    _snackbarEvents.tryEmit(error.localizedMessage ?: "Gagal bergabung dengan kode tersebut.")
                    onComplete(false)
                }
            )
        }
    }

    fun updateTeamSettings(
        team: Team,
        name: String,
        department: String,
        targetProductivity: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateTeamSettings(team, name, department, targetProductivity)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Pengaturan tim diperbarui.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal memperbarui tim.")
                    onComplete(false)
                }
            )
        }
    }

    fun addTeamMember(
        team: Team,
        displayName: String,
        roleTitle: String,
        department: String,
        initialStatus: WorkStatus,
        currentTaskTitle: String,
        avatarColorIndex: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addTeamMember(
                team = team,
                displayName = displayName,
                roleTitle = roleTitle,
                department = department,
                initialStatus = initialStatus,
                currentTaskTitle = currentTaskTitle,
                avatarColorIndex = avatarColorIndex,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("$displayName ditambahkan ke tim.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menambahkan anggota.")
                    onComplete(false)
                }
            )
        }
    }

    fun updateMemberStatusAndFocus(
        team: Team,
        member: TeamMember,
        newStatus: WorkStatus,
        newTaskTitle: String,
        focusMinutesToAdd: Int = 0,
        newProductivityScore: Int? = null,
        newSlaRate: Int? = null,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateMemberStatusAndFocus(
                team = team,
                member = member,
                newStatus = newStatus,
                newCurrentTaskTitle = newTaskTitle,
                focusMinutesToAdd = focusMinutesToAdd,
                newProductivityScore = newProductivityScore,
                newSlaRate = newSlaRate,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    val msg = if (focusMinutesToAdd > 0) {
                        "Sesi fokus +${focusMinutesToAdd}m tercatat untuk ${member.displayName}."
                    } else {
                        "Status ${member.displayName} diperbarui ke ${newStatus.labelId}."
                    }
                    _snackbarEvents.tryEmit(msg)
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal memperbarui status anggota.")
                    onComplete(false)
                }
            )
        }
    }

    fun deleteTeamMember(teamId: String, member: TeamMember, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteTeamMember(teamId, member.id)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("${member.displayName} dihapus dari tim.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menghapus anggota.")
                    onComplete(false)
                }
            )
        }
    }

    fun createTask(
        team: Team,
        assignee: TeamMember,
        title: String,
        description: String,
        priority: TaskPriority,
        estimatedMinutes: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.createTask(
                team = team,
                assignee = assignee,
                title = title,
                description = description,
                priority = priority,
                estimatedMinutes = estimatedMinutes,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Tugas \"$title\" ditugaskan ke ${assignee.displayName}.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal membuat tugas.")
                    onComplete(false)
                }
            )
        }
    }

    fun updateTaskProgress(
        team: Team,
        task: TeamTask,
        newStatus: TaskWorkflowStatus,
        newProgressPercent: Int,
        assignee: TeamMember?,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateTaskProgress(
                team = team,
                task = task,
                newStatus = newStatus,
                newProgressPercent = newProgressPercent,
                assignee = assignee,
            )
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    val msg = if (newStatus == TaskWorkflowStatus.DONE) {
                        "Tugas \"${task.title}\" selesai! Produktivitas tim meningkat."
                    } else {
                        "Progres \"${task.title}\" diperbarui ke $newProgressPercent%."
                    }
                    _snackbarEvents.tryEmit(msg)
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal memperbarui progres tugas.")
                    onComplete(false)
                }
            )
        }
    }

    fun deleteTask(teamId: String, task: TeamTask, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.deleteTask(teamId, task.id)
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("Tugas \"${task.title}\" dihapus.")
                    onComplete(true)
                },
                onFailure = { e ->
                    _snackbarEvents.tryEmit(e.localizedMessage ?: "Gagal menghapus tugas.")
                    onComplete(false)
                }
            )
        }
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private companion object {
        const val TAG = "TeamMonitoringVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
