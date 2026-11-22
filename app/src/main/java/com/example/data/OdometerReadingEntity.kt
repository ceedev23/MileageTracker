package com.example.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(tableName = "odometer_readings", indices = [Index(value = ["syncId"], unique = true)])
data class OdometerReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicle: String,
    val recordedAt: Long,
    val readingKm: Double,
    val source: String,
    val photoPath: String? = null,
    val photoReviewed: Boolean = false,
    @Embedded val sync: SyncRevision = SyncRevision()
)

@Dao
interface OdometerReadingDao {
    @Query("SELECT * FROM odometer_readings WHERE syncDeleted = 0 AND (syncOwner IS NULL OR syncOwner = :owner) ORDER BY recordedAt DESC, syncId DESC, id DESC")
    fun observe(owner: String? = null): Flow<List<OdometerReadingEntity>>

    @Query("SELECT * FROM odometer_readings WHERE vehicle = :vehicle AND syncDeleted = 0 AND (syncOwner IS NULL OR syncOwner = :owner) ORDER BY recordedAt DESC, syncId DESC, id DESC LIMIT 1")
    suspend fun latest(vehicle: String, owner: String? = null): OdometerReadingEntity?

    @Insert
    suspend fun insert(reading: OdometerReadingEntity): Long

    @Update
    suspend fun replace(reading: OdometerReadingEntity)

    @Query("SELECT * FROM odometer_readings WHERE id = :id AND syncDeleted = 0 AND (syncOwner IS NULL OR syncOwner = :owner)")
    suspend fun find(id: Long, owner: String? = null): OdometerReadingEntity?

    @Query("SELECT * FROM odometer_readings WHERE syncId = :syncId AND syncOwner = :owner")
    suspend fun findSynced(syncId: String, owner: String): OdometerReadingEntity?

    @Query("SELECT * FROM odometer_readings WHERE syncOwner = :owner")
    suspend fun syncRecords(owner: String): List<OdometerReadingEntity>

    @Query("UPDATE odometer_readings SET syncOwner = :owner WHERE syncOwner IS NULL")
    suspend fun claimUnowned(owner: String)

    @Transaction
    suspend fun prepareSync(owner: String): List<OdometerReadingEntity> {
        claimUnowned(owner)
        return syncRecords(owner).map { reading ->
            if (reading.sync.syncId != null) reading else {
                reading.copy(sync = reading.sync.copy(syncId = UUID.randomUUID().toString()).changed(
                    deleted = reading.sync.syncDeleted
                )).also { replace(it) }
            }
        }
    }

    @Transaction
    suspend fun delete(id: Long, owner: String? = null): OdometerReadingEntity? {
        val reading = find(id, owner) ?: return null
        replace(reading.copy(photoPath = null, photoReviewed = false, sync = reading.sync.changed(deleted = true)))
        return reading
    }

    @Transaction
    suspend fun mergeDownloaded(readings: List<OdometerReadingEntity>, owner: String) {
        for (reading in readings) {
            require(reading.sync.syncOwner == owner)
            val local = findSynced(requireNotNull(reading.sync.syncId), owner)
            if (local == null) {
                insert(reading)
            } else if (reading.sync > local.sync) {
                replace(reading.copy(id = local.id, photoPath = local.photoPath, photoReviewed = local.photoReviewed))
            }
        }
    }
}
