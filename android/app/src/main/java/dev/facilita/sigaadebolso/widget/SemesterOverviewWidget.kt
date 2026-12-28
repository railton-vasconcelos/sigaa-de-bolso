package dev.facilita.sigaadebolso.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.facilita.sigaadebolso.data.local.CourseSnapshotCodec
import dev.facilita.sigaadebolso.di.AppContainerHolder
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar

/**
 * Widget 4×2+ com lista rolável de todas as cadeiras do semestre,
 * semáforo UFC 25%, faltas em horas/dias, notas e atalho para o bloco.
 */
class SemesterOverviewWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val container = AppContainerHolder.get(appContext)
        val prefs = container.appPreferences.current()
        val dao = container.database.sigaaDao()
        val courses = dao.getAllCourses().map(CourseSnapshotCodec::toSnapshot)
        val syncMeta = dao.getSyncMeta()?.let(CourseSnapshotCodec::toSyncMeta)
        val calendar = runCatching { container.calendarRepository.loadBestAvailable() }.getOrNull()
        val activeSemester = calendar?.let { UfcCalendar.findSemester(it, syncMeta?.semester) }

        val state = WidgetStateMapper.mapOverview(
            courses = courses,
            syncMeta = syncMeta,
            activeSemesterId = activeSemester?.id,
            isDarkTheme = prefs.isDarkTheme,
        )

        provideContent {
            SemesterOverviewContent(context = appContext, state = state)
        }
    }
}

@Composable
private fun SemesterOverviewContent(
    context: Context,
    state: WidgetOverviewState,
) {
    val palette = widgetPalette(state.isDarkTheme)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(palette.border)
            .cornerRadius(14.dp)
            .padding(1.dp),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.bg)
                .cornerRadius(13.dp)
                .padding(12.dp),
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .clickable(actionStartActivity(buildOpenAppIntent(context))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SIGAA de Bolso",
                            style = TextStyle(
                                color = palette.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Box(
                            modifier = GlanceModifier
                                .background(palette.accentSoft)
                                .cornerRadius(4.dp)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = state.semesterLabel,
                                style = TextStyle(
                                    color = palette.accent,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = state.lastSyncLabel,
                        style = TextStyle(
                            color = palette.textMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                        ),
                        maxLines = 1,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    CountPill(count = state.okCount, fg = palette.ok, bg = palette.okSoft)
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    CountPill(count = state.warnCount, fg = palette.warn, bg = palette.warnSoft)
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    CountPill(count = state.dangerCount, fg = palette.danger, bg = palette.dangerSoft)
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            if (state.items.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(palette.surface)
                        .cornerRadius(10.dp)
                        .clickable(actionStartActivity(buildOpenAppIntent(context)))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Nenhuma turma em cache",
                            style = TextStyle(
                                color = palette.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = GlanceModifier.height(3.dp))
                        Text(
                            text = "Toque para conectar no SIGAA",
                            style = TextStyle(
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.SansSerif,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                    items(
                        items = state.items,
                        itemId = { it.courseKey.hashCode().toLong() },
                    ) { item ->
                        Column(modifier = GlanceModifier.fillMaxWidth()) {
                            OverviewCourseRow(
                                context = context,
                                item = item,
                                palette = palette,
                            )
                            Spacer(modifier = GlanceModifier.height(5.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountPill(
    count: Int,
    fg: androidx.glance.unit.ColorProvider,
    bg: androidx.glance.unit.ColorProvider,
) {
    Box(
        modifier = GlanceModifier
            .background(bg)
            .cornerRadius(4.dp)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            text = count.toString(),
            style = TextStyle(
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun OverviewCourseRow(
    context: Context,
    item: WidgetOverviewItemState,
    palette: WidgetPalette,
) {
    val statusColor = palette.statusColor(item.status)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(palette.surface)
            .cornerRadius(8.dp)
            .clickable(actionStartActivity(buildOpenCourseIntent(context, item.courseKey)))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = GlanceModifier
                .width(4.dp)
                .height(30.dp)
                .background(statusColor)
                .cornerRadius(2.dp),
        ) {}

        Spacer(modifier = GlanceModifier.width(8.dp))

        Column(modifier = GlanceModifier.defaultWeight()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.code,
                    style = TextStyle(
                        color = palette.accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.width(5.dp))
                Text(
                    text = item.name,
                    style = TextStyle(
                        color = palette.text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.height(2.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.absencesText,
                    style = TextStyle(
                        color = statusColor,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
                val block = item.blockNumber
                val blockUrl = item.blocoUrl
                if (block != null && blockUrl != null) {
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    BlocoWidgetChip(
                        blockNumber = block,
                        palette = palette,
                        onClick = actionStartActivity(buildOpenUrlIntent(blockUrl)),
                    )
                }
            }
        }

        Spacer(modifier = GlanceModifier.width(8.dp))

        Box(
            modifier = GlanceModifier
                .background(palette.surfaceMuted)
                .cornerRadius(6.dp)
                .padding(horizontal = 7.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = item.gradeText,
                style = TextStyle(
                    color = palette.text,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
        }
    }
}

class SemesterOverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SemesterOverviewWidget()
}
