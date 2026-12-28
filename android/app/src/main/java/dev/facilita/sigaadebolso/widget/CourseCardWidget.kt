package dev.facilita.sigaadebolso.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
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
import dev.facilita.sigaadebolso.MainActivity
import dev.facilita.sigaadebolso.data.local.CourseSnapshotCodec
import dev.facilita.sigaadebolso.di.AppContainerHolder
import dev.facilita.sigaadebolso.domain.calendar.UfcCalendar
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Widget configurável por cadeira (2×2 compacto ou 4×1 largo redimensionável).
 * Design System 02. Instrumento (Dark #0F1115 / Light fosco #D2D7DE).
 */
class CourseCardWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, WIDE_SIZE),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val container = AppContainerHolder.get(appContext)
        val appWidgetId = runCatching {
            GlanceAppWidgetManager(appContext).getAppWidgetId(id)
        }.getOrDefault(AppWidgetManager.INVALID_APPWIDGET_ID)

        val bindings = WidgetBindingsStore(appContext)
        val configuredKey = if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            bindings.getCourseKey(appWidgetId)
        } else {
            null
        }

        val prefs = container.appPreferences.current()
        val dao = container.database.sigaaDao()
        val allCourses = dao.getAllCourses()
        val courseEntity = configuredKey?.let { key -> allCourses.firstOrNull { it.courseKey == key } }
        val course = courseEntity?.let(CourseSnapshotCodec::toSnapshot)
        val syncMeta = dao.getSyncMeta()?.let(CourseSnapshotCodec::toSyncMeta)

        val calendar = runCatching { container.calendarRepository.loadBestAvailable() }.getOrNull()
        val activeSemester = calendar?.let { UfcCalendar.findSemester(it, syncMeta?.semester) }
        val semesterStart = activeSemester?.startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val semesterEnd = activeSemester?.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val excludedDates = if (activeSemester == null) {
            emptySet()
        } else {
            UfcCalendar.excludedDatesSet(
                semester = activeSemester,
                allowedScopes = setOf("nacional", "ceara", "ufc", prefs.campusScope),
            )
        }

        val state = WidgetStateMapper.mapCourseCard(
            course = course,
            hasAnyCoursesInCache = allCourses.isNotEmpty(),
            now = LocalDateTime.now(),
            excludedDates = excludedDates,
            semesterStart = semesterStart,
            semesterEnd = semesterEnd,
            isDarkTheme = prefs.isDarkTheme,
            wasConfigured = !configuredKey.isNullOrBlank(),
        )

        provideContent {
            val size = LocalSize.current
            val isWide = size.width >= 230.dp
            CourseCardWidgetContent(
                context = appContext,
                appWidgetId = appWidgetId,
                state = state,
                isWide = isWide,
                hasAnyCoursesInCache = allCourses.isNotEmpty(),
            )
        }
    }

    companion object {
        private val COMPACT_SIZE = DpSize(130.dp, 110.dp)
        private val WIDE_SIZE = DpSize(250.dp, 72.dp)
    }
}

@Composable
private fun CourseCardWidgetContent(
    context: Context,
    appWidgetId: Int,
    state: WidgetCourseCardState,
    isWide: Boolean,
    hasAnyCoursesInCache: Boolean,
) {
    val palette = widgetPalette(state.isDarkTheme)
    val cardAction = if (!state.courseKey.isNullOrBlank()) {
        actionStartActivity(buildOpenCourseIntent(context, state.courseKey))
    } else if (hasAnyCoursesInCache && appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
        actionStartActivity(buildConfigIntent(context, appWidgetId))
    } else {
        actionStartActivity(buildOpenAppIntent(context))
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(palette.border)
            .cornerRadius(14.dp)
            .padding(1.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.bg)
                .cornerRadius(13.dp)
                .clickable(cardAction)
                .padding(12.dp),
        ) {
            if (state.courseKey == null) {
                EmptyCourseWidgetBody(state = state, palette = palette)
            } else if (isWide) {
                WideCourseWidgetBody(state = state, palette = palette)
            } else {
                CompactCourseWidgetBody(state = state, palette = palette)
            }
        }
    }
}

@Composable
private fun EmptyCourseWidgetBody(
    state: WidgetCourseCardState,
    palette: WidgetPalette,
) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = state.code.uppercase(),
            style = TextStyle(
                color = palette.accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            ),
            maxLines = 1,
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = state.name,
            style = TextStyle(
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
            ),
            maxLines = 2,
        )
        Spacer(modifier = GlanceModifier.height(3.dp))
        Text(
            text = state.locationLine,
            style = TextStyle(
                color = palette.textMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif,
            ),
            maxLines = 2,
        )
    }
}

