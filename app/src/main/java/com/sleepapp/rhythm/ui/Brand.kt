package com.sleepapp.rhythm.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.sleepapp.rhythm.R

private const val RESTING_CORNER_PERCENT = 30
private const val PRESSED_CORNER_PERCENT = 50

/**
 * Softly rounded at rest, springs to fully round while pressed.
 * [primary] uses the accent colour; otherwise the tonal container colours, which keep contrast on any wallpaper.
 */
@Composable
fun MorphButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateIntAsState(
        targetValue = if (pressed) PRESSED_CORNER_PERCENT else RESTING_CORNER_PERCENT,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "buttonCorner",
    )
    val colors = if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(percent = corner.coerceIn(0, 50)),
        colors = colors,
        interactionSource = interaction,
        content = content,
    )
}

/** Roboto Flex (OFL): narrow and slightly slanted, for large numbers and titles. */
@OptIn(ExperimentalTextApi::class)
fun robotoFlex(wdth: Float = 50f, slnt: Float = -10f, wght: Int = 500): FontFamily = FontFamily(
    Font(
        R.font.roboto_flex,
        weight = FontWeight(wght),
        variationSettings = FontVariation.Settings(
            FontVariation.Setting("wdth", wdth),
            FontVariation.Setting("slnt", slnt),
            FontVariation.weight(wght),
            FontVariation.Setting("opsz", 144f),
        ),
    ),
)

val EnergyAmber = androidx.compose.ui.graphics.Color(0xFFF3C969)
val NowCoral = androidx.compose.ui.graphics.Color(0xFFFF8A7A)

/** Sleep is always indigo, whatever the wallpaper makes the accent colour. */
val SleepIndigo = androidx.compose.ui.graphics.Color(0xFF8A97FF)
val SleepIndigoDeep = androidx.compose.ui.graphics.Color(0xFF2A2F78)
