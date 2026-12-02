package com.novabeat.music.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.asClock
import com.novabeat.music.data.settings.LyricLayout
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.RubyText
import com.novabeat.music.ui.components.morphPlayShape
import kotlin.math.abs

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
    val settings by vm.settings.collectAsState()
    val track = vm.currentTrack
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: track?.durationMs ?: 0L
    val pos = pair.first.coerceAtLeast(0L)
    var preview by remember { mutableStateOf<Float?>(null) }
    var speedOpen by remember { mutableStateOf(false) }
    // 分开模式下用户在「封面 / 歌词」两页之间切换；并排模式不用这个值。
    var separatePane by remember { mutableStateOf(false) } // false=封面, true=歌词
    val lines = remember(vm.lyrics) { parseLrc(vm.lyrics) }
    val active = if (lines.isEmpty()) -1 else lines.indexOfLast { it.first <= pos }.coerceAtLeast(0)
    val listState = rememberLazyListState()
    val scrollMs = settings.lyricScrollMs
    val separate = settings.lyricLayout == LyricLayout.SEPARATE
    val showLyricsPane = !separate || separatePane

    // 滚动速度可自定义：按当前行在视口里的位置算出位移，用 tween(scrollMs) 平滑过去；
    // 0ms 时即时跳转。系统开启减弱动效不做额外分支，tween(0) 已等价于无动画。
    LaunchedEffect(active, showLyricsPane, lines, scrollMs) {
        if (!showLyricsPane || active < 0 || lines.isEmpty()) return@LaunchedEffect
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == active }
        if (info == null) {
            listState.scrollToItem(active, 0)
        } else {
            val viewport = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
            val delta = info.offset - viewport * 0.36f
            if (abs(delta) > 4f) {
                if (scrollMs <= 0) listState.scrollBy(delta)
                else listState.animateScrollBy(delta, tween<Float>(scrollMs))
            }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
                    MaterialTheme.colorScheme.surface,
                )
            )
        )
    ) {
        // 参考 Salt Player 的克制语言：封面为主、留白均匀、控制区规整。
        // 不复制其源码或品牌资产（SaltPlayerSource 为发布 / issue 仓库，不含可复用 UI 实现）。
        val coverSide = minOf(maxWidth * 0.42f, maxHeight * 0.28f).coerceIn(120.dp, 280.dp)
        val coverSeparate = minOf(maxWidth * 0.72f, maxHeight * 0.38f).coerceIn(160.dp, 360.dp)
        val lyricHeight = minOf(maxHeight * 0.42f, 420.dp)
        val gap = (maxHeight * 0.012f).coerceIn(4.dp, 14.dp)
        val narrow = maxWidth < 380.dp
        val lyricBody = if (narrow) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
        val lyricActive = if (narrow) MaterialTheme.typography.titleSmall
            else MaterialTheme.typography.titleMediumEmphasized

        // 极淡的封面模糊底只做氛围，不再用大色块抢注意力。
        if (!track?.coverUrl.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = track.coverUrl, contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(70.dp)
                    .graphicsLayer { alpha = 0.10f },
            )
        }

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ExpandMore, contentDescription = "收起播放页") }
                Spacer(Modifier.weight(1f))
                Text("正在播放", style = MaterialTheme.typography.labelLargeEmphasized)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { track?.let { vm.shareTrack(it) } }) {
                    Icon(Icons.Filled.Share, contentDescription = "分享歌曲")
                }
                IconButton(onClick = { vm.toggleQueue() }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列")
                }
            }

            if (separate) {
                Row(Modifier.fillMaxWidth().padding(vertical = gap * 0.6f),
                    horizontalArrangement = Arrangement.Center) {
                    FilterChip(selected = !separatePane, onClick = { separatePane = false },
                        label = { Text("封面") })
                    Spacer(Modifier.width(10.dp))
                    FilterChip(selected = separatePane, onClick = { separatePane = true },
                        label = { Text("歌词") })
                }
            }

            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (separate && !separatePane) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AnimatedContent(targetState = track?.id.orEmpty(),
                            transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sepCover") {
                            val scale by animateFloatAsState(if (vm.isPlaying) 1f else 0.97f, label = "sepPulse")
                            Artwork(track?.coverUrl.orEmpty(), coverSeparate,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).size(coverSeparate * scale),
                                shape = RoundedCornerShape(20.dp))
                        }
                        Spacer(Modifier.height(gap))
                        Text("点上方「歌词」查看同步歌词", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().height(lyricHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!separate) {
                            AnimatedContent(targetState = track?.id.orEmpty(),
                                transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sideCover",
                                modifier = Modifier.size(coverSide)) {
                                Artwork(track?.coverUrl.orEmpty(), coverSide,
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                                    shape = RoundedCornerShape(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                        }
                        LyricPane(
                            modifier = Modifier.weight(1f),
                            lines = lines, active = active, pos = pos,
                            listState = listState,
                            showFurigana = settings.showFurigana,
                            lyricBody = lyricBody, lyricActive = lyricActive,
                            gap = gap, lyricHeight = lyricHeight,
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "还没有播放歌曲",
                        style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1)
                    Text(track?.artist?.ifBlank { "未知艺人" } ?: "去搜索或本地列表点一首歌",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = { track?.let { vm.toggleFavorite(it) } }) {
                    Icon(if (track != null && vm.favorites.any { it.id == track.id })
                        Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(gap))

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
            Spacer(Modifier.height(gap * 0.5f))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "随机播放",
                        tint = if (vm.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.prev() }) { Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首") }
                val shape = morphPlayShape(vm.isPlaying)
                Box(Modifier.size(68.dp).clip(shape).background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button) { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                    Icon(if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(32.dp))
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
            Spacer(Modifier.height(gap * 0.5f))

            // 次级动作横向滚动：窄屏不挤压，宽屏居中，避免比例失调。
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.openLyricEditor() }) {
                    Icon(Icons.Filled.Edit, contentDescription = "手动标注歌词（振假名）")
                }
                IconButton(onClick = { track?.let { vm.downloadTrack(it) } }) {
                    Icon(Icons.Filled.Download, contentDescription = "下载当前歌曲到 音乐/NovaBeat")
                }
                IconButton(onClick = { if (track != null) vm.openAddToPlaylist() }) {
                    Icon(Icons.Filled.PlaylistAdd, contentDescription = "加入歌单")
                }
                IconButton(onClick = { vm.openVolume() }) { Icon(Icons.Filled.VolumeUp, contentDescription = "音量") }
                IconButton(onClick = { vm.openOutput() }) { Icon(Icons.Filled.Devices, contentDescription = "输出设备") }
                Box {
                    IconButton(onClick = { speedOpen = true }) {
                        Text("%.2g×".format(vm.speed), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    }
                    DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { v ->
                            DropdownMenuItem(text = { Text("%.2f×".format(v)) },
                                onClick = { vm.changeSpeed(v); speedOpen = false })
                        }
                    }
                }
                IconButton(onClick = { vm.toggleQueue() }) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列")
                }
            }
            if (vm.downloadProgress != null) {
                Text("正在保存到音乐目录 ${((vm.downloadProgress ?: 0f) * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(gap))
        }
    }
}

@Composable
private fun LyricPane(
    modifier: Modifier,
    lines: List<Pair<Long, String>>,
    active: Int,
    pos: Long,
    listState: androidx.compose.foundation.lazy.LazyListState,
    showFurigana: Boolean,
    lyricBody: androidx.compose.ui.text.TextStyle,
    lyricActive: androidx.compose.ui.text.TextStyle,
    gap: androidx.compose.ui.unit.Dp,
    lyricHeight: androidx.compose.ui.unit.Dp,
) {
    Box(modifier.height(lyricHeight)) {
        if (lines.isEmpty()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无歌词", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("可用铅笔按钮手动粘贴歌词，并给汉字加振假名",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = lyricHeight * 0.36f),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(lines, key = { i, _ -> i }) { index, line ->
                    val isActive = index == active
                    val distance = abs(index - active)
                    val alpha = when (distance) { 0 -> 1f; 1 -> 0.72f; 2 -> 0.46f; else -> 0.28f }
                    val ratio = if (isActive) {
                        val next = lines.getOrNull(index + 1)?.first ?: (line.first + 4000L)
                        ((pos - line.first).toFloat() / (next - line.first).coerceAtLeast(1L)).coerceIn(0f, 1f)
                    } else if (index < active) 1f else 0f
                    val emphasis by animateFloatAsState(if (isActive) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f), label = "lyricEm")
                    val blurRadius = if (distance >= 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1.1.dp else 0.dp
                    val style = if (isActive) lyricActive else lyricBody
                    AnimatedContent(targetState = line.second,
                        transitionSpec = { (slideInVertically { it / 3 } + fadeIn()) togetherWith fadeOut() },
                        label = "lyricLine") { text ->
                        Box(
                            Modifier.fillMaxWidth().graphicsLayer {
                                this.alpha = alpha
                                scaleX = 0.96f + 0.04f * emphasis
                                scaleY = 0.96f + 0.04f * emphasis
                            }.then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (showFurigana) {
                                // 振假名模式下用整行高亮：ruby 段落不适合逐字裁切，避免上下两层排版错位。
                                RubyText(text, style,
                                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    enabled = true)
                            } else {
                                Text(text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start, maxLines = 2)
                                if (ratio > 0f) {
                                    Text(text, style = style, color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Start, maxLines = 2,
                                        modifier = Modifier.drawWithContent {
                                            clipRect(right = size.width * ratio) { this@drawWithContent.drawContent() }
                                        })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
