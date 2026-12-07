package com.example.data.sync

import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemSeverity
import com.example.data.model.TeamMember
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

data class DispatchedSyncItem(
    val draft: ImportedProblemDraft,
    val includeInPush: Boolean = true,
    val targetStatus: ProblemDispatchStatus = draft.excelDispatchStatus,
    val matchedMember: TeamMember? = null,
    val flmDisplayName: String = matchedMember?.displayName ?: draft.excelFlmName,
)

data class ExcelImportStagingState(
    val fileName: String,
    val sourceFormatLabel: String,
    val sheetName: String,
    val items: List<DispatchedSyncItem>,
    val skippedCount: Int,
    val onlyDispatchedDefault: Boolean,
)

data class PushDispatchSummary(
    val sourceLabel: String,
    val totalProcessed: Int,
    val pushedDispatchedCount: Int,
    val importedOpenCount: Int,
    val updatedExistingCount: Int,
    val skippedCount: Int,
    val pushedTickets: List<MasterProblem>,
)

object ExcelMasterParser {

    private const val MAX_FILE_BYTES = 20 * 1024 * 1024 // 20 MB guard

    private enum class FieldRole {
        TICKET_CODE,
        TERMINAL_ID,
        LOCATION_NAME,
        CATEGORY,
        SEVERITY,
        SUMMARY,
        SLA_MINUTES,
        DISPATCH_STATUS,
        FLM_NAME,
        NOTES,
    }

    private val headerAliases: Map<FieldRole, Set<String>> = mapOf(
        FieldRole.TICKET_CODE to setOf(
            "ticketcode", "ticketid", "notiket", "nomortiket", "kodetiket", "ticket",
            "tiket", "incident", "inc", "incidentid", "wo", "workorder", "sr",
            "caseid", "idtiket", "problemid", "ticketno", "nomer",
        ),
        FieldRole.TERMINAL_ID to setOf(
            "terminalid", "terminal", "tid", "atmid", "mesin", "nomesin", "siteid",
            "deviceid", "assetid", "kodeatm", "idterminal", "sn", "serialnumber", "idmesin",
        ),
        FieldRole.LOCATION_NAME to setOf(
            "locationname", "location", "lokasi", "namalokasi", "alamat", "cabang",
            "branch", "kanwil", "area", "region", "kota", "site", "sitelocation", "address",
        ),
        FieldRole.CATEGORY to setOf(
            "category", "kategori", "problemtype", "jenisgangguan", "subkategori",
            "klasifikasi", "type", "jenis", "symptom", "modul", "komponen",
        ),
        FieldRole.SEVERITY to setOf(
            "severity", "priority", "prioritas", "urgensi", "level", "tingkat", "criticality",
        ),
        FieldRole.SUMMARY to setOf(
            "problemsummary", "summary", "ringkasan", "deskripsi", "kendala", "problem",
            "keluhan", "detail", "keterangan", "description", "issue", "masalah", "problemdesc",
        ),
        FieldRole.SLA_MINUTES to setOf(
            "slatargetminutes", "slatarget", "targetsla", "sla", "slamenit",
            "slaminutes", "durasisla", "bataswaktu",
        ),
        FieldRole.DISPATCH_STATUS to setOf(
            "dispatchstatus", "statusdispatch", "dispatch", "status", "statustiket",
            "state", "progress", "statusflm", "statuspenanganan",
        ),
        FieldRole.FLM_NAME to setOf(
            "assignedflmname", "assignedflm", "flm", "namaflm", "flmname", "engineer",
            "namaengineer", "teknisi", "namateknisi", "pic", "petugas", "assignee",
            "handler", "timflm", "dispatchedto", "flmpic",
        ),
        FieldRole.NOTES to setOf(
            "notes", "catatan", "remark", "remarks", "resolutionnotes", "catatanflm",
        ),
    )

    fun parseInputStream(
        inputStream: InputStream,
        fileName: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): ParsedSyncBatch {
        val bytes = readBoundedBytes(inputStream)
        return parseBytes(bytes, fileName, nowMillis)
    }

