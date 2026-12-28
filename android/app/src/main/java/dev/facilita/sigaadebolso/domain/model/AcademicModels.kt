package dev.facilita.sigaadebolso.domain.model

import dev.facilita.sigaadebolso.data.sigaa.AttendanceStatus
import dev.facilita.sigaadebolso.data.sigaa.CourseMaterialType
import dev.facilita.sigaadebolso.data.sigaa.ParticipantRole
import dev.facilita.sigaadebolso.data.sigaa.SigaaAttendanceReport
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseInfo
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseSummary
import dev.facilita.sigaadebolso.data.sigaa.SigaaGradesReport
import dev.facilita.sigaadebolso.data.sigaa.SigaaParticipant
import dev.facilita.sigaadebolso.data.sigaa.SigaaParticipantsReport
import dev.facilita.sigaadebolso.data.sigaa.SigaaTimeSlot
import dev.facilita.sigaadebolso.domain.rules.AttendanceAllowance
import dev.facilita.sigaadebolso.domain.rules.NeededGradeResult
import dev.facilita.sigaadebolso.domain.rules.ScheduledClassSlot
import dev.facilita.sigaadebolso.domain.rules.UfcRules
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

@Serializable
data class TimeSlotSnapshot(
    val weekdaySigaa: Int,
    val startTime: String,
    val endTime: String,
    val durationMinutes: Int,
)

@Serializable
data class CourseNewsSnapshot(
    val title: String,
    val date: String? = null,
    val body: String? = null,
)

@Serializable
data class CourseMaterialSnapshot(
    val title: String,
    val topicTitle: String? = null,
    val type: String = CourseMaterialType.FILE.name,
    val date: String? = null,
    val url: String? = null,
)

@Serializable
data class CourseTopicSnapshot(
    val title: String,
    val period: String? = null,
    val description: String? = null,
    val materials: List<CourseMaterialSnapshot> = emptyList(),
)

@Serializable
data class CourseInfoSnapshot(
    val syllabus: String? = null,
    val objectives: String? = null,
    val news: List<CourseNewsSnapshot> = emptyList(),
    val topics: List<CourseTopicSnapshot> = emptyList(),
) {
    fun allMaterials(): List<CourseMaterialSnapshot> = topics.flatMap { it.materials }
}

@Serializable
data class AttendanceEntrySnapshot(
    val dateIso: String? = null,
    val dateRaw: String,
    val status: String,
    val absencesCount: Int,
)

@Serializable
data class AttendanceSnapshot(
    val workloadHours: Double? = null,
    val hoursPerMeeting: Double? = null,
    val totalAbsencesHours: Double = 0.0,
    val maxAbsencesHours: Double? = null,
    val entries: List<AttendanceEntrySnapshot> = emptyList(),
) {
    fun computeAllowance(
        fallbackWorkloadHours: Double? = null,
        fallbackHoursPerMeeting: Double? = null,
    ): AttendanceAllowance? {
        val ch = workloadHours ?: fallbackWorkloadHours ?: maxAbsencesHours?.takeIf { it > 0 }?.let { it * 4.0 }
        val hpm = hoursPerMeeting ?: fallbackHoursPerMeeting
        return if (ch != null && ch > 0.0 && hpm != null && hpm > 0.0) {
            UfcRules.calculateAttendanceAllowance(
                workloadHours = ch,
                hoursPerMeeting = hpm,
                currentAbsencesHours = totalAbsencesHours,
            )
        } else {
            null
        }
    }
}

@Serializable
data class GradeItemSnapshot(
    val label: String,
    val weight: Double? = null,
    val score: Double? = null,
    val maxScore: Double = 10.0,
)

@Serializable
data class GradesSnapshot(
    val items: List<GradeItemSnapshot> = emptyList(),
    val reportedAverage: Double? = null,
    val finalExamScore: Double? = null,
    val finalAverage: Double? = null,
    val absences: Int? = null,
    val situation: String? = null,
) {
    fun computeNeededResult(totalEvaluationsOverride: Int? = null): NeededGradeResult? {
        val effectiveTotal = totalEvaluationsOverride ?: items.size
        val launched = items.mapNotNull { it.score }
        return if (effectiveTotal > 0 && launched.size <= effectiveTotal) {
            UfcRules.calculateNeededGrade(
                currentGrades = launched,
                totalEvaluations = effectiveTotal,
            )
        } else {
            null
        }
    }
}

@Serializable
data class ParticipantSnapshot(
    val name: String,
    val role: String,
    val registration: String? = null,
    val email: String? = null,
    val course: String? = null,
    val username: String? = null,
)

@Serializable
data class ParticipantsSnapshot(
    val teachers: List<ParticipantSnapshot> = emptyList(),
    val assistants: List<ParticipantSnapshot> = emptyList(),
    val students: List<ParticipantSnapshot> = emptyList(),
) {
    fun toReport(): SigaaParticipantsReport = SigaaParticipantsReport(
        teachers = teachers.map { it.toModel() },
        assistants = assistants.map { it.toModel() },
        students = students.map { it.toModel() },
    )

    private fun ParticipantSnapshot.toModel(): SigaaParticipant = SigaaParticipant(
        name = name,
        role = runCatching { ParticipantRole.valueOf(role) }.getOrDefault(ParticipantRole.STUDENT),
        registration = registration,
        email = email,
        course = course,
        username = username,
    )
}

