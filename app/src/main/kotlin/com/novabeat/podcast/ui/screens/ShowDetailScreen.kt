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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.Podcast
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel
import com.novabeat.podcast.ui.components.EpisodeRow
import com.novabeat.podcast.ui.components.NovaBeatFilterChip
import com.novabeat.podcast.ui.components.PodcastCover
import com.novabeat.podcast.ui.components.SectionTitle
import com.novabeat.podcast.ui.components.SubscribeButton
import com.novabeat.podcast.ui.components.TouchIconButton

@Composable
fun ShowDetailScreen(
    podcast: Podcast,
    vm: NovaBeatViewModel,
    modifier: Modifier = Modifier,
) {
    val tint = Color(podcast.coverTint)
    val surface = MaterialTheme.colorScheme.background

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(tint.copy(alpha = 0.55f), surface),
                ),
            ),
    ) {
        LazyColumn(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = NovaBeatDimens.PagePadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TouchIconButton(
                        Icons.Filled.ArrowBack,
                        contentDescription = "返回上一页",
                        onClick = { vm.closeDetail() },
                    )
                    Spacer(Modifier.weight(1f))
                    TouchIconButton(
                        Icons.Filled.Share,
                        contentDescription = "分享节目",
                        onClick = { vm.showInfo("分享将在第二阶段接入") },
                    )
                    TouchIconButton(
                        Icons.Filled.MoreVert,
                        contentDescription = "更多操作",
                        onClick = { vm.showInfo("节目备注将在第二阶段接入") },
                    )
                }
            }

            item {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PodcastCover(podcast.coverTint, NovaBeatDimens.CoverDetail)
                    Text(
                        podcast.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Text(
                        podcast.author,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "播客 · ${podcast.cadence}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SubscribeButton(
                        subscribed = podcast.id in vm.subscribedIds,
                        onClick = { vm.toggleSubscribe(podcast.id) },
                    )
                    TouchIconButton(
                        Icons.Filled.PlayArrow,
                        contentDescription = "播放最新一集",
                        onClick = { vm.openPlayer() },
                        tint = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.primary,
                    )
                    TouchIconButton(
                        Icons.Filled.Download,
                        contentDescription = "下载节目单集",
                        onClick = { vm.showInfo("下载将在接入播放服务后开放") },
                    )
                }
            }

            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Stat("订阅", podcast.subscriberCount.toString())
                    Stat("单集", podcast.episodeCount.toString())
                    Stat("未播", podcast.unplayedCount.toString())
                }
            }

            item {
                SectionTitle("全部单集", trailing = {
                    NovaBeatFilterChip("最新", selected = true, onClick = {})
                })
            }

            items(SampleData.episodesOf(podcast.id), key = { it.id }) { episode ->
                EpisodeRow(
                    episode = episode,
                    podcast = podcast,
                    onPlay = { vm.openPlayer() },
                    onDownload = { vm.showInfo("下载将在接入播放服务后开放") },
                    onMore = { vm.showInfo("更多操作将在第二阶段接入") },
                    showProgress = true,
                )
            }

            item { Spacer(Modifier.height(NovaBeatDimens.MiniPlayerHeight)) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
