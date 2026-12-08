package com.example.hostelfixfrontend.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "grievance_cache")
data class GrievanceCache(
    @PrimaryKey val id: String,
    val reference: String,
    val category: String,
    val description: String,
    val building: String,
    val room: String,
    val priority: String,
    val status: String,
    val createdAt: String
)

@Entity(tableName = "service_cache")
data class ServiceCache(@PrimaryKey val id: String, val name: String, val description: String?)

@Entity(tableName = "announcement_cache")
data class AnnouncementCache(@PrimaryKey val id: String, val title: String, val body: String, val publishAt: String, val expiresAt: String?)

@Entity(tableName = "pending_actions")
data class PendingAction(
    @PrimaryKey val id: String,
    val kind: String,
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao interface HostelDao {
    @Query("SELECT * FROM grievance_cache ORDER BY createdAt DESC") fun observeGrievances(): Flow<List<GrievanceCache>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveGrievances(items: List<GrievanceCache>)
    @Query("DELETE FROM grievance_cache") suspend fun clearGrievances()

    @Query("SELECT * FROM service_cache ORDER BY name") fun observeServices(): Flow<List<ServiceCache>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveServices(items: List<ServiceCache>)

    @Query("SELECT * FROM announcement_cache ORDER BY publishAt DESC") fun observeAnnouncements(): Flow<List<AnnouncementCache>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveAnnouncements(items: List<AnnouncementCache>)

    @Query("SELECT * FROM pending_actions ORDER BY createdAt ASC") suspend fun pendingActions(): List<PendingAction>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun enqueue(action: PendingAction)
    @Query("DELETE FROM pending_actions WHERE id = :id") suspend fun removeAction(id: String)
    @Query("SELECT COUNT(*) FROM pending_actions") fun pendingCount(): Flow<Int>
}

@Database(entities = [GrievanceCache::class, ServiceCache::class, AnnouncementCache::class, PendingAction::class], version = 1, exportSchema = true)
abstract class HostelDatabase : RoomDatabase() {
    abstract fun hostelDao(): HostelDao
    companion object {
        fun create(context: android.content.Context): HostelDatabase = Room.databaseBuilder(
            context.applicationContext, HostelDatabase::class.java, "hostelfix.db"
        ).build()
    }
}
