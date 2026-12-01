package com.novabeat.podcast.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.model.asClock
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel
import com.novabeat.podcast.ui.components.PodcastCover
import com.novabeat.podcast.ui.components.TouchIconButton

@Composable
fun PlayerScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val episode = SampleData.current
    val podcast = SampleData.podcastOf(episode.podcastId)
    val duration = episode.durationMs.toFloat()
    val position = (vm.previewPositionMs ?: vm.positionMs).toFloat().coerceIn(0f, duration)
    var speedMenuOpen by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(podcast.coverTint).copy(alpha = 0.72f),
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = NovaBeatDimens.PagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TouchIconButton(
                    Icons.Filled.ExpandMore,
                    contentDescription = "收起播放页",
                    onClick = { vm.closePlayer() },
                )
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", style = MaterialTheme.typography.labelMedium)
                    Text(
                        "来自 已订阅",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    Icons.Filled.MoreVert,
                    contentDescription = "更多操作",
                    onClick = { vm.showInfo("节目备注将在第二阶段接入") },
                )
            }

            Spacer(Modifier.height(24.dp))

            PodcastCover(podcast.coverTint, NovaBeatDimens.CoverPlayer)

            Spacer(Modifier.height(24.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(episode.title, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                    Text(
                        "${podcast.title} · ${podcast.author}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TouchIconButton(
                    Icons.Filled.FavoriteBorder,
                    contentDescription = "收藏本集",
                    onClick = { vm.showInfo("已加入收藏示意") },
                )
            }

            Slider(
                value = position,
                onValueChange = { vm.onPreviewPosition(it) },
                onValueChangeFinished = { vm.commitSeek() },
                valueRange = 0f..duration,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(position.toLong().asClock(), style = MaterialTheme.typography.labelSmall)
                Text(episode.durationMs.asClock(), style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TouchIconButton(
                        Icons.Filled.FastRewind,
                        contentDescription = "跳回 15 秒",
                        onClick = { vm.skipBy(-15_000L) },
                    )
                    Text("15", style = MaterialTheme.typography.labelSmall)
                }
                TouchIconButton(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "上一集",
                    onClick = { vm.showInfo("已切到上一集示意") },
                )
                Box(
                    Modifier
                        .size(NovaBeatDimens.PrimaryButtonSize)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    TouchIconButton(
                        if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "暂停" else "播放",
                        onClick = { vm.togglePlay() },
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
                TouchIconButton(
                    Icons.Filled.SkipNext,
                    contentDescription = "下一集",
                    onClick = { vm.showInfo("已切到下一集示意") },
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TouchIconButton(
                        Icons.Filled.FastForward,
                        contentDescription = "快进 30 秒",
                        onClick = { vm.skipBy(30_000L) },
                    )
                    Text("30", style = MaterialTheme.typography.labelSmall)
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    TouchIconButton(
                        Icons.Filled.Speed,
                        contentDescription = "播放倍速",
                        onClick = { speedMenuOpen = true },
                    )
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false },
                    ) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { value ->
                            DropdownMenuItem(
                                text = { Text("%.2f×".format(value)) },
                                onClick = {
                                    vm.updateSpeed(value)
                                    speedMenuOpen = false
                                },
                            )
                        }
                    }
                }
                TouchIconButton(
                    Icons.Filled.Timer,
                    contentDescription = "睡眠定时",
                    onClick = { vm.setSleepTimer(if (vm.sleepTimerMin == 0) 15 else 0) },
                )
                TouchIconButton(
                    Icons.Filled.FormatListBulleted,
                    contentDescription = "章节",
                    onClick = { showChapters = !showChapters },
                )
                TouchIconButton(
                    Icons.Filled.Subtitles,
                    contentDescription = "文字稿",
                    onClick = { vm.showInfo("文字稿已展开示意") },
                )
                TouchIconButton(
                    Icons.Filled.Description,
                    contentDescription = "节目备注",
                    onClick = { vm.showInfo("节目备注将在第二阶段接入") },
                )
            }

            Text(
                "%.2f×".format(vm.speed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            if (showChapters && episode.chapters.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    episode.chapters.forEach { chapter ->
                        Text(
                            "${chapter.startMs.asClock()} · ${chapter.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val lines = episode.transcript
                if (lines.size > 1) {
                    Text(
                        lines[0].text,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        lines[1].text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (vm.sleepTimerMin > 0) {
                    Text(
                        "睡眠定时 ${vm.sleepTimerMin} 分钟",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}
