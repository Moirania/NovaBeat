package com.novabeat.music.ui.compose.components

/*
 * 组件按「目的与行为」选择：
 * - 歌曲列表 → M3 ListItem（连续集合，不逐行套卡片）
 * - 独立开关 → Switch；筛选 → FilterChip；动作 → IconButton / 菜单项
 * - 反馈 → Snackbar / 内联状态块，不堆叠弹窗
 */
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.Song
import com.novabeat.music.download.DownloadPhase
import com.novabeat.music.download.DownloadRecord
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.download.DownloadProgress
import com.novabeat.music.ui.compose.theme.AppMotion
import com.novabeat.music.ui.compose.theme.AppShape
import com.novabeat.music.ui.compose.theme.LocalReduceMotion
import com.novabeat.music.ui.compose.theme.Spacing

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.page, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailing != null) {
                Text(trailing, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(Spacing.s))
            }
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

/**
 * 状态块：统一承载加载、空、错误、成功。错误必须给出恢复路径，
 * 这是两个 skill 里「States & feedback」的硬性验收项。
 */
@Composable
fun StateBlock(
    title: String,
    message: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    busy: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Spacer(Modifier.height(Spacing.m))
        }
        Text(title, style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface)
        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(Spacing.s))
            Text(message, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Spacing.m))
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** 下载进度：determinate 用 M3 LinearProgressIndicator，indeterminate 用于取链阶段 */
@Composable
fun DownloadProgressRow(state: DownloadProgress, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (state.phase) {
                    DownloadPhase.QUEUED -> "等待下载"
                    DownloadPhase.RUNNING -> if (state.progress > 0f)
                        "下载中 ${(state.progress * 100).toInt()}%" else "下载中"
                    DownloadPhase.DONE -> "下载完成"
                    DownloadPhase.FAILED -> "下载失败"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (state.phase == DownloadPhase.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (state.phase == DownloadPhase.FAILED && state.message.isNotBlank()) {
                Text(state.message, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        when (state.phase) {
            DownloadPhase.QUEUED, DownloadPhase.RUNNING ->
                if (state.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            else -> Unit
        }
    }
}

/**
 * 歌曲列表项。用 M3 ListItem 而非逐行卡片；48dp 触控区、图标可访问名称、
 * 状态不只靠颜色（已下载有文字标签），更多菜单里放下载/取消/删除/加入队列。
 */
@Composable
fun SongListItem(
    song: Song,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    downloadState: DownloadProgress?,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onDeleteDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ListItem(
        modifier = modifier.fillMaxWidth(),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        headlineContent = {
            Text(song.title, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(
                        song.artist.ifBlank { null },
                        if (isDownloaded) "已下载" else null
                    ).joinToString(" · ").ifBlank { "未知歌手" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isDownloaded) {
                    Spacer(Modifier.width(Spacing.xs))
                    Icon(Icons.Default.CheckCircle, "已下载",
                        Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        },
        leadingContent = {
            AsyncImage(
                model = coverModel(song.coverUrl),
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(AppShape.coverSmall)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Crop,
                placeholder = painterResource(R.drawable.ic_music_note),
                error = painterResource(R.drawable.ic_music_note),
                fallback = painterResource(R.drawable.ic_music_note)
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onFavorite, modifier = Modifier.size(Spacing.touch)) {
                    Icon(
                        if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { expanded = true }, modifier = Modifier.size(Spacing.touch)) {
                        Icon(Icons.Default.MoreVert, "更多操作",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(
                            text = { Text("播放") },
                            onClick = { expanded = false; onPlay() },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, null) }
                        )
                        DropdownMenuItem(
                            text = { Text("加入播放队列") },
                            onClick = { expanded = false; onAddToQueue() },
                            leadingIcon = { Icon(Icons.Default.PlaylistAdd, null) }
                        )
                        when {
                            isDownloaded -> DropdownMenuItem(
                                text = { Text("删除下载文件") },
                                onClick = { expanded = false; onDeleteDownload() },
                                leadingIcon = { Icon(Icons.Default.Delete, null) }
                            )
                            downloadState?.phase == DownloadPhase.RUNNING ||
                                downloadState?.phase == DownloadPhase.QUEUED -> DropdownMenuItem(
                                text = { Text("取消下载") },
                                onClick = { expanded = false; onCancelDownload() },
                                leadingIcon = { Icon(Icons.Default.Close, null) }
                            )
                            else -> DropdownMenuItem(
                                text = { Text("下载到本地") },
                                onClick = { expanded = false; onDownload() },
                                leadingIcon = { Icon(Icons.Default.Download, null) }
                            )
                        }
                    }
                }
            }
        }
    )
}

/**
 * 表达性时刻之一：主播放按钮在播放/暂停之间做形状 morph。
 * 这是形状对比传递状态的 M3 Expressive 用法；减弱动效时退化为即时切换。
 */
@Composable
fun ExpressivePlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduce = LocalReduceMotion.current
    val corner by animateFloatAsState(
        targetValue = if (isPlaying) 28f else 50f,
        animationSpec = if (reduce) tween(0) else tween(280, easing = AppMotion.Emphasized),
        label = "playShapeMorph"
    )
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(72.dp),
        shape = RoundedCornerShape(corner.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(
            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = if (isPlaying) "暂停" else "播放",
            modifier = Modifier.size(34.dp)
        )
    }
}

/**
 * 列表行与 ViewModel 的绑定层。下载状态由父屏幕一次性 collect 后传入，
 * 避免每个列表项各自订阅 StateFlow 造成 N 个订阅者。
 */
@Composable
fun SongListRow(
    vm: MusicViewModel,
    song: Song,
    ui: UiState,
    downloads: List<DownloadRecord>,
    progressMap: Map<String, DownloadProgress>,
    modifier: Modifier = Modifier
) {
    SongListItem(
        song = song,
        isFavorite = ui.favorites.contains(song.id),
        isDownloaded = downloads.any { it.songId == song.id },
        downloadState = progressMap[song.id],
        onPlay = { vm.play(song) },
        onFavorite = { vm.toggleFavorite(song.id) },
        onDownload = { vm.download(song) },
        onCancelDownload = { vm.cancelDownload(song.id) },
        onDeleteDownload = { vm.deleteDownload(song.id) },
        onAddToQueue = { vm.addToQueue(song) },
        modifier = modifier
    )
}
