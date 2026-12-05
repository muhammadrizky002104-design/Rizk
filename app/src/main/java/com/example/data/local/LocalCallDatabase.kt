package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_screened_calls")
data class LocalScreenedCallEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val phoneKey: String,
    val displayNumber: String,
    val action: String,
    val reason: String,
    val silentNoNotif: Boolean,
    val callSource: String,
    val timestampMillis: Long,
    val syncedToCloud: Boolean = false
)

@Dao
interface LocalScreenedCallDao {
    @Query("SELECT * FROM local_screened_calls ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecentCalls(): Flow<List<LocalScreenedCallEntity>>

    @Query("SELECT * FROM local_screened_calls WHERE syncedToCloud = 0 ORDER BY timestampMillis ASC LIMIT 50")
    suspend fun getUnsyncedCalls(): List<LocalScreenedCallEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCall(call: LocalScreenedCallEntity): Long

    @Query("UPDATE local_screened_calls SET syncedToCloud = 1 WHERE localId IN (:ids)")
    suspend fun markSynced(ids: List<Long>)

    @Query("DELETE FROM local_screened_calls")
    suspend fun clearAll()
}

@Database(entities = [LocalScreenedCallEntity::class], version = 1, exportSchema = false)
abstract class LocalCallDatabase : RoomDatabase() {
    abstract fun screenedCallDao(): LocalScreenedCallDao

    companion object {
        @Volatile
        private var INSTANCE: LocalCallDatabase? = null

        fun getInstance(context: Context): LocalCallDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalCallDatabase::class.java,
                    "gateshield_calls.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
