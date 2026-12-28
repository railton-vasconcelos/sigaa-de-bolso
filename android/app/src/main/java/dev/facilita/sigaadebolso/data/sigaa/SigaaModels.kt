package dev.facilita.sigaadebolso.data.sigaa

import dev.facilita.sigaadebolso.domain.rules.AttendanceAllowance
import dev.facilita.sigaadebolso.domain.rules.NeededGradeResult
import java.time.LocalDate

data class SigaaTimeSlot(
    val weekdaySigaa: Int,
    val startTime: String,
    val endTime: String,
    val durationMinutes: Int,
)

data class SigaaBond(
    val index: Int,
    val label: String,
    val registration: String? = null,
    val unit: String? = null,
    val href: String? = null,
    val formAction: String? = null,
    val formParams: Map<String, String> = emptyMap(),
)

data class SigaaCourseSummary(
    val idTurma: String? = null,
    val code: String,
    val name: String,
    val section: String? = null,
    val scheduleRaw: String? = null,
    val slots: List<SigaaTimeSlot> = emptyList(),
    val location: String? = null,
    val blockNumber: String? = null,
    val semester: String? = null,
    val formAction: String? = null,
    val formParams: Map<String, String> = emptyMap(),
)

data class SigaaPortalData(
    val semester: String? = null,
    val courses: List<SigaaCourseSummary> = emptyList(),
    val viewState: String? = null,
)

data class SigaaCourseNews(
    val title: String,
    val date: String? = null,
    val body: String? = null,
)

enum class CourseMaterialType {
    FILE,
    LINK,
    ASSIGNMENT,
    QUIZ,
    OTHER,
}

data class SigaaCourseMaterial(
    val title: String,
    val topicTitle: String? = null,
    val type: CourseMaterialType = CourseMaterialType.FILE,
    val date: String? = null,
    val url: String? = null,
    val formAction: String? = null,
    val downloadParams: Map<String, String> = emptyMap(),
)

data class SigaaCourseTopic(
    val title: String,
    val period: String? = null,
    val description: String? = null,
    val materials: List<SigaaCourseMaterial> = emptyList(),
)

data class SigaaCourseInfo(
    val code: String? = null,
    val name: String? = null,
    val syllabus: String? = null,
    val objectives: String? = null,
    val news: List<SigaaCourseNews> = emptyList(),
    val topics: List<SigaaCourseTopic> = emptyList(),
)

enum class AttendanceStatus {
    PRESENT,
    ABSENT,
    JUSTIFIED,
    UNKNOWN,
}

data class SigaaAttendanceEntry(
    val date: LocalDate? = null,
    val dateRaw: String,
    val status: AttendanceStatus,
    val absencesCount: Int,
)

data class SigaaAttendanceReport(
    val workloadHours: Double? = null,
    val hoursPerMeeting: Double? = null,
    val totalAbsencesHours: Double,
    val maxAbsencesHours: Double? = null,
    val entries: List<SigaaAttendanceEntry> = emptyList(),
    val allowance: AttendanceAllowance? = null,
)

data class SigaaGradeItem(
    val label: String,
    val weight: Double? = null,
    val score: Double? = null,
    val maxScore: Double? = 10.0,
)

data class SigaaGradesReport(
    val courseName: String? = null,
    val items: List<SigaaGradeItem> = emptyList(),
    val reportedAverage: Double? = null,
    val finalExamScore: Double? = null,
    val finalAverage: Double? = null,
    val absences: Int? = null,
    val situation: String? = null,
    val neededResult: NeededGradeResult? = null,
)

enum class ParticipantRole {
    TEACHER,
    ASSISTANT,
    STUDENT,
}

data class SigaaParticipant(
    val name: String,
    val role: ParticipantRole,
    val registration: String? = null,
    val email: String? = null,
    val course: String? = null,
    val username: String? = null,
)

data class SigaaParticipantsReport(
    val teachers: List<SigaaParticipant> = emptyList(),
    val assistants: List<SigaaParticipant> = emptyList(),
    val students: List<SigaaParticipant> = emptyList(),
) {
    fun all(): List<SigaaParticipant> = teachers + assistants + students

    fun search(query: String): List<SigaaParticipant> {
        val needle = SigaaHtmlUtils.normalizeText(query)
        if (needle.isEmpty()) return all()
        return all().filter { p ->
            listOfNotNull(p.name, p.registration, p.email, p.course, p.username)
                .any { SigaaHtmlUtils.normalizeText(it).contains(needle) }
        }
    }
}
