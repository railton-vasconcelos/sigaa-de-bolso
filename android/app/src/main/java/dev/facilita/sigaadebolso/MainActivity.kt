package dev.facilita.sigaadebolso

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.facilita.sigaadebolso.di.AppContainer
import dev.facilita.sigaadebolso.ui.theme.CortaCaminhoLogo
import dev.facilita.sigaadebolso.ui.theme.InstrumentoTheme
import dev.facilita.sigaadebolso.ui.theme.InstrumentoThemeTokens

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appContainer = AppContainer(this)

        setContent {
            var isDark by remember { mutableStateOf(true) }
            InstrumentoTheme(darkTheme = isDark) {
                BootstrapScreen(
                    isDark = isDark,
                    onToggleTheme = { isDark = !isDark },
                )
            }
        }
    }
}

@Composable
private fun BootstrapScreen(
    isDark: Boolean,
    onToggleTheme: () -> Unit,
) {
    val colors = InstrumentoThemeTokens.colors

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
        color = colors.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CortaCaminhoLogo(size = 32.dp)
                Text(
                    text = "SIGAA de Bolso",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Fundação Android pronta",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                    )
                    Text(
                        text = "Conexão direta com si3.ufc.br, zero servidor próprio e design system 02. Instrumento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "facilita.dev/agenda",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onToggleTheme,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.accentContrast,
                ),
            ) {
                Text(
                    text = if (isDark) "Ativar claro suave" else "Ativar escuro",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
