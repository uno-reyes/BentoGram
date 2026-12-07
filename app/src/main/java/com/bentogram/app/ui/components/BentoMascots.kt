package com.bentogram.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bentogram.app.ui.theme.BentoGramTheme
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.sin

/**
 * Smiling Onigiri sitting on a mini digital kitchen scale.
 * Gently breathes/bobs and blinks; dips when scaleDipTrigger increments!
 */
@Composable
fun SmilingOnigiriOnScale(
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    scaleDipAmount: Float = 0f, // 0f..1f spring dip when typing grams
    isFasting: Boolean = false  // Wears a tiny cozy sleep mask during Fasting Mode!
) {
    val reduceMotion = LocalReduceMotion.current
    val bento = LocalBentoColors.current

    val infinite = rememberInfiniteTransition(label = "onigiri_idle")
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val blinkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blink"
    )

    val dipOffset by animateFloatAsState(
        targetValue = if (reduceMotion) 0f else scaleDipAmount.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "scale_dip"
    )

    val bobY = if (reduceMotion) 0f else (breath - 0.5f) * 3.5f
    val isBlinking = !reduceMotion && blinkCycle in 0.92f..0.97f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val dipPx = dipOffset * h * 0.06f

        // Mini digital kitchen scale base
        drawRoundRect(
            color = bento.matchaContainer,
            topLeft = Offset(w * 0.14f, h * 0.72f),
            size = Size(w * 0.72f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
        )
        drawRoundRect(
            color = bento.matcha,
            topLeft = Offset(w * 0.14f, h * 0.72f),
            size = Size(w * 0.72f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = w * 0.03f)
        )
        // Little LCD window on scale
        drawRoundRect(
            color = Color(0xFF2D2A26),
            topLeft = Offset(w * 0.34f, h * 0.78f),
            size = Size(w * 0.32f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )
        // Scale platform (dips on weight entry)
        val platformY = h * 0.65f + dipPx
        drawRoundRect(
            color = bento.matcha,
            topLeft = Offset(w * 0.20f, platformY),
            size = Size(w * 0.60f, h * 0.06f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )

        // Onigiri body (soft rounded triangle)
        val bodyShiftY = bobY + dipPx
        val onigiriPath = Path().apply {
            moveTo(w * 0.50f, h * 0.12f + bodyShiftY)
            cubicTo(
                w * 0.68f, h * 0.12f + bodyShiftY,
                w * 0.84f, h * 0.44f + bodyShiftY,
                w * 0.79f, h * 0.60f + bodyShiftY
            )
            cubicTo(
                w * 0.75f, h * 0.67f + bodyShiftY,
                w * 0.25f, h * 0.67f + bodyShiftY,
                w * 0.21f, h * 0.60f + bodyShiftY
            )
            cubicTo(
                w * 0.16f, h * 0.44f + bodyShiftY,
                w * 0.32f, h * 0.12f + bodyShiftY,
                w * 0.50f, h * 0.12f + bodyShiftY
            )
            close()
        }
        drawPath(onigiriPath, color = Color(0xFFFFFDF9))
        drawPath(
            onigiriPath,
            color = Color(0xFF2D2A26),
            style = Stroke(width = w * 0.032f, join = StrokeJoin.Round)
        )

        // Nori seaweed wrap at bottom center
        drawRoundRect(
            color = Color(0xFF2D3A30),
            topLeft = Offset(w * 0.36f, h * 0.49f + bodyShiftY),
            size = Size(w * 0.28f, h * 0.16f),
            cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
        )

        // Rosy peach cheeks
        drawCircle(
            color = bento.peach.copy(alpha = 0.65f),
            radius = w * 0.048f,
            center = Offset(w * 0.34f, h * 0.40f + bodyShiftY)
        )
        drawCircle(
            color = bento.peach.copy(alpha = 0.65f),
            radius = w * 0.048f,
            center = Offset(w * 0.66f, h * 0.40f + bodyShiftY)
        )

        // Eyes (tiny sleep mask during Fasting Mode, or blink occasionally)
        val eyeY = h * 0.34f + bodyShiftY
        if (isFasting) {
            // Cozy Taro Lavender sleep mask across eyes
            drawRoundRect(
                color = bento.taro,
                topLeft = Offset(w * 0.27f, eyeY - h * 0.055f),
                size = Size(w * 0.46f, h * 0.11f),
                cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
            )
            // Little strap lines
            drawLine(
                color = bento.taro.copy(alpha = 0.8f),
                start = Offset(w * 0.22f, eyeY),
                end = Offset(w * 0.28f, eyeY),
                strokeWidth = w * 0.025f
            )
            drawLine(
                color = bento.taro.copy(alpha = 0.8f),
                start = Offset(w * 0.72f, eyeY),
                end = Offset(w * 0.78f, eyeY),
                strokeWidth = w * 0.025f
            )
        } else if (isBlinking) {
            drawLine(
                color = Color(0xFF2D2A26),
                start = Offset(w * 0.36f, eyeY),
                end = Offset(w * 0.43f, eyeY),
                strokeWidth = w * 0.03f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFF2D2A26),
                start = Offset(w * 0.57f, eyeY),
                end = Offset(w * 0.64f, eyeY),
                strokeWidth = w * 0.03f,
                cap = StrokeCap.Round
            )
        } else {
            drawCircle(Color(0xFF2D2A26), radius = w * 0.032f, center = Offset(w * 0.40f, eyeY))
            drawCircle(Color(0xFF2D2A26), radius = w * 0.032f, center = Offset(w * 0.60f, eyeY))
            drawCircle(Color.White, radius = w * 0.011f, center = Offset(w * 0.39f, eyeY - w * 0.01f))
            drawCircle(Color.White, radius = w * 0.011f, center = Offset(w * 0.59f, eyeY - w * 0.01f))
        }

        // Cute smile
        val smilePath = Path().apply {
            moveTo(w * 0.45f, h * 0.39f + bodyShiftY)
            quadraticTo(w * 0.50f, h * 0.44f + bodyShiftY, w * 0.55f, h * 0.39f + bodyShiftY)
        }
        drawPath(
            smilePath,
            color = Color(0xFF2D2A26),
            style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
        )
    }
}

