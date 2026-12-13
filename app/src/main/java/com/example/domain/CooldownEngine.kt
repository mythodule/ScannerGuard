package com.example.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ScanStatus(val wireValue: String) {
    APPROVED("APPROVED"),
    BLOCKED_COOLDOWN("BLOCKED_COOLDOWN"),
    OVERRIDE_APPROVED("OVERRIDE_APPROVED");

    val countsTowardCooldown: Boolean
        get() = this == APPROVED || this == OVERRIDE_APPROVED

    companion object {
        fun fromWire(value: String?): ScanStatus {
            return entries.firstOrNull { it.wireValue.equals(value?.trim(), ignoreCase = true) }
                ?: APPROVED
        }
    }
}

enum class ConnectionMode {
    LOCAL_ONLY,
    GOOGLE_OAUTH_SHEET,
    APPS_SCRIPT_BRIDGE
}

data class ScanRecord(
    val scanId: String,
    val membershipId: String,
    val timestampMs: Long,
    val timestampIso: String,
    val boothName: String,
    val crewEmail: String,
    val status: ScanStatus,
    val notes: String = "",
    val syncedToSheet: Boolean = false
)

sealed interface CooldownCheckResult {
    val membershipId: String
    val checkedAtMs: Long

    data class Approved(
        override val membershipId: String,
        override val checkedAtMs: Long,
        val previousApprovedCount: Int,
        val previousApprovedAtMs: Long?
    ) : CooldownCheckResult

    data class CooldownActive(
        override val membershipId: String,
        override val checkedAtMs: Long,
        val lastApprovedScan: ScanRecord,
        val cooldownMinutes: Int,
        val remainingMs: Long,
        val eligibleAtMs: Long,
        val totalApprovedCount: Int
    ) : CooldownCheckResult
}

object CooldownEngine {

    private val sheetUrlRegex = Regex("/spreadsheets/d/([a-zA-Z0-9-_]+)")
    private val sheetIdRegex = Regex("^[a-zA-Z0-9-_]{20,}$")

    fun normalizeMembershipId(raw: String): String {
        return raw.trim()
            .replace(Regex("\\s+"), " ")
            .uppercase(Locale.US)
    }

    fun evaluateScan(
        rawMembershipId: String,
        history: List<ScanRecord>,
        cooldownMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): CooldownCheckResult {
        val normalizedId = normalizeMembershipId(rawMembershipId)
        val safeCooldownMinutes = cooldownMinutes.coerceAtLeast(1)
        val cooldownMs = safeCooldownMinutes * 60_000L

        val approvedForMember = history
            .filter {
                normalizeMembershipId(it.membershipId) == normalizedId &&
                    it.status.countsTowardCooldown &&
                    it.timestampMs <= nowMs + 60_000L // tolerate minor clock skew
            }
            .sortedByDescending { it.timestampMs }

        val latestApproved = approvedForMember.firstOrNull()
        if (latestApproved == null) {
            return CooldownCheckResult.Approved(
                membershipId = normalizedId,
                checkedAtMs = nowMs,
                previousApprovedCount = 0,
                previousApprovedAtMs = null
            )
        }

        val elapsedMs = (nowMs - latestApproved.timestampMs).coerceAtLeast(0L)
        return if (elapsedMs < cooldownMs) {
            val remainingMs = cooldownMs - elapsedMs
            CooldownCheckResult.CooldownActive(
                membershipId = normalizedId,
                checkedAtMs = nowMs,
                lastApprovedScan = latestApproved,
                cooldownMinutes = safeCooldownMinutes,
                remainingMs = remainingMs,
                eligibleAtMs = latestApproved.timestampMs + cooldownMs,
                totalApprovedCount = approvedForMember.size
            )
        } else {
            CooldownCheckResult.Approved(
                membershipId = normalizedId,
                checkedAtMs = nowMs,
                previousApprovedCount = approvedForMember.size,
                previousApprovedAtMs = latestApproved.timestampMs
            )
        }
    }

    fun formatCountdown(remainingMs: Long): String {
        val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationLabel(minutes: Int): String {
        return when {
            minutes < 60 -> "${minutes}m"
            minutes % 60 == 0 -> "${minutes / 60}h"
            else -> "${minutes / 60}h ${minutes % 60}m"
        }
    }

    fun formatIsoUtc(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timestampMs))
    }

    fun formatLocalTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("h:mm:ss a", Locale.getDefault())
        return sdf.format(Date(timestampMs))
    }

    fun formatLocalDateTime(timestampMs: Long): String {
        val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        return sdf.format(Date(timestampMs))
    }

    fun parseIsoToEpochMs(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        val trimmed = iso.trim()
        trimmed.toLongOrNull()?.let { return it }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun extractSpreadsheetId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val urlMatch = sheetUrlRegex.find(trimmed)
        if (urlMatch != null) {
            return urlMatch.groupValues[1]
        }
        return if (sheetIdRegex.matches(trimmed)) trimmed else null
    }
}
