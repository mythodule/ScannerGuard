package com.example

import com.example.domain.CooldownCheckResult
import com.example.domain.CooldownEngine
import com.example.domain.ScanRecord
import com.example.domain.ScanStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CooldownEngineTest {

    @Test
    fun firstScan_isApproved() {
        val result = CooldownEngine.evaluateScan(
            rawMembershipId = "  mbr-1042 ",
            history = emptyList(),
            cooldownMinutes = 60,
            nowMs = 1_000_000L
        )
        assertTrue(result is CooldownCheckResult.Approved)
        val approved = result as CooldownCheckResult.Approved
        assertEquals("MBR-1042", approved.membershipId)
        assertEquals(0, approved.previousApprovedCount)
    }

    @Test
    fun scanWithinCooldownWindow_returnsCooldownActiveWithExactRemainingTime() {
        val lastScanMs = 1_000_000L
        val nowMs = lastScanMs + (25 * 60_000L) // 25m later
        val history = listOf(
            ScanRecord(
                scanId = "1",
                membershipId = "MBR-1042",
                timestampMs = lastScanMs,
                timestampIso = CooldownEngine.formatIsoUtc(lastScanMs),
                boothName = "Booth A",
                crewEmail = "crew@example.com",
                status = ScanStatus.APPROVED
            )
        )

        val result = CooldownEngine.evaluateScan(
            rawMembershipId = "mbr-1042",
            history = history,
            cooldownMinutes = 60,
            nowMs = nowMs
        )

        assertTrue(result is CooldownCheckResult.CooldownActive)
        val active = result as CooldownCheckResult.CooldownActive
        assertEquals(35 * 60_000L, active.remainingMs)
        assertEquals("35:00", CooldownEngine.formatCountdown(active.remainingMs))
    }

    @Test
    fun blockedAttempts_doNotResetRollingCooldownClock() {
        val approvedMs = 1_000_000L
        val blockedAttemptMs = approvedMs + (40 * 60_000L)
        val checkMs = approvedMs + (61 * 60_000L) // 61m after original approved scan

        val history = listOf(
            ScanRecord(
                scanId = "1",
                membershipId = "MBR-99",
                timestampMs = approvedMs,
                timestampIso = "",
                boothName = "Booth A",
                crewEmail = "",
                status = ScanStatus.APPROVED
            ),
            ScanRecord(
                scanId = "2",
                membershipId = "MBR-99",
                timestampMs = blockedAttemptMs,
                timestampIso = "",
                boothName = "Booth B",
                crewEmail = "",
                status = ScanStatus.BLOCKED_COOLDOWN
            )
        )

        val result = CooldownEngine.evaluateScan(
            rawMembershipId = "MBR-99",
            history = history,
            cooldownMinutes = 60,
            nowMs = checkMs
        )

        assertTrue(result is CooldownCheckResult.Approved)
        assertEquals(1, (result as CooldownCheckResult.Approved).previousApprovedCount)
    }

    @Test
    fun overrideApproved_resetsRollingCooldownClock() {
        val originalMs = 1_000_000L
        val overrideMs = originalMs + (20 * 60_000L)
        val checkMs = overrideMs + (10 * 60_000L) // 10m after override, 30m after original

        val history = listOf(
            ScanRecord(
                scanId = "1",
                membershipId = "VIP-1",
                timestampMs = originalMs,
                timestampIso = "",
                boothName = "Booth A",
                crewEmail = "",
                status = ScanStatus.APPROVED
            ),
            ScanRecord(
                scanId = "2",
                membershipId = "VIP-1",
                timestampMs = overrideMs,
                timestampIso = "",
                boothName = "Booth A",
                crewEmail = "",
                status = ScanStatus.OVERRIDE_APPROVED
            )
        )

        val result = CooldownEngine.evaluateScan(
            rawMembershipId = "VIP-1",
            history = history,
            cooldownMinutes = 60,
            nowMs = checkMs
        )

        assertTrue(result is CooldownCheckResult.CooldownActive)
        assertEquals(50 * 60_000L, (result as CooldownCheckResult.CooldownActive).remainingMs)
    }

    @Test
    fun extractSpreadsheetId_parsesFullGoogleSheetUrlAndRawId() {
        val url = "https://docs.google.com/spreadsheets/d/1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms/edit#gid=0"
        assertEquals(
            "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            CooldownEngine.extractSpreadsheetId(url)
        )
        assertEquals(
            "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
            CooldownEngine.extractSpreadsheetId("1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms")
        )
        assertNull(CooldownEngine.extractSpreadsheetId("not-valid"))
    }
}
