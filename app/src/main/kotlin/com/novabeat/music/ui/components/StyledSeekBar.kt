package com.novabeat.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.SeekStyle
import kotlin.math.PI
import kotlin.math.sin

/** 倍速显示：1.25×、1.75×、0.5×、1×，不再用 %.2g（有效数字）把 1.25 舍成 1.3。 */
fun formatSpeed(v: Float): String = "%.2f".format(v).trimEnd('0').trimEnd('.') + "×"

/**
 * 播放进度条。CAPSULE 是 Material 3 默认 Slider；WAVE / THIN / BARS 为自绘形状。
 *
 * 三种自绘样式的几何数值（振幅、柱宽、圆角、游标粗细）是产品自定义表达，
 * 不是 M3 规范值，因此明确标注为设计决策。共同约束：
 * - 触控区 36dp 高，拖动只更新预览，松手才 seek 一次，不每帧触发播放器；
 * - 点击任意位置直接跳转；
 * - 进度仍由外部 StateFlow 驱动，组件本身不订阅进度流。
 */
@Composable
fun StyledSeekBar(
    value: Float,
    max: Float,
    style: SeekStyle,
    onPreview: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val thumb = MaterialTheme.colorScheme.onSurfaceVariant
    var local by remember { mutableStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (!dragging) local = value }

    if (style == SeekStyle.CAPSULE) {
        Slider(
            value = local,
            onValueChange = { local = it; dragging = true; onPreview(it) },
            onValueChangeFinished = { dragging = false; onSeek(local) },
            valueRange = 0f..max.coerceAtLeast(1f),
            modifier = modifier.fillMaxWidth(),
        )
        return
    }

    var dragX by remember { mutableStateOf<Float?>(null) }
    val base = Modifier.fillMaxWidth().height(36.dp)
        .pointerInput(max) {
            detectTapGestures { off ->
                val v = (off.x / size.width * max).coerceIn(0f, max)
                local = v; onPreview(v); onSeek(v)
            }
        }
        .pointerInput(max) {
            detectHorizontalDragGestures(
                onDragStart = { off -> dragging = true; dragX = off.x },
                onHorizontalDrag = { change, _ -> dragX = change.position.x },
                onDragEnd = {
                    dragX?.let {
                        val v = (it / size.width * max).coerceIn(0f, max)
                        local = v; onPreview(v); onSeek(v)
                    }
                    dragX = null; dragging = false
                },
                onDragCancel = { dragX = null; dragging = false },
            )
        }

    Canvas(base.then(modifier)) {
        val w = size.width
        val h = size.height
        val cur = dragX?.let { (it / w * max).coerceIn(0f, max) } ?: local
        val ratio = (cur / max.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val x = w * ratio
        val pad = 10.dp.toPx()
        when (style) {
            SeekStyle.WAVE -> {
                // 未播段：圆角胶囊 + 末端小圆点。
                val tw = (w - x - pad).coerceAtLeast(0f)
                if (tw > 0f) drawRoundRect(
                    color = track,
                    topLeft = Offset(x + pad, h * 0.28f),
                    size = Size(tw, h * 0.44f),
                    cornerRadius = CornerRadius(h * 0.22f, h * 0.22f),
                )
                if (w > pad) drawCircle(thumb, radius = 3.dp.toPx(), center = Offset(w - 6.dp.toPx(), h / 2f))
                // 已播段：正弦波浪线。
                val end = (x - pad).coerceAtLeast(0f)
                if (end > 2f) {
                    val path = Path()
                    val amp = h * 0.11f
                    val period = 46.dp.toPx()
                    var px = 0f
                    while (px <= end) {
                        val py = h / 2f + amp * sin((px / period * 2f * PI).toFloat())
                        if (px == 0f) path.moveTo(px, py) else path.lineTo(px, py)
                        px += 3.dp.toPx()
                    }
                    drawPath(path, active, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
                // 游标：竖直圆角条。
                drawRoundRect(
                    color = active,
                    topLeft = Offset(x - 2.dp.toPx(), h * 0.10f),
                    size = Size(4.dp.toPx(), h * 0.80f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
            }
            SeekStyle.THIN -> {
                drawLine(track, Offset(0f, h / 2f), Offset(w, h / 2f), 3.dp.toPx(), StrokeCap.Round)
                if (x > 0f) drawLine(active, Offset(0f, h / 2f), Offset(x, h / 2f), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(active, radius = 5.dp.toPx(), center = Offset(x, h / 2f))
            }
            SeekStyle.BARS -> {
                val step = 9.dp.toPx()
                val bw = 4.dp.toPx()
                var bx = 0f
                var n = 0
                while (bx < w) {
                    val on = bx <= x
                    val swing = 0.45f + 0.55f * kotlin.math.abs(sin(n * 0.7f))
                    val bh = h * (if (on) 0.26f + 0.50f * swing else 0.20f)
                    drawLine(
                        if (on) active else track,
                        Offset(bx, (h - bh) / 2f), Offset(bx, (h + bh) / 2f),
                        bw, StrokeCap.Round,
                    )
                    bx += step; n++
                }
            }
            SeekStyle.CAPSULE -> Unit
        }
    }
}
