package com.novabeat.music.ui.compose.components

/*
 * 同步歌词。26.6.0 性能修复：旧实现给每一行都创建 3 个 animateFloatAsState，
 * 一首 100 行的歌就是 300 个动画对象随进度刷新；现在只有当前行与相邻行做动画，
 * 其余行保持静态，且减弱动效时全部退化为即时状态。
 */
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.novabeat.music.data.model.LyricLine
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.ui.compose.LyricAnimation
import com.novabeat.music.ui.compose.theme.LocalReduceMotion
import com.novabeat.music.ui.compose.theme.Spacing

@Composable
fun LyricsView(
    lyric: LyricResult,
    positionMs: Long,
    animation: LyricAnimation,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val lines = remember(lyric) {
        lyric.lines.filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    }

    if (lines.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无歌词", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(
                    lyric.sourceLabel.ifBlank {
                        "没有找到可用歌词。按歌名自动匹配仅在标题、歌手与版本都吻合时才会采用"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.s)
                )
            }
        }
        return
    }

    // 只在 positionMs 真正跨行时重算，避免每 500ms 触发整列重组
    val activeIndex = remember(positionMs, lines) {
        lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    }
    val cur = lines[activeIndex]
    val nextTime = lines.getOrNull(activeIndex + 1)?.timeMs ?: (cur.timeMs + 4000L)
    val lineProgress = ((positionMs - cur.timeMs).toFloat() /
        (nextTime - cur.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex) {
        if (reduceMotion) listState.scrollToItem(activeIndex)
        else listState.animateScrollToItem(activeIndex)
    }

    Column(modifier.fillMaxSize()) {
        if (lyric.sourceLabel.isNotBlank()) {
            Text(
                lyric.sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (lyric.matchConfidence < 0.95f) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = Spacing.page, vertical = Spacing.xs)
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 120.dp, horizontal = Spacing.page),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            itemsIndexed(lines, key = { i, l -> "$i-${l.timeMs}" }) { index, line ->
                val near = kotlin.math.abs(index - activeIndex) <= 1
                LyricLineItem(
                    line = line,
                    isCurrent = index == activeIndex,
                    lineProgress = lineProgress,
                    animation = animation,
                    animate = near && !reduceMotion,
                    onClick = { onSeek(line.timeMs) }
                )
            }
        }
    }
}

@Composable
private fun LyricLineItem(
    line: LyricLine,
    isCurrent: Boolean,
    lineProgress: Float,
    animation: LyricAnimation,
    animate: Boolean,
    onClick: () -> Unit
) {
    // 非邻近行直接静态渲染，不创建任何动画对象
    val alpha = if (animate) {
        val a by animateFloatAsState(
            targetValue = if (isCurrent) 1f else 0.42f,
            animationSpec = tween(320), label = "lyricAlpha"
        )
        a
    } else if (isCurrent) 1f else 0.42f

    val scale = if (animate && isCurrent && animation != LyricAnimation.BLUR) {
        val s by animateFloatAsState(
            targetValue = if (animation == LyricAnimation.SCALE) 1.12f else 1.05f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ), label = "lyricScale"
        )
        s
    } else 1f

    // 滑动预设由当前行进度驱动，不额外创建动画对象
    val slide = if (isCurrent && animation == LyricAnimation.SLIDE)
        (1f - lineProgress) * 16f else 0f

    val style = if (isCurrent) MaterialTheme.typography.titleMedium
    else MaterialTheme.typography.bodyMedium
    val color = if (isCurrent) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "跳转到这一句") { onClick() }
            .alpha(if (animation == LyricAnimation.BLUR && !isCurrent) 0.28f else alpha)
            .scale(scale)
            .graphicsLayer { translationX = slide },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            animation == LyricAnimation.KARAOKE && isCurrent -> {
                val shown = (line.text.length * lineProgress).toInt().coerceIn(0, line.text.length)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = color)) { append(line.text.substring(0, shown)) }
                        withStyle(SpanStyle(color = color.copy(alpha = 0.35f))) {
                            append(line.text.substring(shown))
                        }
                    },
                    style = style, textAlign = TextAlign.Center
                )
            }
            animation == LyricAnimation.TYPEWRITER && isCurrent -> {
                val shown = (line.text.length * lineProgress).toInt().coerceIn(0, line.text.length)
                Text(line.text.substring(0, shown) + "▍", style = style,
                    color = color, textAlign = TextAlign.Center)
            }
            else -> Text(line.text, style = style, color = color, textAlign = TextAlign.Center)
        }
        if (line.translation.isNotBlank()) {
            Text(line.translation, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.xs))
        }
    }
}
