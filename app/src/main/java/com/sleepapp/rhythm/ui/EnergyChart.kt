package com.sleepapp.rhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.sleepapp.rhythm.domain.EnergyPoint

private const val DAY_MINUTES = 960f

@Composable
fun EnergyChart(curve: List<EnergyPoint>, minutesSinceWake: Float, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val marker = MaterialTheme.colorScheme.tertiary
    Canvas(modifier) {
        val path = Path()
        curve.forEachIndexed { i, p ->
            val x = p.minutesSinceWake / DAY_MINUTES * size.width
            val y = size.height - p.level / 100f * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(width = 6f))
        if (minutesSinceWake in 0f..DAY_MINUTES) {
            val x = minutesSinceWake / DAY_MINUTES * size.width
            drawLine(marker, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
        }
    }
}