@Composable
private fun CompactCourseWidgetBody(
    state: WidgetCourseCardState,
    palette: WidgetPalette,
) {
    val statusColor = palette.statusColor(state.status)
    val statusSoft = palette.statusSoft(state.status)

    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.code,
                style = TextStyle(
                    color = palette.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Box(
                modifier = GlanceModifier
                    .background(statusSoft)
                    .cornerRadius(6.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = WidgetStateMapper.trafficLightShortLabel(state.status),
                    style = TextStyle(
                        color = statusColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(4.dp))

        Text(
            text = state.name,
            style = TextStyle(
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
            ),
            maxLines = 2,
        )

        Spacer(modifier = GlanceModifier.height(4.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.nextScheduleLine,
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
        }

        val block = state.blockNumber
        val blockUrl = state.blocoUrl
        if (block != null && blockUrl != null) {
            Spacer(modifier = GlanceModifier.height(4.dp))
            BlocoWidgetChip(
                blockNumber = block,
                palette = palette,
                onClick = actionStartActivity(buildOpenUrlIntent(blockUrl)),
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        LinearProgressIndicator(
            progress = state.usedRatio,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(4.dp)
                .cornerRadius(2.dp),
            color = statusColor,
            backgroundColor = palette.surfaceMuted,
        )
        Spacer(modifier = GlanceModifier.height(4.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.absencesShortLine,
                style = TextStyle(
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = FontFamily.Monospace,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Text(
                text = state.gradeShortLine,
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WideCourseWidgetBody(
    state: WidgetCourseCardState,
    palette: WidgetPalette,
) {
    val statusColor = palette.statusColor(state.status)
    val statusSoft = palette.statusSoft(state.status)

    Row(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.code,
                    style = TextStyle(
                        color = palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = state.nextScheduleLine,
                    style = TextStyle(
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = state.name,
                style = TextStyle(
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val block = state.blockNumber
                val blockUrl = state.blocoUrl
                if (block != null && blockUrl != null) {
                    BlocoWidgetChip(
                        blockNumber = block,
                        palette = palette,
                        onClick = actionStartActivity(buildOpenUrlIntent(blockUrl)),
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                }
                Text(
                    text = state.locationLine,
                    style = TextStyle(
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(10.dp))

        Box(
            modifier = GlanceModifier
                .width(114.dp)
                .background(palette.surface)
                .cornerRadius(10.dp)
                .padding(8.dp),
        ) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.absencesShortLine,
                        style = TextStyle(
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        ),
                        modifier = GlanceModifier.defaultWeight(),
                        maxLines = 1,
                    )
                    Box(
                        modifier = GlanceModifier
                            .background(statusSoft)
                            .cornerRadius(4.dp)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = WidgetStateMapper.trafficLightShortLabel(state.status),
                            style = TextStyle(
                                color = statusColor,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.height(3.dp))
                LinearProgressIndicator(
                    progress = state.usedRatio,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .cornerRadius(2.dp),
                    color = statusColor,
                    backgroundColor = palette.surfaceMuted,
                )
                Spacer(modifier = GlanceModifier.height(3.dp))
                Text(
                    text = state.absencesDetailLine,
                    style = TextStyle(
                        color = palette.textMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = state.gradeShortLine,
                    style = TextStyle(
                        color = palette.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun BlocoWidgetChip(
    blockNumber: String,
    palette: WidgetPalette,
    onClick: androidx.glance.action.Action,
) {
    Box(
        modifier = GlanceModifier
            .background(palette.routeBorder)
            .cornerRadius(6.dp)
            .padding(1.dp),
    ) {
        Box(
            modifier = GlanceModifier
                .background(palette.routeSoft)
                .cornerRadius(5.dp)
                .clickable(onClick)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = "Bloco $blockNumber",
                style = TextStyle(
                    color = palette.routeText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                ),
                maxLines = 1,
            )
        }
    }
}

internal fun buildOpenCourseIntent(context: Context, courseKey: String): Intent =
    Intent(context, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_COURSE_KEY, courseKey)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

internal fun buildOpenAppIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

internal fun buildConfigIntent(context: Context, appWidgetId: Int): Intent =
    Intent(context, CourseWidgetConfigActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

internal fun buildOpenUrlIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

class CourseCardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CourseCardWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetBindingsStore(context)
        for (id in appWidgetIds) {
            store.remove(id)
        }
    }
}
