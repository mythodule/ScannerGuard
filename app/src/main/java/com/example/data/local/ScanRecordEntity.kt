package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.ScanRecord
import com.example.domain.ScanStatus

@Entity(
    tableName = "scan_records",
    indices = [
        Index(value = ["membershipId"]),
        Index(value = ["timestampMs"])
    ]
)
data class ScanRecordEntity(
    @PrimaryKey val scanId: String,
    val membershipId: String,
    val timestampMs: Long,
    val timestampIso: String,
    val boothName: String,
    val crewEmail: String,
    val status: String,
    val notes: String,
    val syncedToSheet: Boolean
) {
    fun toDomain(): ScanRecord = ScanRecord(
        scanId = scanId,
        membershipId = membershipId,
        timestampMs = timestampMs,
        timestampIso = timestampIso,
        boothName = boothName,
        crewEmail = crewEmail,
        status = ScanStatus.fromWire(status),
        notes = notes,
        syncedToSheet = syncedToSheet
    )

    companion object {
        fun fromDomain(record: ScanRecord): ScanRecordEntity = ScanRecordEntity(
            scanId = record.scanId,
            membershipId = record.membershipId,
            timestampMs = record.timestampMs,
            timestampIso = record.timestampIso,
            boothName = record.boothName,
            crewEmail = record.crewEmail,
            status = record.status.wireValue,
            notes = record.notes,
            syncedToSheet = record.syncedToSheet
        )
    }
}
