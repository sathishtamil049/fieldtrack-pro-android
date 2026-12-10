package com.fieldtrackpro.app.data

import android.content.Context
import androidx.room.*

@Entity(tableName = "pending_gps")
data class PendingGpsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double, val longitude: Double,
    val accuracy: Float?, val speed: Float?, val heading: Float?, val recordedAt: String
)

@Dao
interface PendingGpsDao {
    @Insert suspend fun insert(point: PendingGpsEntity)
    @Query("SELECT * FROM pending_gps ORDER BY id ASC LIMIT 50") suspend fun getBatch(): List<PendingGpsEntity>
    @Query("DELETE FROM pending_gps WHERE id IN (:ids)") suspend fun deleteByIds(ids: List<Long>)
}

@Database(entities = [PendingGpsEntity::class], version = 1, exportSchema = false)
abstract class LocalGpsDb : RoomDatabase() {
    abstract fun gpsDao(): PendingGpsDao
    companion object {
        @Volatile private var INSTANCE: LocalGpsDb? = null
        fun get(context: Context): LocalGpsDb = INSTANCE ?: synchronized(this) {
            Room.databaseBuilder(context.applicationContext, LocalGpsDb::class.java, "ftp_offline.db").build().also { INSTANCE = it }
        }
    }
}
