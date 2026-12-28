package dev.facilita.sigaadebolso

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.facilita.sigaadebolso.data.local.AppPreferencesState
import dev.facilita.sigaadebolso.data.local.LastCrashStore
import dev.facilita.sigaadebolso.di.AppContainer
import dev.facilita.sigaadebolso.di.AppContainerHolder
import dev.facilita.sigaadebolso.ui.SigaaDeBolsoApp
import dev.facilita.sigaadebolso.ui.theme.InstrumentoTheme

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer
    private var pendingCourseKey by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LastCrashStore.installGlobalHandler(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        appContainer = AppContainerHolder.get(this)
        pendingCourseKey = intent?.getStringExtra(EXTRA_COURSE_KEY)

        setContent {
            val prefs by appContainer.appPreferences.stateFlow.collectAsState(initial = AppPreferencesState())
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
                SigaaDeBolsoApp(
                    container = appContainer,
                    initialCourseKey = pendingCourseKey,
                    onConsumedInitialCourseKey = { pendingCourseKey = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_COURSE_KEY)?.let { key ->
            pendingCourseKey = key
        }
    }

    companion object {
        const val EXTRA_COURSE_KEY = "dev.facilita.sigaadebolso.EXTRA_COURSE_KEY"
    }
}