    fun parseBytes(
        bytes: ByteArray,
        fileName: String = "",
        nowMillis: Long = System.currentTimeMillis(),
    ): ParsedSyncBatch {
        if (bytes.isEmpty()) {
            throw IllegalArgumentException("Berkas yang dipilih kosong.")
        }

        // Detect ZIP / OOXML (.xlsx)
        if (bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())
        ) {
            return parseXlsxBytes(bytes, nowMillis)
        }

        // Detect OLE2 Compound Document (.xls binary BIFF8)
        if (bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() &&
            bytes[3] == 0xE0.toByte()
        ) {
            throw IllegalArgumentException(
                "Format .xls biner lama terdeteksi. Di Excel, pilih 'Save As > Excel Workbook (.xlsx)' atau 'CSV UTF-8 (.csv)' agar bisa diolah langsung."
            )
        }

        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
        if (text.isEmpty()) {
            throw IllegalArgumentException("Isi berkas tidak terbaca atau kosong.")
        }

        val lowerPrefix = text.take(600).lowercase(Locale.ROOT)
        return when {
            text.startsWith("[") || text.startsWith("{") -> {
                MasterDataSyncClient.parseMasterPayload(text, nowMillis)
                    .copy(sourceFormatLabel = "JSON Master")
            }
            lowerPrefix.contains("<workbook") || lowerPrefix.contains("schemas-microsoft-com:office:spreadsheet") -> {
                val rows = parseSpreadsheetMlRows(text)
                convertRowsToBatch(
                    rows = rows,
                    nowMillis = nowMillis,
                    sourceFormatLabel = "Excel XML (.xls)",
                    sheetName = "Sheet1",
                )
            }
            lowerPrefix.contains("<html") || lowerPrefix.contains("<table") || lowerPrefix.contains("<tr") -> {
                val rows = parseHtmlTableRows(text)
                convertRowsToBatch(
                    rows = rows,
                    nowMillis = nowMillis,
                    sourceFormatLabel = "Excel HTML (.xls)",
                    sheetName = "Tabel",
                )
            }
            else -> {
                val formatLabel = if (fileName.lowercase(Locale.ROOT).endsWith(".tsv")) "TSV" else "CSV"
                parseTabularText(text, nowMillis, formatLabel)
            }
        }
    }

    fun parseTabularText(
        rawText: String,
        nowMillis: Long = System.currentTimeMillis(),
        formatLabel: String = "CSV",
    ): ParsedSyncBatch {
        val cleanText = rawText.removePrefix("\uFEFF").trim()
        if (cleanText.isEmpty()) return ParsedSyncBatch(emptyList(), 0, formatLabel)
        val lines = cleanText.lines().filter { it.isNotBlank() }
        val isTsv = lines.take(5).any { it.contains('\t') }
        val rows = lines.map { line ->
            val delimiter = if (isTsv) '\t' else detectLineDelimiter(line)
            splitDelimitedLine(line, delimiter)
        }
        return convertRowsToBatch(rows, nowMillis, formatLabel, sheetName = "")
    }

    fun stageWithFlmMatching(
        fileName: String,
        batch: ParsedSyncBatch,
        members: List<TeamMember>,
    ): ExcelImportStagingState {
        val items = batch.drafts.map { draft ->
            val matched = findBestFlmMatch(draft.excelFlmName, members)
            val resolvedStatus = when {
                draft.excelDispatchStatus == ProblemDispatchStatus.ON_SITE -> ProblemDispatchStatus.ON_SITE
                draft.excelDispatchStatus == ProblemDispatchStatus.DISPATCHED -> ProblemDispatchStatus.DISPATCHED
                draft.excelFlmName.isNotBlank() -> ProblemDispatchStatus.DISPATCHED
                else -> draft.excelDispatchStatus
            }
            DispatchedSyncItem(
                draft = draft,
                includeInPush = true,
                targetStatus = resolvedStatus,
                matchedMember = matched,
                flmDisplayName = matched?.displayName ?: draft.excelFlmName,
            )
        }
        val hasDispatched = items.any {
            it.targetStatus == ProblemDispatchStatus.DISPATCHED ||
                it.targetStatus == ProblemDispatchStatus.ON_SITE
        }
        return ExcelImportStagingState(
            fileName = fileName.ifBlank { "Master_Excel.xlsx" },
            sourceFormatLabel = batch.sourceFormatLabel,
            sheetName = batch.sheetName,
            items = items,
            skippedCount = batch.skippedCount,
            onlyDispatchedDefault = hasDispatched,
        )
    }

    fun findBestFlmMatch(rawFlmName: String, members: List<TeamMember>): TeamMember? {
        val target = normalizeMatchToken(rawFlmName)
        if (target.length < 2 || members.isEmpty()) return null

        members.firstOrNull { normalizeMatchToken(it.displayName) == target }?.let { return it }

        val strippedTarget = target.replace(Regex("\\b(flm|engineer|teknisi|pic|bpk|ibu|pak)\\b"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        var bestMember: TeamMember? = null
        var bestScore = 0
        val targetTokens = strippedTarget.split(" ").filter { it.length >= 2 }.toSet()

        for (member in members) {
            val memberNorm = normalizeMatchToken(member.displayName)
            if (memberNorm == strippedTarget && strippedTarget.isNotEmpty()) return member
            val score = when {
                memberNorm.contains(strippedTarget) || strippedTarget.contains(memberNorm) -> 90
                else -> {
                    val memberTokens = memberNorm.split(" ").filter { it.length >= 2 }.toSet()
                    val overlap = targetTokens.intersect(memberTokens).size
                    if (overlap > 0) overlap * 35 else 0
                }
            }
            if (score > bestScore && score >= 35) {
                bestScore = score
                bestMember = member
            }
        }
        return bestMember
    }

    fun buildFlmDispatchPushMessage(
        teamName: String,
        sourceLabel: String,
        problems: List<MasterProblem>,
    ): String {
        val dateStr = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.forLanguageTag("id-ID")).format(Date())
        val dispatched = problems.filter {
            it.parsedDispatchStatus == ProblemDispatchStatus.DISPATCHED ||
                it.parsedDispatchStatus == ProblemDispatchStatus.ON_SITE
        }
        val grouped = dispatched.groupBy { it.assignedFlmName.ifBlank { "Belum Ditentukan" } }

        return buildString {
            appendLine("PUSH DISPATCH FLM - $teamName")
            appendLine("Sumber Master: $sourceLabel")
            appendLine("Waktu Push   : $dateStr")
            appendLine("Total Tiket  : ${dispatched.size} problem ter-dispatch")
            appendLine("========================================")
            grouped.forEach { (flmName, tickets) ->
                appendLine()
                appendLine("Engineer FLM: $flmName (${tickets.size} tiket)")
                tickets.forEachIndexed { idx, p ->
                    appendLine("  ${idx + 1}. [${p.ticketCode}] ${p.terminalId} - ${p.locationName}")
                    appendLine("     Kendala : ${p.problemSummary}")
                    appendLine("     Prioritas: ${p.parsedSeverity.labelId} | SLA: ${p.slaTargetMinutes} mnt | Status: ${p.parsedDispatchStatus.labelId}")
                }
            }
        }.trim()
    }

    private fun parseXlsxBytes(bytes: ByteArray, nowMillis: Long): ParsedSyncBatch {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.trimStart('/')
                    if (name == "xl/sharedStrings.xml" ||
                        name == "xl/workbook.xml" ||
                        name == "xl/_rels/workbook.xml.rels" ||
                        (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
                    ) {
                        entries[name] = readBoundedBytes(zis)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            .orEmpty()

        val relMap = entries["xl/_rels/workbook.xml.rels"]
            ?.let { parseWorkbookRels(it) }
            .orEmpty()

        val sheetMetaList = entries["xl/workbook.xml"]
            ?.let { parseWorkbookSheets(it, relMap) }
            .orEmpty()

        val candidateSheets: List<Pair<String, ByteArray>> = if (sheetMetaList.isNotEmpty()) {
            sheetMetaList.mapNotNull { (name, path) ->
                entries[path]?.let { name to it }
            }
        } else {
            entries.entries
                .filter { it.key.startsWith("xl/worksheets/") && it.key.endsWith(".xml") }
                .sortedBy { it.key }
                .map { it.key.substringAfterLast('/').removeSuffix(".xml") to it.value }
        }

        if (candidateSheets.isEmpty()) {
            throw IllegalArgumentException("Worksheet tidak ditemukan dalam berkas Excel (.xlsx).")
        }

        var chosenSheetName = candidateSheets.first().first
        var chosenRows: List<List<String>> = emptyList()
        var bestScore = -1

        for ((name, sheetBytes) in candidateSheets) {
            val rows = parseWorksheetRows(sheetBytes, sharedStrings)
            val nonEmptyCount = rows.count { row -> row.any { it.isNotBlank() } }
            if (nonEmptyCount == 0) continue

            val lowerName = name.lowercase(Locale.ROOT)
            val keywordBonus = if (
                lowerName.contains("dispatch") ||
                lowerName.contains("flm") ||
                lowerName.contains("problem") ||
                lowerName.contains("master") ||
                lowerName.contains("tiket") ||
                lowerName.contains("ticket") ||
                lowerName.contains("inc")
            ) 500 else 0

            val score = keywordBonus + nonEmptyCount
            if (score > bestScore) {
                bestScore = score
                chosenSheetName = name
                chosenRows = rows
            }
        }

        if (chosenRows.isEmpty()) {
            throw IllegalArgumentException("Semua sheet di dalam berkas Excel kosong.")
        }

        return convertRowsToBatch(
            rows = chosenRows,
            nowMillis = nowMillis,
            sourceFormatLabel = "Excel (.xlsx)",
            sheetName = chosenSheetName,
        )
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val strings = mutableListOf<String>()
        val parser = newXmlParser()
        parser.setInput(bytes.inputStream(), "UTF-8")

        var inSi = false
        var inText = false
        val current = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inText) current.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "t" -> inText = false
                        "si" -> {
                            if (inSi) {
                                strings.add(current.toString())
                                inSi = false
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorkbookRels(bytes: ByteArray): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = newXmlParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.substringAfterLast(':') == "Relationship") {
                val id = parser.getAttributeValue(null, "Id").orEmpty()
                val target = parser.getAttributeValue(null, "Target").orEmpty().trimStart('/')
                if (id.isNotBlank() && target.isNotBlank()) {
                    val normalizedPath = if (target.startsWith("xl/")) target else "xl/$target"
                    map[id] = normalizedPath
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseWorkbookSheets(bytes: ByteArray, relMap: Map<String, String>): List<Pair<String, String>> {
        val sheets = mutableListOf<Pair<String, String>>()
        val parser = newXmlParser()
        parser.setInput(bytes.inputStream(), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.substringAfterLast(':') == "sheet") {
                val name = parser.getAttributeValue(null, "name").orEmpty().ifBlank { "Sheet" }
                val relId = (0 until parser.attributeCount)
                    .firstOrNull { parser.getAttributeName(it).substringAfterLast(':') == "id" }
                    ?.let { parser.getAttributeValue(it) }
                    .orEmpty()
                val path = relMap[relId]
                if (!path.isNullOrBlank()) {
                    sheets.add(name to path)
                }
            }
            event = parser.next()
        }
        return sheets
    }

    private fun parseWorksheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = newXmlParser()
        parser.setInput(bytes.inputStream(), "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var inRow = false
        var inCell = false
        var inValue = false
        var inInlineText = false
        var cellType = ""
        var cellColIndex = 0
        var nextSequentialCol = 0
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableMapOf()
                            nextSequentialCol = 0
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            cellColIndex = columnRefToIndex(ref).takeIf { it >= 0 } ?: nextSequentialCol
                            nextSequentialCol = cellColIndex + 1
                            valueBuilder.clear()
                        }
                        "v" -> if (inCell) inValue = true
                        "t" -> if (inCell && cellType == "inlineStr") inInlineText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) {
                        valueBuilder.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> if (inCell) {
                            val raw = valueBuilder.toString().trim()
                            val resolved = when (cellType) {
                                "s" -> raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty().trim()
                                "b" -> if (raw == "1") "TRUE" else "FALSE"
                                "inlineStr", "str", "e" -> raw
                                else -> formatNumericCell(raw)
                            }
                            if (resolved.isNotEmpty()) {
                                currentRow[cellColIndex] = resolved
                            }
                            inCell = false
                        }
                        "row" -> if (inRow) {
                            if (currentRow.isNotEmpty()) {
                                val maxCol = currentRow.keys.maxOrNull() ?: 0
                                val rowList = (0..maxCol).map { currentRow[it].orEmpty() }
                                rows.add(rowList)
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseSpreadsheetMlRows(xmlText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = newXmlParser()
        parser.setInput(StringReader(xmlText))

        var currentRow = mutableListOf<String>()
        var inRow = false
        var inCell = false
        var inData = false
        var colCursor = 0
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "Row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                            colCursor = 0
                        }
                        "Cell" -> if (inRow) {
                            inCell = true
                            cellText.clear()
                            val ssIndex = (0 until parser.attributeCount)
                                .firstOrNull { parser.getAttributeName(it).substringAfterLast(':') == "Index" }
                                ?.let { parser.getAttributeValue(it).toIntOrNull() }
                            if (ssIndex != null && ssIndex > colCursor + 1) {
                                repeat(ssIndex - colCursor - 1) {
                                    currentRow.add("")
                                    colCursor++
                                }
                            }
                        }
                        "Data" -> if (inCell) inData = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inData) cellText.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name.substringAfterLast(':')) {
                        "Data" -> inData = false
                        "Cell" -> if (inCell) {
                            currentRow.add(formatNumericCell(cellText.toString().trim()))
                            colCursor++
                            inCell = false
                        }
                        "Row" -> if (inRow) {
                            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseHtmlTableRows(htmlText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val rowRegex = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val cellRegex = Regex("<t[dh]\\b[^>]*>(.*?)</t[dh]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val tagRegex = Regex("<[^>]+>")

        rowRegex.findAll(htmlText).forEach { rowMatch ->
            val cells = cellRegex.findAll(rowMatch.groupValues[1]).map { cellMatch ->
                decodeHtmlEntities(cellMatch.groupValues[1].replace(tagRegex, " "))
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }.toList()
            if (cells.any { it.isNotBlank() }) {
                rows.add(cells)
            }
        }
        return rows
    }

    private fun convertRowsToBatch(
        rows: List<List<String>>,
        nowMillis: Long,
        sourceFormatLabel: String,
        sheetName: String,
    ): ParsedSyncBatch {
        val nonEmptyRows = rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmptyRows.isEmpty()) {
            return ParsedSyncBatch(emptyList(), 0, sourceFormatLabel, sheetName)
        }

        var headerRowIdx = -1
        var headerMapping = emptyMap<FieldRole, Int>()
        for (i in 0 until minOf(10, nonEmptyRows.size)) {
            val mapping = detectHeaderColumns(nonEmptyRows[i])
            if (mapping.size >= 2 && (mapping.containsKey(FieldRole.TICKET_CODE) || mapping.containsKey(FieldRole.TERMINAL_ID))) {
                headerRowIdx = i
                headerMapping = mapping
                break
            }
        }

        val dataRows = if (headerRowIdx >= 0) {
            nonEmptyRows.drop(headerRowIdx + 1)
        } else {
            nonEmptyRows
        }

        val drafts = mutableListOf<ImportedProblemDraft>()
        var skipped = 0

        dataRows.forEach { cols ->
            val draft = if (headerRowIdx >= 0) {
                parseRowWithMapping(cols, headerMapping, nowMillis)
            } else {
                parsePositionalRow(cols, nowMillis)
            }
            if (draft == null) {
                skipped++
            } else {
                drafts.add(draft)
            }
        }

        return ParsedSyncBatch(
            drafts = drafts,
            skippedCount = skipped,
            sourceFormatLabel = sourceFormatLabel,
            sheetName = sheetName,
        )
    }

    private fun detectHeaderColumns(row: List<String>): Map<FieldRole, Int> {
        val result = mutableMapOf<FieldRole, Int>()
        row.forEachIndexed { idx, rawHeader ->
            val key = rawHeader.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            if (key.isBlank()) return@forEachIndexed
            val role = FieldRole.entries.firstOrNull { candidate ->
                headerAliases[candidate].orEmpty().any { alias ->
                    key == alias || (alias.length >= 4 && key.contains(alias))
                }
            }
            if (role != null && !result.containsKey(role)) {
                result[role] = idx
            }
        }
        return result
    }

    private fun parseRowWithMapping(
        cols: List<String>,
        mapping: Map<FieldRole, Int>,
        nowMillis: Long,
    ): ImportedProblemDraft? {
        fun col(role: FieldRole): String =
            mapping[role]?.let { cols.getOrNull(it) }?.trim().orEmpty()

        val ticket = col(FieldRole.TICKET_CODE)
        val terminal = col(FieldRole.TERMINAL_ID)
        if (ticket.length < 2 || terminal.isBlank()) return null

        val rawLocation = col(FieldRole.LOCATION_NAME)
        val location = if (rawLocation.length >= 2) rawLocation else "Lokasi $terminal".take(120)

        val rawCategory = col(FieldRole.CATEGORY)
        val category = if (rawCategory.length >= 2) rawCategory else "Operasional"

        val rawSummary = col(FieldRole.SUMMARY)
        val summary = if (rawSummary.length >= 2) rawSummary else "Gangguan $category pada $terminal"

        val severityRaw = col(FieldRole.SEVERITY).ifBlank { "MEDIUM" }
        val sla = (parseSlaMinutes(col(FieldRole.SLA_MINUTES)) ?: 120L).coerceIn(15L, 2880L)

        val rawFlm = cleanFlmCell(col(FieldRole.FLM_NAME))
        val parsedStatus = parseDispatchStatusCell(col(FieldRole.DISPATCH_STATUS), rawFlm)
        val notes = col(FieldRole.NOTES).take(350)

        return ImportedProblemDraft(
            ticketCode = ticket.take(60),
            terminalId = terminal.take(60),
            locationName = location.take(120),
            category = category.take(50),
            severity = parseSeverityCell(severityRaw),
            problemSummary = summary.take(300),
            slaTargetMinutes = sla,
            openedAtMillis = nowMillis,
            excelDispatchStatus = parsedStatus,
            excelFlmName = rawFlm.take(60),
            excelNotes = notes,
        )
    }

    private fun parsePositionalRow(cols: List<String>, nowMillis: Long): ImportedProblemDraft? {
        if (cols.size < 4) return null
        val ticket = cols.getOrNull(0).orEmpty().trim()
        val terminal = cols.getOrNull(1).orEmpty().trim()
        if (ticket.length < 2 || terminal.isBlank()) return null

        val rawLocation = cols.getOrNull(2).orEmpty().trim()
        val location = if (rawLocation.length >= 2) rawLocation else "Lokasi Master"
        val rawCategory = cols.getOrNull(3).orEmpty().trim()
        val category = if (rawCategory.length >= 2) rawCategory else "Operasional"
        val severityRaw = cols.getOrNull(4).orEmpty().trim().ifEmpty { "MEDIUM" }
        val rawSummary = cols.getOrNull(5).orEmpty().trim()
        val summary = if (rawSummary.length >= 2) rawSummary else "Gangguan $category pada $terminal"
        val sla = (parseSlaMinutes(cols.getOrNull(6).orEmpty()) ?: 120L).coerceIn(15L, 2880L)
        val rawFlm = cleanFlmCell(cols.getOrNull(8).orEmpty())
        val status = parseDispatchStatusCell(cols.getOrNull(7).orEmpty(), rawFlm)

        return ImportedProblemDraft(
            ticketCode = ticket.take(60),
            terminalId = terminal.take(60),
            locationName = location.take(120),
            category = category.take(50),
            severity = parseSeverityCell(severityRaw),
            problemSummary = summary.take(300),
            slaTargetMinutes = sla,
            openedAtMillis = nowMillis,
            excelDispatchStatus = status,
            excelFlmName = rawFlm.take(60),
        )
    }

    fun parseSeverityCell(raw: String): ProblemSeverity {
        val norm = raw.trim().lowercase(Locale.ROOT)
        return when {
            norm.contains("crit") || norm.contains("kritis") || norm == "p1" || norm.contains("emergency") ->
                ProblemSeverity.CRITICAL
            norm.contains("high") || norm.contains("tinggi") || norm.contains("urgent") || norm == "p2" ->
                ProblemSeverity.HIGH
            norm.contains("low") || norm.contains("rendah") || norm.contains("minor") || norm == "p4" ->
                ProblemSeverity.LOW
            else -> ProblemSeverity.fromRaw(raw)
        }
    }

    fun parseDispatchStatusCell(rawStatus: String, flmName: String): ProblemDispatchStatus {
        val norm = rawStatus.trim().lowercase(Locale.ROOT)
        return when {
            norm.contains("on_site") || norm.contains("on-site") || norm.contains("onsite") ||
                norm.contains("tiba") || norm.contains("lokasi") || norm.contains("in progress") ->
                ProblemDispatchStatus.ON_SITE
            norm.contains("closed") || norm.contains("close") || norm.contains("selesai") ||
                norm.contains("done") || norm.contains("resolved") ->
                ProblemDispatchStatus.CLOSED
            norm.contains("dispatch") || norm.contains("assign") || norm.contains("kirim") ||
                norm.contains("terjadwal") || norm.contains("sent") ->
                ProblemDispatchStatus.DISPATCHED
            flmName.isNotBlank() && !norm.contains("open") ->
                ProblemDispatchStatus.DISPATCHED
            else -> ProblemDispatchStatus.OPEN
        }
    }

    private fun cleanFlmCell(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        return if (lower.isBlank() || lower == "-" || lower == "n/a" || lower == "none" ||
            lower == "null" || lower == "unassigned" || lower == "belum ada"
        ) {
            ""
        } else {
            trimmed
        }
    }

    private fun parseSlaMinutes(raw: String): Long? {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        if (trimmed.isBlank()) return null
        val number = Regex("(\\d+)").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        return if (trimmed.contains("jam") || trimmed.contains("hour") || trimmed.endsWith("h")) {
            number * 60L
        } else {
            number
        }
    }

    private fun columnRefToIndex(ref: String): Int {
        if (ref.isBlank()) return -1
        var col = 0
        var seenLetters = false
        for (ch in ref) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                seenLetters = true
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return if (seenLetters) col - 1 else -1
    }

    private fun formatNumericCell(raw: String): String {
        if (raw.isEmpty()) return raw
        if (raw.endsWith(".0") && raw.indexOf('.') == raw.length - 2) {
            val whole = raw.dropLast(2)
            if (whole.toLongOrNull() != null) return whole
        }
        return raw
    }

    private fun detectLineDelimiter(line: String): Char {
        var inQuotes = false
        var commaCount = 0
        var semiCount = 0
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> commaCount++
                ch == ';' && !inQuotes -> semiCount++
            }
        }
        return if (semiCount > commaCount) ';' else ','
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }

    private fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")

    private fun normalizeMatchToken(raw: String): String = raw
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun readBoundedBytes(stream: InputStream): ByteArray {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_FILE_BYTES) {
                throw IllegalArgumentException("Ukuran berkas melebihi batas maksimum 20 MB.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun newXmlParser(): XmlPullParser =
        XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
}
