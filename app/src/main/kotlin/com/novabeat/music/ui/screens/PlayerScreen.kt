package com.novabeat.music.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.asClock
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.core.theme.NovaBeatMotion
import com.novabeat.music.data.model.RepeatMode
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.AlbumCover
import com.novabeat.music.ui.components.TouchIconButton

@Composable
fun PlayerScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val song = vm.currentSong
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: song?.durationMs ?: 0L
    val position = (vm.previewPositionMs ?: pair.first).toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f))
    var speedMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val lines = vm.lyrics.lines
    val activeLine = if (lines.isEmpty()) -1 else {
        lines.indexOfLast { it.timeMs <= pair.first }.coerceAtLeast(0)
    }

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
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
                        "来自 ${sourceName(song?.source)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    Icons.Filled.MoreVert,
                    contentDescription = "更多操作",
                    onClick = { vm.showInfo("离线下载将在下一阶段接入") },
                )
            }

            Spacer(Modifier.height(20.dp))

            AlbumCover(song?.coverUrl.orEmpty(), NovaBeatDimens.CoverPlayer)

            Spacer(Modifier.height(20.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        song?.title ?: "还没有播放歌曲",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                    )
                    Text(
                        song?.artist?.ifBlank { "未知艺人" } ?: "去搜索或本地列表点一首歌",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TouchIconButton(
                    if (song != null && song.id in vm.favoriteIds) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (song != null && song.id in vm.favoriteIds) "取消收藏" else "收藏",
                    onClick = { song?.let { vm.toggleFavorite(it.id) } },
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            Slider(
                value = position,
                onValueChange = { vm.onPreviewPosition(it) },
                onValueChangeFinished = { vm.commitSeek() },
                valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(position.toLong().asClock(), style = MaterialTheme.typography.labelSmall)
                Text(duration.asClock(), style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TouchIconButton(
                    Icons.Filled.SkipPrevious,
                    contentDescription = "上一首",
                    onClick = { vm.playPrev() },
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
                    contentDescription = "下一首",
                    onClick = { vm.playNext() },
                )
            }

            Spacer(Modifier.height(8.dp))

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
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { value ->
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
                Text(
                    "%.2f×".format(vm.speed),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                TouchIconButton(
                    if (vm.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = when (vm.repeatMode) {
                        RepeatMode.OFF -> "循环：关闭"
                        RepeatMode.ONE -> "循环：单曲"
                        RepeatMode.ALL -> "循环：列表"
                    },
                    onClick = {
                        vm.updateRepeatMode(
                            when (vm.repeatMode) {
                                RepeatMode.OFF -> RepeatMode.ALL
                                RepeatMode.ALL -> RepeatMode.ONE
                                RepeatMode.ONE -> RepeatMode.OFF
                            }
                        )
                    },
                    tint = if (vm.repeatMode == RepeatMode.OFF)
                        MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(8.dp))

            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (lines.isEmpty()) {
                    Text(
                        "暂无歌词",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 24.dp),
                    ) {
                        itemsIndexed(lines, key = { i, _ -> i }) { index, line ->
                            val active = index == activeLine
                            Text(
                                line.text,
                                style = if (active) MaterialTheme.typography.titleMedium
                                else MaterialTheme.typography.bodyMedium,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (vm.lyrics.sourceLabel.isNotBlank()) {
                Text(
                    vm.lyrics.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        }
    }
}

private fun sourceName(source: String?): String = when (source) {
    "local" -> "本地音乐"
    "netease" -> "网易云音乐"
    "bilibili" -> "哔哩哔哩"
    "backup" -> "备用音源"
    else -> "音乐库"
}
