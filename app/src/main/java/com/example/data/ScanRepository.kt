package com.example.data

import com.example.data.local.ScanRecordDao
import com.example.data.local.ScanRecordEntity
import com.example.data.prefs.BoothSettings
import com.example.data.prefs.BoothSettingsStore
import com.example.data.remote.AppsScriptBridgeClient
import com.example.data.remote.BridgeAppendRequest
import com.example.data.remote.CreateSpreadsheetRequest
import com.example.data.remote.GoogleAuthManager
import com.example.data.remote.GoogleSheetsService
import com.example.data.remote.GoogleUserInfoService
import com.example.data.remote.SheetDto
import com.example.data.remote.SheetPropertiesDto
import com.example.data.remote.SpreadsheetMetadataDto
import com.example.data.remote.SpreadsheetPropertiesDto
import com.example.data.remote.ValueRangeDto
import com.example.domain.ConnectionMode
import com.example.domain.CooldownCheckResult
import com.example.domain.CooldownEngine
import com.example.domain.ScanRecord
import com.example.domain.ScanStatus
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface SheetSyncStatus {
    data object LocalOnly : SheetSyncStatus
    data object Syncing : SheetSyncStatus
    data class LiveSynced(val lastSyncMs: Long, val remoteRowCount: Int) : SheetSyncStatus
    data class NeedsReauth(val message: String) : SheetSyncStatus
    data class SyncError(val message: String, val lastSyncMs: Long? = null) : SheetSyncStatus
}

data class ScanOutcome(
    val result: CooldownCheckResult,
    val createdRecord: ScanRecord?,
    val syncedToRemote: Boolean,
    val remoteCheckedBeforeDecision: Boolean,
    val syncNote: String? = null
)

