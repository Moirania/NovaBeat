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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.ExpressiveHero
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.theme.CardShape

@Composable
fun PodcastScreen(vm: NovaBeatViewModel) {
    val tabs = listOf("推荐", "我的订阅", "分类", "排行榜")
    var tab by remember { mutableIntStateOf(0) }
    val widthDp = LocalConfiguration.current.screenWidthDp
    val chipTone = if (widthDp < 360) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    val titleStyle = if (widthDp < 360) MaterialTheme.typography.headlineMediumEmphasized
        else MaterialTheme.typography.headlineLargeEmphasized

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("播客", style = titleStyle, maxLines = 1, modifier = Modifier.weight(1f))
                Button(onClick = { vm.openAddFeed() }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp)); Text("添加订阅", maxLines = 1)
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tabs.size) { i ->
                    FilterChip(selected = tab == i, onClick = { tab = i },
                        label = { Text(tabs[i], style = chipTone, maxLines = 1) })
                }
            }
        }
        when (tab) {
            0 -> {
                item { ExpressiveHero("听见另一种叙述", "添加你的第一个订阅", onClick = { vm.openAddFeed() }) }
                item { SectionHeader("我的订阅", "全部") { vm.chooseLibraryTab(LibraryTab.SUBSCRIPTIONS); vm.select(Destination.LIBRARY) } }
                if (vm.subscriptions.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "还没有订阅。点右上「添加订阅」填入公开 RSS / Atom 地址，解析后即可收听。") }
                } else {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(vm.subscriptions, key = { it.id }) { p ->
                                Column(Modifier.width(150.dp).clickable(role = Role.Button) { vm.openDetail(p) }) {
                                    Artwork(p.coverUrl, 150.dp, shape = RoundedCornerShape(28.dp))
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
                item { SectionHeader("继续收听") }
                if (vm.history.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "还没有收听记录。订阅节目后点开单集即可播放。") }
                } else {
                    items(vm.history.take(5), key = { "ph_${it.id}" }) { e -> EpisodeRow(e) { vm.playEpisode(e) } }
                }
            }
            1 -> {
                item { SectionHeader("我的订阅", "添加") { vm.openAddFeed() } }
                if (vm.subscriptions.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "还没有订阅。点右上「添加订阅」填入公开 RSS / Atom 地址。") }
                } else {
                    items(vm.subscriptions, key = { it.id }) { p ->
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
                item { SectionHeader("播放历史", "下载管理") {
                    vm.chooseLibraryTab(LibraryTab.DOWNLOADS); vm.select(Destination.LIBRARY)
                } }
                if (vm.history.isEmpty()) item { InlineStatus(InlineMode.EMPTY, "还没有播客播放历史。") }
                else items(vm.history.take(5), key = { "ph2_${it.id}" }) { e -> EpisodeRow(e) { vm.playEpisode(e) } }
            }
            2 -> {
                item { SectionHeader("播客分类") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("科技", "故事", "商业", "喜剧", "新闻", "文化").chunked(2).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowItems.forEach { c ->
                                    Box(Modifier.weight(1f).height(96.dp).clip(CardShape)
                                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                                        .clickable(role = Role.Button) { vm.updateQuery(c); vm.openSearch(); vm.search(c) }
                                        .padding(14.dp), contentAlignment = Alignment.BottomStart) {
                                        Text(c, style = MaterialTheme.typography.titleLargeEmphasized,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                item { SectionHeader("订阅排行榜") }
                if (vm.subscriptions.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "没有可排序的节目。添加订阅后按你的订阅顺序列出。") }
                } else {
                    items(vm.subscriptions, key = { "rank_${it.id}" }) { p ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                            .clickable(role = Role.Button) { vm.openDetail(p) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Artwork(p.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(p.author, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
fun EpisodeRow(e: Episode, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(e.coverUrl, 54.dp); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text("${e.podcastTitle} · ${e.published}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
