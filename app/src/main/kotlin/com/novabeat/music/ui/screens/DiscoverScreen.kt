package com.novabeat.music.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.ExpressiveHero
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow
import com.novabeat.music.ui.theme.CardShape

@Composable
fun DiscoverScreen(vm: NovaBeatViewModel) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val cardWidth = if (widthDp < 360) 116.dp else 132.dp
    val catStyle = if (widthDp < 360) MaterialTheme.typography.titleMediumEmphasized
        else MaterialTheme.typography.titleLargeEmphasized
    val titleStyle = if (widthDp < 360) MaterialTheme.typography.headlineMediumEmphasized
        else MaterialTheme.typography.headlineLargeEmphasized

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("发现", style = titleStyle) }
        item { Text("找到下一段会反复听的声音。", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { SectionHeader("本地热播", "去搜索") { vm.openSearch() } }
        if (vm.localTracks.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "扫描本地音乐后，这里会按你的曲库列出条目；也可以直接去搜索在线音源。") }
        } else {
            items(vm.localTracks.take(3), key = { "chart_${it.id}" }) { track ->
                TrackRow(track, { vm.playTrack(track, vm.localTracks) })
            }
        }
        item { SectionHeader("最近加入") }
        if (vm.recent.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "播放几首后，这里会出现你最近听过的条目。") }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(vm.recent.take(5), key = { "new_${it.id}" }) { track ->
                        Column(Modifier.width(cardWidth).clickable(role = Role.Button) { vm.playTrack(track, vm.recent) }) {
                            Artwork(track.coverUrl, cardWidth); Spacer(Modifier.height(6.dp))
                            Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(track.source.label, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { SectionHeader("编辑精选") }
        item { ExpressiveHero("按分类去发现", "真实检索入口", onClick = { vm.openSearch() }) }
        item { SectionHeader("音乐分类") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                vm.categories.chunked(2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowItems.forEach { c ->
                            Box(Modifier.weight(1f).height(100.dp).clip(CardShape).background(c.color)
                                .clickable(role = Role.Button) { vm.updateQuery(c.query); vm.openSearch(); vm.search(c.query) }
                                .padding(14.dp), contentAlignment = Alignment.BottomStart) {
                                Text(c.title, style = catStyle, color = c.onColor, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionHeader("我的播客", "添加订阅") { vm.openAddFeed() } }
        if (vm.subscriptions.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "还没有订阅节目。填入公开 RSS / Atom 地址即可收听。") }
        } else {
            items(vm.subscriptions, key = { "rank_${it.id}" }) { p ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { vm.openDetail(p) }
                    .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(p.coverUrl, 52.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(p.author, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        item { SectionHeader("为你推荐") }
        if (vm.favorites.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "收藏几首歌曲后，这里会依据你的喜好列出条目。") }
        } else {
            items(vm.favorites.take(3), key = { "fav_${it.id}" }) { t ->
                TrackRow(t, { vm.playTrack(t, vm.favorites) })
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
