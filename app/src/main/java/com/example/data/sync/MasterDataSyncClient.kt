package com.example.data.sync

import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemResolutionCode
import com.example.data.model.ProblemSeverity
import com.example.data.model.ProblemSyncSource
import com.example.data.model.SanggahanStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ImportedProblemDraft(
    val ticketCode: String,
    val terminalId: String,
    val locationName: String,
    val category: String,
    val severity: ProblemSeverity,
    val problemSummary: String,
    val slaTargetMinutes: Long,
    val openedAtMillis: Long,
    val excelDispatchStatus: ProblemDispatchStatus = ProblemDispatchStatus.OPEN,
    val excelFlmName: String = "",
    val excelNotes: String = "",
)

data class ParsedSyncBatch(
    val drafts: List<ImportedProblemDraft>,
    val skippedCount: Int,
    val sourceFormatLabel: String = "Master Feed",
    val sheetName: String = "",
)

data class SanggahanRecapSummary(
    val totalProblems: Int = 0,
    val openCount: Int = 0,
    val dispatchedCount: Int = 0,
    val onSiteCount: Int = 0,
    val closedCount: Int = 0,
    val closedWithinSlaCount: Int = 0,
    val closedBreachedSlaCount: Int = 0,
    val sanggahanEligibleCount: Int = 0,
    val draftCount: Int = 0,
    val submittedCount: Int = 0,
    val approvedCount: Int = 0,
    val rejectedCount: Int = 0,
    val resolutionBreakdown: Map<ProblemResolutionCode, Int> = emptyMap(),
)

