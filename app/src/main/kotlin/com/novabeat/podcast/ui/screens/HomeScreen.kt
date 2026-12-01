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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.ContentType
import com.novabeat.podcast.core.model.Destination
import com.novabeat.podcast.core.model.Podcast
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel
import com.novabeat.podcast.ui.components.EpisodeRow
import com.novabeat.podcast.ui.components.InlineState
import com.novabeat.podcast.ui.components.InlineStatus
import com.novabeat.podcast.ui.components.NovaBeatFilterChip
import com.novabeat.podcast.ui.components.PodcastCover
import com.novabeat.podcast.ui.components.PodcastGridCard
import com.novabeat.podcast.ui.components.SectionTitle
import com.novabeat.podcast.ui.components.TouchIconButton

@Composable
fun HomeScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val podcasts = SampleData.podcasts

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = NovaBeatDimens.PagePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { HomeTopRow(vm) }

        item {
            Text(
                "晚上好",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (vm.contentType == ContentType.PODCAST) {
            item { PodcastGrid(podcasts.take(6)) { vm.openDetail(it.id) } }

            item {
                SectionTitle("新单集", trailing = {
                    Text(
                        "全部",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                })
            }

            items(SampleData.episodes.take(3), key = { it.id }) { episode ->
                EpisodeRow(
                    episode = episode,
                    podcast = SampleData.podcastOf(episode.podcastId),
                    onPlay = { vm.openPlayer() },
                    onDownload = { vm.showInfo("下载将在接入播放服务后开放") },
                    onMore = { vm.showInfo("更多操作将在第二阶段接入") },
                )
            }

            item { SectionTitle("为你推荐") }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(podcasts.take(4), key = { it.id }) { podcast ->
                        Column(Modifier.width(NovaBeatDimens.CoverShelf)) {
                            Box(
                                Modifier
                                    .size(NovaBeatDimens.CoverShelf)
                                    .clip(MaterialTheme.shapes.small),
                            ) {
                                PodcastCover(podcast.coverTint, NovaBeatDimens.CoverShelf)
                            }
                            Text(
                                podcast.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            Text(
                                podcast.author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        } else {
            item {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = "音乐侧保留为独立顶层内容维度，四个音源将在播放服务接入阶段迁移。",
                )
            }
        }
    }
}

@Composable
private fun HomeTopRow(vm: NovaBeatViewModel) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
        Spacer(Modifier.weight(1f))
        NovaBeatFilterChip(
            "音乐",
            vm.contentType == ContentType.MUSIC,
            onClick = { vm.updateContentType(ContentType.MUSIC) },
        )
        NovaBeatFilterChip(
            "播客",
            vm.contentType == ContentType.PODCAST,
            onClick = { vm.updateContentType(ContentType.PODCAST) },
        )
        TouchIconButton(
            Icons.Filled.Settings,
            contentDescription = "设置",
            onClick = { vm.selectDestination(Destination.MINE) },
        )
    }
}

@Composable
private fun PodcastGrid(items: List<Podcast>, onOpen: (Podcast) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
        items.chunked(2).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                rowItems.forEach { podcast ->
                    Box(Modifier.weight(1f)) { PodcastGridCard(podcast) { onOpen(podcast) } }
                }
                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
