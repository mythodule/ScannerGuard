package com.example.data.remote

import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetAddress

class AppsScriptBridgeClient(
    private val okHttpClient: OkHttpClient,
    private val moshi: Moshi
) {
    private val responseAdapter = moshi.adapter(BridgeResponseDto::class.java)
    private val appendAdapter = moshi.adapter(BridgeAppendRequest::class.java)

    fun validateBridgeUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid HTTPS URL."))
        if (parsed.scheme != "https") {
            return Result.failure(IllegalArgumentException("Bridge URL must use HTTPS."))
        }
        val host = parsed.host.lowercase()
        if (host == "localhost" || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Local network hosts are not allowed."))
        }
        val isPrivateIp = runCatching {
            val addr = InetAddress.getByName(host)
            addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
        if (isPrivateIp) {
            return Result.failure(IllegalArgumentException("Private IP addresses are not allowed."))
        }
        return Result.success(trimmed)
    }

    suspend fun fetchRows(bridgeUrl: String): BridgeResponseDto = withContext(Dispatchers.IO) {
        val validUrl = validateBridgeUrl(bridgeUrl).getOrThrow()
        val separator = if (validUrl.contains("?")) "&" else "?"
        val request = Request.Builder()
            .url("${validUrl}${separator}action=list")
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Bridge HTTP ${response.code}: ${bodyStr.take(120)}")
            }
            responseAdapter.fromJson(bodyStr)
                ?: throw IllegalStateException("Invalid JSON response from Booth Bridge.")
        }
    }

    suspend fun appendRow(bridgeUrl: String, payload: BridgeAppendRequest): BridgeResponseDto =
        withContext(Dispatchers.IO) {
            val validUrl = validateBridgeUrl(bridgeUrl).getOrThrow()
            val json = appendAdapter.toJson(payload)
            val request = Request.Builder()
                .url(validUrl)
                .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Bridge HTTP ${response.code}: ${bodyStr.take(120)}")
                }
                responseAdapter.fromJson(bodyStr)
                    ?: throw IllegalStateException("Invalid JSON response from Booth Bridge.")
            }
        }
}