object MasterDataSyncClient {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchFromMasterEndpoint(
        endpointUrl: String,
        bearerToken: String = "",
    ): Result<ParsedSyncBatch> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = endpointUrl.trim()
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "URL endpoint master harus diawali http:// atau https://"
            }
            val requestBuilder = Request.Builder()
                .url(cleanUrl)
                .get()
                .header("Accept", "application/json, text/csv;q=0.9")
            if (bearerToken.isNotBlank()) {
                requestBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Endpoint master merespons HTTP ${response.code}")
                    )
                }
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException("Respons dari server master kosong.")
                    )
                }
                val parsed = ExcelMasterParser.parseBytes(bytes)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushClosureWebhook(
        webhookUrl: String,
        bearerToken: String,
        problem: MasterProblem,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = webhookUrl.trim()
            if (cleanUrl.isBlank()) return@withContext Result.success(Unit)
            val payload = JSONObject().apply {
                put("ticketCode", problem.ticketCode)
                put("terminalId", problem.terminalId)
                put("dispatchStatus", problem.dispatchStatus)
                put("assignedFlmName", problem.assignedFlmName)
                put("elapsedMinutes", problem.elapsedMinutes)
                put("resolutionCode", problem.resolutionCode)
                put("resolutionNotes", problem.resolutionNotes)
                put("sanggahanEligible", problem.sanggahanEligible)
                put("sanggahanStatus", problem.sanggahanStatus)
                put("sanggahanReason", problem.sanggahanReason)
                put("evidenceRef", problem.evidenceRef)
                put("closedAtMillis", problem.closedAtMillis)
            }
            val requestBuilder = Request.Builder()
                .url(cleanUrl)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (bearerToken.isNotBlank()) {
                requestBuilder.header("Authorization", "Bearer ${bearerToken.trim()}")
            }
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Webhook master HTTP ${response.code}")
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseMasterPayload(rawText: String, nowMillis: Long = System.currentTimeMillis()): ParsedSyncBatch {
        val trimmed = rawText.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return ParsedSyncBatch(emptyList(), 0)

        return if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseJsonPayload(trimmed, nowMillis)
        } else {
            parseCsvPayload(trimmed, nowMillis)
        }
    }

    private fun parseJsonPayload(jsonText: String, nowMillis: Long): ParsedSyncBatch {
        val array = when {
            jsonText.startsWith("[") -> JSONArray(jsonText)
            else -> {
                val root = JSONObject(jsonText)
                when {
                    root.has("problems") -> root.getJSONArray("problems")
                    root.has("data") -> root.getJSONArray("data")
                    root.has("items") -> root.getJSONArray("items")
                    root.has("tickets") -> root.getJSONArray("tickets")
                    else -> JSONArray().put(root)
                }
            }
        }

        val drafts = mutableListOf<ImportedProblemDraft>()
        var skipped = 0
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i)
            if (obj == null) {
                skipped++
                continue
            }
            val ticket = firstNonBlank(
                obj.optString("ticketCode"),
                obj.optString("ticket_code"),
                obj.optString("ticketId"),
                obj.optString("id"),
            )
            val terminal = firstNonBlank(
                obj.optString("terminalId"),
                obj.optString("terminal_id"),
                obj.optString("siteId"),
                obj.optString("assetId"),
            )
            val location = firstNonBlank(
                obj.optString("locationName"),
                obj.optString("location"),
                obj.optString("lokasi"),
                "Lokasi Master",
            )
            val category = firstNonBlank(
                obj.optString("category"),
                obj.optString("kategori"),
                "Operasional",
            )
            val summary = firstNonBlank(
                obj.optString("problemSummary"),
                obj.optString("summary"),
                obj.optString("description"),
                obj.optString("kendala"),
            )
            if (ticket.length < 2 || terminal.isEmpty() || summary.length < 2) {
                skipped++
                continue
            }
            val severityRaw = firstNonBlank(obj.optString("severity"), obj.optString("priority"), "MEDIUM")
            val sla = (obj.optLong("slaTargetMinutes", 0L).takeIf { it > 0 }
                ?: obj.optLong("slaMinutes", 0L).takeIf { it > 0 }
                ?: 120L).coerceIn(15L, 2880L)
            val openedAt = obj.optLong("openedAtMillis", 0L).takeIf { it > 0 } ?: nowMillis
            val flmName = firstNonBlank(
                obj.optString("assignedFlmName"),
                obj.optString("flmName"),
                obj.optString("flm"),
                obj.optString("engineer"),
                obj.optString("teknisi"),
                obj.optString("pic"),
            )
            val dispatchRaw = firstNonBlank(
                obj.optString("dispatchStatus"),
                obj.optString("statusDispatch"),
                obj.optString("status"),
            )
            val parsedDispatch = ExcelMasterParser.parseDispatchStatusCell(dispatchRaw, flmName)
            val notes = firstNonBlank(
                obj.optString("resolutionNotes"),
                obj.optString("notes"),
                obj.optString("catatan"),
            )

            drafts.add(
                ImportedProblemDraft(
                    ticketCode = ticket.take(60),
                    terminalId = terminal.take(60),
                    locationName = location.take(120),
                    category = category.take(50),
                    severity = ExcelMasterParser.parseSeverityCell(severityRaw),
                    problemSummary = summary.take(300),
                    slaTargetMinutes = sla,
                    openedAtMillis = openedAt,
                    excelDispatchStatus = parsedDispatch,
                    excelFlmName = flmName.take(60),
                    excelNotes = notes.take(350),
                )
            )
        }
        return ParsedSyncBatch(drafts = drafts, skippedCount = skipped, sourceFormatLabel = "JSON Master")
    }

    private fun parseCsvPayload(csvText: String, nowMillis: Long): ParsedSyncBatch =
        ExcelMasterParser.parseTabularText(csvText, nowMillis, formatLabel = "CSV")

    private fun firstNonBlank(vararg values: String?): String =
        values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
}

object MasterRecapFormatter {

    fun computeSanggahanRecap(problems: List<MasterProblem>): SanggahanRecapSummary {
        val closed = problems.filter { it.parsedDispatchStatus == ProblemDispatchStatus.CLOSED }
        val withinSla = closed.count { it.elapsedMinutes <= it.slaTargetMinutes }
        val breachedSla = closed.count { it.elapsedMinutes > it.slaTargetMinutes }
        val eligible = problems.filter { it.sanggahanEligible }

        val breakdown = closed
            .groupBy { it.parsedResolutionCode }
            .mapValues { it.value.size }

        return SanggahanRecapSummary(
            totalProblems = problems.size,
            openCount = problems.count { it.parsedDispatchStatus == ProblemDispatchStatus.OPEN },
            dispatchedCount = problems.count { it.parsedDispatchStatus == ProblemDispatchStatus.DISPATCHED },
            onSiteCount = problems.count { it.parsedDispatchStatus == ProblemDispatchStatus.ON_SITE },
            closedCount = closed.size,
            closedWithinSlaCount = withinSla,
            closedBreachedSlaCount = breachedSla,
            sanggahanEligibleCount = eligible.size,
            draftCount = eligible.count { it.parsedSanggahanStatus == SanggahanStatus.DRAFT },
            submittedCount = eligible.count { it.parsedSanggahanStatus == SanggahanStatus.SUBMITTED },
            approvedCount = eligible.count { it.parsedSanggahanStatus == SanggahanStatus.APPROVED },
            rejectedCount = eligible.count { it.parsedSanggahanStatus == SanggahanStatus.REJECTED },
            resolutionBreakdown = breakdown,
        )
    }

