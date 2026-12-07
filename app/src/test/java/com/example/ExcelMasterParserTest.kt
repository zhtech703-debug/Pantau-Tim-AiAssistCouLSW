package com.example

import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemSeverity
import com.example.data.model.TeamMember
import com.example.data.sync.ExcelMasterParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExcelMasterParserTest {

    @Test
    fun `parseBytes reads xlsx with banner rows, shared strings, inline strings, and FLM dispatch columns`() {
        val xlsxBytes = buildMinimalXlsx(
            sheetName = "Dispatch FLM",
            sharedStrings = listOf(
                "LAPORAN EXPORT MASTER MONITORING",
                "No Tiket",
                "TID",
                "Lokasi",
                "Kategori",
                "Prioritas",
                "Kendala",
                "SLA",
                "Status Dispatch",
                "Nama FLM",
                "INC-8801",
                "ATM Sudirman Lt 1",
                "Dispenser",
                "Kritis",
                "Cash jam modul 2",
                "Dispatched",
                "Budi Santoso",
                "INC-8802",
                "KC Bandung Asia Afrika",
                "Jaringan",
                "High",
                "Open",
            ),
            worksheetXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>1</v></c>
                      <c r="B2" t="s"><v>2</v></c>
                      <c r="C2" t="s"><v>3</v></c>
                      <c r="D2" t="s"><v>4</v></c>
                      <c r="E2" t="s"><v>5</v></c>
                      <c r="F2" t="s"><v>6</v></c>
                      <c r="G2" t="s"><v>7</v></c>
                      <c r="H2" t="s"><v>8</v></c>
                      <c r="I2" t="s"><v>9</v></c>
                    </row>
                    <row r="3">
                      <c r="A3" t="s"><v>10</v></c>
                      <c r="B3"><v>104501.0</v></c>
                      <c r="C3" t="s"><v>11</v></c>
                      <c r="D3" t="s"><v>12</v></c>
                      <c r="E3" t="s"><v>13</v></c>
                      <c r="F3" t="s"><v>14</v></c>
                      <c r="G3"><v>90.0</v></c>
                      <c r="H3" t="s"><v>15</v></c>
                      <c r="I3" t="s"><v>16</v></c>
                    </row>
                    <row r="4">
                      <c r="A4" t="s"><v>17</v></c>
                      <c r="B4" t="inlineStr"><is><t>ATM-BDG-22</t></is></c>
                      <c r="C4" t="s"><v>18</v></c>
                      <c r="D4" t="s"><v>19</v></c>
                      <c r="E4" t="s"><v>20</v></c>
                      <c r="F4" t="inlineStr"><is><t>Router offline sejak pagi</t></is></c>
                      <c r="G4"><v>120</v></c>
                      <c r="H4" t="s"><v>21</v></c>
                    </row>
                  </sheetData>
                </worksheet>
            """.trimIndent(),
        )

        val batch = ExcelMasterParser.parseBytes(
            bytes = xlsxBytes,
            fileName = "Export_Master_Harian.xlsx",
            nowMillis = 1_700_000_000_000L,
        )

        assertEquals("Excel (.xlsx)", batch.sourceFormatLabel)
        assertEquals("Dispatch FLM", batch.sheetName)
        assertEquals(2, batch.drafts.size)

        val first = batch.drafts[0]
        assertEquals("INC-8801", first.ticketCode)
        assertEquals("104501", first.terminalId)
        assertEquals("ATM Sudirman Lt 1", first.locationName)
        assertEquals(ProblemSeverity.CRITICAL, first.severity)
        assertEquals(90L, first.slaTargetMinutes)
        assertEquals(ProblemDispatchStatus.DISPATCHED, first.excelDispatchStatus)
        assertEquals("Budi Santoso", first.excelFlmName)

        val second = batch.drafts[1]
        assertEquals("INC-8802", second.ticketCode)
        assertEquals("ATM-BDG-22", second.terminalId)
        assertEquals(ProblemDispatchStatus.OPEN, second.excelDispatchStatus)
        assertEquals("", second.excelFlmName)

        val members = listOf(
            TeamMember(id = "m_budi", linkedUid = "u_budi", displayName = "Budi Santoso", roleTitle = "FLM Senior"),
            TeamMember(id = "m_andi", linkedUid = "u_andi", displayName = "Andi Pratama", roleTitle = "FLM Area"),
        )
        val staging = ExcelMasterParser.stageWithFlmMatching("Export_Master_Harian.xlsx", batch, members)
        assertTrue(staging.onlyDispatchedDefault)
        assertNotNull(staging.items[0].matchedMember)
        assertEquals("m_budi", staging.items[0].matchedMember?.id)
        assertNull(staging.items[1].matchedMember)
    }

    @Test
    fun `parseBytes reads legacy html xls export and builds grouped FLM dispatch broadcast`() {
        val htmlXls = """
            <html>
              <body>
                <table>
                  <tr>
                    <th>Ticket ID</th>
                    <th>TID</th>
                    <th>Cabang</th>
                    <th>Kategori</th>
                    <th>Severity</th>
                    <th>Keluhan</th>
                    <th>SLA</th>
                    <th>Status Dispatch</th>
                    <th>Teknisi</th>
                  </tr>
                  <tr>
                    <td>INC-9001</td>
                    <td>ATM-SBY-05</td>
                    <td>KCU Basuki Rahmat</td>
                    <td>Card Reader</td>
                    <td>High</td>
                    <td>Kartu tertelan</td>
                    <td>2 jam</td>
                    <td>On-Site</td>
                    <td>FLM Andi Pratama</td>
                  </tr>
                </table>
              </body>
            </html>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val batch = ExcelMasterParser.parseBytes(htmlXls, fileName = "rekap_master.xls")
        assertEquals("Excel HTML (.xls)", batch.sourceFormatLabel)
        assertEquals("Tabel", batch.sheetName)
        assertEquals(1, batch.drafts.size)
        val draft = batch.drafts.first()
        assertEquals("INC-9001", draft.ticketCode)
        assertEquals(120L, draft.slaTargetMinutes)
        assertEquals(ProblemDispatchStatus.ON_SITE, draft.excelDispatchStatus)
        assertEquals("FLM Andi Pratama", draft.excelFlmName)

        val members = listOf(
            TeamMember(id = "m_andi", linkedUid = "u_andi", displayName = "Andi Pratama", roleTitle = "FLM Area"),
        )
        val staging = ExcelMasterParser.stageWithFlmMatching("rekap_master.xls", batch, members)
        assertEquals("m_andi", staging.items.first().matchedMember?.id)

        val message = ExcelMasterParser.buildFlmDispatchPushMessage(
            teamName = "Tim FLM Surabaya",
            sourceLabel = "rekap_master.xls",
            problems = listOf(
                MasterProblem(
                    id = "p1",
                    ticketCode = "INC-9001",
                    terminalId = "ATM-SBY-05",
                    locationName = "KCU Basuki Rahmat",
                    severity = ProblemSeverity.HIGH.name,
                    problemSummary = "Kartu tertelan",
                    dispatchStatus = ProblemDispatchStatus.DISPATCHED.name,
                    assignedFlmName = "Andi Pratama",
                    slaTargetMinutes = 120L,
                )
            ),
        )
        assertTrue(message.contains("PUSH DISPATCH FLM - Tim FLM Surabaya"))
        assertTrue(message.contains("Engineer FLM: Andi Pratama"))
        assertTrue(message.contains("[INC-9001] ATM-SBY-05"))
    }

    private fun buildMinimalXlsx(
        sheetName: String,
        sharedStrings: List<String>,
        worksheetXml: String,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="$sheetName" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            val sstBody = sharedStrings.joinToString("") { str ->
                "<si><t>${escapeXml(str)}</t></si>"
            }
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">
                  $sstBody
                </sst>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(worksheetXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
