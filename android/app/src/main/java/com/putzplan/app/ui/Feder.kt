package com.putzplan.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Taktiles Feder-Feedback beim Antippen ohne deprecated `composed {}`.
 * Schatten werden nur noch gerendert, wenn [mitSchatten] aktiv ist (Standard: nur bei
 * betonten Elementen mit Akzentfarbe und >= 4.dp Ruhe-Elevation), sodass transparente
 * TextButtons und FilterChips keine grauen Schatten-Artefakte erhalten.
 */
@Composable
fun Modifier.federPress(
    pressScale: Float = 0.97f,
    akzent: Color? = null,
    form: Shape = MaterialTheme.shapes.medium,
    ruheElevation: Dp = 6.dp,
    gedruecktElevation: Dp = 2.dp,
    mitSchatten: Boolean = akzent != null && ruheElevation >= 4.dp,
    haptik: Boolean = false
): Modifier {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val maxOffset = with(density) { 2.5.dp.toPx() }

    var zielScale by remember { mutableFloatStateOf(1f) }
    var zielX by remember { mutableFloatStateOf(0f) }
    var zielY by remember { mutableFloatStateOf(0f) }
    var zielElevation by remember(ruheElevation) { mutableStateOf(ruheElevation) }

    val feder = spring<Float>(dampingRatio = 0.74f, stiffness = 380f)
    val scale by animateFloatAsState(zielScale, feder, label = "federScale")
    val offX by animateFloatAsState(zielX, feder, label = "federX")
    val offY by animateFloatAsState(zielY, feder, label = "federY")
    val elevation by animateDpAsState(
        zielElevation,
        spring(dampingRatio = 0.74f, stiffness = 380f),
        label = "federElev"
    )

    val schatten = akzent?.copy(alpha = 0.28f) ?: Color.Black.copy(alpha = 0.16f)

    val basis = if (mitSchatten && ruheElevation > 0.dp) {
        this.shadow(
            elevation = elevation,
            shape = form,
            clip = false,
            ambientColor = schatten,
            spotColor = schatten
        )
    } else {
        this
    }

    return basis
        .pointerInput(pressScale, ruheElevation, gedruecktElevation, haptik) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (haptik) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                val cx = size.width / 2f
                val cy = size.height / 2f
                zielX = (down.position.x - cx).coerceIn(-maxOffset, maxOffset)
                zielY = (down.position.y - cy).coerceIn(-maxOffset, maxOffset)
                zielScale = pressScale
                zielElevation = gedruecktElevation
                waitForUpOrCancellation()
                zielScale = 1f
                zielX = 0f
                zielY = 0f
                zielElevation = ruheElevation
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationX = offX
            translationY = offY
        }
}

/**
 * Schlanke, schattenfreie Feder-Variante für flache Material-3-Karten, Pills und Buttons.
 */
@Composable
fun Modifier.federDruck(
    pressScale: Float = 0.97f,
    haptik: Boolean = false
): Modifier = federPress(
    pressScale = pressScale,
    akzent = null,
    ruheElevation = 0.dp,
    gedruecktElevation = 0.dp,
    mitSchatten = false,
    haptik = haptik
)
