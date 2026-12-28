package dev.facilita.sigaadebolso.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Logo oficial "Corta Caminho /" (4 formas geométricas em viewBox 32×32),
 * fiel a web/src/components/BrandMark.tsx.
 */
@Composable
fun CortaCaminhoLogo(
    size: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    val colors = InstrumentoThemeTokens.colors

    Canvas(modifier = modifier.size(size)) {
        val factor = this.size.minDimension / 32f
        scale(scaleX = factor, scaleY = factor, pivot = Offset.Zero) {
            rotate(degrees = -58f, pivot = Offset(16f, 16f)) {
                val trackPath = Path().apply {
                    arcTo(
                        rect = Rect(left = 5.6f, top = 16.6f, right = 10.8f, bottom = 21.8f),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = true,
                    )
                    lineTo(10.8f, 21.4f)
                    arcTo(
                        rect = Rect(left = 10.8f, top = 18.8f, right = 16.0f, bottom = 24.0f),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -180f,
                        forceMoveTo = false,
                    )
                    lineTo(16.0f, 10.6f)
                    arcTo(
                        rect = Rect(left = 16.0f, top = 8.0f, right = 21.2f, bottom = 13.2f),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false,
                    )
                    lineTo(21.2f, 12.8f)
                    arcTo(
                        rect = Rect(left = 21.2f, top = 10.2f, right = 26.4f, bottom = 15.4f),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -180f,
                        forceMoveTo = false,
                    )
                }

                drawPath(
                    path = trackPath,
                    color = colors.logoPath,
                    style = Stroke(
                        width = 2.8f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                drawLine(
                    color = colors.logoSlash,
                    start = Offset(3.5f, 16f),
                    end = Offset(26.2f, 16f),
                    strokeWidth = 3.1f,
                    cap = StrokeCap.Round,
                )

                val arrowHead = Path().apply {
                    moveTo(21.4f, 11.4f)
                    lineTo(26.8f, 16f)
                    lineTo(21.4f, 20.6f)
                }
                drawPath(
                    path = arrowHead,
                    color = colors.logoSlash,
                    style = Stroke(
                        width = 3.1f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                drawCircle(
                    color = colors.logoNode,
                    radius = 3f,
                    center = Offset(16f, 16f),
                )
            }
        }
    }
}
