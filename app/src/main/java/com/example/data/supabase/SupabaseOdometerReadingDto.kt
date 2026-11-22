package com.example.data.supabase

import com.example.data.InputCheck
import com.example.data.OdometerReadingEntity
import com.example.data.SyncRevision
import org.json.JSONObject

data class SupabaseOdometerReadingDto(
    val userId: String,
    val reading: OdometerReadingEntity
) {
    fun toJsonObject(): JSONObject = JSONObject()
        .put("user_id", userId)
        .put("sync_id", requireNotNull(reading.sync.syncId))
        .put("sync_updated_at", reading.sync.syncUpdatedAt)
        .put("sync_change_id", reading.sync.syncChangeId)
        .put("sync_deleted", reading.sync.syncDeleted)
        .put("vehicle", reading.vehicle)
        .put("recorded_at", reading.recordedAt)
        .put("reading_km", reading.readingKm)
        .put("source", reading.source)

    companion object {
        fun fromJsonObject(json: JSONObject): SupabaseOdometerReadingDto {
            val owner = json.getString("user_id")
            val revision = SyncRevision(
                syncId = json.getString("sync_id"),
                syncOwner = owner,
                syncUpdatedAt = json.getLong("sync_updated_at"),
                syncChangeId = json.getString("sync_change_id"),
                syncDeleted = json.getBoolean("sync_deleted")
            )
            val reading = OdometerReadingEntity(
                vehicle = json.getString("vehicle"),
                recordedAt = json.getLong("recorded_at"),
                readingKm = json.getDouble("reading_km"),
                source = json.getString("source"),
                sync = revision
            )
            require(revision.syncDeleted || (reading.vehicle.isNotBlank() && reading.recordedAt > 0 &&
                InputCheck.odometerKm(reading.readingKm) != null && InputCheck.odometerSource(reading.source) != null))
            return SupabaseOdometerReadingDto(owner, reading)
        }
    }
}
