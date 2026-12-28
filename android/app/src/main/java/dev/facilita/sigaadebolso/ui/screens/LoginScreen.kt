package dev.facilita.sigaadebolso.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.data.sigaa.SigaaBond
import dev.facilita.sigaadebolso.ui.components.InstrumentoCard
import dev.facilita.sigaadebolso.ui.components.InstrumentoIcons
import dev.facilita.sigaadebolso.ui.components.InstrumentoPrimaryButton
import dev.facilita.sigaadebolso.ui.components.InstrumentoSecondaryButton
import dev.facilita.sigaadebolso.ui.components.SectionEyebrow
import dev.facilita.sigaadebolso.ui.components.StatusPill
import dev.facilita.sigaadebolso.ui.theme.CortaCaminhoLogo
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens

data class LoginUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val pendingBonds: List<SigaaBond> = emptyList(),
    val webViewSuggestedReason: String? = null,
    val webViewTargetUrl: String? = null,
)

@Composable
fun LoginScreen(
    state: LoginUiState,
    hasOfflineCache: Boolean,
    lastCrashSummary: String? = null,
    onDismissLastCrash: () -> Unit = {},
    onLoginSubmit: (username: String, password: String) -> Unit,
    onSelectBond: (SigaaBond) -> Unit,
    onCancelBondSelection: () -> Unit,
    onOpenWebView: (targetUrl: String?) -> Unit,
    onContinueOffline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CortaCaminhoLogo(size = 38.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "SIGAA de Bolso",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.text,
                )
                Text(
                    text = "UFC · conexão direta no si3.ufc.br",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                )
            }
        }

        if (!lastCrashSummary.isNullOrBlank()) {
            InstrumentoCard(
                backgroundColor = colors.warnSoft,
                borderColor = colors.warn.copy(alpha = 0.5f),
            ) {
                SectionEyebrow("Diagnóstico local (último erro)")
                Text(
                    text = lastCrashSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.warn,
                )
                InstrumentoSecondaryButton(
                    text = "Fechar aviso",
                    onClick = onDismissLastCrash,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (state.pendingBonds.isNotEmpty()) {
            BondSelectionSection(
                bonds = state.pendingBonds,
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
                onSelectBond = onSelectBond,
                onBackToLogin = onCancelBondSelection,
            )
        } else {
            InstrumentoCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)) {
                SectionEyebrow("Acesso direto")
                Text(
                    text = "Entre com sua conta do SIGAA",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
                Text(
                    text = "Seu usuário e senha vão direto do celular para si3.ufc.br e ficam criptografados no Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )

                Spacer(modifier = Modifier.height(4.dp))

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderStrong,
                    focusedTextColor = colors.text,
                    unfocusedTextColor = colors.text,
                    cursorColor = colors.accent,
                    focusedLabelColor = colors.accent,
                    unfocusedLabelColor = colors.textMuted,
                    focusedContainerColor = colors.surfaceMuted,
                    unfocusedContainerColor = colors.surfaceMuted,
                )

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Usuário SIGAA") },
                    singleLine = true,
                    enabled = !state.isLoading,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Senha") },
                    singleLine = true,
                    enabled = !state.isLoading,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) InstrumentoIcons.EyeOff else InstrumentoIcons.Eye,
                                contentDescription = if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                                tint = colors.textMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (!state.isLoading && username.isNotBlank() && password.isNotEmpty()) {
                                onLoginSubmit(username, password)
                            }
                        },
                    ),
                    shape = RoundedCornerShape(8.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = colors.dangerSoft,
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.danger,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (!state.webViewSuggestedReason.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = colors.warnSoft,
                        border = BorderStroke(1.dp, colors.warn.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = state.webViewSuggestedReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.warn,
                            )
                            InstrumentoSecondaryButton(
                                text = "Abrir login isolado (WebView)",
                                onClick = { onOpenWebView(state.webViewTargetUrl) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                InstrumentoPrimaryButton(
                    text = if (state.isLoading) "Conectando ao SIGAA..." else "Entrar no SIGAA",
                    enabled = !state.isLoading && username.isNotBlank() && password.isNotEmpty(),
                    onClick = { onLoginSubmit(username, password) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Baixando turmas e histórico direto do aparelho...",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                }

                InstrumentoSecondaryButton(
                    text = "Usar navegador isolado (CAPTCHA)",
                    enabled = !state.isLoading,
                    onClick = { onOpenWebView(null) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (hasOfflineCache) {
                    InstrumentoSecondaryButton(
                        text = "Abrir dados salvos offline",
                        enabled = !state.isLoading,
                        onClick = onContinueOffline,
                        contentColor = colors.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        InstrumentoCard(
            backgroundColor = colors.surfaceMuted,
            borderColor = colors.border,
        ) {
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
                Text(
                    text = "Privacidade verificável",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text,
                )
            }
            Text(
                text = "Zero servidor próprio · zero telemetria · backup na nuvem desativado (allowBackup=false) · credenciais cifradas via Tink AES-256-GCM no Android Keystore.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill("si3.ufc.br", colors.accent, colors.accentSoft)
                StatusPill("local-first", colors.ok, colors.okSoft)
            }
        }
    }
}

@Composable
private fun BondSelectionSection(
    bonds: List<SigaaBond>,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectBond: (SigaaBond) -> Unit,
    onBackToLogin: () -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors

    InstrumentoCard {
        SectionEyebrow("vinculos.jsf")
        Text(
            text = "Escolha seu vínculo",
            style = MaterialTheme.typography.titleMedium,
            color = colors.text,
        )
        Text(
            text = "Sua conta tem mais de um vínculo no SIGAA. Selecione o curso que deseja acompanhar:",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.danger,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (bond in bonds) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isLoading) { onSelectBond(bond) },
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceElevated,
                    border = BorderStroke(1.dp, colors.borderStrong),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = bond.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.text,
                        )
                        val meta = listOfNotNull(
                            bond.registration?.let { "Matrícula $it" },
                            bond.unit,
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        InstrumentoSecondaryButton(
            text = "Trocar usuário",
            enabled = !isLoading,
            onClick = onBackToLogin,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
