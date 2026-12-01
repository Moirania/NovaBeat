package com.novabeat.music.ui.compose.components

/*
 * 正在播放。M3 Expressive 只用在两处：封面容器的大形状对比、主播放按钮的形状 morph；
 * 其余控件保持冷静，例行操作不额外装饰。宽屏 (>=600dp) 改为封面/歌词 + 控制双栏，
 * 而不是把手机布局等比拉宽。
 */
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.model.RepeatMode
import com.novabeat.music.download.DownloadPhase
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.theme.AppShape
import com.novabeat.music.ui.compose.theme.AppType
import com.novabeat.music.ui.compose.theme.Spacing
import com.novabeat.music.ui.compose.theme.WindowClass
import com.novabeat.music.ui.compose.theme.windowClassOf

private val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@Composable
fun FullPlayer(vm: MusicViewModel, ui: UiState, playback: PlaybackState, lyric: LyricResult) {
    val song = playback.currentSong ?: return
    val progressPair by vm.progress.collectAsState()
    val position = progressPair.first
    val duration = progressPair.second
    val downloadProgress by vm.downloadProgress.collectAsState()
    val downloads by vm.downloads.collectAsState()
    val dState = downloadProgress[song.id]
    val isDownloaded = downloads.any { it.songId == song.id }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            PlayerTopBar(vm, ui, song, isDownloaded, dState)
            BoxWithConstraints(Modifier.weight(1f)) {
                val wide = windowClassOf(maxWidth.value.toInt()) != WindowClass.COMPACT
                if (wide) {
                    Row(Modifier.fillMaxSize().padding(Spacing.l)) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            ArtworkOrLyrics(vm, ui, song, lyric, position)
                        }
                        Spacer(Modifier.width(Spacing.xl))
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            Controls(vm, ui, playback, lyric, position, duration, isDownloaded, dState)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            ArtworkOrLyrics(vm, ui, song, lyric, position)
                        }
                        Controls(vm, ui, playback, lyric, position, duration, isDownloaded, dState,
                            Modifier.padding(horizontal = Spacing.page))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerTopBar(
    vm: MusicViewModel, ui: UiState,
    song: com.novabeat.music.data.model.Song,
    isDownloaded: Boolean,
    dState: com.novabeat.music.download.DownloadProgress?
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { vm.setShowPlayer(false) }) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "收起播放器")
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("正在播放", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when (ui.source) {
                    com.novabeat.music.data.repository.MusicSource.BILIBILI -> "哔哩哔哩音源"
                    com.novabeat.music.data.repository.MusicSource.BACKUP -> "备用音源"
                    else -> "聚合音源"
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        IconButton(onClick = { vm.setShowLyrics(!ui.showLyrics) }) {
            Icon(Icons.Filled.Subtitles, contentDescription = "切换歌词与封面",
                tint = if (ui.showLyrics) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        when {
            isDownloaded -> IconButton(onClick = { vm.deleteDownload(song.id) }) {
                Icon(Icons.Filled.Delete, contentDescription = "删除下载文件")
            }
            dState?.phase == DownloadPhase.RUNNING || dState?.phase == DownloadPhase.QUEUED ->
                IconButton(onClick = { vm.cancelDownload(song.id) }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "取消下载")
                }
            else -> IconButton(onClick = { vm.download(song) }) {
                Icon(Icons.Filled.Download, contentDescription = "下载这首歌")
            }
        }
    }
}

@Composable
private fun ArtworkOrLyrics(
    vm: MusicViewModel, ui: UiState,
    song: com.novabeat.music.data.model.Song,
    lyric: LyricResult, position: Long
) {
    if (ui.showLyrics) {
        LyricsView(lyric, position, ui.lyricAnimation, vm::seek, Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = coverModel(song.coverUrl),
                contentDescription = "专辑封面",
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(1f)
                    .clip(AppShape.coverLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Crop,
                placeholder = painterResource(R.drawable.ic_music_note),
                error = painterResource(R.drawable.ic_music_note),
                fallback = painterResource(R.drawable.ic_music_note)
            )
        }
    }
}

@Composable
private fun Controls(
    vm: MusicViewModel,
    ui: UiState,
    playback: PlaybackState,
    lyric: LyricResult,
    position: Long,
    duration: Long,
    isDownloaded: Boolean,
    dState: com.novabeat.music.download.DownloadProgress?,
    modifier: Modifier = Modifier
) {
    val song = playback.currentSong ?: return
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(song.title, style = AppType.nowPlaying,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Spacing.xs))
        Text(song.artist, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        Spacer(Modifier.height(Spacing.l))
        MusicProgressBar(
            positionMs = position, durationMs = duration,
            isPlaying = playback.isPlaying, style = ui.progressStyle,
            animation = ui.progressAnimation, onSeek = vm::seek,
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatTime(duration), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(Spacing.m))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = vm::prev, Modifier.size(Spacing.touch)) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首", Modifier.size(28.dp))
            }
            ExpressivePlayButton(playback.isPlaying, vm::toggle)
            IconButton(onClick = vm::next, Modifier.size(Spacing.touch)) {
                Icon(Icons.Filled.SkipNext, contentDescription = "下一首", Modifier.size(28.dp))
            }
        }

        Spacer(Modifier.height(Spacing.s))
        // 动作组：倍速是互相排斥的选择 → 下拉菜单；循环/随机是即时开关 → 图标按钮
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var speedMenu by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { speedMenu = true }) { Text("${ui.playbackSpeed}×") }
                DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                    speeds.forEach { s ->
                        DropdownMenuItem(
                            text = { Text("${s}×") },
                            onClick = { speedMenu = false; vm.setPlaybackSpeed(s) }
                        )
                    }
                }
            }
            IconButton(onClick = {
                vm.setRepeatMode(
                    when (ui.repeatMode) {
                        RepeatMode.OFF -> RepeatMode.ALL
                        RepeatMode.ALL -> RepeatMode.ONE
                        RepeatMode.ONE -> RepeatMode.OFF
                    }
                )
            }) {
                Icon(
                    if (ui.repeatMode == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = when (ui.repeatMode) {
                        RepeatMode.OFF -> "循环：关闭，点击切换为列表循环"
                        RepeatMode.ALL -> "循环：列表，点击切换为单曲循环"
                        RepeatMode.ONE -> "循环：单曲，点击关闭循环"
                    },
                    tint = if (ui.repeatMode == RepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = vm::toggleShuffle) {
                Icon(Icons.Filled.Shuffle, contentDescription = if (ui.shuffle) "随机播放：开" else "随机播放：关",
                    tint = if (ui.shuffle) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { vm.toggleFavorite(song.id) }) {
                Icon(
                    if (ui.favorites.contains(song.id)) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = if (ui.favorites.contains(song.id)) "取消收藏" else "收藏"
                )
            }
            IconButton(onClick = { vm.download(song) }, enabled = !isDownloaded) {
                Icon(Icons.Filled.Download, contentDescription = if (isDownloaded) "已下载" else "下载这首歌")
            }
        }

        if (dState != null && dState.phase != DownloadPhase.DONE) {
            Spacer(Modifier.height(Spacing.s))
            DownloadProgressRow(dState)
        }
        if (lyric.sourceLabel.isNotBlank() && !ui.showLyrics) {
            Spacer(Modifier.height(Spacing.xs))
            Text(lyric.sourceLabel, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(Spacing.m))
    }
}
