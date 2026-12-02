package com.novabeat.music.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.morphPlayShape
import com.novabeat.music.ui.theme.HeroShape

/** 简易 LRC 解析：[mm:ss.xx] 文本。 */
private fun parseLrc(lrc: String): List<Pair<Long, String>> = lrc.lines().mapNotNull { line ->
    val m = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\](.*)""").find(line) ?: return@mapNotNull null
    val min = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
    val sec = m.groupValues[2].toLongOrNull() ?: return@mapNotNull null
    val frac = m.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
    (min * 60_000 + sec * 1000 + frac) to m.groupValues[4].trim()
}.filter { it.second.isNotBlank() }

@Composable
fun MusicPlayerScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val track = vm.currentTrack
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: track?.durationMs ?: 0L
    val pos = pair.first.coerceAtLeast(0L)
    var preview by remember { mutableStateOf<Float?>(null) }
    var showLyrics by remember { mutableStateOf(false) }
    val lines = remember(vm.lyrics) { parseLrc(vm.lyrics) }
    val active = if (lines.isEmpty()) -1 else lines.indexOfLast { it.first <= pos }.coerceAtLeast(0)
    val listState = rememberLazyListState()

    LaunchedEffect(active) { if (showLyrics && active >= 0) runCatching { listState.animateScrollToItem(active) } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    MaterialTheme.colorScheme.surfaceContainerLow,
                    MaterialTheme.colorScheme.surface,
                )
            )
        )
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ExpandMore, contentDescription = "收起播放页") }
                Spacer(Modifier.weight(1f))
                Text("正在播放", style = MaterialTheme.typography.labelLargeEmphasized)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.toggleQueue() }) { Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列") }
            }

            Spacer(Modifier.height(16.dp))

            // 封面切换动画：按当前歌曲 id 做 Crossfade，避免切歌瞬间硬跳。
            AnimatedContent(
                targetState = track?.id.orEmpty(),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "coverSwitch",
            ) { id ->
                val scale by animateFloatAsState(if (vm.isPlaying) 1f else 0.94f, label = "coverPulse")
                Artwork(
                    track?.coverUrl.orEmpty(), 300.dp,
                    modifier = Modifier.clip(HeroShape).size(300.dp * scale),
                    shape = HeroShape,
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track?.title ?: "还没有播放歌曲",
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        maxLines = 1,
                    )
                    Text(
                        track?.artist?.ifBlank { "未知艺人" } ?: "去搜索或本地列表点一首歌",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = { track?.let { vm.toggleFavorite(it) } }) {
                    Icon(
                        if (track != null && vm.favorites.any { it.id == track.id }) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Slider(
                value = preview ?: pos.toFloat(),
                onValueChange = { preview = it },
                onValueChangeFinished = { preview?.let { vm.seekTo(it.toLong()) }; preview = null },
                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(((preview ?: pos.toFloat()).toLong()).asClock(), style = MaterialTheme.typography.labelSmall)
                Text(duration.asClock(), style = MaterialTheme.typography.labelSmall)
            }

            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "随机播放",
                        tint = if (vm.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.prev() }) { Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首") }
                val shape = morphPlayShape(vm.isPlaying)
                Box(
                    Modifier.size(80.dp).clip(shape).background(MaterialTheme.colorScheme.primary)
                        .clickable(role = Role.Button) { vm.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp),
                    )
                }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Filled.SkipNext, contentDescription = "下一首") }
                IconButton(onClick = {
                    vm.changeRepeat(when (vm.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF })
                }) {
                    Icon(
                        if (vm.repeat == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "循环模式",
                        tint = if (vm.repeat == RepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { showLyrics = !showLyrics }) { Icon(Icons.Filled.Lyrics, contentDescription = "歌词") }
                IconButton(onClick = { vm.notify("音量由媒体会话与系统音量统一控制") }) { Icon(Icons.Filled.VolumeUp, contentDescription = "音量") }
                IconButton(onClick = { vm.notify("当前输出：本设备") }) { Icon(Icons.Filled.Devices, contentDescription = "设备切换") }
                IconButton(onClick = { vm.toggleQueue() }) { Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列") }
            }

            Spacer(Modifier.height(8.dp))

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!showLyrics) {
                    Text("点歌词图标查看同步歌词", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (lines.isEmpty()) {
                    Text("暂无歌词", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(lines, key = { i, _ -> i }) { index, line ->
                            Text(
                                line.second,
                                style = if (index == active) MaterialTheme.typography.titleMediumEmphasized
                                else MaterialTheme.typography.bodyMedium,
                                color = if (index == active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