data class CourseSnapshot(
    val courseKey: String,
    val idTurma: String?,
    val code: String,
    val name: String,
    val section: String?,
    val semester: String?,
    val scheduleRaw: String?,
    val slots: List<TimeSlotSnapshot>,
    val location: String?,
    val blockNumber: String?,
    val info: CourseInfoSnapshot? = null,
    val attendance: AttendanceSnapshot? = null,
    val grades: GradesSnapshot? = null,
    val participants: ParticipantsSnapshot? = null,
    val updatedAtMillis: Long = 0L,
) {
    fun inferredHoursPerMeeting(): Double? {
        val fromAttendance = attendance?.hoursPerMeeting?.takeIf { it > 0.0 }
        if (fromAttendance != null) return fromAttendance
        val minutes = slots.map { it.durationMinutes }.filter { it > 0 }.minOrNull() ?: return null
        return minutes / 60.0
    }

    fun computedAllowance(): AttendanceAllowance? =
        attendance?.computeAllowance(fallbackHoursPerMeeting = inferredHoursPerMeeting())

    fun computedNeededGrade(): NeededGradeResult? = grades?.computeNeededResult()

    fun toScheduledClassSlots(
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
    ): List<ScheduledClassSlot> = slots.mapNotNull { slot ->
        if (slot.weekdaySigaa !in 2..7) return@mapNotNull null
        val start = parseLocalTimeSafe(slot.startTime) ?: return@mapNotNull null
        val end = parseLocalTimeSafe(slot.endTime) ?: return@mapNotNull null
        if (!end.isAfter(start)) return@mapNotNull null
        ScheduledClassSlot(
            courseCode = code,
            courseName = name,
            weekdaySigaa = slot.weekdaySigaa,
            startTime = start,
            endTime = end,
            location = location,
            blockNumber = blockNumber,
            startDate = startDate,
            endDate = endDate,
        )
    }

    private fun parseLocalTimeSafe(raw: String): LocalTime? = try {
        LocalTime.parse(raw)
    } catch (_: DateTimeParseException) {
        null
    }
}

data class SyncMeta(
    val semester: String?,
    val lastSyncedAtMillis: Long?,
    val lastAttemptAtMillis: Long?,
    val lastError: String?,
)

fun SigaaCourseSummary.toCourseKey(): String {
    val cleanId = idTurma?.trim().orEmpty()
    if (cleanId.isNotEmpty()) return "turma:$cleanId"
    val cleanSem = semester?.trim().orEmpty()
    val cleanSec = section?.trim().orEmpty().uppercase()
    return "code:${code.trim().uppercase()}:$cleanSem:$cleanSec"
}

fun SigaaTimeSlot.toSnapshot(): TimeSlotSnapshot = TimeSlotSnapshot(
    weekdaySigaa = weekdaySigaa,
    startTime = startTime,
    endTime = endTime,
    durationMinutes = durationMinutes,
)

fun SigaaCourseInfo.toSnapshot(): CourseInfoSnapshot = CourseInfoSnapshot(
    syllabus = syllabus,
    objectives = objectives,
    news = news.map { CourseNewsSnapshot(title = it.title, date = it.date, body = it.body) },
    topics = topics.map { topic ->
        CourseTopicSnapshot(
            title = topic.title,
            period = topic.period,
            description = topic.description,
            materials = topic.materials.map { mat ->
                CourseMaterialSnapshot(
                    title = mat.title,
                    topicTitle = mat.topicTitle,
                    type = mat.type.name,
                    date = mat.date,
                    url = mat.url,
                )
            },
        )
    },
)

fun SigaaAttendanceReport.toSnapshot(): AttendanceSnapshot = AttendanceSnapshot(
    workloadHours = workloadHours,
    hoursPerMeeting = hoursPerMeeting,
    totalAbsencesHours = totalAbsencesHours,
    maxAbsencesHours = maxAbsencesHours,
    entries = entries.map { entry ->
        AttendanceEntrySnapshot(
            dateIso = entry.date?.toString(),
            dateRaw = entry.dateRaw,
            status = entry.status.name,
            absencesCount = entry.absencesCount,
        )
    },
)

fun SigaaGradesReport.toSnapshot(): GradesSnapshot = GradesSnapshot(
    items = items.map { item ->
        GradeItemSnapshot(
            label = item.label,
            weight = item.weight,
            score = item.score,
            maxScore = item.maxScore ?: 10.0,
        )
    },
    reportedAverage = reportedAverage,
    finalExamScore = finalExamScore,
    finalAverage = finalAverage,
    absences = absences,
    situation = situation,
)

fun SigaaParticipantsReport.toSnapshot(): ParticipantsSnapshot = ParticipantsSnapshot(
    teachers = teachers.map { it.toSnapshot() },
    assistants = assistants.map { it.toSnapshot() },
    students = students.map { it.toSnapshot() },
)

private fun SigaaParticipant.toSnapshot(): ParticipantSnapshot = ParticipantSnapshot(
    name = name,
    role = role.name,
    registration = registration,
    email = email,
    course = course,
    username = username,
)

fun parseAttendanceStatus(raw: String): AttendanceStatus =
    runCatching { AttendanceStatus.valueOf(raw) }.getOrDefault(AttendanceStatus.UNKNOWN)

fun parseMaterialType(raw: String): CourseMaterialType =
    runCatching { CourseMaterialType.valueOf(raw) }.getOrDefault(CourseMaterialType.OTHER)
