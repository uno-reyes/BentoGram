package com.bentogram.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bentogram.app.ui.theme.LocalBentoColors
import com.bentogram.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Rolling Odometer Number that smoothly flips digit-by-digit when values change.
 */
@Composable
fun RollingOdometerNumber(
    value: Int,
    suffix: String = "",
    style: TextStyle = MaterialTheme.typography.displaySmall,
    color: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val text = value.toString()

    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        text.forEachIndexed { index, ch ->
            if (reduceMotion) {
                Text(text = ch.toString(), style = style, color = color)
            } else {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically { it } + fadeIn(tween(180))) togetherWith
                            (slideOutVertically { -it } + fadeOut(tween(180))) using
                            SizeTransform(clip = false)
                    },
                    label = "odometer_$index"
                ) { digit ->
                    Text(text = digit.toString(), style = style, color = color)
                }
            }
        }
        if (suffix.isNotEmpty()) {
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelLarge,
                color = color.copy(alpha = 0.72f),
                modifier = Modifier.padding(start = 3.dp, bottom = 5.dp)
            )
        }
    }
}

/**
 * Springy Macro Ring with bouncy overshoot physics.
 */
@Composable
fun SpringyMacroRing(
    progress: Float,
    color: Color,
    trackColor: Color,
    label: String,
    valueText: String,
    subText: String = "",
    size: Dp = 104.dp,
    strokeWidth: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1.15f),
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "macro_ring_$label"
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = (animatedProgress.coerceAtMost(1f)) * 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (subText.isNotEmpty()) {
                Text(
                    text = subText,
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
            }
        }
    }
}

/**
 * Liquid-Fill Water Progress Bar with bouncy spring fill and gentle sine-wave ripple.
 */
@Composable
fun LiquidFillWaterBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 20.dp
) {
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val animatedFill by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "water_fill"
    )
    val infinite = rememberInfiniteTransition(label = "water_wave")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(bento.waterContainer)
    ) {
        val fillW = size.width * animatedFill
        if (fillW <= 2f) return@Canvas
        val path = Path().apply {
            moveTo(0f, 0f)
            val steps = 16
            for (i in 0..steps) {
                val y = size.height * i / steps
                val ripple = if (reduceMotion) 0f else sin(wavePhase + i * 0.7f) * 3.5f
                lineTo((fillW + ripple).coerceIn(0f, size.width), y)
            }
            lineTo(0f, size.height)
            close()
        }
        drawPath(path, color = bento.water)
    }
}

/**
 * Lightweight 60 FPS Canvas Confetti / Sparkle Burst when hitting daily Protein or Streak goals.
 */
@Composable
fun ConfettiSparkleBurst(
    triggerKey: Int,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val bento = LocalBentoColors.current
    val progress = remember { Animatable(1f) }

    LaunchedEffect(triggerKey) {
        if (triggerKey > 0 && !reduceMotion) {
            progress.snapTo(0f)
            progress.animateTo(1f, animationSpec = tween(1100, easing = FastOutSlowInEasing))
        }
    }

    if (progress.value < 0.99f) {
        val colors = remember(bento) {
            listOf(bento.matcha, bento.peach, bento.taro, bento.berry, Color(0xFFFFD166))
        }
        Canvas(modifier = modifier.fillMaxSize()) {
            val t = progress.value
            val cx = size.width / 2f
            val cy = size.height * 0.35f
            val count = 24
            for (i in 0 until count) {
                val angle = (2 * PI * i / count) + (i % 3) * 0.18
                val dist = (size.minDimension * 0.45f) * t * (0.65f + (i % 4) * 0.15f)
                val x = cx + cos(angle).toFloat() * dist
                val y = cy + sin(angle).toFloat() * dist + (t * t * 90f)
                val alpha = (1f - t).coerceIn(0f, 1f)
                drawCircle(
                    color = colors[i % colors.size].copy(alpha = alpha),
                    radius = (5f + (i % 3) * 2.5f) * (1f - t * 0.4f),
                    center = Offset(x, y)
                )
            }
        }
    }
}

/**
 * Press-scale bounce (0.96f on press) wrapper for tactile primary actions.
 */
@Composable
fun BentoBounceSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    content: @Composable () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bounce_scale"
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier.scale(scale),
        color = color,
        contentColor = contentColor,
        shape = shape,
        content = content
    )
}

/**
 * Subtle shimmer sweep chip for AI / Smart Scan badges.
 */
@Composable
fun ShimmerAiChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bento = LocalBentoColors.current
    val reduceMotion = LocalReduceMotion.current
    val infinite = rememberInfiniteTransition(label = "shimmer")
    val offset by infinite.animateFloat(
        initialValue = -150f,
        targetValue = 450f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    val bgBrush = if (reduceMotion) {
        Brush.horizontalGradient(listOf(bento.taroContainer, bento.taroContainer))
    } else {
        Brush.linearGradient(
            colors = listOf(
                bento.taroContainer,
                bento.taro.copy(alpha = 0.35f),
                bento.taroContainer
            ),
            start = Offset(offset, 0f),
            end = Offset(offset + 140f, 40f)
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgBrush)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = bento.taro
        )
    }
}
