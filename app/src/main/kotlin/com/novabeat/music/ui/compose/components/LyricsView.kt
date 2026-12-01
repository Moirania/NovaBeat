package com.novabeat.music.ui.compose.components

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.novabeat.music.data.model.LyricLine
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.ui.compose.LyricAnimation

/** 滚动歌词 + 6 种可切换动画预设；点击任意行可跳转 */
@Composable
fun LyricsView(
    lyric: LyricResult,
    positionMs: Long,
    animation: LyricAnimation,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(lyric) {
        lyric.lines.filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    }

    if (lines.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无歌词", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "已尝试按歌名匹配网易云官方歌词，仍未找到。部分冷门曲目可能没有歌词",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
                )
            }
        }
        return
    }

    val currentIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    val cur = lines[currentIndex]
    val nextTime = lines.getOrNull(currentIndex + 1)?.timeMs ?: (cur.timeMs + 4000L)
    val lineProgress = ((positionMs - cur.timeMs).toFloat() /
        (nextTime - cur.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)

    val listState = rememberLazyListState()
    LaunchedEffect(currentIndex) {
        listState.animateScrollToItem(currentIndex.coerceAtLeast(0))
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 120.dp, horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        itemsIndexed(lines, key = { i, l -> "$i-${l.timeMs}" }) { index, line ->
            LyricLineItem(
                line = line,
                isCurrent = index == currentIndex,
                lineProgress = lineProgress,
                animation = animation,
                onClick = { onSeek(line.timeMs) }
            )
        }
    }
}

@Composable
private fun LyricLineItem(
    line: LyricLine,
    isCurrent: Boolean,
    lineProgress: Float,
    animation: LyricAnimation,
    onClick: () -> Unit
) {
    val alpha by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0.42f,
        animationSpec = tween(360), label = "lyricAlpha"
    )
    val scale by animateFloatAsState(
        targetValue = if (isCurrent && animation != LyricAnimation.BLUR) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ), label = "lyricScale"
    )
    val slide by animateFloatAsState(
        targetValue = if (isCurrent && animation == LyricAnimation.SLIDE) 0f else 24f,
        animationSpec = tween(420), label = "lyricSlide"
    )

    val base = Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .alpha(if (animation == LyricAnimation.BLUR && !isCurrent) 0.28f else alpha)
        .scale(scale)
        .graphicsLayer { translationX = if (animation == LyricAnimation.SLIDE) slide else 0f }

    val style = if (isCurrent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    val color = if (isCurrent) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Column(base, horizontalAlignment = Alignment.CenterHorizontally) {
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
                Text(line.text.substring(0, shown) + "▍", style = style, color = color,
                    textAlign = TextAlign.Center)
            }
            else -> Text(line.text, style = style, color = color, textAlign = TextAlign.Center)
        }
        if (line.translation.isNotBlank()) {
            Text(line.translation, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp))
        }
    }

}
