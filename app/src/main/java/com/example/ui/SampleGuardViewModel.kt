package com.example.ui

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ScanOutcome
import com.example.data.ScanRepository
import com.example.data.SheetSyncStatus
import com.example.data.local.SampleGuardDatabase
import com.example.data.prefs.BoothSettings
import com.example.data.prefs.BoothSettingsStore
import com.example.data.remote.AuthAttemptResult
import com.example.data.remote.GoogleAuthManager
import com.example.domain.CooldownCheckResult
import com.example.domain.CooldownEngine
import com.example.domain.ScanRecord
import com.example.util.ScannerFeedback
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface ScannerUiState {
    data object Ready : ScannerUiState
    data class Checking(val membershipId: String) : ScannerUiState
    data class Result(val outcome: ScanOutcome) : ScannerUiState
    data class Error(val message: String) : ScannerUiState
}

data class SheetSetupState(
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

class SampleGuardViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SampleGuardDatabase.getInstance(application)
    private val settingsStore = BoothSettingsStore(application)
    private val authManager = GoogleAuthManager()
    val repository = ScanRepository(
        dao = database.scanRecordDao(),
        settingsStore = settingsStore,
        authManager = authManager
    )

    val settings: StateFlow<BoothSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BoothSettings()
    )

    val allScans: StateFlow<List<ScanRecord>> = repository.allScansFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    val syncStatus: StateFlow<SheetSyncStatus> = repository.syncStatus
    val accessToken: StateFlow<String?> = authManager.accessToken

    private val _scannerState = MutableStateFlow<ScannerUiState>(ScannerUiState.Ready)
    val scannerState: StateFlow<ScannerUiState> = _scannerState.asStateFlow()

    private val _sheetSetupState = MutableStateFlow(SheetSetupState())
    val sheetSetupState: StateFlow<SheetSetupState> = _sheetSetupState.asStateFlow()

    private val _nowTickMs = MutableStateFlow(System.currentTimeMillis())
    val nowTickMs: StateFlow<Long> = _nowTickMs.asStateFlow()

    private val _pendingAuthIntent = MutableSharedFlow<PendingIntent>(extraBufferCapacity = 1)
    val pendingAuthIntent: SharedFlow<PendingIntent> = _pendingAuthIntent.asSharedFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private var autoResetJob: Job? = null
    private var lastCameraScanId: String? = null
    private var lastCameraScanTimeMs: Long = 0L

    init {
        startClockTicker()
        startRemotePollingLoop()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                _nowTickMs.value = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    private fun startRemotePollingLoop() {
        viewModelScope.launch {
            while (isActive) {
                val currentSettings = settingsStore.settingsFlow.first()
                if (currentSettings.isSheetConnected) {
                    repository.syncWithRemote()
                }
                delay(4_000L)
            }
        }
    }

    fun onCameraBarcodeDetected(rawValue: String) {
        val normalized = CooldownEngine.normalizeMembershipId(rawValue)
        if (normalized.isBlank()) return

        // Do not re-trigger while already checking or showing a result card
        if (_scannerState.value !is ScannerUiState.Ready) return

        val now = System.currentTimeMillis()
        if (normalized == lastCameraScanId && (now - lastCameraScanTimeMs) < 2_500L) {
            return
        }
        lastCameraScanId = normalized
        lastCameraScanTimeMs = now
        verifyMembershipId(normalized)
    }

    fun verifyMembershipId(rawId: String) {
        val normalized = CooldownEngine.normalizeMembershipId(rawId)
        if (normalized.isBlank()) {
            _scannerState.value = ScannerUiState.Error("Please enter or scan a valid Membership ID.")
            return
        }
        if (_scannerState.value is ScannerUiState.Checking) return

        autoResetJob?.cancel()
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Checking(normalized)
            try {
                val outcome = repository.evaluateAndRecordScan(normalized)
                _scannerState.value = ScannerUiState.Result(outcome)
                val prefs = settingsStore.settingsFlow.first()
                when (outcome.result) {
                    is CooldownCheckResult.Approved -> {
                        ScannerFeedback.playApproved(
                            getApplication(),
                            sound = prefs.soundEnabled,
                            haptic = prefs.hapticEnabled
                        )
                    }
                    is CooldownCheckResult.CooldownActive -> {
                        ScannerFeedback.playCooldownWarning(
                            getApplication(),
                            sound = prefs.soundEnabled,
                            haptic = prefs.hapticEnabled
                        )
                    }
                }
                scheduleAutoResetIfEnabled(prefs.autoResetSeconds)
            } catch (e: Exception) {
                _scannerState.value = ScannerUiState.Error(
                    e.localizedMessage ?: "Failed to verify Membership ID."
                )
            }
        }
    }

    fun scanFromGalleryImage(context: Context, imageUri: Uri) {
        autoResetJob?.cancel()
        viewModelScope.launch {
            _scannerState.value = ScannerUiState.Checking("Reading barcode from photo…")
            try {
                val image = InputImage.fromFilePath(context, imageUri)
                val options = BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                    .build()
                val scanner = BarcodeScanning.getClient(options)
                val barcodes = suspendCancellableCoroutine<List<Barcode>> { cont ->
                    scanner.process(image)
                        .addOnSuccessListener { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                        .addOnFailureListener { exc ->
                            if (cont.isActive) cont.resumeWithException(exc)
                        }
                }
                scanner.close()

                val rawValue = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                    ?: barcodes.firstOrNull { !it.displayValue.isNullOrBlank() }?.displayValue

                if (rawValue.isNullOrBlank()) {
                    _scannerState.value = ScannerUiState.Ready
                    _toastMessages.tryEmit("No barcode or QR code found in that image.")
                } else {
                    _scannerState.value = ScannerUiState.Ready
                    verifyMembershipId(rawValue)
                }
            } catch (e: Exception) {
                _scannerState.value = ScannerUiState.Ready
                _toastMessages.tryEmit(
                    e.localizedMessage ?: "Could not decode barcode from selected photo."
                )
            }
        }
    }

    fun grantCrewOverride(membershipId: String, reason: String) {
        autoResetJob?.cancel()
        viewModelScope.launch {
            try {
                val record = repository.recordCrewOverride(membershipId, reason)
                val outcome = ScanOutcome(
                    result = CooldownCheckResult.Approved(
                        membershipId = record.membershipId,
                        checkedAtMs = record.timestampMs,
                        previousApprovedCount = 1,
                        previousApprovedAtMs = record.timestampMs
                    ),
                    createdRecord = record,
                    syncedToRemote = record.syncedToSheet,
                    remoteCheckedBeforeDecision = true,
                    syncNote = "Crew override applied"
                )
                _scannerState.value = ScannerUiState.Result(outcome)
                val prefs = settingsStore.settingsFlow.first()
                ScannerFeedback.playApproved(
                    getApplication(),
                    sound = prefs.soundEnabled,
                    haptic = prefs.hapticEnabled
                )
                scheduleAutoResetIfEnabled(prefs.autoResetSeconds)
            } catch (e: Exception) {
                _toastMessages.tryEmit(e.localizedMessage ?: "Failed to record crew override.")
            }
        }
    }

    fun resetScannerToReady() {
        autoResetJob?.cancel()
        _scannerState.value = ScannerUiState.Ready
    }

    private fun scheduleAutoResetIfEnabled(seconds: Int) {
        if (seconds <= 0) return
        autoResetJob = viewModelScope.launch {
            delay(seconds * 1_000L)
            _scannerState.value = ScannerUiState.Ready
        }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            val ok = repository.syncWithRemote()
            if (ok) {
                _toastMessages.tryEmit("Google Sheet synced.")
            }
        }
    }

    fun authorizeGoogleSheets(activity: Activity) {
        viewModelScope.launch {
            _sheetSetupState.value = SheetSetupState(isBusy = true, message = "Connecting to Google…")
            when (val res = authManager.requestSheetsAuthorization(activity)) {
                is AuthAttemptResult.Authorized -> {
                    val email = repository.fetchUserEmail(res.accessToken)
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = if (email != null) "Authorized as $email" else "Google Sheets authorized!"
                    )
                    repository.syncWithRemote()
                }
                is AuthAttemptResult.NeedsResolution -> {
                    _sheetSetupState.value = SheetSetupState(isBusy = true, message = "Complete Google consent…")
                    _pendingAuthIntent.tryEmit(res.pendingIntent)
                }
                is AuthAttemptResult.Failed -> {
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = res.message,
                        isError = true
                    )
                }
            }
        }
    }

    fun onGoogleAuthIntentResult(data: Intent?) {
        viewModelScope.launch {
            when (val res = authManager.handleAuthorizationIntentResult(getApplication(), data)) {
                is AuthAttemptResult.Authorized -> {
                    val email = repository.fetchUserEmail(res.accessToken)
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = if (email != null) "Authorized as $email" else "Google Sheets authorized!"
                    )
                    repository.syncWithRemote()
                }
                is AuthAttemptResult.Failed -> {
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = res.message,
                        isError = true
                    )
                }
                is AuthAttemptResult.NeedsResolution -> Unit
            }
        }
    }

    fun createNewSampleGuardSheet(title: String) {
        val token = authManager.currentToken
        if (token.isNullOrBlank()) {
            _sheetSetupState.value = SheetSetupState(
                isBusy = false,
                message = "Please authorize Google Account first.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _sheetSetupState.value = SheetSetupState(isBusy = true, message = "Creating Google Sheet…")
            repository.createSampleGuardSheet(title, token)
                .onSuccess { meta ->
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = "Connected to new sheet \"${meta.properties?.title ?: title}\""
                    )
                }
                .onFailure { err ->
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = err.localizedMessage ?: "Failed to create Google Sheet.",
                        isError = true
                    )
                }
        }
    }

    fun connectExistingSheet(urlOrId: String, tabName: String) {
        val token = authManager.currentToken
        if (token.isNullOrBlank()) {
            _sheetSetupState.value = SheetSetupState(
                isBusy = false,
                message = "Please authorize Google Account first.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            _sheetSetupState.value = SheetSetupState(isBusy = true, message = "Verifying Google Sheet…")
            repository.connectExistingGoogleSheet(urlOrId, tabName, token)
                .onSuccess { meta ->
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = "Connected to \"${meta.properties?.title ?: meta.spreadsheetId}\""
                    )
                }
                .onFailure { err ->
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = err.localizedMessage ?: "Could not access that Google Sheet.",
                        isError = true
                    )
                }
        }
    }

    fun connectAppsScriptBridge(url: String, label: String) {
        viewModelScope.launch {
            _sheetSetupState.value = SheetSetupState(isBusy = true, message = "Testing Booth Bridge URL…")
            repository.connectAppsScriptBridge(url, label)
                .onSuccess {
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = "Connected to Booth Bridge Google Sheet!"
                    )
                }
                .onFailure { err ->
                    _sheetSetupState.value = SheetSetupState(
                        isBusy = false,
                        message = err.localizedMessage ?: "Failed to connect to Booth Bridge.",
                        isError = true
                    )
                }
        }
    }

    fun disconnectSheet() {
        viewModelScope.launch {
            repository.disconnectRemoteSheet()
            authManager.clearToken()
            _sheetSetupState.value = SheetSetupState(message = "Switched to Local Device Mode.")
        }
    }

    fun updateCooldownMinutes(minutes: Int) {
        viewModelScope.launch { settingsStore.updateCooldownMinutes(minutes) }
    }

    fun updateBoothName(name: String) {
        viewModelScope.launch { settingsStore.updateBoothName(name) }
    }

    fun updateLogBlockedAttempts(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateLogBlockedAttempts(enabled) }
    }

    fun updateSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateSoundEnabled(enabled) }
    }

    fun updateHapticEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateHapticEnabled(enabled) }
    }

    fun updateAutoResetSeconds(seconds: Int) {
        viewModelScope.launch { settingsStore.updateAutoResetSeconds(seconds) }
    }

    fun updateDarkTheme(dark: Boolean) {
        viewModelScope.launch { settingsStore.updateDarkTheme(dark) }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearLocalHistory()
            _toastMessages.tryEmit("Local scan cache cleared.")
        }
    }
}
