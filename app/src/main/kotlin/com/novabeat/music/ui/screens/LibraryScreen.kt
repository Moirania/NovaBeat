package com.novabeat.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow

@Composable
fun LibraryScreen(vm: NovaBeatViewModel) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val titleStyle = if (widthDp < 360) MaterialTheme.typography.headlineMediumEmphasized
        else MaterialTheme.typography.headlineLargeEmphasized
    val chipTone = if (widthDp < 360) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("音乐库", style = titleStyle, maxLines = 1) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryTab.entries.toList(), key = { it.name }) { tab ->
                    FilterChip(selected = vm.libraryTab == tab, onClick = { vm.chooseLibraryTab(tab) },
                        label = { Text(tab.label, style = chipTone, maxLines = 1) })
                }
            }
        }
        when (vm.libraryTab) {
            LibraryTab.LIKED -> {
                item { SectionHeader("我喜欢的歌曲", "去发现") { vm.select(Destination.DISCOVER) } }
                if (vm.favorites.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有收藏。播放页点心形按钮即可收藏。") }
                else items(vm.favorites, key = { it.id }) { t -> TrackRow(t, { vm.playTrack(t, vm.favorites) }) }
            }
            LibraryTab.PLAYLISTS -> {
                item { SectionHeader("我的歌单", "新建") { vm.createPlaylist("新歌单") } }
                if (vm.playlists.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有歌单。点「新建」创建。") }
                else items(vm.playlists, key = { it.id }) { pl ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                        Artwork("", 56.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pl.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text("${pl.trackIds.size} 首", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.openAddTracks(pl.id) }) {
                            Icon(Icons.Filled.Add, contentDescription = "给 ${pl.name} 添加歌曲")
                        }
                        IconButton(onClick = { vm.removePlaylist(pl.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除歌单 ${pl.name}")
                        }
                    }
                }
            }
            LibraryTab.SUBSCRIPTIONS -> {
                item { SectionHeader("我的播客订阅", "添加") { vm.openAddFeed() } }
                if (vm.subscriptions.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有订阅。填入公开 RSS / Atom 地址即可添加。") }
                else items(vm.subscriptions, key = { it.id }) { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .clickable(role = Role.Button) { vm.openDetail(p) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Artwork(p.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(p.author, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
            LibraryTab.DOWNLOADS -> {
                item { SectionHeader("下载内容") }
                if (vm.downloadProgress != null) {
                    item { InlineStatus(InlineMode.LOADING, "正在下载 ${((vm.downloadProgress ?: 0f) * 100).toInt()}%") }
                }
                if (vm.downloadedTracks.isNotEmpty()) {
                    item { SectionHeader("已下载歌曲") }
                    items(vm.downloadedTracks, key = { "dt_${it.id}" }) { t ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                            Artwork(t.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(if (t.id.endsWith("_video")) "已下载视频 · 可离线" else "已下载 · 可离线", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { vm.playTrack(t, vm.downloadedTracks) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "播放 ${t.title}")
                            }
                            IconButton(onClick = { vm.removeTrackDownload(t) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除下载 ${t.title}")
                            }
                        }
                    }
                    item { SectionHeader("已下载播客单集") }
                }
                if (vm.downloads.isEmpty() && vm.downloadedTracks.isEmpty())
                    item { InlineStatus(InlineMode.EMPTY, "还没有下载。搜索结果或播放页点下载图标，节目详情里也可下载单集。") }
                else items(vm.downloads, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                        Artwork(e.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text("已下载 · 可离线", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { vm.playEpisode(e) }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "播放 ${e.title}")
                        }
                        IconButton(onClick = { vm.removeDownload(e) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除下载")
                        }
                    }
                }
            }
            LibraryTab.RECENT -> {
                item { SectionHeader("最近播放") }
                if (vm.recent.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有播放记录。") }
                else items(vm.recent, key = { "lr_${it.id}" }) { t -> TrackRow(t, { vm.playTrack(t, vm.recent) }) }
            }
            LibraryTab.LOCAL -> {
                item { SectionHeader("本地音乐", "重新扫描") { vm.scanLocal() } }
                if (vm.localTracks.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "没有扫描到本地音频。点「重新扫描」，并确认已授予音频读取权限。") }
                } else items(vm.localTracks, key = { it.id }) { t ->
                    TrackRow(t, { vm.playTrack(t, vm.localTracks) })
                }
            }
            LibraryTab.HISTORY -> {
                item { SectionHeader("播放历史") }
                if (vm.history.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有播客播放历史。") }
                else items(vm.history, key = { "lh_${it.id}" }) { e ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .clickable(role = Role.Button) { vm.playEpisode(e) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Artwork(e.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(e.podcastTitle, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
