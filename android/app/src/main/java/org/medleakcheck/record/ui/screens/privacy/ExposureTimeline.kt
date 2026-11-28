package org.medleakcheck.record.ui.screens.privacy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.max
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.TimelinePoint
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.theme.colors

/** One point of the step chart, with the position of its date as a day number. */
internal data class ChartPoint(val day: Long, val value: Int, val level: RiskLevel, val label: String)

internal fun chartPoints(points: List<TimelinePoint>): List<ChartPoint> {
    val fmt = DateTimeFormatter.ofPattern("MMM yy")
    return points.mapNotNull { p ->
        val date = try { LocalDate.parse(p.date.take(10)) } catch (_: Exception) { return@mapNotNull null }
        ChartPoint(date.toEpochDay(), p.exposureAfter.coerceIn(0, 100), RiskLevel.fromApi(p.levelAfter), date.format(fmt))
    }.sortedBy { it.day }
}

/**
 * Exposure index over time as a step chart drawn on a Canvas: every leak lifts the line; markers carry the
 * colour of the level reached. Threshold lines at 25 / 50 / 75 mark the level boundaries.
 */
@Composable
fun ExposureTimeline(points: List<TimelinePoint>, modifier: Modifier = Modifier) {
    val data = chartPoints(points)
    if (data.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val markerRing = MaterialTheme.colorScheme.surface
    val markerColors = data.map { it.level.colors().accent }
    val labelStyle = TextStyle(color = textColor, fontSize = 10.sp)
    val description = stringResource(R.string.timeline_description, data.size, data.first().value, data.last().value)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(190.dp)
            .semantics { contentDescription = description },
    ) {
        val left = 30.dp.toPx()
        val right = 12.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = 24.dp.toPx()
        val w = size.width - left - right
        val h = size.height - top - bottom
        fun y(v: Int) = top + h * (1f - v / 100f)

        val minDay = data.first().day
        val maxDay = data.last().day
        val span = max(maxDay - minDay, 60L).toFloat()
        val startDay = minDay - span * 0.12f
        val endDay = maxDay + span * 0.12f
        fun x(day: Float) = left + w * ((day - startDay) / (endDay - startDay))

        // grid + y labels
        for (v in listOf(0, 25, 50, 75, 100)) {
            drawLine(grid, Offset(left, y(v)), Offset(left + w, y(v)), strokeWidth = 1.dp.toPx(), pathEffect = if (v in 25..75) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null)
            val layout = measurer.measure(v.toString(), labelStyle)
            drawText(layout, topLeft = Offset(left - 6.dp.toPx() - layout.size.width, y(v) - layout.size.height / 2f))
        }

        // step path
        val path = Path().apply {
            moveTo(x(startDay), y(0))
            var prevValue = 0
            data.forEach { p ->
                lineTo(x(p.day.toFloat()), y(prevValue))
                lineTo(x(p.day.toFloat()), y(p.value))
                prevValue = p.value
            }
            lineTo(x(endDay), y(prevValue))
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(x(endDay), y(0))
            lineTo(x(startDay), y(0))
            close()
        }
        drawPath(fill, line.copy(alpha = 0.12f))
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // incident markers + x labels (skip a label that would overlap the previous one)
        var lastLabelEnd = Float.NEGATIVE_INFINITY
        data.forEachIndexed { i, p ->
            val c = Offset(x(p.day.toFloat()), y(p.value))
            drawCircle(markerRing, radius = 8.dp.toPx(), center = c)
            drawCircle(markerColors[i], radius = 6.dp.toPx(), center = c)
            val layout = measurer.measure(p.label, labelStyle)
            val lx = (c.x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
            if (lx > lastLabelEnd + 4.dp.toPx()) {
                drawText(layout, topLeft = Offset(lx, top + h + 6.dp.toPx()))
                lastLabelEnd = lx + layout.size.width
            }
        }
    }
}
