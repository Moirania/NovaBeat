package com.novabeat.music.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
fun PodcastScreen(vm: NovaBeatViewModel) {
    val tabs = listOf("推荐", "我的订阅", "分类", "排行榜")
    var tab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("播客", style = MaterialTheme.typography.headlineLargeEmphasized, modifier = Modifier.weight(1f))
                Button(onClick = { vm.openAddFeed() }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("添加订阅")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, label ->
                    FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) })
                }
            }
        }
        when (tab) {
            0 -> {
                item { ExpressiveHero("听见另一种叙述", "播客精选 · 示例", onClick = { vm.openDetail(vm.featuredPodcasts.first()) }) }
                item { SectionHeader("推荐节目") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(vm.featuredPodcasts, key = { it.id }) { p ->
                            Column(Modifier.width(150.dp).clickable(role = Role.Button) { vm.openDetail(p) }) {
                                Artwork("", 150.dp, shape = RoundedCornerShape(28.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                Text(p.author, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { SectionHeader("最近更新") }
                items(com.novabeat.music.core.model.SampleData.sampleEpisodes, key = { it.id }) { e ->
                    EpisodeRow(e = e, onClick = { vm.playEpisode(e) })
                }
            }
            1 -> {
                if (vm.subscriptions.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "还没有订阅。点右上「添加订阅」填入公开的 RSS / Atom 地址。") }
                } else {
                    items(vm.subscriptions, key = { it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 72.dp)
                                .clickable(role = Role.Button) { vm.openDetail(p) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(p.coverUrl, 56.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(p.author, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { SectionHeader("播放历史", "下载管理") {
                    vm.chooseLibraryTab(com.novabeat.music.core.model.LibraryTab.DOWNLOADS)
                    vm.select(com.novabeat.music.core.model.Destination.LIBRARY)
                } }
                if (vm.history.isEmpty()) {
                    item { InlineStatus(InlineMode.EMPTY, "还没有播客播放历史。") }
                } else {
                    items(vm.history.take(5), key = { "ph_${it.id}" }) { e -> EpisodeRow(e) { vm.playEpisode(e) } }
                }
            }
            2 -> {
                item { SectionHeader("播客分类") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("科技", "故事", "商业", "喜剧", "新闻", "文化").chunked(2).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowItems.forEach { c ->
                                    Box(
                                        Modifier.weight(1f).height(96.dp).clip(CardShape)
                                            .background(MaterialTheme.colorScheme.tertiaryContainer)
                                            .clickable(role = Role.Button) {
                                                vm.updateQuery(c); vm.openSearch(); vm.search(c)
                                            }
                                            .padding(14.dp),
                                        contentAlignment = Alignment.BottomStart,
                                    ) { Text(c, style = MaterialTheme.typography.titleLargeEmphasized,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer) }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                item { SectionHeader("播客排行榜") }
                items(vm.featuredPodcasts, key = { "rank_${it.id}" }) { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp)
                        .clickable(role = Role.Button) { vm.openDetail(p) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Artwork("", 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                            Text("${p.author} · ${p.updated}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SampleBadge()
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
fun EpisodeRow(e: com.novabeat.music.core.model.Episode, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(e.coverUrl, 54.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${e.podcastTitle} · ${e.published}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (e.sample) SampleBadge()
    }
}
