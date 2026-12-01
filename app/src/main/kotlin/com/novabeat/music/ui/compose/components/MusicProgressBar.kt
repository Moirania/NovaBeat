package com.novabeat.music.ui.compose.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.music.ui.compose.ProgressAnimation
import com.novabeat.music.ui.compose.ProgressStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * 可换外观 + 可换动画的进度条。
 *
 * 拖动卡顿的根因：旧实现在 onValueChange 里每帧都调 exoPlayer.seekTo()。
 * 这里拖动时只更新本地 dragValue，松手（或点击）后才回调 onSeek 一次。
 */
@Composable
fun MusicProgressBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    style: ProgressStyle,
    animation: ProgressAnimation,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val dur = durationMs.coerceAtLeast(1L).toFloat()
    val live = (positionMs.toFloat() / dur).coerceIn(0f, 1f)

    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val progress by animateFloatAsState(
        targetValue = if (dragging) dragValue else live,
        animationSpec = tween(if (dragging) 0 else 220),
        label = "progress"
    )

    val infinite = rememberInfiniteTransition(label = "progressAnim")
    val phase by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing)),
        label = "phase"
    )
    val activePhase = if (isPlaying) phase else 0.35f

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    fun seekAt(x: Float, width: Int) {
        if (width <= 0) return
        val p = (x / width.toFloat()).coerceIn(0f, 1f)
        onSeek((p * durationMs.coerceAtLeast(0L)).toLong())
    }

    val gesture = Modifier
        .pointerInput(Unit) {
            detectTapGestures { offset -> seekAt(offset.x, size.width) }
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    dragging = true
                    dragValue = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                },
                onDragEnd = {
                    dragging = false
                    onSeek((dragValue * durationMs.coerceAtLeast(0L)).toLong())
                },
                onDragCancel = { dragging = false },
                onHorizontalDrag = { change, _ ->
                    dragValue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                }
            )
        }

    val h = if (compact) 22.dp else if (style == ProgressStyle.RING) 150.dp else 54.dp

    if (style == ProgressStyle.LINEAR) {
        // M3 原生滑块：拖动只改本地值，松手才 seek
        var sliderValue by remember { mutableFloatStateOf(0f) }
        var sliderDragging by remember { mutableStateOf(false) }
        Slider(
            value = if (sliderDragging) sliderValue else live,
            onValueChange = { sliderDragging = true; sliderValue = it },
            onValueChangeFinished = {
                sliderDragging = false
                onSeek((sliderValue * durationMs.coerceAtLeast(0L)).toLong())
            },
            valueRange = 0f..1f,
            modifier = modifier.fillMaxWidth().height(if (compact) 20.dp else 40.dp)
        )
        return
    }

    Box(
        modifier = modifier.fillMaxWidth().height(h).then(gesture),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxWidth().height(h)) {
            val w = size.width
            val cy = size.height / 2f
            val p = progress
            val barH = if (compact) 5.dp.toPx() else 8.dp.toPx()
            val amp = when (animation) {
                ProgressAnimation.NONE -> 0f
                ProgressAnimation.FLOW -> 0.45f
                ProgressAnimation.PULSE -> 0.6f + 0.4f * sin(activePhase * 2f * PI).toFloat()
                ProgressAnimation.BOUNCE -> kotlin.math.abs(sin(activePhase * 4f * PI)).toFloat()
                ProgressAnimation.SPARKLE -> (0.3f + 0.7f * kotlin.math.abs(sin(activePhase * 8f * PI))).toFloat()
            }

            when (style) {
                ProgressStyle.GRADIENT -> {
                    drawRoundRect(
                        color = track, cornerRadius = CornerRadius(barH / 2),
                        topLeft = Offset(0f, cy - barH / 2), size = Size(w, barH)
                    )
                    if (p > 0f) {
                        val shift = activePhase * w
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(primary, secondary, primary),
                                startX = -w + shift, endX = w * p + shift
                            ),
                            cornerRadius = CornerRadius(barH / 2),
                            topLeft = Offset(0f, cy - barH / 2),
                            size = Size(w * p, barH)
                        )
                    }
                    drawCircle(primary, radius = barH * 0.85f, center = Offset(w * p, cy))
                }

                ProgressStyle.WAVE -> {
                    val steps = 90
                    val baseAmp = (if (compact) 6f else 18f) * (0.35f + 0.65f * amp)
                    for (i in 0 until steps) {
                        val x = w * i / steps.toFloat()
                        val nextX = w * (i + 1) / steps.toFloat()
                        val y1 = cy + sin(i * 0.38f + activePhase * 6f * PI).toFloat() * baseAmp
                        val y2 = cy + sin((i + 1) * 0.38f + activePhase * 6f * PI).toFloat() * baseAmp
                        val c = if (x / w <= p) primary else track
                        drawLine(c, Offset(x, y1), Offset(nextX, y2), barH * 0.7f, StrokeCap.Round)
                    }
                    drawCircle(primary, radius = barH * 0.9f, center = Offset(w * p, cy))
                }

                ProgressStyle.BARS -> {
                    val count = if (compact) 24 else 48
                    val gap = 3.dp.toPx()
                    val bw = (w - gap * (count - 1)) / count
                    for (i in 0 until count) {
                        val x = i * (bw + gap)
                        val ratio = x / w
                        val v = (0.35f + 0.65f * kotlin.math.abs(sin(i * 0.7f + activePhase * 8f * PI))).toFloat()
                        val bh = size.height * 0.85f * v * (0.5f + 0.5f * amp)
                        drawRoundRect(
                            color = if (ratio <= p) primary else track,
                            cornerRadius = CornerRadius(bw / 2),
                            topLeft = Offset(x, cy - bh / 2),
                            size = Size(bw, bh.coerceAtLeast(3.dp.toPx()))
                        )
                    }
                }

                ProgressStyle.NEON -> {
                    val glow = barH * 2.4f * (0.7f + 0.3f * amp)
                    drawRoundRect(
                        color = primary.copy(alpha = 0.12f),
                        cornerRadius = CornerRadius(glow / 2),
                        topLeft = Offset(0f, cy - glow / 2), size = Size(w, glow)
                    )
                    drawRoundRect(
                        color = track, cornerRadius = CornerRadius(barH / 2),
                        topLeft = Offset(0f, cy - barH / 2), size = Size(w, barH)
                    )
                    if (p > 0f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(primary, secondary)),
                            cornerRadius = CornerRadius(barH / 2),
                            topLeft = Offset(0f, cy - barH / 2), size = Size(w * p, barH)
                        )
                        drawCircle(
                            Color.White.copy(alpha = 0.65f),
                            radius = barH * 1.1f, center = Offset(w * p, cy)
                        )
                    }
                }

                ProgressStyle.RING -> {
                    val radius = (size.height - 20.dp.toPx()) / 2f
                    val stroke = 12.dp.toPx()
                    drawArc(
                        color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false,
                        topLeft = Offset(w / 2f - radius, cy - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = primary,
                        startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                        topLeft = Offset(w / 2f - radius, cy - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }

                ProgressStyle.LINEAR -> Unit
            }
        }

        if (style == ProgressStyle.RING && !compact) {
            Text(
                "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}
