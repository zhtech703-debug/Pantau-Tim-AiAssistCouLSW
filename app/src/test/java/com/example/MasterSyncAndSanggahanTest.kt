package com.example

import com.example.data.model.MasterProblem
import com.example.data.model.ProblemDispatchStatus
import com.example.data.model.ProblemResolutionCode
import com.example.data.model.ProblemSeverity
import com.example.data.model.SanggahanStatus
import com.example.data.sync.MasterDataSyncClient
import com.example.data.sync.MasterRecapFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MasterSyncAndSanggahanTest {

    @Test
    fun `parseMasterPayload parses wrapped JSON problems and skips invalid rows`() {
        val json = """
            {
              "problems": [
                {
                  "ticketCode": "INC-1001",
                  "terminalId": "ATM-JKT-01",
                  "locationName": "Cabang Sudirman",
                  "category": "Cash Dispenser",
                  "severity": "CRITICAL",
                  "problemSummary": "Dispenser error kode 402",
                  "slaTargetMinutes": 90
                },
                {
                  "ticketCode": "X",
                  "terminalId": "",
                  "problemSummary": "Kurang lengkap"
                }
              ]
            }
        """.trimIndent()

        val batch = MasterDataSyncClient.parseMasterPayload(json, nowMillis = 1_700_000_000_000L)
        assertEquals(1, batch.drafts.size)
        assertEquals(1, batch.skippedCount)

        val item = batch.drafts.first()
        assertEquals("INC-1001", item.ticketCode)
        assertEquals("ATM-JKT-01", item.terminalId)
        assertEquals("Cabang Sudirman", item.locationName)
        assertEquals(ProblemSeverity.CRITICAL, item.severity)
        assertEquals(90L, item.slaTargetMinutes)
    }

    @Test
    fun `parseMasterPayload parses CSV with header and semicolon or comma delimiters`() {
        val csv = """
            ticketCode,terminalId,locationName,category,severity,problemSummary,slaTargetMinutes
            INC-2001,ATM-BDG-08,"Plaza Dago, Lt 1",Network,HIGH,"Link VSAT terputus",120
            INC-2002;EDC-SBY-12;Tunjungan;Power;LOW;Adaptor tidak stabil;180
            BADROW
        """.trimIndent()

        val batch = MasterDataSyncClient.parseMasterPayload(csv, nowMillis = 1_700_000_000_000L)
        assertEquals(2, batch.drafts.size)
        assertEquals(1, batch.skippedCount)
        assertEquals("Plaza Dago, Lt 1", batch.drafts[0].locationName)
        assertEquals(ProblemSeverity.HIGH, batch.drafts[0].severity)
        assertEquals("EDC-SBY-12", batch.drafts[1].terminalId)
        assertEquals(180L, batch.drafts[1].slaTargetMinutes)
    }

    @Test
    fun `computeSanggahanRecap aggregates SLA and dispute counts accurately`() {
        val problems = listOf(
            MasterProblem(
                id = "prob_1",
                ticketCode = "INC-001",
                terminalId = "ATM-01",
                locationName = "Jakarta",
                dispatchStatus = ProblemDispatchStatus.CLOSED.name,
                slaTargetMinutes = 120L,
                elapsedMinutes = 80L,
                resolutionCode = ProblemResolutionCode.RESOLVED_FLM.name,
                sanggahanEligible = false,
                sanggahanStatus = SanggahanStatus.NONE.name,
            ),
            MasterProblem(
                id = "prob_2",
                ticketCode = "INC-002",
                terminalId = "ATM-02",
                locationName = "Bandung",
                dispatchStatus = ProblemDispatchStatus.CLOSED.name,
                slaTargetMinutes = 120L,
                elapsedMinutes = 165L,
                resolutionCode = ProblemResolutionCode.POWER_OUTAGE_PLN.name,
                sanggahanEligible = true,
                sanggahanStatus = SanggahanStatus.SUBMITTED.name,
                sanggahanReason = "Padam PLN area Bandung Utara",
                evidenceRef = "BA-PLN-002",
            ),
            MasterProblem(
                id = "prob_3",
                ticketCode = "INC-003",
                terminalId = "ATM-03",
                locationName = "Surabaya",
                dispatchStatus = ProblemDispatchStatus.CLOSED.name,
                slaTargetMinutes = 120L,
                elapsedMinutes = 150L,
                resolutionCode = ProblemResolutionCode.ACCESS_DENIED_SITE.name,
                sanggahanEligible = true,
                sanggahanStatus = SanggahanStatus.APPROVED.name,
            ),
            MasterProblem(
                id = "prob_4",
                ticketCode = "INC-004",
                terminalId = "ATM-04",
                locationName = "Medan",
                dispatchStatus = ProblemDispatchStatus.DISPATCHED.name,
                slaTargetMinutes = 120L,
                openedAtMillis = 1_000_000L,
            ),
        )

        val recap = MasterRecapFormatter.computeSanggahanRecap(problems)
        assertEquals(4, recap.totalProblems)
        assertEquals(3, recap.closedCount)
        assertEquals(1, recap.dispatchedCount)
        assertEquals(1, recap.closedWithinSlaCount)
        assertEquals(2, recap.closedBreachedSlaCount)
        assertEquals(2, recap.sanggahanEligibleCount)
        assertEquals(1, recap.submittedCount)
        assertEquals(1, recap.approvedCount)
        assertEquals(1, recap.resolutionBreakdown[ProblemResolutionCode.POWER_OUTAGE_PLN])

        val csv = MasterRecapFormatter.buildSanggahanCsv("Tim Operasional", problems)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("INC-002"))
        assertTrue(csv.contains("Listrik Padam / PLN"))
        assertTrue(csv.contains("BA-PLN-002"))

        val report = MasterRecapFormatter.buildSanggahanShareReport("Tim Operasional", recap, problems)
        assertTrue(report.contains("REKAP DATA SANGGAHAN & SLA FLM - Tim Operasional"))
        assertTrue(report.contains("INC-002"))
        assertFalse(report.contains("1. [INC-001]"))
    }

    @Test
    fun `master problem SLA elapsed time respects open and closed states`() {
        val openProblem = MasterProblem(
            dispatchStatus = ProblemDispatchStatus.DISPATCHED.name,
            slaTargetMinutes = 60L,
            openedAtMillis = 1_000_000L,
        )
        assertEquals(70L, openProblem.currentElapsedMinutes(nowMillis = 1_000_000L + 70L * 60_000L))
        assertTrue(openProblem.hasExceededSla(nowMillis = 1_000_000L + 70L * 60_000L))
        assertFalse(openProblem.hasExceededSla(nowMillis = 1_000_000L + 45L * 60_000L))

        val closedProblem = MasterProblem(
            dispatchStatus = ProblemDispatchStatus.CLOSED.name,
            slaTargetMinutes = 60L,
            elapsedMinutes = 42L,
            openedAtMillis = 1_000_000L,
        )
        assertEquals(42L, closedProblem.currentElapsedMinutes(nowMillis = 1_000_000L + 500L * 60_000L))
        assertFalse(closedProblem.hasExceededSla(nowMillis = 1_000_000L + 500L * 60_000L))
    }
}
