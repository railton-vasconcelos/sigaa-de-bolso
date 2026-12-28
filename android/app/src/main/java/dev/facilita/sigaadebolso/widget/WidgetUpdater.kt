package dev.facilita.sigaadebolso.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll

/**
 * Centraliza atualização segura de todos os widgets Glance após sync, logout ou troca de tema/campus.
 * Qualquer falha transitória de launcher é absorvida para não quebrar o fluxo principal/worker.
 */
object WidgetUpdater {
    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        runCatching { CourseCardWidget().updateAll(appContext) }
        runCatching { SemesterOverviewWidget().updateAll(appContext) }
    }

    suspend fun refreshCourseWidget(context: Context, glanceId: GlanceId) {
        val appContext = context.applicationContext
        runCatching { CourseCardWidget().update(appContext, glanceId) }
    }

    suspend fun refreshCourseWidgetByAppWidgetId(context: Context, appWidgetId: Int) {
        val appContext = context.applicationContext
        runCatching {
            val glanceId = GlanceAppWidgetManager(appContext).getGlanceIdBy(appWidgetId)
            CourseCardWidget().update(appContext, glanceId)
        }
    }
}
