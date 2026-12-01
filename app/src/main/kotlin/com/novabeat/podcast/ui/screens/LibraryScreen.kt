package com.novabeat.podcast.ui.screens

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
import com.novabeat.podcast.core.model.Destination
import com.novabeat.podcast.core.model.LibraryFilter
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel
import com.novabeat.podcast.ui.components.EpisodeRow
import com.novabeat.podcast.ui.components.NovaBeatFilterChip
import com.novabeat.podcast.ui.components.PodcastCover
import com.novabeat.podcast.ui.components.SectionTitle
import com.novabeat.podcast.ui.components.TouchIconButton

@Composable
fun LibraryScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val subscribed = SampleData.podcasts.filter { it.id in vm.subscribedIds }
    val shown = when (vm.libraryFilter) {
        LibraryFilter.SUBSCRIBED -> subscribed
        LibraryFilter.DOWNLOADED -> SampleData.podcasts.filter { podcast ->
            SampleData.episodesOf(podcast.id).any { it.downloaded }
        }
        LibraryFilter.RECENT -> subscribed.take(4)
        LibraryFilter.QUEUE -> subscribed.takeLast(2)
    }
    val continuing = SampleData.episodes.filter { it.positionMs in 1 until it.durationMs }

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
                        contentDescription = "默认头像",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text("你的播客库", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    Icons.Filled.Search,
                    contentDescription = "搜索播客库",
                    onClick = { vm.selectDestination(Destination.SEARCH) },
                )
                TouchIconButton(
                    Icons.Filled.Add,
                    contentDescription = "添加订阅源",
                    onClick = { vm.showInfo("RSS / OPML 订阅将在第二阶段接入") },
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaBeatFilterChip(
                    "已订阅",
                    vm.libraryFilter == LibraryFilter.SUBSCRIBED,
                    onClick = { vm.updateLibraryFilter(LibraryFilter.SUBSCRIBED) },
                )
                NovaBeatFilterChip(
                    "已下载",
                    vm.libraryFilter == LibraryFilter.DOWNLOADED,
                    onClick = { vm.updateLibraryFilter(LibraryFilter.DOWNLOADED) },
                )
                NovaBeatFilterChip(
                    "最近播放",
                    vm.libraryFilter == LibraryFilter.RECENT,
                    onClick = { vm.updateLibraryFilter(LibraryFilter.RECENT) },
                )
                NovaBeatFilterChip(
                    "队列",
                    vm.libraryFilter == LibraryFilter.QUEUE,
                    onClick = { vm.updateLibraryFilter(LibraryFilter.QUEUE) },
                )
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("最近更新", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.weight(1f))
                TouchIconButton(
                    if (vm.gridView) Icons.Filled.List else Icons.Filled.GridView,
                    contentDescription = "切换网格与列表视图",
                    onClick = { vm.toggleGridView() },
                )
            }
        }

        if (vm.gridView) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                    shown.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                            rowItems.forEach { podcast ->
                                Column(Modifier.weight(1f)) {
                                    PodcastCover(podcast.coverTint, 140.dp)
                                    Text(
                                        podcast.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    if (podcast.unplayedCount > 0) {
                                        Text(
                                            "${podcast.unplayedCount} 集未播",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                            if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            items(shown, key = { it.id }) { podcast ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PodcastCover(podcast.coverTint, NovaBeatDimens.CoverSmall)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(podcast.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${podcast.episodeCount} 集 · ${podcast.cadence}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { SectionTitle("继续收听") }

        items(continuing.take(2), key = { it.id }) { episode ->
            EpisodeRow(
                episode = episode,
                podcast = SampleData.podcastOf(episode.podcastId),
                onPlay = { vm.openPlayer() },
                onDownload = { vm.showInfo("下载将在接入播放服务后开放") },
                showProgress = true,
            )
        }
    }
}
