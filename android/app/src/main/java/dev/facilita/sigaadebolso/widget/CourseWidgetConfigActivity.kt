package dev.facilita.sigaadebolso.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.data.local.AppPreferencesState
import dev.facilita.sigaadebolso.di.AppContainerHolder
import dev.facilita.sigaadebolso.domain.model.CourseSnapshot
import dev.facilita.sigaadebolso.domain.rules.TrafficLightStatus
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoPrimaryButton
import dev.facilita.sigaadebolso.ui.components.InstrumentoSecondaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.TrafficLightBadge
import dev.facilita.sigaadebolso.ui.theme.CortaCaminhoLogo
import dev.facilita.sigaadebolso.ui.theme.InstrumentoTheme
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens
import kotlinx.coroutines.launch

/**
 * Activity de configuração de cada instância do CourseCardWidget.
 * Permite escolher exatamente qual cadeira o widget acompanha na tela inicial.
 */
class CourseWidgetConfigActivity : ComponentActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setResult(
            Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
        )

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val container = AppContainerHolder.get(this)
        val bindings = WidgetBindingsStore(this)
        val initialSelectedKey = bindings.getCourseKey(appWidgetId)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            val prefs by container.appPreferences.stateFlow.collectAsState(initial = AppPreferencesState())
            val courses by container.repository.coursesFlow.collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            LaunchedEffect(prefs.isDarkTheme) {
                if (prefs.isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
            }

            InstrumentoTheme(darkTheme = prefs.isDarkTheme) {
                CourseWidgetConfigScreen(
                    courses = courses,
                    selectedCourseKey = initialSelectedKey,
                    onPickCourse = { course ->
                        scope.launch {
                            bindings.saveCourseKey(appWidgetId, course.courseKey)
                            WidgetUpdater.refreshCourseWidgetByAppWidgetId(
                                context = this@CourseWidgetConfigActivity,
                                appWidgetId = appWidgetId,
                            )
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                            )
                            finish()
                        }
                    },
                    onOpenApp = {
                        startActivity(buildOpenAppIntent(this@CourseWidgetConfigActivity))
                        finish()
                    },
                    onCancel = { finish() },
                )
            }
        }
    }
}

@Composable
private fun CourseWidgetConfigScreen(
    courses: List<CourseSnapshot>,
    selectedCourseKey: String?,
    onPickCourse: (CourseSnapshot) -> Unit,
    onOpenApp: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors
    var query by remember { mutableStateOf("") }

    val filtered = remember(courses, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            courses
        } else {
            courses.filter { course ->
                course.name.lowercase().contains(needle) ||
                    course.code.lowercase().contains(needle) ||
                    course.blockNumber?.lowercase()?.contains(needle) == true
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CortaCaminhoLogo(size = 30.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Escolher cadeira",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.text,
                    )
                    Text(
                        text = "Cada widget acompanha 1 disciplina na tela inicial.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        if (courses.size > 3) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Filtrar por nome, código ou bloco") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.border,
                        focusedLabelColor = colors.accent,
                        unfocusedLabelColor = colors.textMuted,
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text,
                        cursorColor = colors.accent,
                    ),
                )
            }
        }

        if (courses.isEmpty()) {
            item {
                InstrumentoCard(backgroundColor = colors.surfaceElevated) {
                    SectionEyebrow("Sem turmas em cache")
                    Text(
                        text = "Conecte-se ao SIGAA no app antes de vincular uma cadeira ao widget.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    InstrumentoPrimaryButton(
                        text = "Abrir SIGAA de Bolso",
                        onClick = onOpenApp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                InstrumentoCard {
                    Text(
                        text = "Nenhuma cadeira encontrada para \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }
        } else {
            item {
                SectionEyebrow("Disciplinas sincronizadas (${filtered.size})")
            }

            items(filtered, key = { it.courseKey }) { course ->
                val isSelected = course.courseKey == selectedCourseKey
                val allowance = course.computedAllowance()
                val status = allowance?.status ?: TrafficLightStatus.OK
                val absencesText = WidgetStateMapper.formatAbsencesCompact(course)
                val gradeText = WidgetStateMapper.extractPrimaryGradeText(course)

                InstrumentoCard(
                    borderColor = if (isSelected) colors.accent else colors.border,
                    backgroundColor = if (isSelected) colors.surfaceElevated else colors.surface,
                    onClick = { onPickCourse(course) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isSelected) "${course.code} · ATUAL" else course.code,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                        )
                        TrafficLightBadge(status = status)
                    }
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = course.blockNumber?.let { "Bloco $it · Faltas: $absencesText" }
                                ?: "Faltas: $absencesText",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Média $gradeText",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            InstrumentoSecondaryButton(
                text = "Cancelar",
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
