package com.example.data.remote

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface AuthAttemptResult {
    data class Authorized(val accessToken: String) : AuthAttemptResult
    data class NeedsResolution(val pendingIntent: PendingIntent) : AuthAttemptResult
    data class Failed(val message: String) : AuthAttemptResult
}

class GoogleAuthManager {

    private val _accessToken = MutableStateFlow<String?>(null)
    val accessToken: StateFlow<String?> = _accessToken.asStateFlow()

    val currentToken: String?
        get() = _accessToken.value

    suspend fun requestSheetsAuthorization(activity: Activity): AuthAttemptResult {
        return try {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(
                    listOf(
                        Scope(SCOPE_SHEETS),
                        Scope(SCOPE_DRIVE_FILE),
                        Scope(SCOPE_USER_EMAIL)
                    )
                )
                .build()

            val result = suspendCancellableCoroutine { cont ->
                Identity.getAuthorizationClient(activity)
                    .authorize(request)
                    .addOnSuccessListener { authResult ->
                        if (cont.isActive) cont.resume(authResult)
                    }
                    .addOnFailureListener { exc ->
                        if (cont.isActive) cont.resumeWithException(exc)
                    }
            }

            val pendingIntent = result.pendingIntent
            val token = result.accessToken
            when {
                result.hasResolution() && pendingIntent != null -> {
                    AuthAttemptResult.NeedsResolution(pendingIntent)
                }
                !token.isNullOrBlank() -> {
                    _accessToken.value = token
                    AuthAttemptResult.Authorized(token)
                }
                else -> {
                    AuthAttemptResult.Failed("Google authorization did not return an access token.")
                }
            }
        } catch (e: Exception) {
            AuthAttemptResult.Failed(
                e.localizedMessage ?: "Google Sign-In / Play Services unavailable on this device."
            )
        }
    }

    fun handleAuthorizationIntentResult(context: Context, data: Intent?): AuthAttemptResult {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                _accessToken.value = token
                AuthAttemptResult.Authorized(token)
            } else {
                AuthAttemptResult.Failed("Authorization completed without an access token.")
            }
        } catch (e: Exception) {
            AuthAttemptResult.Failed(e.localizedMessage ?: "Google authorization was cancelled.")
        }
    }

    fun clearToken() {
        _accessToken.value = null
    }

    companion object {
        const val SCOPE_SHEETS = "https://www.googleapis.com/auth/spreadsheets"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_USER_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    }
}
