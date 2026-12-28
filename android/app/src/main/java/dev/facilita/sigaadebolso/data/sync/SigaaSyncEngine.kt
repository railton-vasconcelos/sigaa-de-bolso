package dev.facilita.sigaadebolso.data.sync

import dev.facilita.sigaadebolso.data.sigaa.SigaaClient
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseMenuExtractor
import dev.facilita.sigaadebolso.data.sigaa.SigaaCourseSummary
import dev.facilita.sigaadebolso.data.sigaa.SigaaLoginFlow
import dev.facilita.sigaadebolso.data.sigaa.SigaaMenuAction
import dev.facilita.sigaadebolso.data.sigaa.SigaaPortalData
import dev.facilita.sigaadebolso.data.sigaa.SigaaSecurityException
import dev.facilita.sigaadebolso.data.sigaa.parsers.AttendanceParser
import dev.facilita.sigaadebolso.data.sigaa.parsers.CourseInfoParser
import dev.facilita.sigaadebolso.data.sigaa.parsers.GradesParser
import dev.facilita.sigaadebolso.data.sigaa.parsers.ParticipantsParser
import dev.facilita.sigaadebolso.domain.model.AttendanceSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseInfoSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.GradesSnapshot
import dev.facilita.sigaadebolso.domain.model.ParticipantsSnapshot
import dev.facilita.sigaadebolso.domain.model.toCourseKey
import dev.facilita.sigaadebolso.domain.model.toSnapshot
import dev.facilita.sigaadebolso.domain.sync.AcademicChange
import dev.facilita.sigaadebolso.domain.sync.ChangeDetector

interface CourseStorage {
    suspend fun readAll(): List<CourseSnapshot>
    suspend fun replaceAll(courses: List<CourseSnapshot>, semester: String?, syncedAtMillis: Long)
}

data class SigaaSyncOutcome(
    val semester: String?,
    val courses: List<CourseSnapshot>,
    val changes: List<AcademicChange>,
    val partialFailures: Int,
)

/**
 * Orquestra o sync completo após o login no Portal do Discente:
 * abre cada Turma Virtual, extrai Info/Faltas/Notas/Participantes, preserva dados em cache
 * quando uma aba falha individualmente e detecta mudanças via ChangeDetector.
 */
class SigaaSyncEngine(
    private val client: SigaaClient,
    private val loginFlow: SigaaLoginFlow,
    private val storage: CourseStorage,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    suspend fun syncFromPortal(portal: SigaaPortalData): SigaaSyncOutcome {
        val now = clockMillis()
        val previousCourses = storage.readAll()
        val previousByKey = previousCourses.associateBy { it.courseKey }
        val newSnapshots = mutableListOf<CourseSnapshot>()
        var partialFailures = 0

        for (course in portal.courses) {
            val key = course.toCourseKey()
            val prev = previousByKey[key]
            val inferredHpm = course.slots.map { it.durationMinutes }.filter { it > 0 }.minOrNull()?.div(60.0)

            var infoSnapshot: CourseInfoSnapshot? = prev?.info
            var attendanceSnapshot: AttendanceSnapshot? = prev?.attendance
            var gradesSnapshot: GradesSnapshot? = prev?.grades
            var participantsSnapshot: ParticipantsSnapshot? = prev?.participants

            if (canOpenCourse(course)) {
                val courseHtml = try {
                    loginFlow.openCourse(course)
                } catch (ex: SigaaSecurityException) {
                    throw ex
                } catch (_: Exception) {
                    partialFailures += 1
                    null
                }

                if (!courseHtml.isNullOrBlank()) {
                    runCatching { CourseInfoParser.parse(courseHtml).toSnapshot() }
                        .onSuccess { infoSnapshot = it }
                        .onFailure { partialFailures += 1 }

                    val menuActions = SigaaCourseMenuExtractor.extract(courseHtml)

                    menuActions.attendance?.let { action ->
                        fetchMenuHtml(action)?.let { html ->
                            runCatching {
                                AttendanceParser.parse(
                                    html = html,
                                    fallbackWorkloadHours = prev?.attendance?.workloadHours,
                                    fallbackHoursPerMeeting = inferredHpm ?: prev?.attendance?.hoursPerMeeting,
                                ).toSnapshot()
                            }.onSuccess { parsed ->
                                attendanceSnapshot = parsed
                            }.onFailure {
                                partialFailures += 1
                            }
                        } ?: run { partialFailures += 1 }
                    }

                    menuActions.grades?.let { action ->
                        fetchMenuHtml(action)?.let { html ->
                            runCatching {
                                GradesParser.parse(html).toSnapshot()
                            }.onSuccess { parsed ->
                                val hasUsefulData = parsed.items.isNotEmpty() ||
                                    parsed.reportedAverage != null ||
                                    parsed.finalAverage != null ||
                                    parsed.finalExamScore != null ||
                                    !parsed.situation.isNullOrBlank()
                                if (hasUsefulData || gradesSnapshot == null) {
                                    gradesSnapshot = parsed
                                }
                            }.onFailure {
                                partialFailures += 1
                            }
                        } ?: run { partialFailures += 1 }
                    }

                    menuActions.participants?.let { action ->
                        fetchMenuHtml(action)?.let { html ->
                            runCatching {
                                ParticipantsParser.parse(html).toSnapshot()
                            }.onSuccess { parsed ->
                                val hasAny = parsed.teachers.isNotEmpty() ||
                                    parsed.assistants.isNotEmpty() ||
                                    parsed.students.isNotEmpty()
                                if (hasAny || participantsSnapshot == null) {
                                    participantsSnapshot = parsed
                                }
                            }.onFailure {
                                partialFailures += 1
                            }
                        } ?: run { partialFailures += 1 }
                    }
                }
            }

            newSnapshots.add(
                CourseSnapshot(
                    courseKey = key,
                    idTurma = course.idTurma,
                    code = course.code,
                    name = course.name,
                    section = course.section,
                    semester = course.semester ?: portal.semester,
                    scheduleRaw = course.scheduleRaw,
                    slots = course.slots.map { it.toSnapshot() },
                    location = course.location,
                    blockNumber = course.blockNumber,
                    info = infoSnapshot,
                    attendance = attendanceSnapshot,
                    grades = gradesSnapshot,
                    participants = participantsSnapshot,
                    updatedAtMillis = now,
                ),
            )
        }

        val changes = ChangeDetector.detect(previousCourses, newSnapshots)
        storage.replaceAll(
            courses = newSnapshots,
            semester = portal.semester,
            syncedAtMillis = now,
        )

        return SigaaSyncOutcome(
            semester = portal.semester,
            courses = newSnapshots,
            changes = changes,
            partialFailures = partialFailures,
        )
    }

    private fun canOpenCourse(course: SigaaCourseSummary): Boolean =
        course.formParams.isNotEmpty() || !course.idTurma.isNullOrBlank()

    private suspend fun fetchMenuHtml(action: SigaaMenuAction): String? {
        return try {
            val response = when {
                action.formParams.isNotEmpty() -> client.postForm(
                    pathOrUrl = action.formAction ?: DEFAULT_AVA_ACTION,
                    formFields = action.formParams,
                    includeViewState = true,
                )
                !action.href.isNullOrBlank() -> client.get(action.href)
                else -> return null
            }
            if (response.statusCode !in 200..299) {
                return null
            }
            response.body.takeIf { it.isNotBlank() }
        } catch (ex: SigaaSecurityException) {
            throw ex
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val DEFAULT_AVA_ACTION = "ava/index.jsf"
    }
}
