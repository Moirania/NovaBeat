package com.novabeat.music.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight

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
fun DiscoverScreen(vm: NovaBeatViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("发现", style = MaterialTheme.typography.headlineLargeEmphasized) }
        item {
            Text("找到下一段会反复听的声音。", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { SectionHeader("热门音乐排行榜", "去搜索") { vm.openSearch() } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.featuredTracks.take(3).forEachIndexed { index, track ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(CardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(role = Role.Button) { vm.playTrack(track) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}", style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(38.dp))
                        Artwork(track.coverUrl, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(track.artist, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }
        item { SectionHeader("最新发行") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.featuredTracks.reversed().take(5), key = { "new_${it.id}" }) { track ->
                    Column(Modifier.width(132.dp).clickable(role = Role.Button) { vm.playTrack(track) }) {
                        Artwork(track.coverUrl, 132.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("示例 · 最新", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionHeader("编辑精选") }
        item {
            ExpressiveHero(
                title = "适合通勤的一小时",
                subtitle = "编辑精选 · 示例",
                onClick = { vm.updateQuery("通勤"); vm.openSearch(); vm.search("通勤") },
            )
        }
        item { SectionHeader("音乐分类") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                vm.categories.chunked(2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowItems.forEach { c ->
                            Box(
                                Modifier.weight(1f).height(100.dp).clip(CardShape)
                                    .background(c.color)
                                    .clickable(role = Role.Button) {
                                        vm.updateQuery(c.query); vm.openSearch(); vm.search(c.query)
                                    }
                                    .padding(14.dp),
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                Text(c.title, style = MaterialTheme.typography.titleLargeEmphasized, color = c.onColor)
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionHeader("播客排行榜") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.featuredPodcasts.forEachIndexed { i, p ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp)
                            .clickable(role = Role.Button) { vm.openDetail(p) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(32.dp))
                        Artwork("", 52.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.titleMedium)
                            Text(p.author, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SampleBadge()
                    }
                }
            }
        }
        item { SectionHeader("推荐播客节目") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(vm.featuredPodcasts, key = { "rp_${it.id}" }) { p ->
                    Column(Modifier.width(140.dp).clickable(role = Role.Button) { vm.openDetail(p) }) {
                        Artwork("", 140.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(p.category, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { SectionHeader("个性化内容推荐") }
        item {
            InlineStatus(InlineMode.EMPTY, "推荐依据你的收藏与播放历史生成；播放几首后这里会逐步填充。")
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
