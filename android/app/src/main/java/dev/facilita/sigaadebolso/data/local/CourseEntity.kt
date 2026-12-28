package dev.facilita.sigaadebolso.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val courseKey: String,
    val idTurma: String?,
    val code: String,
    val name: String,
    val section: String?,
    val semester: String?,
    val scheduleRaw: String?,
    val location: String?,
    val blockNumber: String?,
    val workloadHours: Double?,
    val absencesHours: Double?,
    val maxAbsencesHours: Double?,
    val remainingMeetings: Int?,
    val attendanceStatus: String?,
    val currentAverage: Double?,
    val slotsJson: String,
    val infoJson: String?,
    val attendanceJson: String?,
    val gradesJson: String?,
    val participantsJson: String?,
    val updatedAtMillis: Long,
)

@Entity(tableName = "sync_meta")
data class SyncMetaEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val semester: String?,
    val lastSyncedAtMillis: Long?,
    val lastAttemptAtMillis: Long?,
    val lastError: String?,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Entity(tableName = "calendar_cache")
data class CalendarSnapshotEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val rawJson: String,
    val fetchedAtMillis: Long,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
