package dev.facilita.sigaadebolso.data.local

import dev.facilita.sigaadebolso.domain.model.AttendanceEntrySnapshot
import dev.facilita.sigaadebolso.domain.model.AttendanceSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseInfoSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseMaterialSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.model.CourseTopicSnapshot
import dev.facilita.sigaadebolso.domain.model.GradeItemSnapshot
import dev.facilita.sigaadebolso.domain.model.GradesSnapshot
import dev.facilita.sigaadebolso.domain.model.ParticipantSnapshot
import dev.facilita.sigaadebolso.domain.model.ParticipantsSnapshot
import dev.facilita.sigaadebolso.domain.model.TimeSlotSnapshot
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseSnapshotCodecTest {
    @Test
    fun `round trips CourseSnapshot to CourseEntity and preserves derived UFC metrics`() {
        val original = CourseSnapshot(
            courseKey = "turma:999",
            idTurma = "999",
            code = "CB0535",
            name = "Cálculo II",
            section = "08",
            semester = "2026.2",
            scheduleRaw = "SEG 14:00-16:00",
            slots = listOf(TimeSlotSnapshot(2, "14:00", "16:00", 120)),
            location = "Bloco 919 - Sala 05",
            blockNumber = "919",
            info = CourseInfoSnapshot(
                syllabus = "Integrais e séries.",
                topics = listOf(
                    CourseTopicSnapshot(
                        title = "Aula 1",
                        materials = listOf(CourseMaterialSnapshot(title = "lista1.pdf", topicTitle = "Aula 1", type = "FILE")),
                    ),
                ),
            ),
            attendance = AttendanceSnapshot(
                workloadHours = 64.0,
                hoursPerMeeting = 2.0,
                totalAbsencesHours = 8.0,
                entries = listOf(AttendanceEntrySnapshot("2026-08-17", "17/08/2026", "ABSENT", 2)),
            ),
            grades = GradesSnapshot(
                items = listOf(GradeItemSnapshot("AP1", score = 7.5), GradeItemSnapshot("AP2", score = null)),
                reportedAverage = 7.5,
            ),
            participants = ParticipantsSnapshot(
                teachers = listOf(ParticipantSnapshot("Docente Fictício", "TEACHER", registration = "123456")),
            ),
            updatedAtMillis = 1755500000000L,
        )

        val entity = CourseSnapshotCodec.toEntity(original)
        assertEquals("919", entity.blockNumber)
        assertEquals(8.0, entity.absencesHours!!, 0.001)
        assertEquals(16.0, entity.maxAbsencesHours!!, 0.001)
        assertEquals(4, entity.remainingMeetings)
        assertEquals(TrafficLightStatus.WARN.name, entity.attendanceStatus)
        assertEquals(7.5, entity.currentAverage!!, 0.001)

        val restored = CourseSnapshotCodec.toSnapshot(entity)
        assertEquals(original, restored)
    }
}
