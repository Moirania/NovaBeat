package com.novabeat.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LibraryFilter
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.data.model.Song
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.AlbumCover
import com.novabeat.music.ui.components.InlineState
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.NovaBeatFilterChip
import com.novabeat.music.ui.components.SectionTitle
import com.novabeat.music.ui.components.SongRow
import com.novabeat.music.ui.components.TouchIconButton

@Composable
fun LibraryScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val all = (vm.localSongs + vm.recentSongs + vm.queue + vm.songs).distinctBy { it.id }
    val shown: List<Song> = when (vm.libraryFilter) {
        LibraryFilter.ALL -> all
        LibraryFilter.LOCAL -> vm.localSongs
        LibraryFilter.DOWNLOADED -> vm.downloadedSongs
        LibraryFilter.RECENT -> vm.recentSongs
        LibraryFilter.QUEUE -> vm.queue
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = NovaBeatDimens.PagePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = "打开个人设置",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text("音乐库", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    Icons.Filled.Search,
                    contentDescription = "搜索音乐",
                    onClick = { vm.selectDestination(Destination.SEARCH) },
                )
                TouchIconButton(
                    Icons.Filled.Add,
                    contentDescription = "扫描本地音乐",
                    onClick = { vm.loadLocal() },
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaBeatFilterChip("全部", vm.libraryFilter == LibraryFilter.ALL) {
                    vm.updateLibraryFilter(LibraryFilter.ALL)
                }
                NovaBeatFilterChip("本地", vm.libraryFilter == LibraryFilter.LOCAL) {
                    vm.updateLibraryFilter(LibraryFilter.LOCAL)
                }
                NovaBeatFilterChip("已下载", vm.libraryFilter == LibraryFilter.DOWNLOADED) {
                    vm.updateLibraryFilter(LibraryFilter.DOWNLOADED)
                }
                NovaBeatFilterChip("最近", vm.libraryFilter == LibraryFilter.RECENT) {
                    vm.updateLibraryFilter(LibraryFilter.RECENT)
                }
                NovaBeatFilterChip("队列", vm.libraryFilter == LibraryFilter.QUEUE) {
                    vm.updateLibraryFilter(LibraryFilter.QUEUE)
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("共 ${shown.size} 首", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    if (vm.gridView) Icons.Filled.List else Icons.Filled.GridView,
                    contentDescription = "切换网格与列表视图",
                    onClick = { vm.toggleGridView() },
                )
            }
        }

        if (shown.isEmpty()) {
            item {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = emptyMessage(vm.libraryFilter),
                )
            }
        } else if (vm.gridView) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                    shown.take(20).chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                            rowItems.forEach { song ->
                                Column(Modifier.weight(1f)) {
                                    AlbumCover(
                                        song.coverUrl,
                                        140.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        song.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    Text(
                                        song.artist.ifBlank { "未知艺人" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            items(shown, key = { it.id }) { song ->
                SongRow(
                    song = song,
                    onPlay = { vm.play(song, shown) },
                    onMore = { vm.showInfo("已加入播放队列") },
                    onFavorite = { vm.toggleFavorite(song.id) },
                    favorite = song.id in vm.favoriteIds,
                )
            }
        }

        item { SectionTitle("继续播放") }
        item {
            InlineStatus(
                state = InlineState.EMPTY,
                message = "播放队列会保留当前会话的歌曲；点任意一首即可继续。",
            )
        }

        item { Spacer(Modifier.size(NovaBeatDimens.MiniPlayerHeight)) }
    }
}

private fun emptyMessage(filter: LibraryFilter): String = when (filter) {
    LibraryFilter.ALL -> "音乐库还是空的。去搜索一首歌，或扫描本地音乐。"
    LibraryFilter.LOCAL -> "没有本地歌曲，先授权并扫描设备里的音频。"
    LibraryFilter.DOWNLOADED -> "还没有下载歌曲。离线下载将在下一阶段接入。"
    LibraryFilter.RECENT -> "还没有播放记录。"
    LibraryFilter.QUEUE -> "播放队列是空的，去搜索或本地列表点一首歌。"
}
