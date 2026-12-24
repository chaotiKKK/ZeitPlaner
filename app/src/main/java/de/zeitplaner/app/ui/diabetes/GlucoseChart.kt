package de.zeitplaner.app.ui.diabetes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import de.zeitplaner.app.domain.diabetes.DiabetesSettings
import de.zeitplaner.app.domain.diabetes.GlucoseCalculator
import de.zeitplaner.app.domain.diabetes.GlucosePoint
import de.zeitplaner.app.domain.diabetes.GlucoseUnit
import de.zeitplaner.app.ui.theme.TrafficGreenAccent
import de.zeitplaner.app.ui.theme.TrafficRedAccent

/**
 * Lightweight Compose Canvas chart for glucose readings in ascending time order.
 * Draws the target band, urgent thresholds, the connecting line and status-coloured points.
 */
@Composable
internal fun GlucoseChart(
    points: List<GlucosePoint>,
    settings: DiabetesSettings,
    unit: GlucoseUnit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lineColor = MaterialTheme.colorScheme.primary
    val targetColor = TrafficGreenAccent.copy(alpha = 0.16f)
    val urgentColor = TrafficRedAccent.copy(alpha = 0.40f)

    val values = points.map { it.valueMgDl }
    val lowest = minOf(values.min(), settings.targetLowMgDl)
    val highest = maxOf(values.max(), settings.targetHighMgDl)
    val yMin = minOf(40.0, lowest - 20.0, settings.urgentLowMgDl - 15.0).coerceAtLeast(20.0)
    val yMax = maxOf(400.0, highest + 20.0, settings.urgentHighMgDl + 15.0)
    val startTs = points.first().timestamp
    val endTs = points.last().timestamp
    val crossesDay = localDate(startTs) != localDate(endTs)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = GlucoseCalculator.format(yMax, unit, withUnit = false),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
                Text(
                    text = GlucoseCalculator.format(yMin, unit, withUnit = false),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
            }
            Spacer(Modifier.width(6.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                val w = size.width
                val h = size.height
                fun yFor(value: Double): Float =
                    (h - ((value - yMin) / (yMax - yMin)).toFloat() * h).coerceIn(0f, h)

                fun xFor(timestamp: Long): Float {
                    if (points.size <= 1 || endTs == startTs) return w / 2f
                    val fraction = (timestamp - startTs).toDouble() / (endTs - startTs).toDouble()
                    return (fraction * w).toFloat().coerceIn(0f, w)
                }

                val yHigh = yFor(settings.targetHighMgDl)
                val yLow = yFor(settings.targetLowMgDl)
                drawRect(
                    color = targetColor,
                    topLeft = Offset(0f, yHigh),
                    size = Size(w, (yLow - yHigh).coerceAtLeast(1f)),
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, yHigh),
                    end = Offset(w, yHigh),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, yLow),
                    end = Offset(w, yLow),
                    strokeWidth = 1.dp.toPx(),
                )
                val yUrgentLow = yFor(settings.urgentLowMgDl)
                val yUrgentHigh = yFor(settings.urgentHighMgDl)
                drawLine(
                    color = urgentColor,
                    start = Offset(0f, yUrgentLow),
                    end = Offset(w, yUrgentLow),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = urgentColor,
                    start = Offset(0f, yUrgentHigh),
                    end = Offset(w, yUrgentHigh),
                    strokeWidth = 1.dp.toPx(),
                )

                if (points.size > 1) {
                    val path = Path()
                    points.forEachIndexed { index, point ->
                        val x = xFor(point.timestamp)
                        val y = yFor(point.valueMgDl)
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                if (points.size <= 600) {
                    val radius = when {
                        points.size > 120 -> 1.8.dp.toPx()
                        points.size > 40 -> 2.4.dp.toPx()
                        else -> 3.4.dp.toPx()
                    }
                    points.forEach { point ->
                        drawCircle(
                            color = glucoseStatusAccent(GlucoseCalculator.statusFor(point.valueMgDl, settings)),
                            radius = radius,
                            center = Offset(xFor(point.timestamp), yFor(point.valueMgDl)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = clockLabel(startTs, includeDate = crossesDay),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
            if (points.size > 2) {
                Text(
                    text = clockLabel(startTs + (endTs - startTs) / 2, includeDate = false),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
            }
            Text(
                text = clockLabel(endTs, includeDate = crossesDay),
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
            )
        }
    }
}
