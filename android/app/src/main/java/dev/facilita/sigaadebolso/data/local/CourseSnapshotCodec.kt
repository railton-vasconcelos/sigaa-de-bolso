package dev.facilita.sigaadebolso.data.local

import dev.facilita.sigaadebolso.domain.model.AttendanceSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseInfoSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.GradesSnapshot
import dev.facilita.sigaadebolso.domain.model.ParticipantsSnapshot
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.domain.model.TimeSlotSnapshot
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Codec determinístico entre entidades Room e snapshots de domínio (100% testável na JVM).
 */
object CourseSnapshotCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val slotsSerializer = ListSerializer(TimeSlotSnapshot.serializer())

    fun toEntity(snapshot: CourseSnapshot): CourseEntity {
        val allowance = snapshot.computedAllowance()
        val needed = snapshot.computedNeededGrade()
        return CourseEntity(
            courseKey = snapshot.courseKey,
            idTurma = snapshot.idTurma,
            code = snapshot.code,
            name = snapshot.name,
            section = snapshot.section,
            semester = snapshot.semester,
            scheduleRaw = snapshot.scheduleRaw,
            location = snapshot.location,
            blockNumber = snapshot.blockNumber,
            workloadHours = snapshot.attendance?.workloadHours,
            absencesHours = snapshot.attendance?.totalAbsencesHours,
            maxAbsencesHours = allowance?.maxAbsencesHours ?: snapshot.attendance?.maxAbsencesHours,
            remainingMeetings = allowance?.remainingMeetings,
            attendanceStatus = allowance?.status?.name,
            currentAverage = snapshot.grades?.finalAverage ?: snapshot.grades?.reportedAverage ?: needed?.currentAverage,
            slotsJson = json.encodeToString(slotsSerializer, snapshot.slots),
            infoJson = snapshot.info?.let { json.encodeToString(CourseInfoSnapshot.serializer(), it) },
            attendanceJson = snapshot.attendance?.let { json.encodeToString(AttendanceSnapshot.serializer(), it) },
            gradesJson = snapshot.grades?.let { json.encodeToString(GradesSnapshot.serializer(), it) },
            participantsJson = snapshot.participants?.let { json.encodeToString(ParticipantsSnapshot.serializer(), it) },
            updatedAtMillis = snapshot.updatedAtMillis,
        )
    }

    fun toSnapshot(entity: CourseEntity): CourseSnapshot = CourseSnapshot(
        courseKey = entity.courseKey,
        idTurma = entity.idTurma,
        code = entity.code,
        name = entity.name,
        section = entity.section,
        semester = entity.semester,
        scheduleRaw = entity.scheduleRaw,
        slots = runCatching { json.decodeFromString(slotsSerializer, entity.slotsJson) }
            .getOrDefault(emptyList()),
        location = entity.location,
        blockNumber = entity.blockNumber,
        info = entity.infoJson?.let { raw ->
            runCatching { json.decodeFromString(CourseInfoSnapshot.serializer(), raw) }.getOrNull()
        },
        attendance = entity.attendanceJson?.let { raw ->
            runCatching { json.decodeFromString(AttendanceSnapshot.serializer(), raw) }.getOrNull()
        },
        grades = entity.gradesJson?.let { raw ->
            runCatching { json.decodeFromString(GradesSnapshot.serializer(), raw) }.getOrNull()
        },
        participants = entity.participantsJson?.let { raw ->
            runCatching { json.decodeFromString(ParticipantsSnapshot.serializer(), raw) }.getOrNull()
        },
        updatedAtMillis = entity.updatedAtMillis,
    )

    fun toSyncMeta(entity: SyncMetaEntity?): SyncMeta = SyncMeta(
        semester = entity?.semester,
        lastSyncedAtMillis = entity?.lastSyncedAtMillis,
        lastAttemptAtMillis = entity?.lastAttemptAtMillis,
        lastError = entity?.lastError,
    )
}