    fun buildSanggahanCsv(teamName: String, problems: List<MasterProblem>): String {
        val header = listOf(
            "Tim",
            "Kode Tiket",
            "Terminal ID",
            "Lokasi",
            "Kategori",
            "Severity",
            "Status Dispatch",
            "Engineer FLM",
            "Target SLA (Menit)",
            "Durasi Aktual (Menit)",
            "Status SLA",
            "Kode Penyelesaian",
            "Layak Sanggahan",
            "Status Sanggahan",
            "Alasan Sanggahan",
            "Referensi Bukti",
            "Catatan Teknisi",
        ).joinToString(",") { csvEscape(it) }

        val rows = problems.map { p ->
            val slaLabel = when {
                p.parsedDispatchStatus != ProblemDispatchStatus.CLOSED -> "Berjalan"
                p.elapsedMinutes <= p.slaTargetMinutes -> "Tepat SLA"
                else -> "Melewati SLA"
            }
            listOf(
                teamName,
                p.ticketCode,
                p.terminalId,
                p.locationName,
                p.category,
                p.parsedSeverity.labelId,
                p.parsedDispatchStatus.labelId,
                p.assignedFlmName.ifBlank { "-" },
                p.slaTargetMinutes.toString(),
                p.currentElapsedMinutes().toString(),
                slaLabel,
                p.parsedResolutionCode.labelId,
                if (p.sanggahanEligible) "YA" else "TIDAK",
                p.parsedSanggahanStatus.labelId,
                p.sanggahanReason,
                p.evidenceRef,
                p.resolutionNotes,
            ).joinToString(",") { csvEscape(it) }
        }
        return "\uFEFF" + (listOf(header) + rows).joinToString("\n")
    }

    fun buildSanggahanShareReport(
        teamName: String,
        summary: SanggahanRecapSummary,
        problems: List<MasterProblem>,
    ): String {
        val dateStr = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val sanggahanList = problems.filter { it.sanggahanEligible }
        return buildString {
            appendLine("REKAP DATA SANGGAHAN & SLA FLM - $teamName")
            appendLine("Tanggal Rekap: $dateStr")
            appendLine("----------------------------------------")
            appendLine("Total Problem Master : ${summary.totalProblems}")
            appendLine("Problem Ditutup      : ${summary.closedCount} (Tepat SLA: ${summary.closedWithinSlaCount}, Lewat SLA: ${summary.closedBreachedSlaCount})")
            appendLine("Layak Sanggahan      : ${summary.sanggahanEligibleCount} tiket")
            appendLine("  - Draft            : ${summary.draftCount}")
            appendLine("  - Diajukan         : ${summary.submittedCount}")
            appendLine("  - Disetujui        : ${summary.approvedCount}")
            appendLine("  - Ditolak          : ${summary.rejectedCount}")
            if (sanggahanList.isNotEmpty()) {
                appendLine()
                appendLine("RINCIAN TIKET SANGGAHAN:")
                sanggahanList.forEachIndexed { idx, p ->
                    appendLine("${idx + 1}. [${p.ticketCode}] ${p.terminalId} (${p.locationName})")
                    appendLine("   FLM: ${p.assignedFlmName.ifBlank { "-" }} | Durasi: ${p.currentElapsedMinutes()}m / SLA ${p.slaTargetMinutes}m")
                    appendLine("   Penyebab: ${p.parsedResolutionCode.labelId} | Status: ${p.parsedSanggahanStatus.labelId}")
                    if (p.sanggahanReason.isNotBlank()) appendLine("   Alasan: ${p.sanggahanReason}")
                    if (p.evidenceRef.isNotBlank()) appendLine("   Bukti: ${p.evidenceRef}")
                }
            }
        }
    }

    private fun csvEscape(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains(";")) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
