package dev.facilita.sigaadebolso.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.data.local.AppPreferences
import dev.facilita.sigaadebolso.data.local.AppPreferencesState
import dev.facilita.sigaadebolso.domain.model.SyncMeta
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.components.InstrumentoPrimaryButton
import dev.facilita.sigaadebolso.ui.components.InstrumentoSecondaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.StatusPill
import dev.facilita.sigaadebolso.ui.components.formatSyncTimestamp
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens

@Composable
fun SettingsScreen(
    prefs: AppPreferencesState,
    syncMeta: SyncMeta,
    isSyncing: Boolean,
    hasNotificationPermission: Boolean,
    calendarFeedback: String?,
    onToggleTheme: (Boolean) -> Unit,
    onToggleSyncEnabled: (Boolean) -> Unit,
    onChangeSyncInterval: (Int) -> Unit,
    onManualSync: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleNotifyNewGrade: (Boolean) -> Unit,
    onToggleNotifyNewAbsence: (Boolean) -> Unit,
    onToggleNotifyAbsenceLimit: (Boolean) -> Unit,
    onToggleNotifyNewMaterial: (Boolean) -> Unit,
    onChangeCampus: (String) -> Unit,
    onRefreshCalendar: () -> Unit,
    onLogoutConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    var showLogoutDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .statusBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
                Text(
                    text = "Design System 02. Instrumento · local-first",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
            }
        }

        item {
            InstrumentoCard {
                SectionEyebrow("Aparência")
                ToggleRow(
                    title = "Modo escuro (padrão)",
                    subtitle = if (prefs.isDarkTheme) "Fundo #0F1115 de alto conforto" else "Claro suave fosco #D2D7DE",
                    checked = prefs.isDarkTheme,
                    onCheckedChange = onToggleTheme,
                )
            }
        }

        item {
            InstrumentoCard {
                SectionEyebrow("Sincronização em segundo plano")
                ToggleRow(
                    title = "Sync automático (WorkManager)",
                    subtitle = "Executa com internet ativa e bateria fora do modo crítico.",
                    checked = prefs.syncEnabled,
                    onCheckedChange = onToggleSyncEnabled,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (hours in listOf(6, 8, 12)) {
                        FilterChip(
                            selected = prefs.syncIntervalHours == hours,
                            enabled = prefs.syncEnabled,
                            onClick = { onChangeSyncInterval(hours) },
                            label = { Text("${hours}h", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.accent,
                                containerColor = colors.surfaceMuted,
                                labelColor = colors.textSecondary,
                            ),
                        )
                    }
                }
                Text(
                    text = "Última atualização: ${formatSyncTimestamp(syncMeta.lastSyncedAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )
                InstrumentoPrimaryButton(
                    text = if (isSyncing) "Sincronizando..." else "Sincronizar agora",
                    enabled = !isSyncing,
                    onClick = onManualSync,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            InstrumentoCard {
                SectionEyebrow("Notificações locais")
                ToggleRow(
                    title = "Alertas no aparelho",
                    subtitle = "Gerados localmente pelo ChangeDetector após cada sync.",
                    checked = prefs.notificationsEnabled,
                    onCheckedChange = onToggleNotifications,
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = colors.warnSoft,
                        border = BorderStroke(1.dp, colors.warn.copy(alpha = 0.4f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Permissão de notificação desativada no Android 13+.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.warn,
                            )
                            InstrumentoSecondaryButton(
                                text = "Permitir notificações",
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.border)

                ToggleRow(
                    title = "Nova nota lançada",
                    subtitle = "Avisa quando uma avaliação recebe nota ou é atualizada.",
                    checked = prefs.notifyNewGrade,
                    enabled = prefs.notificationsEnabled,
                    onCheckedChange = onToggleNotifyNewGrade,
                )
                ToggleRow(
                    title = "Nova falta registrada",
                    subtitle = "Avisa quando o total de faltas da cadeira sobe.",
                    checked = prefs.notifyNewAbsence,
                    enabled = prefs.notificationsEnabled,
                    onCheckedChange = onToggleNotifyNewAbsence,
                )
                ToggleRow(
                    title = "Limite ≥ 75% / ≥ 80%",
                    subtitle = "Alerta de proximidade do limite de 25% da UFC.",
                    checked = prefs.notifyAbsenceLimit,
                    enabled = prefs.notificationsEnabled,
                    onCheckedChange = onToggleNotifyAbsenceLimit,
                )
                ToggleRow(
                    title = "Novo arquivo ou tarefa",
                    subtitle = "Avisa sobre materiais publicados na Turma Virtual.",
                    checked = prefs.notifyNewMaterial,
                    enabled = prefs.notificationsEnabled,
                    onCheckedChange = onToggleNotifyNewMaterial,
                )
            }
        }

        item {
            InstrumentoCard {
                SectionEyebrow("Calendário UFC & Campus")
                Text(
                    text = "Define quais feriados municipais entram na regra de próxima aula e no EXDATE do arquivo .ics.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for ((slug, label) in AppPreferences.SUPPORTED_CAMPUSES) {
                        FilterChip(
                            selected = prefs.campusScope == slug,
                            onClick = { onChangeCampus(slug) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentSoft,
                                selectedLabelColor = colors.accent,
                                containerColor = colors.surfaceMuted,
                                labelColor = colors.textSecondary,
                            ),
                        )
                    }
                }
                InstrumentoSecondaryButton(
                    text = "Atualizar feriados (JSON público)",
                    onClick = onRefreshCalendar,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!calendarFeedback.isNullOrBlank()) {
                    Text(
                        text = calendarFeedback,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                    )
                }
            }
        }

        item {
            InstrumentoCard(backgroundColor = colors.surfaceMuted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = InstrumentoIcons.Shield,
                        contentDescription = null,
                        tint = colors.ok,
                        modifier = Modifier.size(18.dp),
                    )
                    SectionEyebrow("Privacidade & Auditoria")
                }
                Text(
                    text = "• Zero servidor próprio ou proxy de login.\n" +
                        "• Zero telemetria, analytics ou envio de erro externo.\n" +
                        "• Credenciais cifradas em DataStore + Tink AES-256-GCM (Android Keystore).\n" +
                        "• Únicos hosts permitidos: si3.ufc.br (autenticação/dados) e facilita.dev (JSON estático opcional de feriados).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("allowBackup=false", colors.ok, colors.okSoft)
                    StatusPill("HTTPS estrito", colors.accent, colors.accentSoft)
                }
            }
        }

        item {
            InstrumentoCard(borderColor = colors.danger.copy(alpha = 0.4f)) {
                SectionEyebrow("Sessão & Cofre")
                Text(
                    text = "Remove usuário e senha do Android Keystore, apaga o banco Room offline e cancela o sync automático.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                InstrumentoSecondaryButton(
                    text = "Sair e limpar cofre",
                    onClick = { showLogoutDialog = true },
                    contentColor = colors.danger,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.text,
            textContentColor = colors.textSecondary,
            title = { Text("Sair e limpar cofre?") },
            text = {
                Text("Suas credenciais criptografadas, turmas em cache e agendamento de sync serão apagados deste aparelho.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        onLogoutConfirmed()
                    },
                ) {
                    Text("Limpar tudo", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Cancelar", color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val colors = InstrumentoThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.text else colors.textMuted,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted,
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.accentContrast,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.surfaceMuted,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}
