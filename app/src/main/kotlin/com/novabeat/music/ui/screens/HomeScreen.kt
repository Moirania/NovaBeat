package com.novabeat.music.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.ExpressiveHero
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.QuickActionGroup
import com.novabeat.music.ui.components.SampleBadge
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow
import com.novabeat.music.ui.theme.CardShape

@Composable
fun HomeScreen(vm: NovaBeatViewModel, onSettings: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Text("N", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary) }
                Spacer(Modifier.width(10.dp))
                Text("NovaBeat", style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.openSearch() }) {
                    Icon(Icons.Filled.Search, contentDescription = "搜索")
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "设置")
                }
                IconButton(onClick = { vm.select(com.novabeat.music.core.model.Destination.LIBRARY) }) {
                    Icon(Icons.Filled.Person, contentDescription = "我的音乐库")
                }
            }
        }
        item {
            Text(homeGreeting(), style = MaterialTheme.typography.headlineLargeEmphasized)
            Text("音乐与播客，归于同一处聆听。", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(role = Role.Button, onClick = { vm.openSearch() })
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text("搜索歌曲、艺人、播客", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            ExpressiveHero(
                title = "今日推荐 · 夜航以西",
                subtitle = "为你精选",
                onClick = { vm.updateQuery("夜航"); vm.openSearch(); vm.search("夜航") },
            )
        }
        item {
            SectionHeader("快捷入口")
            QuickActionGroup(listOf("本地音乐", "排行榜", "播客", "歌单")) { index ->
                when (index) {
                    0 -> { vm.scanLocal(); vm.select(com.novabeat.music.core.model.Destination.LIBRARY); vm.chooseLibraryTab(com.novabeat.music.core.model.LibraryTab.LOCAL) }
                    1 -> vm.select(com.novabeat.music.core.model.Destination.DISCOVER)
                    2 -> vm.select(com.novabeat.music.core.model.Destination.PODCAST)
                    3 -> { vm.select(com.novabeat.music.core.model.Destination.LIBRARY); vm.chooseLibraryTab(com.novabeat.music.core.model.LibraryTab.PLAYLISTS) }
                }
            }
        }
        item { SectionHeader("为你推荐", "搜索更多") { vm.openSearch() } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.featuredTracks.take(6), key = { it.id }) { track ->
                    Column(
                        Modifier.width(140.dp).clickable(role = Role.Button) { vm.playTrack(track) },
                    ) {
                        Artwork(track.coverUrl, 140.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(track.artist, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false))
                            SampleBadge()
                        }
                    }
                }
            }
        }
        item { SectionHeader("热门歌曲", "全部") { vm.select(com.novabeat.music.core.model.Destination.DISCOVER) } }
        items(vm.featuredTracks.take(4), key = { "hot_${it.id}" }) { track ->
            TrackRow(track, onClick = { vm.playTrack(track) })
        }
        item { SectionHeader("推荐歌单", "新建") { vm.createPlaylist("新歌单") } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.playlists.take(6), key = { it.id }) { pl ->
                    Column(
                        Modifier.width(132.dp).clickable(role = Role.Button) {
                            vm.chooseLibraryTab(com.novabeat.music.core.model.LibraryTab.PLAYLISTS)
                            vm.select(com.novabeat.music.core.model.Destination.LIBRARY)
                        },
                    ) {
                        Artwork("", 132.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("${pl.trackIds.size} 首", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (vm.playlists.isEmpty()) {
                    item {
                        Column(Modifier.width(132.dp)) {
                            Artwork("", 132.dp)
                            Spacer(Modifier.height(6.dp))
                            Text("点「新建」创建歌单", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { SectionHeader("热门播客", "查看全部") { vm.select(com.novabeat.music.core.model.Destination.PODCAST) } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.featuredPodcasts, key = { it.id }) { p ->
                    Column(Modifier.width(140.dp).clickable(role = Role.Button) { vm.openDetail(p) }) {
                        Artwork("", 140.dp, shape = RoundedCornerShape(20.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(p.author, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionHeader("最近播放", "音乐库") { vm.select(com.novabeat.music.core.model.Destination.LIBRARY) } }
        if (vm.recent.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "还没有播放记录。去搜索或本地列表点一首歌。") }
        } else {
            items(vm.recent.take(5), key = { "recent_${it.id}" }) { track ->
                TrackRow(track, onClick = { vm.playTrack(track, vm.recent) })
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

private fun homeGreeting(): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when { h < 6 -> "夜深了"; h < 11 -> "早上好"; h < 14 -> "中午好"; h < 18 -> "下午好"; else -> "晚上好" }
}
