package com.novabeat.music.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.morphPlayShape
import com.novabeat.music.ui.theme.HeroShape

/** LRC 解析：支持一行多个 [mm:ss.xx] 时间戳，忽略 [ar:] 等元数据。 */
private fun parseLrc(lrc: String): List<Pair<Long, String>> = lrc.lines().flatMap { line ->
    val tags = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?\]""").findAll(line).toList()
    if (tags.isEmpty()) return@flatMap emptyList()
    val text = line.replace(Regex("""\[[^\]]*\]"""), "").trim()
    if (text.isBlank()) return@flatMap emptyList()
    tags.map { m ->
        val min = m.groupValues[1].toLongOrNull() ?: 0L
        val sec = m.groupValues[2].toLongOrNull() ?: 0L
        val frac = m.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        (min * 60_000 + sec * 1000 + frac) to text
    }
}.sortedBy { it.first }

@Composable
fun MusicPlayerScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val track = vm.currentTrack
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: track?.durationMs ?: 0L
    val pos = pair.first.coerceAtLeast(0L)
    var preview by remember { mutableStateOf<Float?>(null) }
    var showLyrics by remember { mutableStateOf(true) }
    val lines = remember(vm.lyrics) { parseLrc(vm.lyrics) }
    val active = if (lines.isEmpty()) -1 else lines.indexOfLast { it.first <= pos }.coerceAtLeast(0)
    val listState = rememberLazyListState()

    LaunchedEffect(active, showLyrics) {
        if (showLyrics && active >= 0 && lines.isNotEmpty()) {
            runCatching { listState.animateScrollToItem((active - 1).coerceAtLeast(0)) }
        }
    }

    BoxWithConstraints(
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
        val coverSize = minOf(260.dp, maxWidth * 0.42f).coerceAtLeast(132.dp)
        val compact = maxWidth < 380.dp
        val lyricBody = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
        val lyricActive = if (compact) MaterialTheme.typography.titleSmall
            else MaterialTheme.typography.titleMediumEmphasized

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ExpandMore, contentDescription = "收起播放页") }
                Spacer(Modifier.weight(1f))
                Text("正在播放", style = MaterialTheme.typography.labelLargeEmphasized)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.toggleQueue() }) { Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列") }
            }

            Spacer(Modifier.height(14.dp))

            // 封面与歌词并排：歌词在封面右侧，当前行同步高亮，邻近行渐隐并带轻微模糊。
            Row(Modifier.fillMaxWidth().height(coverSize), verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = track?.id.orEmpty(),
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "coverSwitch",
                    modifier = Modifier.size(coverSize),
                ) { _ ->
                    val scale by animateFloatAsState(if (vm.isPlaying) 1f else 0.95f, label = "coverPulse")
                    Box(Modifier.size(coverSize), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(coverSize * 0.92f).clip(HeroShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
                                    )
                                )
                                .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(18.dp) else Modifier)
                        )
                        Artwork(
                            track?.coverUrl.orEmpty(), coverSize,
                            modifier = Modifier.clip(HeroShape).size(coverSize * scale),
                            shape = HeroShape,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f).height(coverSize)) {
                    if (!showLyrics) {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("点歌词图标显示同步歌词", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    } else if (lines.isEmpty()) {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("暂无歌词", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("部分音源不提供 LRC，可在设置里填 Cookie 提高命中率",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center)
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = coverSize * 0.36f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(lines, key = { i, _ -> i }) { index, line ->
                                val isActive = index == active
                                val distance = kotlin.math.abs(index - active)
                                val alpha = when (distance) { 0 -> 1f; 1 -> 0.72f; 2 -> 0.46f; else -> 0.28f }
                                // 当前行按已播放比例做逐字点亮，形成卡拉 OK 动画。
                                val ratio = if (isActive) {
                                    val next = lines.getOrNull(index + 1)?.first ?: (line.first + 4000L)
                                    ((pos - line.first).toFloat() / (next - line.first).coerceAtLeast(1L))
                                        .coerceIn(0f, 1f)
                                } else if (index < active) 1f else 0f
                                val emphasis by animateFloatAsState(
                                    if (isActive) 1f else 0f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                                    label = "lyricEmphasis",
                                )
                                val blurRadius = if (distance >= 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1.1.dp else 0.dp
                                val text = line.second
                                AnimatedContent(
                                    targetState = text,
                                    transitionSpec = {
                                        (slideInVertically { it / 3 } + fadeIn()) togetherWith fadeOut()
                                    },
                                    label = "lyricLine",
                                ) { animatedText ->
                                    Box(
                                        Modifier.fillMaxWidth()
                                            .graphicsLayer {
                                                this.alpha = alpha
                                                scaleX = 0.96f + 0.04f * emphasis
                                                scaleY = 0.96f + 0.04f * emphasis
                                            }
                                            .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(animatedText, style = if (isActive) lyricActive else lyricBody,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Start, maxLines = 2)
                                        if (ratio > 0f) {
                                            Text(
                                                animatedText, style = if (isActive) lyricActive else lyricBody,
                                                color = MaterialTheme.colorScheme.primary,
                                                textAlign = TextAlign.Start, maxLines = 2,
                                                modifier = Modifier.drawWithContent {
                                                    clipRect(right = size.width * ratio) {
                                                        this@drawWithContent.drawContent()
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "还没有播放歌曲",
                        style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1)
                    Text(track?.artist?.ifBlank { "未知艺人" } ?: "去搜索或本地列表点一首歌",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = { track?.let { vm.toggleFavorite(it) } }) {
                    Icon(
                        if (track != null && vm.favorites.any { it.id == track.id }) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏", tint = MaterialTheme.colorScheme.primary)
                }
            }

            Spacer(Modifier.height(6.dp))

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

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "随机播放",
                        tint = if (vm.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.prev() }) { Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首") }
                val shape = morphPlayShape(vm.isPlaying)
                Box(Modifier.size(72.dp).clip(shape).background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button) { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                    Icon(if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Filled.SkipNext, contentDescription = "下一首") }
                IconButton(onClick = {
                    vm.changeRepeat(when (vm.repeat) {
                        RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF
                    })
                }) {
                    Icon(if (vm.repeat == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "循环模式",
                        tint = if (vm.repeat == RepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary)
                }
            }

            Spacer(Modifier.height(6.dp))

            // 六个动作全部接上真实行为：歌词、下载、加歌单、音量、输出设备、队列。
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(Icons.Filled.Lyrics, contentDescription = "显示/隐藏歌词",
                        tint = if (showLyrics) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { track?.let { vm.downloadTrack(it) } }) {
                    Icon(Icons.Filled.Download, contentDescription = "下载当前歌曲")
                }
                IconButton(onClick = { if (track != null) vm.openAddToPlaylist() }) {
                    Icon(Icons.Filled.PlaylistAdd, contentDescription = "加入歌单")
                }
                IconButton(onClick = { vm.openVolume() }) { Icon(Icons.Filled.VolumeUp, contentDescription = "音量") }
                IconButton(onClick = { vm.openOutput() }) { Icon(Icons.Filled.Devices, contentDescription = "输出设备") }
                IconButton(onClick = { vm.toggleQueue() }) { Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列") }
            }
            if (vm.downloadProgress != null) {
                Text("正在下载 ${((vm.downloadProgress ?: 0f) * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
