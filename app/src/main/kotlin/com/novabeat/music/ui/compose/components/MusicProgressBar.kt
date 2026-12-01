package com.novabeat.music.ui.compose.components

/*
 * 进度条：默认走 M3 Slider（原生语义、状态与无障碍）；
 * 自定义外观是明确标注的 spec-aligned 实现，继承主题 token 与拖动状态逻辑。
 *
 * 性能修复（26.6.0）：
 * - 无限动画只在「正在播放 + 用户选了动效 + 系统未减弱动效」时运行，暂停/静态时零刷新；
 * - 波形采样 90→48、频谱柱 48→28，减少每帧 Canvas 绘制；
 * - 拖动只改本地值，松手才回调 onSeek，且 seek 后 Service 立即同步进度流。
 */
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.music.ui.compose.ProgressAnimation
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.theme.AppMotion
import com.novabeat.music.ui.compose.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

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

    if (style == ProgressStyle.LINEAR) {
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
            modifier = modifier.fillMaxWidth().height(if (compact) 24.dp else 40.dp)
        )
        return
    }

    val reduceMotion = LocalReduceMotion.current
    val animate = isPlaying && !reduceMotion && animation != ProgressAnimation.NONE

    // 只在需要时创建无限转场；暂停、静态预设或减弱动效时完全不刷新
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "progressAnim")
        val p by transition.animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2_400, easing = LinearEasing)),
            label = "phase"
        )
        p
    } else 0.35f

    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val progress = if (dragging) dragValue else live

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    val gesture = Modifier
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                if (size.width > 0) {
                    onSeek(((offset.x / size.width.toFloat()).coerceIn(0f, 1f) *
                        durationMs.coerceAtLeast(0L)).toLong())
                }
            }
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragging = true
                    dragValue = (it.x / size.width.toFloat()).coerceIn(0f, 1f)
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

    val h = if (compact) 24.dp else if (style == ProgressStyle.RING) 150.dp else 56.dp
    val amp = when (animation) {
        ProgressAnimation.NONE -> 0f
        ProgressAnimation.FLOW -> 0.45f
        ProgressAnimation.PULSE -> 0.6f + 0.4f * sin(phase * 2f * PI).toFloat()
        ProgressAnimation.BOUNCE -> abs(sin(phase * 4f * PI)).toFloat()
        ProgressAnimation.SPARKLE -> (0.3f + 0.7f * abs(sin(phase * 8f * PI))).toFloat()
    }
    val activeAmp = if (animate) amp else 0.45f

    Box(
        modifier.fillMaxWidth().height(h).then(gesture),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxWidth().height(h)) {
            val w = size.width
            val cy = size.height / 2f
            val p = progress
            val barH = if (compact) 5.dp.toPx() else 8.dp.toPx()

            when (style) {
                ProgressStyle.GRADIENT -> {
                    drawRoundRect(track, cornerRadius = CornerRadius(barH / 2),
                        topLeft = Offset(0f, cy - barH / 2), size = Size(w, barH))
                    if (p > 0f) {
                        val shift = phase * w
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                listOf(primary, tertiary, primary),
                                startX = -w + shift, endX = w * p + shift
                            ),
                            cornerRadius = CornerRadius(barH / 2),
                            topLeft = Offset(0f, cy - barH / 2), size = Size(w * p, barH)
                        )
                    }
                    drawCircle(primary, radius = barH * 0.85f, center = Offset(w * p, cy))
                }
                ProgressStyle.WAVE -> {
                    val steps = 48
                    val baseAmp = (if (compact) 5f else 14f) * (0.35f + 0.65f * activeAmp)
                    for (i in 0 until steps) {
                        val x = w * i / steps.toFloat()
                        val nx = w * (i + 1) / steps.toFloat()
                        val y1 = cy + sin(i * 0.38f + phase * 6f * PI).toFloat() * baseAmp
                        val y2 = cy + sin((i + 1) * 0.38f + phase * 6f * PI).toFloat() * baseAmp
                        drawLine(if (x / w <= p) primary else track,
                            Offset(x, y1), Offset(nx, y2), barH * 0.7f, StrokeCap.Round)
                    }
                    drawCircle(primary, radius = barH * 0.9f, center = Offset(w * p, cy))
                }
                ProgressStyle.BARS -> {
                    val count = if (compact) 20 else 28
                    val gap = 3.dp.toPx()
                    val bw = (w - gap * (count - 1)) / count
                    for (i in 0 until count) {
                        val x = i * (bw + gap)
                        val v = (0.35f + 0.65f * abs(sin(i * 0.7f + phase * 8f * PI))).toFloat()
                        val bh = size.height * 0.85f * v * (0.5f + 0.5f * activeAmp)
                        drawRoundRect(
                            color = if (x / w <= p) primary else track,
                            cornerRadius = CornerRadius(bw / 2),
                            topLeft = Offset(x, cy - bh / 2),
                            size = Size(bw, bh.coerceAtLeast(3.dp.toPx()))
                        )
                    }
                }
                ProgressStyle.NEON -> {
                    val glow = barH * 2.2f
                    drawRoundRect(primary.copy(alpha = 0.12f),
                        cornerRadius = CornerRadius(glow / 2),
                        topLeft = Offset(0f, cy - glow / 2), size = Size(w, glow))
                    drawRoundRect(track, cornerRadius = CornerRadius(barH / 2),
                        topLeft = Offset(0f, cy - barH / 2), size = Size(w, barH))
                    if (p > 0f) {
                        drawRoundRect(Brush.horizontalGradient(listOf(primary, tertiary)),
                            cornerRadius = CornerRadius(barH / 2),
                            topLeft = Offset(0f, cy - barH / 2), size = Size(w * p, barH))
                    }
                }
                ProgressStyle.RING -> {
                    val radius = (size.height - 20.dp.toPx()) / 2f
                    val stroke = 12.dp.toPx()
                    val topLeft = Offset(w / 2f - radius, cy - radius)
                    val size2 = Size(radius * 2, radius * 2)
                    drawArc(track, -90f, 360f, false, topLeft, size2,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                    drawArc(primary, -90f, 360f * p, false, topLeft, size2,
                        style = Stroke(stroke, cap = StrokeCap.Round))
                }
                ProgressStyle.LINEAR -> Unit
            }
        }
        if (style == ProgressStyle.RING && !compact) {
            Text("${formatTime(positionMs)} / ${formatTime(durationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = onSurface, textAlign = TextAlign.Center)
        }
    }
}
