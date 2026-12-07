package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WorkspaceRole(val labelId: String) {
    MANAGER("Manajer"),
    MEMBER("Anggota");

    companion object {
        fun fromRaw(raw: String?): WorkspaceRole =
            entries.firstOrNull { it.name == raw } ?: MANAGER
    }
}

enum class WorkStatus(val labelId: String) {
    FOCUS("Fokus"),
    ONLINE("Aktif"),
    MEETING("Rapat"),
    BREAK("Istirahat"),
    OFFLINE("Offline");

    companion object {
        fun fromRaw(raw: String?): WorkStatus =
            entries.firstOrNull { it.name == raw } ?: OFFLINE
    }
}

enum class TaskPriority(val labelId: String) {
    HIGH("Tinggi"),
    MEDIUM("Sedang"),
    LOW("Rendah");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class TaskWorkflowStatus(val labelId: String) {
    TODO("Antrean"),
    IN_PROGRESS("Berjalan"),
    REVIEW("Tinjauan"),
    DONE("Selesai");

    companion object {
        fun fromRaw(raw: String?): TaskWorkflowStatus =
            entries.firstOrNull { it.name == raw } ?: TODO
    }
}

enum class ActivityActionType(val labelId: String) {
    STATUS_CHANGE("Perubahan Status"),
    TASK_COMPLETED("Tugas Selesai"),
    TASK_CREATED("Tugas Baru"),
    TASK_PROGRESS("Progres Tugas"),
    CHECK_IN("Sesi Fokus"),
    MEMBER_JOINED("Anggota Bergabung"),
    PROBLEM_SYNCED("Sinkron Master"),
    PROBLEM_DISPATCHED("Dispatch FLM"),
    PROBLEM_CLOSED("Problem Ditutup"),
    SANGGAHAN_UPDATED("Update Sanggahan");

    companion object {
        fun fromRaw(raw: String?): ActivityActionType =
            entries.firstOrNull { it.name == raw } ?: CHECK_IN
    }
}

enum class ProblemSeverity(val labelId: String) {
    CRITICAL("Kritis"),
    HIGH("Tinggi"),
    MEDIUM("Sedang"),
    LOW("Rendah");

