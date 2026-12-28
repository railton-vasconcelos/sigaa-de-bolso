package dev.facilita.sigaadebolso.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.facilita.sigaadebolso.MainActivity
import dev.facilita.sigaadebolso.R
import dev.facilita.sigaadebolso.data.local.AppPreferencesState
import dev.facilita.sigaadebolso.domain.sync.AcademicChange
import java.util.Locale

/**
 * Emite notificações locais para mudanças detectadas pelo ChangeDetector.
 * Respeita toggles do usuário e a permissão POST_NOTIFICATIONS no Android 13+.
 */
class LocalNotifier(private val context: Context) {
    private val appContext = context.applicationContext

    fun ensureChannels() {
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_GRADES,
                appContext.getString(R.string.notif_channel_grades_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = appContext.getString(R.string.notif_channel_grades_desc)
            },
            NotificationChannel(
                CHANNEL_ATTENDANCE,
                appContext.getString(R.string.notif_channel_attendance_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = appContext.getString(R.string.notif_channel_attendance_desc)
            },
            NotificationChannel(
                CHANNEL_MATERIALS,
                appContext.getString(R.string.notif_channel_materials_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = appContext.getString(R.string.notif_channel_materials_desc)
            },
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun notifyChanges(changes: List<AcademicChange>, prefs: AppPreferencesState) {
        if (changes.isEmpty() || !prefs.notificationsEnabled) return
        if (!hasNotificationPermission()) return
        ensureChannels()

        val filtered = changes.filter { change ->
            when (change) {
                is AcademicChange.NewGrade -> prefs.notifyNewGrade
                is AcademicChange.NewAbsence -> prefs.notifyNewAbsence
                is AcademicChange.AbsenceLimitWarning -> prefs.notifyAbsenceLimit
                is AcademicChange.NewMaterial -> prefs.notifyNewMaterial
            }
        }
        if (filtered.isEmpty()) return

        val manager = NotificationManagerCompat.from(appContext)
        for (change in filtered.take(MAX_NOTIFICATIONS_PER_SYNC)) {
            val (channelId, title, body) = formatChange(change)
            val notificationId = (change.hashCode() and 0x7FFFFFFF).takeIf { it != 0 } ?: 1001
            val pendingIntent = buildCoursePendingIntent(change.courseKey, notificationId)

            val notification = NotificationCompat.Builder(appContext, channelId)
                .setSmallIcon(R.drawable.ic_stat_facilita)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(
                    if (change is AcademicChange.AbsenceLimitWarning) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    },
                )
                .build()

            if (hasNotificationPermission()) {
                try {
                    manager.notify(notificationId, notification)
                } catch (_: SecurityException) {
                    return
                }
            }
        }
    }

    private fun formatChange(change: AcademicChange): Triple<String, String, String> = when (change) {
        is AcademicChange.NewGrade -> {
            val scoreStr = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", change.score)
            val verb = if (change.updatedExisting) "Nota atualizada" else "Nova nota"
            Triple(
                CHANNEL_GRADES,
                "$verb · ${change.courseCode}",
                "${change.label}: $scoreStr em ${change.courseName}",
            )
        }
        is AcademicChange.NewAbsence -> {
            val deltaStr = formatHours(change.deltaHours)
            val totalStr = formatHours(change.totalAbsencesHours)
            Triple(
                CHANNEL_ATTENDANCE,
                "Nova falta · ${change.courseCode}",
                "+$deltaStr em ${change.courseName} (total: $totalStr).",
            )
        }
        is AcademicChange.AbsenceLimitWarning -> {
            val remHours = formatHours(change.remainingHours)
            val severity = if (change.thresholdPercent >= 80) "Alerta crítico" else "Atenção ao limite"
            Triple(
                CHANNEL_ATTENDANCE,
                "$severity (${change.usedPercent}%) · ${change.courseCode}",
                "Restam $remHours (${change.remainingMeetings} aula(s)) em ${change.courseName}.",
            )
        }
        is AcademicChange.NewMaterial -> {
            val kind = when (change.materialType) {
                "ASSIGNMENT" -> "Nova tarefa"
                "QUIZ" -> "Novo questionário"
                "LINK" -> "Novo link"
                else -> "Novo arquivo"
            }
            Triple(
                CHANNEL_MATERIALS,
                "$kind · ${change.courseCode}",
                "${change.materialTitle} (${change.courseName})",
            )
        }
    }

    private fun buildCoursePendingIntent(courseKey: String, requestCode: Int): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_COURSE_KEY, courseKey)
        }
        return PendingIntent.getActivity(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatHours(hours: Double): String =
        if (hours % 1.0 == 0.0) {
            "${hours.toInt()}h"
        } else {
            String.format(Locale.forLanguageTag("pt-BR"), "%.1fh", hours)
        }

    companion object {
        const val CHANNEL_GRADES = "grades"
        const val CHANNEL_ATTENDANCE = "attendance"
        const val CHANNEL_MATERIALS = "materials"
        private const val MAX_NOTIFICATIONS_PER_SYNC = 8
    }
}
