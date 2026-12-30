package com.droidnova.notificationhistory.presentation.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Bello, the app's little bell: it swings gently, blinks now and then, and has a few sparkles
 * twinkling around it. Drawn in code (no image files), in the theme's primary color.
 */
@Composable
fun BellMascot(
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    /** Raises a hand and waves for a moment every few seconds (Home greeting). */
    waving: Boolean = false,
    /** The soft circle behind and the sparkles; off for small sizes like the top bar. */
    decorated: Boolean = true,
    /** Milliseconds until it stands still, for screens that stay open; null keeps it moving. */
    restsAfter: Long? = null
) {
    val body = MaterialTheme.colorScheme.primary
    val halo = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val sparkle = Color(0xFFF5B400)
    var resting by remember { mutableStateOf(false) }
    if (restsAfter != null) LaunchedEffect(Unit) {
        delay(restsAfter)
        resting = true
    }
    val pose = if (resting) restingPose() else livelyPose()
    val swing by pose.swing
    val eyeOpen by pose.eyeOpen
    val twinkle by pose.twinkle
    val breathe by pose.breathe
    val wave by pose.wave

    Canvas(modifier.size(size)) {
        val w = this.size.width
        val c = Offset(w / 2f, w / 2f)
        if (decorated) drawCircle(halo, radius = w * 0.46f * breathe, center = c)

        if (decorated) sparkle(Offset(w * 0.16f, w * 0.26f), w * 0.05f, sparkle.copy(alpha = 0.35f + 0.65f * twinkle))
        if (decorated) sparkle(Offset(w * 0.86f, w * 0.20f), w * 0.04f, sparkle.copy(alpha = 1f - 0.65f * twinkle))
        if (decorated) sparkle(Offset(w * 0.84f, w * 0.78f), w * 0.035f, sparkle.copy(alpha = 0.4f + 0.6f * twinkle))

        // Swings from the knob at the top, like a real bell.
        rotate(swing, pivot = Offset(w / 2f, w * 0.2f)) {
            drawCircle(body, radius = w * 0.045f, center = Offset(w / 2f, w * 0.2f))
            val bell = Path().apply {
                moveTo(w * 0.29f, w * 0.68f)
                cubicTo(w * 0.29f, w * 0.40f, w * 0.34f, w * 0.23f, w * 0.5f, w * 0.23f)
                cubicTo(w * 0.66f, w * 0.23f, w * 0.71f, w * 0.40f, w * 0.71f, w * 0.68f)
                close()
            }
            drawPath(bell, body)
            drawRoundRect(
                body,
                topLeft = Offset(w * 0.24f, w * 0.66f),
                size = Size(w * 0.52f, w * 0.07f),
                cornerRadius = CornerRadius(w * 0.035f)
            )
            drawCircle(body, radius = w * 0.05f, center = Offset(w / 2f, w * 0.78f))
            if (waving) {
                // Right arm from the bell's side, raised, turning at the shoulder.
                val shoulder = Offset(w * 0.68f, w * 0.52f)
                rotate(wave, pivot = shoulder) {
                    val hand = Offset(w * 0.86f, w * 0.30f)
                    drawLine(body, shoulder, hand, strokeWidth = w * 0.07f, cap = StrokeCap.Round)
                    drawCircle(body, radius = w * 0.065f, center = hand)
                }
            }

            // Face
            val eyeY = w * 0.46f
            listOf(w * 0.42f, w * 0.58f).forEach { x ->
                drawOval(
                    Color.White,
                    topLeft = Offset(x - w * 0.035f, eyeY - w * 0.045f * eyeOpen),
                    size = Size(w * 0.07f, w * 0.09f * eyeOpen)
                )
                if (eyeOpen > 0.5f) drawCircle(Color(0xFF1B1B1B), radius = w * 0.02f, center = Offset(x + w * 0.005f, eyeY + w * 0.008f))
            }
            drawCircle(Color(0xFFFF8FA3).copy(alpha = 0.7f), radius = w * 0.03f, center = Offset(w * 0.36f, w * 0.55f))
            drawCircle(Color(0xFFFF8FA3).copy(alpha = 0.7f), radius = w * 0.03f, center = Offset(w * 0.64f, w * 0.55f))
            drawArc(
                Color.White,
                startAngle = 20f, sweepAngle = 140f, useCenter = false,
                topLeft = Offset(w * 0.45f, w * 0.50f),
                size = Size(w * 0.10f, w * 0.07f),
                style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
            )
        }
    }
}

/** When to rest [BellMascot] in the top bar: three full swings, with the hand down and the eyes open. */
const val MASCOT_REST_MS = 7_800L
private const val MAX_SWING = 7f

private class MascotPose(
    val swing: State<Float>,
    val eyeOpen: State<Float>,
    val twinkle: State<Float>,
    val breathe: State<Float>,
    val wave: State<Float>
)

@Composable
private fun livelyPose(): MascotPose {
    val transition = rememberInfiniteTransition(label = "mascot")
    val swing = transition.animateFloat(
        initialValue = -MAX_SWING, targetValue = MAX_SWING,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "swing"
    )
    // Eyes open (1) most of the time, a quick close (0.1) once every 3.2 s.
    val eyeOpen = transition.animateFloat(
        initialValue = 1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3200
                1f at 2900
                0.1f at 3000
                1f at 3100
            }
        ),
        label = "blink"
    )
    val twinkle = transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "twinkle"
    )
    val breathe = transition.animateFloat(
        initialValue = 0.92f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo"
    )
    // Hand angle: a quick wave (four swings) in the first 1.3 s of every 4 s, then rest.
    val wave = transition.animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4000
                -35f at 200
                25f at 450
                -35f at 700
                25f at 950
                0f at 1300
            }
        ),
        label = "wave"
    )
    return MascotPose(swing, eyeOpen, twinkle, breathe, wave)
}

/** Swings back upright once and then stays still, so nothing is redrawn. */
@Composable
private fun restingPose(): MascotPose {
    val swing = remember { Animatable(-MAX_SWING) }
    LaunchedEffect(Unit) { swing.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) }
    val still = remember { mutableFloatStateOf(1f) }
    val handDown = remember { mutableFloatStateOf(0f) }
    return MascotPose(swing.asState(), still, still, still, handDown)
}

/** A four-point twinkle star. */
internal fun DrawScope.sparkle(center: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(p, color)
}

/** A light tick for small confirmations (star, trash); a softer click before Android 11. */
@Composable
fun rememberSoftHaptic(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        {
            view.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                else HapticFeedbackConstants.VIRTUAL_KEY
            )
        }
    }
}