    companion object {
        fun fromRaw(raw: String?): ProblemSeverity =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

enum class ProblemSyncSource(val labelId: String) {
    API_SYNC("REST API Master"),
    FILE_IMPORT("Impor Berkas"),
    PASTE_FEED("Tempel Feed"),
    MANUAL("Input Manual");

    companion object {
        fun fromRaw(raw: String?): ProblemSyncSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class ProblemDispatchStatus(val labelId: String) {
    OPEN("Open"),
    DISPATCHED("Dispatched"),
    ON_SITE("On-Site"),
    CLOSED("Closed");

    companion object {
        fun fromRaw(raw: String?): ProblemDispatchStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

enum class ProblemResolutionCode(
    val labelId: String,
    val defaultSanggahanEligible: Boolean,
    val defaultSanggahanNarrative: String,
) {
    NONE("Belum Ditutup", false, ""),
    RESOLVED_FLM("Selesai Ditangani FLM", false, ""),
    EXTERNAL_FORCE_MAJEURE(
        "Kendala Eksternal / Cuaca",
        true,
        "Keterlambatan penanganan disebabkan kondisi eksternal/force majeure di area operasional."
    ),
    ACCESS_DENIED_SITE(
        "Akses Lokasi Ditutup",
        true,
        "Engineer FLM tiba sesuai jadwal namun akses lokasi/gedung tertutup atau dibatasi pengelola."
    ),
    POWER_OUTAGE_PLN(
        "Listrik Padam / PLN",
        true,
        "Gangguan terminal disebabkan pemadaman listrik PLN di lokasi sehingga di luar kendali FLM."
    ),
    TELCO_PROVIDER_DOWN(
        "Gangguan Jaringan Provider",
        true,
        "Down disebabkan link komunikasi/provider jaringan mengalami gangguan massal."
    ),
    FALSE_ALERT_MASTER(
        "False Alert Master Data",
        true,
        "Hasil pengecekan FLM di lokasi menunjukkan perangkat normal (false alarm sistem master)."
    ),
    PENDING_PART_SLM(
        "Eskalasi SLM / Sparepart",
        true,
        "Tindakan FLM selesai dan telah dieskalasikan ke SLM untuk penggantian modul/sparepart."
    );

    companion object {
        fun fromRaw(raw: String?): ProblemResolutionCode =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class SanggahanStatus(val labelId: String) {
    NONE("Tanpa Sanggahan"),
    DRAFT("Draft Sanggahan"),
    SUBMITTED("Diajukan"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak");

    companion object {
        fun fromRaw(raw: String?): SanggahanStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val activeTeamId: String? = null,
    val role: String = WorkspaceRole.MANAGER.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val managerUid: String = "",
    val name: String = "",
    val department: String = "",
    val joinCode: String = "",
    val targetProductivity: Long = 85L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TeamInvite(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val managerUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TeamMember(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val managerUid: String = "",
    val linkedUid: String = "",
    val displayName: String = "",
    val roleTitle: String = "",
    val department: String = "",
    val workStatus: String = WorkStatus.ONLINE.name,
    val currentTaskTitle: String = "",
    val productivityScore: Long = 80L,
    val tasksCompletedToday: Long = 0L,
    val tasksAssignedCount: Long = 0L,
    val focusMinutesToday: Long = 0L,
    val slaOnTimeRate: Long = 90L,
    val avatarColorIndex: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: WorkStatus
        get() = WorkStatus.fromRaw(workStatus)
}

@Keep
@IgnoreExtraProperties
data class TeamTask(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val managerUid: String = "",
    val assigneeMemberId: String = "",
    val assigneeName: String = "",
    val title: String = "",
    val description: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val status: String = TaskWorkflowStatus.TODO.name,
    val progressPercent: Long = 0L,
    val estimatedMinutes: Long = 60L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedPriority: TaskPriority
        get() = TaskPriority.fromRaw(priority)

    val parsedStatus: TaskWorkflowStatus
        get() = TaskWorkflowStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class MasterProblem(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val managerUid: String = "",
    val ticketCode: String = "",
    val terminalId: String = "",
    val locationName: String = "",
    val category: String = "",
    val severity: String = ProblemSeverity.MEDIUM.name,
    val problemSummary: String = "",
    val syncSource: String = ProblemSyncSource.MANUAL.name,
    val dispatchStatus: String = ProblemDispatchStatus.OPEN.name,
    val assignedFlmId: String = "",
    val assignedFlmName: String = "",
    val assignedFlmUid: String = "",
    val slaTargetMinutes: Long = 120L,
    val elapsedMinutes: Long = 0L,
    val openedAtMillis: Long = 0L,
    val dispatchedAtMillis: Long = 0L,
    val closedAtMillis: Long = 0L,
    val resolutionCode: String = ProblemResolutionCode.NONE.name,
    val resolutionNotes: String = "",
    val sanggahanEligible: Boolean = false,
    val sanggahanStatus: String = SanggahanStatus.NONE.name,
    val sanggahanReason: String = "",
    val evidenceRef: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedSeverity: ProblemSeverity
        get() = ProblemSeverity.fromRaw(severity)

    val parsedSyncSource: ProblemSyncSource
        get() = ProblemSyncSource.fromRaw(syncSource)

    val parsedDispatchStatus: ProblemDispatchStatus
        get() = ProblemDispatchStatus.fromRaw(dispatchStatus)

    val parsedResolutionCode: ProblemResolutionCode
        get() = ProblemResolutionCode.fromRaw(resolutionCode)

    val parsedSanggahanStatus: SanggahanStatus
        get() = SanggahanStatus.fromRaw(sanggahanStatus)

    fun currentElapsedMinutes(nowMillis: Long = System.currentTimeMillis()): Long {
        if (parsedDispatchStatus == ProblemDispatchStatus.CLOSED) {
            return elapsedMinutes.coerceAtLeast(0L)
        }
        if (openedAtMillis <= 0L) return 0L
        return ((nowMillis - openedAtMillis) / 60_000L).coerceAtLeast(0L)
    }

    fun hasExceededSla(nowMillis: Long = System.currentTimeMillis()): Boolean =
        currentElapsedMinutes(nowMillis) > slaTargetMinutes
}

@Keep
@IgnoreExtraProperties
data class SyncLog(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val managerUid: String = "",
    val actorUid: String = "",
    val syncSource: String = ProblemSyncSource.MANUAL.name,
    val sourceLabel: String = "",
    val importedCount: Long = 0L,
    val skippedCount: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedSyncSource: ProblemSyncSource
        get() = ProblemSyncSource.fromRaw(syncSource)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val managerUid: String = "",
    val actorUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val actionType: String = ActivityActionType.CHECK_IN.name,
    val summary: String = "",
    val impactPoints: Long = 0L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedActionType: ActivityActionType
        get() = ActivityActionType.fromRaw(actionType)
}
