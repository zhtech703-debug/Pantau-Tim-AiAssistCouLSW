package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ActivityActionType
import com.example.data.model.ActivityLog
import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemResolutionCode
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
import com.example.data.model.WorkspaceRole
import com.example.data.sync.ImportedProblemDraft
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class TeamMonitoringRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun <T> wrapStreamErrors(
        flow: Flow<T>,
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) return@flow
        val path = "users/$uid"
        emitAll(
            wrapStreamErrors(
                db.collection("users").document(uid)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else null
                    },
                uid,
                OperationType.GET,
                path,
            )
        )
    }

    fun observeTeams(uid: String): Flow<List<Team>> = flow {
        if (uid.isBlank()) return@flow
        val path = "teams"
        emitAll(
            wrapStreamErrors(
                db.collection("teams")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            Team::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    fun observeTeamMembers(teamId: String, uid: String): Flow<List<TeamMember>> = flow {
        if (teamId.isBlank() || uid.isBlank()) return@flow
        val path = "teams/$teamId/members"
        emitAll(
            wrapStreamErrors(
                db.collection("teams").document(teamId).collection("members")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            TeamMember::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.productivityScore }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    fun observeTeamTasks(teamId: String, uid: String): Flow<List<TeamTask>> = flow {
        if (teamId.isBlank() || uid.isBlank()) return@flow
        val path = "teams/$teamId/tasks"
        emitAll(
            wrapStreamErrors(
                db.collection("teams").document(teamId).collection("tasks")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            TeamTask::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    fun observeActivityLogs(teamId: String, uid: String): Flow<List<ActivityLog>> = flow {
        if (teamId.isBlank() || uid.isBlank()) return@flow
        val path = "teams/$teamId/activityLogs"
        emitAll(
            wrapStreamErrors(
                db.collection("teams").document(teamId).collection("activityLogs")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ActivityLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    fun observeMasterProblems(teamId: String, uid: String): Flow<List<MasterProblem>> = flow {
        if (teamId.isBlank() || uid.isBlank()) return@flow
        val path = "teams/$teamId/problems"
        emitAll(
            wrapStreamErrors(
                db.collection("teams").document(teamId).collection("problems")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            MasterProblem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    fun observeSyncLogs(teamId: String, uid: String): Flow<List<SyncLog>> = flow {
        if (teamId.isBlank() || uid.isBlank()) return@flow
        val path = "teams/$teamId/syncLogs"
        emitAll(
            wrapStreamErrors(
                db.collection("teams").document(teamId).collection("syncLogs")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SyncLog::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    },
                uid,
                OperationType.LIST,
                path,
            )
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "UID pengguna tidak cocok." }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            val cleanName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Manajer Tim")
                .take(60)
            val cleanEmail = user.email?.take(120)
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "role" to WorkspaceRole.MANAGER.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setActiveTeam(teamId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum masuk"))
        val path = "users/$uid"
        return try {
            require(teamId.length in 1..128) { "ID tim tidak valid" }
            db.collection("users").document(uid).update(
                mapOf(
                    "activeTeamId" to teamId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createTeam(
        name: String,
        department: String,
        targetProductivity: Int,
        creatorDisplayName: String,
        includeSelfAsMember: Boolean = true,
    ): Result<String> {
        val uid = auth.currentUser?.uid
        val path = "teams"
        return try {
            val managerUid = requireUserId()
            val cleanName = name.trim()
            val cleanDept = department.trim()
            require(cleanName.length in 2..60) { "Nama tim harus 2-60 karakter." }
            require(cleanDept.length in 2..40) { "Departemen harus 2-40 karakter." }
            val clampedTarget = targetProductivity.coerceIn(50, 100).toLong()

            val teamRef = db.collection("teams").document()
            val joinCode = generateJoinCode()
            val inviteRef = db.collection("teamInvites").document(joinCode)
            val userRef = db.collection("users").document(managerUid)
            val currentUser = auth.currentUser
            if (!userRef.get().await().exists() && currentUser != null) {
                ensureUserProfile(currentUser)
            }

            val batch = db.batch()
            batch.set(
                teamRef,
                mapOf(
                    "managerUid" to managerUid,
                    "name" to cleanName,
                    "department" to cleanDept,
                    "joinCode" to joinCode,
                    "targetProductivity" to clampedTarget,
                    "memberUids" to listOf(managerUid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "teamId" to teamRef.id,
                    "teamName" to cleanName,
                    "managerUid" to managerUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "activeTeamId" to teamRef.id,
                    "role" to WorkspaceRole.MANAGER.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()

            if (includeSelfAsMember) {
                val safeCreator = creatorDisplayName.trim().ifBlank { "Manajer Tim" }.take(60)
                val memberRef = teamRef.collection("members").document(managerUid)
                val logRef = teamRef.collection("activityLogs").document()
                val postBatch = db.batch()
                postBatch.set(
                    memberRef,
                    mapOf(
                        "teamId" to teamRef.id,
                        "managerUid" to managerUid,
                        "linkedUid" to managerUid,
                        "displayName" to safeCreator,
                        "roleTitle" to "Manajer Tim",
                        "department" to cleanDept,
                        "workStatus" to WorkStatus.ONLINE.name,
                        "currentTaskTitle" to "Memantau produktivitas tim",
                        "productivityScore" to 90L,
                        "tasksCompletedToday" to 1L,
                        "tasksAssignedCount" to 1L,
                        "focusMinutesToday" to 45L,
                        "slaOnTimeRate" to 96L,
                        "avatarColorIndex" to 0L,
                        "memberUids" to listOf(managerUid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                postBatch.set(
                    logRef,
                    mapOf(
                        "teamId" to teamRef.id,
                        "managerUid" to managerUid,
                        "actorUid" to managerUid,
                        "memberId" to managerUid,
                        "memberName" to safeCreator,
                        "actionType" to ActivityActionType.MEMBER_JOINED.name,
                        "summary" to "Membentuk tim $cleanName ($cleanDept)",
                        "impactPoints" to 10L,
                        "memberUids" to listOf(managerUid),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                postBatch.commit().await()
            }

            Result.success(teamRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$path/${uid ?: ""}")
            Result.failure(e)
        }
    }

    suspend fun joinTeamByCode(
        rawCode: String,
        displayName: String,
        roleTitle: String,
        department: String,
    ): Result<String> {
        val cleanCode = rawCode.trim().uppercase()
        var path = "teamInvites/$cleanCode"
        return try {
            val uid = requireUserId()
            require(cleanCode.matches(Regex("^[A-Z0-9]{6,12}$"))) {
                "Kode undangan harus 6-12 karakter huruf kapital atau angka."
            }
            val cleanDisplay = displayName.trim().ifBlank { "Anggota Tim" }.take(60)
            val cleanRole = roleTitle.trim().ifBlank { "Spesialis" }.take(60)
            val cleanDept = department.trim().ifBlank { "Operasional" }.take(40)
            require(cleanDisplay.length >= 2) { "Nama anggota minimal 2 karakter." }
            require(cleanRole.length >= 2) { "Jabatan minimal 2 karakter." }
            require(cleanDept.length >= 2) { "Departemen minimal 2 karakter." }

            val inviteSnap = db.collection("teamInvites").document(cleanCode).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Kode undangan $cleanCode tidak ditemukan."))
            }
            val teamId = inviteSnap.getString("teamId")
                ?: return Result.failure(IllegalStateException("Data undangan tidak lengkap."))

            path = "teams/$teamId"
            val teamRef = db.collection("teams").document(teamId)
            // Append uid via FieldValue.arrayUnion so security rules verify membership increment before get()
            teamRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val teamSnap = teamRef.get().await()
            val team = teamSnap.toObject(Team::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Tim tidak dapat dimuat."))
            val updatedMemberUids = (team.memberUids + uid).distinct().take(50)

            val memberRef = teamRef.collection("members").document(uid)
            val existingMember = memberRef.get().await()
            val batch = db.batch()
            if (!existingMember.exists()) {
                batch.set(
                    memberRef,
                    mapOf(
                        "teamId" to teamId,
                        "managerUid" to team.managerUid,
                        "linkedUid" to uid,
                        "displayName" to cleanDisplay,
                        "roleTitle" to cleanRole,
                        "department" to cleanDept,
                        "workStatus" to WorkStatus.ONLINE.name,
                        "currentTaskTitle" to "Siap menerima tugas",
                        "productivityScore" to 82L,
                        "tasksCompletedToday" to 0L,
                        "tasksAssignedCount" to 0L,
                        "focusMinutesToday" to 0L,
                        "slaOnTimeRate" to 92L,
                        "avatarColorIndex" to (kotlin.math.abs(uid.hashCode()) % 8).toLong(),
                        "memberUids" to updatedMemberUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }
            val logRef = teamRef.collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to teamId,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to uid,
                    "memberName" to cleanDisplay,
                    "actionType" to ActivityActionType.MEMBER_JOINED.name,
                    "summary" to "$cleanDisplay bergabung ke ${team.name}",
                    "impactPoints" to 5L,
                    "memberUids" to updatedMemberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "activeTeamId" to teamId,
                    "role" to WorkspaceRole.MEMBER.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(teamId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTeamSettings(
        team: Team,
        newName: String,
        newDepartment: String,
        newTargetProductivity: Int,
    ): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer tim yang dapat mengubah pengaturan tim." }
            val cleanName = newName.trim()
            val cleanDept = newDepartment.trim()
            require(cleanName.length in 2..60) { "Nama tim harus 2-60 karakter." }
            require(cleanDept.length in 2..40) { "Departemen harus 2-40 karakter." }
            db.collection("teams").document(team.id).update(
                mapOf(
                    "name" to cleanName,
                    "department" to cleanDept,
                    "targetProductivity" to newTargetProductivity.coerceIn(50, 100).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTeamMember(
        team: Team,
        displayName: String,
        roleTitle: String,
        department: String,
        initialStatus: WorkStatus,
        currentTaskTitle: String,
        avatarColorIndex: Int,
    ): Result<Unit> {
        val path = "teams/${team.id}/members"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer tim yang dapat menambahkan anggota." }
            val cleanName = displayName.trim()
            val cleanRole = roleTitle.trim()
            val cleanDept = department.trim()
            val cleanTask = currentTaskTitle.trim().take(120)
            require(cleanName.length in 2..60) { "Nama anggota harus 2-60 karakter." }
            require(cleanRole.length in 2..60) { "Jabatan harus 2-60 karakter." }
            require(cleanDept.length in 2..40) { "Departemen harus 2-40 karakter." }

            val memberRef = db.collection("teams").document(team.id).collection("members").document()
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            val initialScore = when (initialStatus) {
                WorkStatus.FOCUS -> 88L
                WorkStatus.ONLINE -> 84L
                WorkStatus.MEETING -> 78L
                WorkStatus.BREAK -> 72L
                WorkStatus.OFFLINE -> 65L
            }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }

            val batch = db.batch()
            batch.set(
                memberRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "displayName" to cleanName,
                    "roleTitle" to cleanRole,
                    "department" to cleanDept,
                    "workStatus" to initialStatus.name,
                    "currentTaskTitle" to cleanTask,
                    "productivityScore" to initialScore,
                    "tasksCompletedToday" to 0L,
                    "tasksAssignedCount" to 0L,
                    "focusMinutesToday" to if (initialStatus == WorkStatus.FOCUS) 30L else 0L,
                    "slaOnTimeRate" to 92L,
                    "avatarColorIndex" to avatarColorIndex.coerceIn(0, 7).toLong(),
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to memberRef.id,
                    "memberName" to cleanName,
                    "actionType" to ActivityActionType.MEMBER_JOINED.name,
                    "summary" to "$cleanName ditambahkan sebagai $cleanRole",
                    "impactPoints" to 5L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberStatusAndFocus(
        team: Team,
        member: TeamMember,
        newStatus: WorkStatus,
        newCurrentTaskTitle: String,
        focusMinutesToAdd: Int = 0,
        newProductivityScore: Int? = null,
        newSlaRate: Int? = null,
    ): Result<Unit> {
        val path = "teams/${team.id}/members/${member.id}"
        return try {
            val uid = requireUserId()
            val isManager = uid == team.managerUid
            val isLinkedSelf = member.linkedUid == uid
            check(isManager || isLinkedSelf) { "Tidak memiliki izin mengubah status anggota ini." }

            val cleanTask = newCurrentTaskTitle.trim().take(120)
            val updatedFocus = (member.focusMinutesToday + focusMinutesToAdd).coerceIn(0L, 1440L)
            val autoScoreDelta = when {
                focusMinutesToAdd > 0 -> 4L
                newStatus == WorkStatus.FOCUS && member.parsedStatus != WorkStatus.FOCUS -> 2L
                else -> 0L
            }
            val updatedScore = (newProductivityScore?.toLong() ?: (member.productivityScore + autoScoreDelta))
                .coerceIn(0L, 100L)

            val memberUpdates = mutableMapOf<String, Any>(
                "workStatus" to newStatus.name,
                "currentTaskTitle" to cleanTask,
                "focusMinutesToday" to updatedFocus,
                "productivityScore" to updatedScore,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (isManager && newSlaRate != null) {
                memberUpdates["slaOnTimeRate"] = newSlaRate.coerceIn(0, 100).toLong()
            }

            val logAction = if (focusMinutesToAdd > 0) ActivityActionType.CHECK_IN else ActivityActionType.STATUS_CHANGE
            val logSummary = if (focusMinutesToAdd > 0) {
                "Sesi fokus +${focusMinutesToAdd}m (${newStatus.labelId})"
            } else {
                "Status diperbarui ke ${newStatus.labelId}"
            }.take(200)
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }

            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("members").document(member.id),
                memberUpdates
            )
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to member.id,
                    "memberName" to member.displayName.take(60),
                    "actionType" to logAction.name,
                    "summary" to logSummary,
                    "impactPoints" to if (focusMinutesToAdd > 0) 8L else 3L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(teamId: String, memberId: String): Result<Unit> {
        val path = "teams/$teamId/members/$memberId"
        return try {
            requireUserId()
            require(memberId.isNotBlank()) { "ID anggota kosong" }
            db.collection("teams").document(teamId).collection("members").document(memberId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createTask(
        team: Team,
        assignee: TeamMember,
        title: String,
        description: String,
        priority: TaskPriority,
        estimatedMinutes: Int,
    ): Result<Unit> {
        val path = "teams/${team.id}/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanDesc = description.trim().take(400)
            require(cleanTitle.length in 2..120) { "Judul tugas harus 2-120 karakter." }
            val clampedMinutes = estimatedMinutes.coerceIn(5, 960).toLong()
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }

            val taskRef = db.collection("teams").document(team.id).collection("tasks").document()
            val memberRef = db.collection("teams").document(team.id).collection("members").document(assignee.id)
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()

            val batch = db.batch()
            batch.set(
                taskRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "assigneeMemberId" to assignee.id,
                    "assigneeName" to assignee.displayName.take(60),
                    "title" to cleanTitle,
                    "description" to cleanDesc,
                    "priority" to priority.name,
                    "status" to TaskWorkflowStatus.TODO.name,
                    "progressPercent" to 0L,
                    "estimatedMinutes" to clampedMinutes,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            if (uid == team.managerUid || assignee.linkedUid == uid) {
                val memberUpdates = mutableMapOf<String, Any>(
                    "currentTaskTitle" to cleanTitle,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (uid == team.managerUid) {
                    memberUpdates["tasksAssignedCount"] = (assignee.tasksAssignedCount + 1L).coerceAtMost(200L)
                }
                batch.update(memberRef, memberUpdates)
            }
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to assignee.id,
                    "memberName" to assignee.displayName.take(60),
                    "actionType" to ActivityActionType.TASK_CREATED.name,
                    "summary" to "Ditugaskan: $cleanTitle".take(200),
                    "impactPoints" to 2L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskProgress(
        team: Team,
        task: TeamTask,
        newStatus: TaskWorkflowStatus,
        newProgressPercent: Int,
        assignee: TeamMember?,
    ): Result<Unit> {
        val path = "teams/${team.id}/tasks/${task.id}"
        return try {
            val uid = requireUserId()
            val clampedProgress = when (newStatus) {
                TaskWorkflowStatus.DONE -> 100L
                TaskWorkflowStatus.TODO -> newProgressPercent.coerceIn(0, 20).toLong()
                else -> newProgressPercent.coerceIn(10, 99).toLong()
            }
            val wasDone = task.parsedStatus == TaskWorkflowStatus.DONE
            val nowDone = newStatus == TaskWorkflowStatus.DONE
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }

            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("tasks").document(task.id),
                mapOf(
                    "status" to newStatus.name,
                    "progressPercent" to clampedProgress,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            if (assignee != null && (uid == team.managerUid || assignee.linkedUid == uid)) {
                val memberRef = db.collection("teams").document(team.id).collection("members").document(assignee.id)
                val memberUpdates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!wasDone && nowDone) {
                    memberUpdates["tasksCompletedToday"] = (assignee.tasksCompletedToday + 1L).coerceAtMost(200L)
                    memberUpdates["productivityScore"] = (assignee.productivityScore + 6L).coerceAtMost(100L)
                    if (uid == team.managerUid) {
                        memberUpdates["slaOnTimeRate"] = (assignee.slaOnTimeRate + 1L).coerceAtMost(100L)
                    }
                } else if (newStatus == TaskWorkflowStatus.IN_PROGRESS) {
                    memberUpdates["currentTaskTitle"] = task.title.take(120)
                }
                batch.update(memberRef, memberUpdates)
            }

            val logAction = if (nowDone) ActivityActionType.TASK_COMPLETED else ActivityActionType.TASK_PROGRESS
            val logSummary = if (nowDone) {
                "Menyelesaikan: ${task.title}"
            } else {
                "Progres ${task.title}: $clampedProgress% (${newStatus.labelId})"
            }.take(200)

            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to task.assigneeMemberId,
                    "memberName" to task.assigneeName.take(60),
                    "actionType" to logAction.name,
                    "summary" to logSummary,
                    "impactPoints" to if (nowDone) 15L else 5L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(teamId: String, taskId: String): Result<Unit> {
        val path = "teams/$teamId/tasks/$taskId"
        return try {
            requireUserId()
            db.collection("teams").document(teamId).collection("tasks").document(taskId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncAndPushDispatchedProblems(
        team: Team,
        items: List<com.example.data.sync.DispatchedSyncItem>,
        syncSource: ProblemSyncSource,
        sourceLabel: String,
        preSkippedCount: Int = 0,
    ): Result<com.example.data.sync.PushDispatchSummary> {
        val path = "teams/${team.id}/problems"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer yang dapat mengolah dan push dispatch FLM." }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }
            val problemsCol = db.collection("teams").document(team.id).collection("problems")
            val nowMillis = System.currentTimeMillis()

            var pushedDispatched = 0
            var importedOpen = 0
            var updatedExisting = 0
            var skipped = preSkippedCount

            val uniqueItems = items
                .filter { it.includeInPush }
                .distinctBy { it.draft.ticketCode.uppercase() }
                .take(150)

            val batch = db.batch()
            val pushedTickets = mutableListOf<MasterProblem>()
            val memberDispatchAccum = linkedMapOf<String, Pair<TeamMember, MutableList<Pair<String, String>>>>()

            for (item in uniqueItems) {
                val draft = item.draft
                val matchedMember = item.matchedMember
                val flmName = (matchedMember?.displayName ?: item.flmDisplayName).trim().take(60)
                val flmId = matchedMember?.id.orEmpty().take(128)
                val flmUid = matchedMember?.linkedUid.orEmpty().take(128)

                val effectiveStatus = when {
                    item.targetStatus == ProblemDispatchStatus.ON_SITE -> ProblemDispatchStatus.ON_SITE
                    item.targetStatus == ProblemDispatchStatus.DISPATCHED -> ProblemDispatchStatus.DISPATCHED
                    flmName.isNotBlank() -> ProblemDispatchStatus.DISPATCHED
                    else -> ProblemDispatchStatus.OPEN
                }
                val isDispatchedState = effectiveStatus == ProblemDispatchStatus.DISPATCHED ||
                    effectiveStatus == ProblemDispatchStatus.ON_SITE
                val safeLocation = draft.locationName.trim().let { if (it.length >= 2) it else "Lokasi Master" }.take(120)
                val safeCategory = draft.category.trim().let { if (it.length >= 2) it else "Operasional" }.take(50)
                val safeSummary = draft.problemSummary.trim().let {
                    if (it.length >= 2) it else "Gangguan $safeCategory pada ${draft.terminalId}"
                }.take(300)
                val safeSla = draft.slaTargetMinutes.coerceIn(15L, 2880L)
                val safeNotes = draft.excelNotes.trim().take(400)

                val docId = "prob_" + draft.ticketCode.uppercase()
                    .replace(Regex("[^A-Z0-9_-]"), "_")
                    .take(100)
                val docRef = problemsCol.document(docId)
                val existingSnap = docRef.get().await()

                if (existingSnap.exists()) {
                    val existingStatus = existingSnap.getString("dispatchStatus") ?: ProblemDispatchStatus.OPEN.name
                    if (existingStatus == ProblemDispatchStatus.CLOSED.name) {
                        skipped++
                        continue
                    }
                    val existingFlmId = existingSnap.getString("assignedFlmId").orEmpty()
                    val existingDispatchedAt = existingSnap.getLong("dispatchedAtMillis") ?: 0L
                    val effectiveDispatchedAt = when {
                        existingDispatchedAt > 0L -> existingDispatchedAt
                        isDispatchedState -> nowMillis
                        else -> 0L
                    }
                    val updateMap = mutableMapOf<String, Any>(
                        "terminalId" to draft.terminalId.take(60),
                        "locationName" to safeLocation,
                        "category" to safeCategory,
                        "severity" to draft.severity.name,
                        "problemSummary" to safeSummary,
                        "slaTargetMinutes" to safeSla,
                        "dispatchStatus" to effectiveStatus.name,
                        "assignedFlmId" to flmId,
                        "assignedFlmName" to flmName,
                        "assignedFlmUid" to flmUid,
                        "dispatchedAtMillis" to effectiveDispatchedAt,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (safeNotes.isNotBlank()) {
                        updateMap["resolutionNotes"] = safeNotes
                    }
                    batch.update(docRef, updateMap)
                    updatedExisting++
                    if (isDispatchedState) {
                        pushedDispatched++
                        if (matchedMember != null && existingFlmId != matchedMember.id) {
                            val acc = memberDispatchAccum.getOrPut(matchedMember.id) {
                                matchedMember to mutableListOf()
                            }
                            acc.second.add(draft.ticketCode to draft.terminalId)
                        }
                    } else {
                        importedOpen++
                    }
                } else {
                    val dispatchedAt = if (isDispatchedState) nowMillis else 0L
                    batch.set(
                        docRef,
                        mapOf(
                            "teamId" to team.id,
                            "managerUid" to team.managerUid,
                            "ticketCode" to draft.ticketCode.take(60),
                            "terminalId" to draft.terminalId.take(60),
                            "locationName" to safeLocation,
                            "category" to safeCategory,
                            "severity" to draft.severity.name,
                            "problemSummary" to safeSummary,
                            "syncSource" to syncSource.name,
                            "dispatchStatus" to effectiveStatus.name,
                            "assignedFlmId" to flmId,
                            "assignedFlmName" to flmName,
                            "assignedFlmUid" to flmUid,
                            "slaTargetMinutes" to safeSla,
                            "elapsedMinutes" to 0L,
                            "openedAtMillis" to draft.openedAtMillis.coerceAtLeast(0L),
                            "dispatchedAtMillis" to dispatchedAt,
                            "closedAtMillis" to 0L,
                            "resolutionCode" to ProblemResolutionCode.NONE.name,
                            "resolutionNotes" to safeNotes,
                            "sanggahanEligible" to false,
                            "sanggahanStatus" to SanggahanStatus.NONE.name,
                            "sanggahanReason" to "",
                            "evidenceRef" to "",
                            "memberUids" to memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    if (isDispatchedState) {
                        pushedDispatched++
                        if (matchedMember != null) {
                            val acc = memberDispatchAccum.getOrPut(matchedMember.id) {
                                matchedMember to mutableListOf()
                            }
                            acc.second.add(draft.ticketCode to draft.terminalId)
                        }
                    } else {
                        importedOpen++
                    }
                }

                if (isDispatchedState) {
                    pushedTickets.add(
                        MasterProblem(
                            id = docId,
                            teamId = team.id,
                            managerUid = team.managerUid,
                            ticketCode = draft.ticketCode.take(60),
                            terminalId = draft.terminalId.take(60),
                            locationName = safeLocation,
                            category = safeCategory,
                            severity = draft.severity.name,
                            problemSummary = safeSummary,
                            syncSource = syncSource.name,
                            dispatchStatus = effectiveStatus.name,
                            assignedFlmId = flmId,
                            assignedFlmName = flmName,
                            assignedFlmUid = flmUid,
                            slaTargetMinutes = safeSla,
                            openedAtMillis = draft.openedAtMillis.coerceAtLeast(0L),
                            dispatchedAtMillis = nowMillis,
                            resolutionNotes = safeNotes,
                            memberUids = memberUids,
                        )
                    )
                }
            }

            memberDispatchAccum.values.forEach { (member, assignedTickets) ->
                val last = assignedTickets.last()
                val taskSummary = if (assignedTickets.size > 1) {
                    "FLM: ${assignedTickets.size} tiket push (${last.first})"
                } else {
                    "FLM: ${last.first} • ${last.second}"
                }.take(120)

                val memberRef = db.collection("teams").document(team.id).collection("members").document(member.id)
                batch.update(
                    memberRef,
                    mapOf(
                        "currentTaskTitle" to taskSummary,
                        "tasksAssignedCount" to (member.tasksAssignedCount + assignedTickets.size.toLong()).coerceAtMost(200L),
                        "workStatus" to if (member.parsedStatus == WorkStatus.OFFLINE) {
                            WorkStatus.ONLINE.name
                        } else member.workStatus,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }

            val totalProcessed = pushedDispatched + importedOpen
            val safeLabel = sourceLabel.ifBlank { syncSource.labelId }.take(120)
            val syncRef = db.collection("teams").document(team.id).collection("syncLogs").document()
            batch.set(
                syncRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "syncSource" to syncSource.name,
                    "sourceLabel" to safeLabel,
                    "importedCount" to totalProcessed.coerceIn(0, 500).toLong(),
                    "skippedCount" to skipped.coerceIn(0, 500).toLong(),
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            val logAction = if (pushedDispatched > 0) {
                ActivityActionType.PROBLEM_DISPATCHED
            } else {
                ActivityActionType.PROBLEM_SYNCED
            }
            val logSummary = if (pushedDispatched > 0) {
                "Push $pushedDispatched tiket dispatch ke ${memberDispatchAccum.size.coerceAtLeast(1)} tim FLM ($safeLabel)"
            } else {
                "Sinkron $totalProcessed tiket problem (${syncSource.labelId})"
            }.take(200)

            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to uid,
                    "memberName" to if (pushedDispatched > 0) "Push Dispatch Excel" else "Sinkronisasi Master",
                    "actionType" to logAction.name,
                    "summary" to logSummary,
                    "impactPoints" to if (totalProcessed > 0) 8L else 0L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(
                com.example.data.sync.PushDispatchSummary(
                    sourceLabel = safeLabel,
                    totalProcessed = totalProcessed,
                    pushedDispatchedCount = pushedDispatched,
                    importedOpenCount = importedOpen,
                    updatedExistingCount = updatedExisting,
                    skippedCount = skipped,
                    pushedTickets = pushedTickets,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncMasterProblems(
        team: Team,
        drafts: List<ImportedProblemDraft>,
        syncSource: ProblemSyncSource,
        sourceLabel: String,
        preSkippedCount: Int = 0,
    ): Result<Pair<Int, Int>> {
        val path = "teams/${team.id}/problems"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer yang dapat menyinkronkan data master." }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }
            val problemsCol = db.collection("teams").document(team.id).collection("problems")

            var imported = 0
            var skipped = preSkippedCount
            val batch = db.batch()
            val uniqueDrafts = drafts.distinctBy { it.ticketCode.uppercase() }.take(150)

            for (draft in uniqueDrafts) {
                val docId = "prob_" + draft.ticketCode.uppercase()
                    .replace(Regex("[^A-Z0-9_-]"), "_")
                    .take(100)
                val docRef = problemsCol.document(docId)
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    val existingStatus = existingSnap.getString("dispatchStatus") ?: ProblemDispatchStatus.OPEN.name
                    if (existingStatus == ProblemDispatchStatus.OPEN.name) {
                        batch.update(
                            docRef,
                            mapOf(
                                "terminalId" to draft.terminalId.take(60),
                                "locationName" to draft.locationName.take(120),
                                "category" to draft.category.take(50),
                                "severity" to draft.severity.name,
                                "problemSummary" to draft.problemSummary.take(300),
                                "slaTargetMinutes" to draft.slaTargetMinutes.coerceIn(15L, 2880L),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        imported++
                    } else {
                        skipped++
                    }
                } else {
                    batch.set(
                        docRef,
                        mapOf(
                            "teamId" to team.id,
                            "managerUid" to team.managerUid,
                            "ticketCode" to draft.ticketCode.take(60),
                            "terminalId" to draft.terminalId.take(60),
                            "locationName" to draft.locationName.take(120),
                            "category" to draft.category.take(50),
                            "severity" to draft.severity.name,
                            "problemSummary" to draft.problemSummary.take(300),
                            "syncSource" to syncSource.name,
                            "dispatchStatus" to ProblemDispatchStatus.OPEN.name,
                            "assignedFlmId" to "",
                            "assignedFlmName" to "",
                            "assignedFlmUid" to "",
                            "slaTargetMinutes" to draft.slaTargetMinutes.coerceIn(15L, 2880L),
                            "elapsedMinutes" to 0L,
                            "openedAtMillis" to draft.openedAtMillis.coerceAtLeast(0L),
                            "dispatchedAtMillis" to 0L,
                            "closedAtMillis" to 0L,
                            "resolutionCode" to ProblemResolutionCode.NONE.name,
                            "resolutionNotes" to "",
                            "sanggahanEligible" to false,
                            "sanggahanStatus" to SanggahanStatus.NONE.name,
                            "sanggahanReason" to "",
                            "evidenceRef" to "",
                            "memberUids" to memberUids,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    imported++
                }
            }

            val syncRef = db.collection("teams").document(team.id).collection("syncLogs").document()
            batch.set(
                syncRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "syncSource" to syncSource.name,
                    "sourceLabel" to sourceLabel.ifBlank { syncSource.labelId }.take(120),
                    "importedCount" to imported.coerceIn(0, 500).toLong(),
                    "skippedCount" to skipped.coerceIn(0, 500).toLong(),
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to uid,
                    "memberName" to "Sinkronisasi Master",
                    "actionType" to ActivityActionType.PROBLEM_SYNCED.name,
                    "summary" to "Sinkron $imported tiket problem (${syncSource.labelId})".take(200),
                    "impactPoints" to if (imported > 0) 5L else 0L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            batch.commit().await()
            Result.success(imported to skipped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun dispatchProblemToFlm(
        team: Team,
        problem: MasterProblem,
        flmEngineer: TeamMember,
    ): Result<Unit> {
        val path = "teams/${team.id}/problems/${problem.id}"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer yang dapat melakukan dispatch FLM." }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }
            val nowMillis = System.currentTimeMillis()

            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("problems").document(problem.id),
                mapOf(
                    "dispatchStatus" to ProblemDispatchStatus.DISPATCHED.name,
                    "assignedFlmId" to flmEngineer.id,
                    "assignedFlmName" to flmEngineer.displayName.take(60),
                    "assignedFlmUid" to flmEngineer.linkedUid.take(128),
                    "dispatchedAtMillis" to nowMillis,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.update(
                db.collection("teams").document(team.id).collection("members").document(flmEngineer.id),
                mapOf(
                    "currentTaskTitle" to "FLM: ${problem.ticketCode} • ${problem.terminalId}".take(120),
                    "tasksAssignedCount" to (flmEngineer.tasksAssignedCount + 1L).coerceAtMost(200L),
                    "workStatus" to if (flmEngineer.parsedStatus == WorkStatus.OFFLINE) {
                        WorkStatus.ONLINE.name
                    } else flmEngineer.workStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to flmEngineer.id,
                    "memberName" to flmEngineer.displayName.take(60),
                    "actionType" to ActivityActionType.PROBLEM_DISPATCHED.name,
                    "summary" to "Dispatch ${problem.ticketCode} (${problem.terminalId}) ke FLM ${flmEngineer.displayName}".take(200),
                    "impactPoints" to 5L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markProblemOnSite(
        team: Team,
        problem: MasterProblem,
    ): Result<Unit> {
        val path = "teams/${team.id}/problems/${problem.id}"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid || problem.assignedFlmUid == uid) {
                "Tidak memiliki izin memperbarui status On-Site."
            }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }
            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("problems").document(problem.id),
                mapOf(
                    "dispatchStatus" to ProblemDispatchStatus.ON_SITE.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to problem.assignedFlmId.ifBlank { uid },
                    "memberName" to problem.assignedFlmName.ifBlank { "Engineer FLM" }.take(60),
                    "actionType" to ActivityActionType.STATUS_CHANGE.name,
                    "summary" to "FLM tiba di lokasi ${problem.terminalId} (${problem.ticketCode})".take(200),
                    "impactPoints" to 4L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun closeProblem(
        team: Team,
        problem: MasterProblem,
        assigneeMember: TeamMember?,
        resolutionCode: ProblemResolutionCode,
        resolutionNotes: String,
        sanggahanEligible: Boolean,
        sanggahanReason: String,
        evidenceRef: String,
        elapsedMinutesOverride: Int? = null,
    ): Result<MasterProblem> {
        val path = "teams/${team.id}/problems/${problem.id}"
        return try {
            val uid = requireUserId()
            val isManager = uid == team.managerUid
            val isAssignedFlm = problem.assignedFlmUid == uid
            check(isManager || isAssignedFlm) { "Tidak memiliki izin menutup problem ini." }

            val nowMillis = System.currentTimeMillis()
            val computedElapsed = (elapsedMinutesOverride?.toLong()
                ?: problem.currentElapsedMinutes(nowMillis)).coerceIn(1L, 100_000L)
            val cleanNotes = resolutionNotes.trim().take(400)
            val cleanReason = if (sanggahanEligible) {
                sanggahanReason.trim().ifBlank { resolutionCode.defaultSanggahanNarrative }.take(400)
            } else ""
            val cleanEvidence = evidenceRef.trim().take(200)
            val sanggahanStatus = if (sanggahanEligible) SanggahanStatus.DRAFT.name else SanggahanStatus.NONE.name
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }

            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("problems").document(problem.id),
                mapOf(
                    "dispatchStatus" to ProblemDispatchStatus.CLOSED.name,
                    "elapsedMinutes" to computedElapsed,
                    "closedAtMillis" to nowMillis,
                    "resolutionCode" to resolutionCode.name,
                    "resolutionNotes" to cleanNotes,
                    "sanggahanEligible" to sanggahanEligible,
                    "sanggahanStatus" to sanggahanStatus,
                    "sanggahanReason" to cleanReason,
                    "evidenceRef" to cleanEvidence,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )

            if (assigneeMember != null && (isManager || assigneeMember.linkedUid == uid)) {
                val slaMetOrDisputed = computedElapsed <= problem.slaTargetMinutes || sanggahanEligible
                val memberUpdates = mutableMapOf<String, Any>(
                    "tasksCompletedToday" to (assigneeMember.tasksCompletedToday + 1L).coerceAtMost(200L),
                    "productivityScore" to (assigneeMember.productivityScore + 5L).coerceAtMost(100L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (isManager) {
                    val newSla = if (slaMetOrDisputed) {
                        (assigneeMember.slaOnTimeRate + 1L).coerceAtMost(100L)
                    } else {
                        (assigneeMember.slaOnTimeRate - 2L).coerceAtLeast(0L)
                    }
                    memberUpdates["slaOnTimeRate"] = newSla
                }
                batch.update(
                    db.collection("teams").document(team.id).collection("members").document(assigneeMember.id),
                    memberUpdates
                )
            }

            val logSummary = buildString {
                append("Tutup ${problem.ticketCode} (${resolutionCode.labelId}, ${computedElapsed}m)")
                if (sanggahanEligible) append(" • Layak Sanggahan")
            }.take(200)

            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to problem.assignedFlmId.ifBlank { uid },
                    "memberName" to problem.assignedFlmName.ifBlank { "Engineer FLM" }.take(60),
                    "actionType" to ActivityActionType.PROBLEM_CLOSED.name,
                    "summary" to logSummary,
                    "impactPoints" to if (sanggahanEligible) 12L else 15L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()

            val updatedProblem = problem.copy(
                dispatchStatus = ProblemDispatchStatus.CLOSED.name,
                elapsedMinutes = computedElapsed,
                closedAtMillis = nowMillis,
                resolutionCode = resolutionCode.name,
                resolutionNotes = cleanNotes,
                sanggahanEligible = sanggahanEligible,
                sanggahanStatus = sanggahanStatus,
                sanggahanReason = cleanReason,
                evidenceRef = cleanEvidence,
            )
            Result.success(updatedProblem)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSanggahan(
        team: Team,
        problem: MasterProblem,
        newStatus: SanggahanStatus,
        newReason: String,
        newEvidenceRef: String,
    ): Result<Unit> {
        val path = "teams/${team.id}/problems/${problem.id}"
        return try {
            val uid = requireUserId()
            check(uid == team.managerUid) { "Hanya manajer yang dapat memperbarui status sanggahan." }
            val memberUids = team.memberUids.ifEmpty { listOf(team.managerUid) }
            val cleanReason = newReason.trim().take(400)
            val cleanEvidence = newEvidenceRef.trim().take(200)

            val batch = db.batch()
            batch.update(
                db.collection("teams").document(team.id).collection("problems").document(problem.id),
                mapOf(
                    "sanggahanEligible" to (newStatus != SanggahanStatus.NONE),
                    "sanggahanStatus" to newStatus.name,
                    "sanggahanReason" to cleanReason,
                    "evidenceRef" to cleanEvidence,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val logRef = db.collection("teams").document(team.id).collection("activityLogs").document()
            batch.set(
                logRef,
                mapOf(
                    "teamId" to team.id,
                    "managerUid" to team.managerUid,
                    "actorUid" to uid,
                    "memberId" to problem.assignedFlmId.ifBlank { uid },
                    "memberName" to problem.assignedFlmName.ifBlank { "Manajer Tim" }.take(60),
                    "actionType" to ActivityActionType.SANGGAHAN_UPDATED.name,
                    "summary" to "Sanggahan ${problem.ticketCode}: ${newStatus.labelId}".take(200),
                    "impactPoints" to if (newStatus == SanggahanStatus.APPROVED) 10L else 3L,
                    "memberUids" to memberUids,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProblem(teamId: String, problemId: String): Result<Unit> {
        val path = "teams/$teamId/problems/$problemId"
        return try {
            requireUserId()
            db.collection("teams").document(teamId).collection("problems").document(problemId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncTeamMemberUids(
        team: Team,
        members: List<TeamMember>,
        tasks: List<TeamTask>,
        problems: List<MasterProblem> = emptyList(),
    ): Result<Unit> {
        val path = "teams/${team.id}"
        return try {
            val uid = requireUserId()
            if (uid != team.managerUid || team.memberUids.isEmpty()) return Result.success(Unit)
            val targetUids = team.memberUids.take(50)
            val staleMembers = members.filter { !it.memberUids.containsAll(targetUids) }
            val staleTasks = tasks.filter { !it.memberUids.containsAll(targetUids) }
            val staleProblems = problems.filter { !it.memberUids.containsAll(targetUids) }
            if (staleMembers.isEmpty() && staleTasks.isEmpty() && staleProblems.isEmpty()) {
                return Result.success(Unit)
            }

            val batch = db.batch()
            staleMembers.take(150).forEach { member ->
                batch.update(
                    db.collection("teams").document(team.id).collection("members").document(member.id),
                    mapOf("memberUids" to targetUids, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            staleTasks.take(150).forEach { task ->
                batch.update(
                    db.collection("teams").document(team.id).collection("tasks").document(task.id),
                    mapOf("memberUids" to targetUids, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            staleProblems.take(150).forEach { problem ->
                batch.update(
                    db.collection("teams").document(team.id).collection("problems").document(problem.id),
                    mapOf("memberUids" to targetUids, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun generateJoinCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            append("PT")
            repeat(4) {
                append(chars[Random.nextInt(chars.length)])
            }
        }
    }
}
