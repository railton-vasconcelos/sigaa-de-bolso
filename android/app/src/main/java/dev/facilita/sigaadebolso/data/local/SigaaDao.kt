package dev.facilita.sigaadebolso.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SigaaDao {
    @Query("SELECT * FROM courses ORDER BY code ASC, name ASC")
    fun observeCourses(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY code ASC, name ASC")
    suspend fun getAllCourses(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE courseKey = :courseKey LIMIT 1")
    suspend fun getCourseByKey(courseKey: String): CourseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourses(courses: List<CourseEntity>)

    @Query("DELETE FROM courses")
    suspend fun clearCourses()

    @Transaction
    suspend fun replaceAllCourses(courses: List<CourseEntity>) {
        clearCourses()
        if (courses.isNotEmpty()) {
            upsertCourses(courses)
        }
    }

    @Query("SELECT * FROM sync_meta WHERE id = 1 LIMIT 1")
    fun observeSyncMeta(): Flow<SyncMetaEntity?>

    @Query("SELECT * FROM sync_meta WHERE id = 1 LIMIT 1")
    suspend fun getSyncMeta(): SyncMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncMeta(meta: SyncMetaEntity)

    @Query("DELETE FROM sync_meta")
    suspend fun clearSyncMeta()

    @Query("SELECT * FROM calendar_cache WHERE id = 1 LIMIT 1")
    suspend fun getCalendarCache(): CalendarSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendarCache(cache: CalendarSnapshotEntity)

    @Query("DELETE FROM calendar_cache")
    suspend fun clearCalendarCache()
}