/**
 * Sleepy coffee mug with animated drifting rising steam curls (for Caffeine decay timer).
 */
@Composable
fun SleepyCoffeeMug(
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    isWarning: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    val bento = LocalBentoColors.current
    val infinite = rememberInfiniteTransition(label = "coffee_steam")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "steam_phase"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Rising steam curls
        val steamColor = if (isWarning) bento.berry else bento.taro
        for (idx in 0..1) {
            val p = if (reduceMotion) 0.4f else (phase + idx * 0.5f) % 1f
            val baseX = w * (0.36f + idx * 0.22f)
            val topY = h * (0.30f - p * 0.22f)
            val wave = sin(p * 2 * PI).toFloat() * w * 0.04f
            val alpha = (1f - p).coerceIn(0f, 0.8f)
            val steam = Path().apply {
                moveTo(baseX, topY + h * 0.14f)
                quadraticTo(baseX + wave, topY + h * 0.07f, baseX - wave * 0.6f, topY)
            }
            drawPath(
                steam,
                color = steamColor.copy(alpha = alpha),
                style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
            )
        }

        // Mug handle
        drawArc(
            color = Color(0xFF2D2A26),
            startAngle = -90f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.65f, h * 0.44f),
            size = Size(w * 0.22f, h * 0.28f),
            style = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
        )

        // Mug body
        val mugBg = if (isWarning) bento.berryContainer else bento.peachContainer
        drawRoundRect(
            color = mugBg,
            topLeft = Offset(w * 0.18f, h * 0.36f),
            size = Size(w * 0.56f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        drawRoundRect(
            color = Color(0xFF2D2A26),
            topLeft = Offset(w * 0.18f, h * 0.36f),
            size = Size(w * 0.56f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = w * 0.045f)
        )

        // Sleepy closed eyes (u  u)
        val leftEye = Path().apply {
            moveTo(w * 0.30f, h * 0.57f)
            quadraticTo(w * 0.35f, h * 0.62f, w * 0.40f, h * 0.57f)
        }
        val rightEye = Path().apply {
            moveTo(w * 0.52f, h * 0.57f)
            quadraticTo(w * 0.57f, h * 0.62f, w * 0.62f, h * 0.57f)
        }
        drawPath(leftEye, Color(0xFF2D2A26), style = Stroke(w * 0.04f, cap = StrokeCap.Round))
        drawPath(rightEye, Color(0xFF2D2A26), style = Stroke(w * 0.04f, cap = StrokeCap.Round))
    }
}

