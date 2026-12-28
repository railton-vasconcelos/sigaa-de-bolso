package dev.facilita.sigaadebolso.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens

enum class MainTab(
    val label: String,
    val icon: ImageVector,
) {
    HOME("Início", InstrumentoIcons.Home),
    TIMETABLE("Grade", InstrumentoIcons.Calendar),
    SETTINGS("Ajustes", InstrumentoIcons.Settings),
}

sealed interface AppScreen {
    data object Login : AppScreen
    data class Main(val tab: MainTab = MainTab.HOME) : AppScreen
    data class CourseDetail(val courseKey: String, val returnTab: MainTab = MainTab.HOME) : AppScreen
}

@Composable
fun InstrumentoBottomNav(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (tab in MainTab.entries) {
                val selected = tab == activeTab
                val tint = if (selected) colors.accent else colors.textMuted
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTab(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) colors.accentSoft else colors.surface,
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                        )
                    }
                }
            }
        }
    }
}
