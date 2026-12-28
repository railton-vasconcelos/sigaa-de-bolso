package dev.facilita.sigaadebolso.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Conjunto mínimo de ícones geométricos 24x24 (stroke 1.8dp) alinhados ao Design System 02. Instrumento.
 * Evita adicionar ~15 MB de material-icons-extended ao APK.
 */
object InstrumentoIcons {
    private fun strokeIcon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    val Home: ImageVector by lazy {
        strokeIcon("Home") {
            moveTo(3f, 10.5f)
            lineTo(12f, 3f)
            lineTo(21f, 10.5f)
            moveTo(5.5f, 9.5f)
            lineTo(5.5f, 20f)
            lineTo(18.5f, 20f)
            lineTo(18.5f, 9.5f)
            moveTo(9.5f, 20f)
            lineTo(9.5f, 14f)
            lineTo(14.5f, 14f)
            lineTo(14.5f, 20f)
        }
    }

    val Calendar: ImageVector by lazy {
        strokeIcon("Calendar") {
            moveTo(4f, 6f)
            lineTo(20f, 6f)
            lineTo(20f, 20f)
            lineTo(4f, 20f)
            close()
            moveTo(8f, 3f)
            lineTo(8f, 7f)
            moveTo(16f, 3f)
            lineTo(16f, 7f)
            moveTo(4f, 10.5f)
            lineTo(20f, 10.5f)
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            moveTo(12f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, true, true, 11.99f, 8.5f)
            close()
            moveTo(12f, 3f)
            lineTo(12f, 5.5f)
            moveTo(12f, 18.5f)
            lineTo(12f, 21f)
            moveTo(3f, 12f)
            lineTo(5.5f, 12f)
            moveTo(18.5f, 12f)
            lineTo(21f, 12f)
            moveTo(5.6f, 5.6f)
            lineTo(7.4f, 7.4f)
            moveTo(16.6f, 16.6f)
            lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f)
            lineTo(16.6f, 7.4f)
            moveTo(7.4f, 16.6f)
            lineTo(5.6f, 18.4f)
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            moveTo(19f, 12f)
            arcTo(7f, 7f, 0f, true, true, 16.9f, 7f)
            moveTo(17f, 3.5f)
            lineTo(17f, 7.5f)
            lineTo(13f, 7.5f)
        }
    }

    val MapPin: ImageVector by lazy {
        strokeIcon("MapPin") {
            moveTo(12f, 21f)
            curveTo(12f, 21f, 6f, 14.8f, 6f, 10f)
            arcTo(6f, 6f, 0f, true, true, 18f, 10f)
            curveTo(18f, 14.8f, 12f, 21f, 12f, 21f)
            close()
            moveTo(12f, 7.8f)
            arcTo(2.2f, 2.2f, 0f, true, true, 11.99f, 7.8f)
            close()
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            moveTo(10.5f, 4.5f)
            arcTo(6f, 6f, 0f, true, true, 10.49f, 4.5f)
            close()
            moveTo(15f, 15f)
            lineTo(20f, 20f)
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            moveTo(12f, 4f)
            lineTo(12f, 15f)
            moveTo(7.5f, 10.5f)
            lineTo(12f, 15f)
            lineTo(16.5f, 10.5f)
            moveTo(5f, 19.5f)
            lineTo(19f, 19.5f)
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            moveTo(12f, 3f)
            lineTo(19.5f, 6f)
            lineTo(19.5f, 11.5f)
            curveTo(19.5f, 16f, 16.4f, 19.4f, 12f, 21f)
            curveTo(7.6f, 19.4f, 4.5f, 16f, 4.5f, 11.5f)
            lineTo(4.5f, 6f)
            close()
            moveTo(9f, 12f)
            lineTo(11.2f, 14.2f)
            lineTo(15.2f, 9.8f)
        }
    }

    val Clock: ImageVector by lazy {
        strokeIcon("Clock") {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
            close()
            moveTo(12f, 7.5f)
            lineTo(12f, 12f)
            lineTo(15.5f, 14f)
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            moveTo(2.5f, 12f)
            curveTo(5f, 7.5f, 8.2f, 5.5f, 12f, 5.5f)
            curveTo(15.8f, 5.5f, 19f, 7.5f, 21.5f, 12f)
            curveTo(19f, 16.5f, 15.8f, 18.5f, 12f, 18.5f)
            curveTo(8.2f, 18.5f, 5f, 16.5f, 2.5f, 12f)
            close()
            moveTo(12f, 9.5f)
            arcTo(2.5f, 2.5f, 0f, true, true, 11.99f, 9.5f)
            close()
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            moveTo(3f, 3f)
            lineTo(21f, 21f)
            moveTo(10f, 6f)
            curveTo(10.6f, 5.8f, 11.3f, 5.7f, 12f, 5.7f)
            curveTo(15.8f, 5.7f, 19f, 7.7f, 21.5f, 12f)
            curveTo(20.6f, 13.6f, 19.5f, 14.9f, 18.2f, 15.9f)
            moveTo(14.5f, 18f)
            curveTo(13.7f, 18.2f, 12.9f, 18.3f, 12f, 18.3f)
            curveTo(8.2f, 18.3f, 5f, 16.3f, 2.5f, 12f)
            curveTo(3.5f, 10.2f, 4.9f, 8.7f, 6.5f, 7.7f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        }
    }

    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink") {
            moveTo(14f, 4f)
            lineTo(20f, 4f)
            lineTo(20f, 10f)
            moveTo(20f, 4f)
            lineTo(11f, 13f)
            moveTo(17f, 14f)
            lineTo(17f, 19.5f)
            lineTo(4.5f, 19.5f)
            lineTo(4.5f, 7f)
            lineTo(10f, 7f)
        }
    }

    val Logout: ImageVector by lazy {
        strokeIcon("Logout") {
            moveTo(9.5f, 4f)
            lineTo(4.5f, 4f)
            lineTo(4.5f, 20f)
            lineTo(9.5f, 20f)
            moveTo(15f, 8f)
            lineTo(19.5f, 12f)
            lineTo(15f, 16f)
            moveTo(19.5f, 12f)
            lineTo(9.5f, 12f)
        }
    }
}