/**
 * Happy cute Avocado vector badge.
 */
@Composable
fun HappyAvocadoIcon(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    val bento = LocalBentoColors.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Outer pear shape
        drawOval(
            color = bento.matcha,
            topLeft = Offset(w * 0.18f, h * 0.10f),
            size = Size(w * 0.64f, h * 0.82f)
        )
        // Inner creamy flesh
        drawOval(
            color = Color(0xFFEAF4CC),
            topLeft = Offset(w * 0.25f, h * 0.18f),
            size = Size(w * 0.50f, h * 0.66f)
        )
        // Warm pit
        drawCircle(
            color = Color(0xFF8B5E3C),
            radius = w * 0.16f,
            center = Offset(w * 0.50f, h * 0.60f)
        )
        // Cute eyes
        drawCircle(Color(0xFF2D2A26), radius = w * 0.038f, center = Offset(w * 0.40f, h * 0.36f))
        drawCircle(Color(0xFF2D2A26), radius = w * 0.038f, center = Offset(w * 0.60f, h * 0.36f))
    }
}

/**
 * Cute Bento Padlock badge that animates shackle open with a spring pop when unlocked!
 */
@Composable
fun BentoPadlockBadge(
    isLocked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val unlockProgress by animateFloatAsState(
        targetValue = if (isLocked) 0f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "padlock_open"
    )
    val lift = if (reduceMotion) (if (isLocked) 0f else 1f) else unlockProgress

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val color = if (isLocked) bento.berry else bento.matcha

        // Shackle lifts & shifts right slightly when unlocked
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * (0.28f + lift * 0.08f), h * (0.16f - lift * 0.12f)),
            size = Size(w * 0.44f, h * 0.42f),
            style = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
        )
        // Lock body
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.44f),
            size = Size(w * 0.64f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Keyhole dot
        drawCircle(
            color = Color.White,
            radius = w * 0.075f,
            center = Offset(w * 0.50f, h * 0.64f)
        )
    }
}

/**
 * Signature BentoGram Logo Icon (Cute Matcha & Warm Bento Box with Onigiri, Peach Salmon & Matcha Veggies).
 */
@Composable
fun BentoLogoIcon(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    val bento = LocalBentoColors.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // Outer dark espresso bento frame
        drawRoundRect(
            color = Color(0xFF2D2A26),
            topLeft = Offset(w * 0.06f, h * 0.10f),
            size = Size(w * 0.88f, h * 0.80f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
        )
        // Inner warm milk tray
        drawRoundRect(
            color = Color(0xFFFFFDF9),
            topLeft = Offset(w * 0.13f, h * 0.17f),
            size = Size(w * 0.74f, h * 0.66f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
        )
        // Dividers
        drawLine(Color(0xFF2D2A26), Offset(w * 0.54f, h * 0.17f), Offset(w * 0.54f, h * 0.83f), strokeWidth = w * 0.05f)
        drawLine(Color(0xFF2D2A26), Offset(w * 0.54f, h * 0.50f), Offset(w * 0.87f, h * 0.50f), strokeWidth = w * 0.05f)

        // Left: Cute Mini Onigiri
        val onigiri = Path().apply {
            moveTo(w * 0.34f, h * 0.28f)
            lineTo(w * 0.48f, h * 0.66f)
            lineTo(w * 0.20f, h * 0.66f)
            close()
        }
        drawPath(onigiri, color = Color(0xFFFAF7F2))
        drawPath(onigiri, color = Color(0xFF2D2A26), style = Stroke(w * 0.04f, join = StrokeJoin.Round))
        drawRect(Color(0xFF2D3A30), topLeft = Offset(w * 0.28f, h * 0.56f), size = Size(w * 0.12f, h * 0.12f))

        // Top-Right: Peach Salmon block
        drawRoundRect(
            color = bento.peach,
            topLeft = Offset(w * 0.60f, h * 0.23f),
            size = Size(w * 0.22f, h * 0.21f),
            cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
        )
        // Bottom-Right: Matcha Veggies + Berry Tomato
        drawCircle(bento.matcha, radius = w * 0.085f, center = Offset(w * 0.66f, h * 0.64f))
        drawCircle(bento.berry, radius = w * 0.065f, center = Offset(w * 0.77f, h * 0.71f))
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewMascots() {
    BentoGramTheme {
        SmilingOnigiriOnScale()
    }
}
