package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ValueRangeDto(
    @Json(name = "range") val range: String? = null,
    @Json(name = "majorDimension") val majorDimension: String? = "ROWS",
    @Json(name = "values") val values: List<List<String>>? = null
)

@JsonClass(generateAdapter = true)
data class SpreadsheetMetadataDto(
    @Json(name = "spreadsheetId") val spreadsheetId: String,
    @Json(name = "spreadsheetUrl") val spreadsheetUrl: String? = null,
    @Json(name = "properties") val properties: SpreadsheetPropertiesDto? = null,
    @Json(name = "sheets") val sheets: List<SheetDto>? = null
)

@JsonClass(generateAdapter = true)
data class SpreadsheetPropertiesDto(
    @Json(name = "title") val title: String
)

@JsonClass(generateAdapter = true)
data class SheetDto(
    @Json(name = "properties") val properties: SheetPropertiesDto? = null
)

@JsonClass(generateAdapter = true)
data class SheetPropertiesDto(
    @Json(name = "sheetId") val sheetId: Int? = null,
    @Json(name = "title") val title: String
)

@JsonClass(generateAdapter = true)
data class CreateSpreadsheetRequest(
    @Json(name = "properties") val properties: SpreadsheetPropertiesDto,
    @Json(name = "sheets") val sheets: List<SheetDto>
)

@JsonClass(generateAdapter = true)
data class GoogleUserInfoDto(
    @Json(name = "email") val email: String? = null,
    @Json(name = "name") val name: String? = null
)

@JsonClass(generateAdapter = true)
data class BridgeResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "error") val error: String? = null,
    @Json(name = "sheetTitle") val sheetTitle: String? = null,
    @Json(name = "cooldownMinutes") val cooldownMinutes: Int? = null,
    @Json(name = "rows") val rows: List<List<String>>? = null
)

@JsonClass(generateAdapter = true)
data class BridgeAppendRequest(
    @Json(name = "action") val action: String = "append",
    @Json(name = "scanId") val scanId: String,
    @Json(name = "membershipId") val membershipId: String,
    @Json(name = "timestampIso") val timestampIso: String,
    @Json(name = "timestampMs") val timestampMs: Long,
    @Json(name = "boothName") val boothName: String,
    @Json(name = "crewEmail") val crewEmail: String,
    @Json(name = "status") val status: String,
    @Json(name = "notes") val notes: String
)