class ScanRepository(
    private val dao: ScanRecordDao,
    private val settingsStore: BoothSettingsStore,
    val authManager: GoogleAuthManager
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    private val sheetsService: GoogleSheetsService = Retrofit.Builder()
        .baseUrl("https://sheets.googleapis.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleSheetsService::class.java)

    private val userInfoService: GoogleUserInfoService = Retrofit.Builder()
        .baseUrl("https://www.googleapis.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleUserInfoService::class.java)

    val bridgeClient = AppsScriptBridgeClient(okHttpClient, moshi)

    private val _syncStatus = MutableStateFlow<SheetSyncStatus>(SheetSyncStatus.LocalOnly)
    val syncStatus: StateFlow<SheetSyncStatus> = _syncStatus.asStateFlow()

    val settingsFlow: Flow<BoothSettings> = settingsStore.settingsFlow

    val allScansFlow: Flow<List<ScanRecord>> = dao.observeAllScans().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun fetchUserEmail(accessToken: String): String? {
        return runCatching {
            userInfoService.getUserInfo("Bearer $accessToken").email
        }.getOrNull()?.also { email ->
            settingsStore.setConnectedUserEmail(email)
        }
    }

    suspend fun createSampleGuardSheet(title: String, accessToken: String): Result<SpreadsheetMetadataDto> {
        return runCatching {
            val cleanTitle = title.trim().ifBlank { "SampleGuard Booth Database" }
            val bearer = "Bearer $accessToken"
            val created = sheetsService.createSpreadsheet(
                bearerToken = bearer,
                request = CreateSpreadsheetRequest(
                    properties = SpreadsheetPropertiesDto(title = cleanTitle),
                    sheets = listOf(
                        SheetDto(SheetPropertiesDto(title = DEFAULT_TAB_NAME))
                    )
                )
            )
            val tabName = created.sheets?.firstOrNull()?.properties?.title ?: DEFAULT_TAB_NAME
            ensureHeaders(bearer, created.spreadsheetId, tabName)
            val email = fetchUserEmail(accessToken)
            settingsStore.setGoogleOAuthSheet(
                spreadsheetId = created.spreadsheetId,
                spreadsheetTitle = created.properties?.title ?: cleanTitle,
                sheetTabName = tabName,
                userEmail = email
            )
            syncWithRemote()
            created
        }
    }

    suspend fun connectExistingGoogleSheet(
        urlOrId: String,
        preferredTabName: String,
        accessToken: String
    ): Result<SpreadsheetMetadataDto> {
        return runCatching {
            val sheetId = CooldownEngine.extractSpreadsheetId(urlOrId)
                ?: throw IllegalArgumentException("Could not find a valid Google Sheet ID in that URL or ID.")
            val bearer = "Bearer $accessToken"
            val meta = sheetsService.getSpreadsheetMetadata(bearer, sheetId)
            val availableTabs = meta.sheets?.mapNotNull { it.properties?.title }.orEmpty()
            val tabName = when {
                preferredTabName.isNotBlank() && availableTabs.any { it.equals(preferredTabName, ignoreCase = true) } ->
                    availableTabs.first { it.equals(preferredTabName, ignoreCase = true) }
                availableTabs.any { it.equals(DEFAULT_TAB_NAME, ignoreCase = true) } ->
                    availableTabs.first { it.equals(DEFAULT_TAB_NAME, ignoreCase = true) }
                availableTabs.isNotEmpty() -> availableTabs.first()
                else -> DEFAULT_TAB_NAME
            }
            ensureHeaders(bearer, meta.spreadsheetId, tabName)
            val email = fetchUserEmail(accessToken)
            settingsStore.setGoogleOAuthSheet(
                spreadsheetId = meta.spreadsheetId,
                spreadsheetTitle = meta.properties?.title ?: "SampleGuard Sheet",
                sheetTabName = tabName,
                userEmail = email
            )
            syncWithRemote()
            meta
        }
    }

    suspend fun connectAppsScriptBridge(url: String, label: String): Result<Unit> {
        return runCatching {
            val validUrl = bridgeClient.validateBridgeUrl(url).getOrThrow()
            val response = bridgeClient.fetchRows(validUrl)
            if (!response.ok && response.error != null) {
                throw IllegalStateException(response.error)
            }
            settingsStore.setAppsScriptBridge(
                url = validUrl,
                label = response.sheetTitle ?: label.ifBlank { "Booth Bridge Sheet" }
            )
            syncWithRemote()
        }
    }

    suspend fun disconnectRemoteSheet() {
        settingsStore.disconnectSheet()
        _syncStatus.value = SheetSyncStatus.LocalOnly
    }

    private suspend fun ensureHeaders(bearer: String, spreadsheetId: String, tabName: String) {
        val existing = runCatching {
            sheetsService.getValues(bearer, spreadsheetId, "$tabName!A1:H1")
        }.getOrNull()
        val firstRow = existing?.values?.firstOrNull().orEmpty()
        if (firstRow.isEmpty()) {
            sheetsService.updateValues(
                bearerToken = bearer,
                spreadsheetId = spreadsheetId,
                range = "$tabName!A1:H1",
                body = ValueRangeDto(values = listOf(SHEET_HEADERS))
            )
        }
    }

    suspend fun syncWithRemote(): Boolean {
        val settings = settingsStore.settingsFlow.first()
        if (!settings.isSheetConnected) {
            _syncStatus.value = SheetSyncStatus.LocalOnly
            return false
        }

        _syncStatus.value = SheetSyncStatus.Syncing
        return try {
            when (settings.connectionMode) {
                ConnectionMode.GOOGLE_OAUTH_SHEET -> {
                    val token = authManager.currentToken
                    if (token.isNullOrBlank()) {
                        _syncStatus.value = SheetSyncStatus.NeedsReauth(
                            "Tap Reconnect Google to refresh your Google Sheets session."
                        )
                        return false
                    }
                    val bearer = "Bearer $token"
                    flushPendingOAuthRows(bearer, settings.spreadsheetId, settings.sheetTabName)
                    val remoteRows = pullOAuthRows(bearer, settings.spreadsheetId, settings.sheetTabName)
                    if (remoteRows.isNotEmpty()) {
                        dao.upsertAll(remoteRows.map { ScanRecordEntity.fromDomain(it) })
                    }
                    _syncStatus.value = SheetSyncStatus.LiveSynced(
                        lastSyncMs = System.currentTimeMillis(),
                        remoteRowCount = remoteRows.size
                    )
                    true
                }

                ConnectionMode.APPS_SCRIPT_BRIDGE -> {
                    flushPendingBridgeRows(settings.appsScriptUrl)
                    val response = bridgeClient.fetchRows(settings.appsScriptUrl)
                    val remoteRows = parseSheetRows(response.rows.orEmpty())
                    if (remoteRows.isNotEmpty()) {
                        dao.upsertAll(remoteRows.map { ScanRecordEntity.fromDomain(it) })
                    }
                    _syncStatus.value = SheetSyncStatus.LiveSynced(
                        lastSyncMs = System.currentTimeMillis(),
                        remoteRowCount = remoteRows.size
                    )
                    true
                }

                ConnectionMode.LOCAL_ONLY -> {
                    _syncStatus.value = SheetSyncStatus.LocalOnly
                    false
                }
            }
        } catch (e: Exception) {
            val prevSync = (_syncStatus.value as? SheetSyncStatus.LiveSynced)?.lastSyncMs
            _syncStatus.value = SheetSyncStatus.SyncError(
                message = e.localizedMessage ?: "Unable to reach Google Sheet.",
                lastSyncMs = prevSync
            )
            false
        }
    }

    suspend fun evaluateAndRecordScan(rawMembershipId: String): ScanOutcome {
        val normalizedId = CooldownEngine.normalizeMembershipId(rawMembershipId)
        require(normalizedId.isNotBlank()) { "Membership ID cannot be empty." }

        val settings = settingsStore.settingsFlow.first()
        var remoteChecked = false
        var syncNote: String? = null

        // Real-time pre-decision pull from Google Sheet so other crew phones' scans are enforced immediately
        if (settings.isSheetConnected) {
            remoteChecked = syncWithRemote()
            if (!remoteChecked) {
                syncNote = "Checked local booth cache (remote sheet unreachable)"
            }
        }

        val nowMs = System.currentTimeMillis()
        val history = dao.getScansForMember(normalizedId).map { it.toDomain() }
        val evaluation = CooldownEngine.evaluateScan(
            rawMembershipId = normalizedId,
            history = history,
            cooldownMinutes = settings.cooldownMinutes,
            nowMs = nowMs
        )

        var createdRecord: ScanRecord? = null
        var syncedToRemote = false

        when (evaluation) {
            is CooldownCheckResult.Approved -> {
                val record = buildRecord(
                    membershipId = normalizedId,
                    timestampMs = nowMs,
                    settings = settings,
                    status = ScanStatus.APPROVED,
                    notes = if (evaluation.previousApprovedCount > 0) {
                        "Repeat visit #${evaluation.previousApprovedCount + 1}"
                    } else {
                        "First booth scan"
                    }
                )
                dao.upsert(ScanRecordEntity.fromDomain(record))
                syncedToRemote = pushSingleRecord(record, settings)
                if (syncedToRemote) {
                    dao.markSynced(record.scanId)
                }
                createdRecord = record.copy(syncedToSheet = syncedToRemote)
            }

            is CooldownCheckResult.CooldownActive -> {
                if (settings.logBlockedAttempts) {
                    val blockedRecord = buildRecord(
                        membershipId = normalizedId,
                        timestampMs = nowMs,
                        settings = settings,
                        status = ScanStatus.BLOCKED_COOLDOWN,
                        notes = "Blocked (${CooldownEngine.formatCountdown(evaluation.remainingMs)} remaining)"
                    )
                    dao.upsert(ScanRecordEntity.fromDomain(blockedRecord))
                    syncedToRemote = pushSingleRecord(blockedRecord, settings)
                    if (syncedToRemote) {
                        dao.markSynced(blockedRecord.scanId)
                    }
                    createdRecord = blockedRecord.copy(syncedToSheet = syncedToRemote)
                }
            }
        }

        return ScanOutcome(
            result = evaluation,
            createdRecord = createdRecord,
            syncedToRemote = syncedToRemote,
            remoteCheckedBeforeDecision = remoteChecked,
            syncNote = syncNote
        )
    }

    suspend fun recordCrewOverride(membershipId: String, reason: String): ScanRecord {
        val settings = settingsStore.settingsFlow.first()
        val nowMs = System.currentTimeMillis()
        val normalizedId = CooldownEngine.normalizeMembershipId(membershipId)
        val record = buildRecord(
            membershipId = normalizedId,
            timestampMs = nowMs,
            settings = settings,
            status = ScanStatus.OVERRIDE_APPROVED,
            notes = reason.ifBlank { "Crew manual override" }
        )
        dao.upsert(ScanRecordEntity.fromDomain(record))
        val pushed = pushSingleRecord(record, settings)
        if (pushed) {
            dao.markSynced(record.scanId)
        }
        return record.copy(syncedToSheet = pushed)
    }

    suspend fun clearLocalHistory() {
        dao.clearAll()
    }

    private fun buildRecord(
        membershipId: String,
        timestampMs: Long,
        settings: BoothSettings,
        status: ScanStatus,
        notes: String
    ): ScanRecord {
        return ScanRecord(
            scanId = UUID.randomUUID().toString(),
            membershipId = membershipId,
            timestampMs = timestampMs,
            timestampIso = CooldownEngine.formatIsoUtc(timestampMs),
            boothName = settings.boothName,
            crewEmail = settings.connectedUserEmail.ifBlank { "local-crew" },
            status = status,
            notes = notes,
            syncedToSheet = false
        )
    }

    private suspend fun pushSingleRecord(record: ScanRecord, settings: BoothSettings): Boolean {
        if (!settings.isSheetConnected) return false
        return runCatching {
            when (settings.connectionMode) {
                ConnectionMode.GOOGLE_OAUTH_SHEET -> {
                    val token = authManager.currentToken ?: return false
                    sheetsService.appendValues(
                        bearerToken = "Bearer $token",
                        spreadsheetId = settings.spreadsheetId,
                        range = "${settings.sheetTabName}!A:H",
                        body = ValueRangeDto(values = listOf(recordToSheetRow(record)))
                    )
                    true
                }

                ConnectionMode.APPS_SCRIPT_BRIDGE -> {
                    val resp = bridgeClient.appendRow(
                        settings.appsScriptUrl,
                        BridgeAppendRequest(
                            scanId = record.scanId,
                            membershipId = record.membershipId,
                            timestampIso = record.timestampIso,
                            timestampMs = record.timestampMs,
                            boothName = record.boothName,
                            crewEmail = record.crewEmail,
                            status = record.status.wireValue,
                            notes = record.notes
                        )
                    )
                    resp.ok
                }

                ConnectionMode.LOCAL_ONLY -> false
            }
        }.getOrDefault(false)
    }

    private suspend fun pullOAuthRows(
        bearer: String,
        spreadsheetId: String,
        tabName: String
    ): List<ScanRecord> {
        val result = sheetsService.getValues(bearer, spreadsheetId, "$tabName!A1:H")
        return parseSheetRows(result.values.orEmpty())
    }

    private suspend fun flushPendingOAuthRows(
        bearer: String,
        spreadsheetId: String,
        tabName: String
    ) {
        val unsynced = dao.getUnsyncedScans()
        if (unsynced.isEmpty()) return
        val rows = unsynced.map { recordToSheetRow(it.toDomain()) }
        sheetsService.appendValues(
            bearerToken = bearer,
            spreadsheetId = spreadsheetId,
            range = "$tabName!A:H",
            body = ValueRangeDto(values = rows)
        )
        unsynced.forEach { dao.markSynced(it.scanId) }
    }

    private suspend fun flushPendingBridgeRows(bridgeUrl: String) {
        val unsynced = dao.getUnsyncedScans()
        for (entity in unsynced) {
            val rec = entity.toDomain()
            val resp = bridgeClient.appendRow(
                bridgeUrl,
                BridgeAppendRequest(
                    scanId = rec.scanId,
                    membershipId = rec.membershipId,
                    timestampIso = rec.timestampIso,
                    timestampMs = rec.timestampMs,
                    boothName = rec.boothName,
                    crewEmail = rec.crewEmail,
                    status = rec.status.wireValue,
                    notes = rec.notes
                )
            )
            if (resp.ok) {
                dao.markSynced(rec.scanId)
            }
        }
    }

    private fun recordToSheetRow(record: ScanRecord): List<String> = listOf(
        record.scanId,
        record.membershipId,
        record.timestampIso,
        record.timestampMs.toString(),
        record.boothName,
        record.crewEmail,
        record.status.wireValue,
        record.notes
    )

    private fun parseSheetRows(rows: List<List<String>>): List<ScanRecord> {
        if (rows.isEmpty()) return emptyList()
        return rows.mapIndexedNotNull { idx, row ->
            if (idx == 0 && row.getOrNull(0)?.equals("ScanID", ignoreCase = true) == true) {
                return@mapIndexedNotNull null
            }
            val membershipId = row.getOrNull(1)?.trim().orEmpty()
            if (membershipId.isBlank()) return@mapIndexedNotNull null
            val scanId = row.getOrNull(0)?.trim().takeUnless { it.isNullOrBlank() }
                ?: "sheet_${idx}_${membershipId}"
            val iso = row.getOrNull(2)?.trim().orEmpty()
            val parsedMs = row.getOrNull(3)?.trim()?.toLongOrNull()
                ?: CooldownEngine.parseIsoToEpochMs(iso)
                ?: return@mapIndexedNotNull null
            val boothName = row.getOrNull(4)?.trim().orEmpty().ifBlank { "Crew Phone" }
            val crewEmail = row.getOrNull(5)?.trim().orEmpty()
            val status = ScanStatus.fromWire(row.getOrNull(6))
            val notes = row.getOrNull(7)?.trim().orEmpty()
            ScanRecord(
                scanId = scanId,
                membershipId = CooldownEngine.normalizeMembershipId(membershipId),
                timestampMs = parsedMs,
                timestampIso = iso.ifBlank { CooldownEngine.formatIsoUtc(parsedMs) },
                boothName = boothName,
                crewEmail = crewEmail,
                status = status,
                notes = notes,
                syncedToSheet = true
            )
        }
    }

    companion object {
        const val DEFAULT_TAB_NAME = "Scans"
        val SHEET_HEADERS = listOf(
            "ScanID",
            "MembershipID",
            "TimestampISO",
            "TimestampMs",
            "BoothName",
            "CrewEmail",
            "Status",
            "Notes"
        )
    }
}
