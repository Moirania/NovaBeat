package com.novabeat.music.ui.screens

import androidx.compose.runtime.LaunchedEffect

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.ExpressiveHero
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.QuickActionGroup
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow

@Composable
fun HomeScreen(vm: NovaBeatViewModel, onSettings: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val widthDp = LocalConfiguration.current.screenWidthDp
    val cardWidth = if (widthDp < 360) 116.dp else 140.dp
    val titleStyle = if (widthDp < 360) MaterialTheme.typography.headlineMediumEmphasized
        else MaterialTheme.typography.headlineLargeEmphasized
    val greeting = homeGreeting() + if (settings.displayName.isBlank()) "" else "，${settings.displayName}"
    // 自动推荐：由最近播放的歌手/曲名派生关键词，再去真实音源检索，
    // 不再把「最近播放」原样换个标题摆上来。进入首页时刷新一次。
    val recommend = vm.recommendations
    // recent.size 每播一首歌都会变，旧写法会反复全量检索 12 个插件。
    // 冷启动推荐在 ViewModel 初始化时已跑一次，这里只在列表为空时补一次。
    LaunchedEffect(Unit) { if (vm.recommendations.isEmpty()) vm.refreshRecommendations() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    if (settings.avatarUri.isNotBlank()) {
                        AsyncImage(model = settings.avatarUri, contentDescription = "我的头像",
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Text((settings.displayName.firstOrNull() ?: 'N').toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(settings.displayName.ifBlank { "NovaBeat" },
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = { vm.openSearch() }) { Icon(Icons.Filled.Search, contentDescription = "搜索") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "设置") }
                IconButton(onClick = { vm.select(Destination.LIBRARY) }) {
                    Icon(Icons.Filled.Person, contentDescription = "我的音乐库")
                }
            }
        }
        item {
            Text(greeting, style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    Icon(Icons.Filled.Search, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text("搜索歌曲、艺人、播客", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        item {
            val first = vm.recent.firstOrNull()
            ExpressiveHero(
                title = first?.let { "继续聆听 · ${it.title}" } ?: "从一首歌开始",
                subtitle = if (first != null) "最近播放" else "开始探索",
                coverUrl = first?.let { vm.coverFor(it) }.orEmpty(),
                onClick = { if (first != null) vm.playTrack(first, vm.recent) else vm.openSearch() },
            )
        }
        item {
            SectionHeader("快捷入口")
            QuickActionGroup(listOf("本地音乐", "去发现", "播客", "歌单")) { index ->
                when (index) {
                    0 -> { vm.scanLocal(); vm.select(Destination.LIBRARY); vm.chooseLibraryTab(LibraryTab.LOCAL) }
                    1 -> vm.select(Destination.DISCOVER)
                    2 -> vm.select(Destination.PODCAST)
                    3 -> { vm.select(Destination.LIBRARY); vm.chooseLibraryTab(LibraryTab.PLAYLISTS) }
                }
            }
        }
        item { SectionHeader("为你推荐", "换一批") { vm.refreshRecommendations(force = true, user = true) } }
        item {
            Text(
                when {
                    vm.recommendLoading -> "正在根据你的最近播放生成推荐…"
                    recommend.isNotEmpty() -> "根据最近播放自动检索，已排除听过的曲目"
                    else -> "多听几首或先装一个音源插件，这里会自动生成推荐"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (recommend.isEmpty()) {
            item {
                if (vm.recommendLoading) InlineStatus(InlineMode.LOADING, "正在检索推荐曲目…")
                else InlineStatus(InlineMode.EMPTY,
                    "暂时没有可推荐的曲目。去搜索听几首、或在设置里安装音源插件后点「换一批」。")
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recommend, key = { it.id }) { track ->
                        Column(Modifier.width(cardWidth)
                            .clickable(role = Role.Button) { vm.playTrack(track, recommend, fromRecommend = true) }) {
                            Artwork(track.coverUrl, cardWidth)
                            Spacer(Modifier.height(8.dp))
                            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(track.artist.ifBlank { track.source.label },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        item { SectionHeader("本地音乐", "全部") { vm.select(Destination.LIBRARY); vm.chooseLibraryTab(LibraryTab.LOCAL) } }
        if (vm.localTracks.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "还没有本地音频。授权后点「全部」里的重新扫描。") }
        } else {
            items(vm.localTracks.take(4), key = { "hot_${it.id}" }) { track ->
                TrackRow(track, onClick = { vm.playTrack(track, vm.localTracks) })
            }
        }
        item { SectionHeader("推荐歌单", "新建") { vm.createPlaylist("新歌单") } }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.playlists.take(6), key = { it.id }) { pl ->
                    Column(Modifier.width(cardWidth).clickable(role = Role.Button) {
                        vm.chooseLibraryTab(LibraryTab.PLAYLISTS); vm.select(Destination.LIBRARY)
                    }) {
                        Artwork("", cardWidth); Spacer(Modifier.height(6.dp))
                        Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("${pl.trackIds.size} 首", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (vm.playlists.isEmpty()) {
                    item {
                        Column(Modifier.width(cardWidth).clickable(role = Role.Button) { vm.createPlaylist("新歌单") }) {
                            Artwork("", cardWidth); Spacer(Modifier.height(6.dp))
                            Text("点「新建」创建歌单", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { SectionHeader("我的播客", "添加订阅") { vm.openAddFeed() } }
        if (vm.subscriptions.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "还没有订阅。填入公开 RSS / Atom 地址即可收听。") }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(vm.subscriptions, key = { it.id }) { p ->
                        Column(Modifier.width(cardWidth).clickable(role = Role.Button) { vm.openDetail(p) }) {
                            Artwork(p.coverUrl, cardWidth, shape = RoundedCornerShape(20.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(p.author, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        item { SectionHeader("最近播放", "音乐库") { vm.select(Destination.LIBRARY) } }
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
