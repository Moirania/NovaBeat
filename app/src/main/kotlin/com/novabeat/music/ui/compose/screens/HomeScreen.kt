package com.novabeat.music.ui.compose.screens

/*
 * 首页：Feed 结构。表达性只用在首屏主区（形状对比 + 强调排版），
 * 列表保持冷静的 M3 ListItem，不逐行套卡片。
 */
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.Tab
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.SectionHeader
import com.novabeat.music.ui.compose.components.SongListRow
import com.novabeat.music.ui.compose.components.StateBlock
import com.novabeat.music.ui.compose.theme.AppShape
import com.novabeat.music.ui.compose.theme.AppType
import com.novabeat.music.ui.compose.theme.Spacing

private data class Recommend(val title: String, val subtitle: String, val keyword: String, val source: MusicSource)

private val recommends = listOf(
    Recommend("华语流行", "本周热歌", "热门华语歌曲", MusicSource.BILIBILI),
    Recommend("治愈轻音乐", "深夜电台", "治愈 轻音乐", MusicSource.BILIBILI),
    Recommend("网易云热歌", "官方榜单", "热门华语歌曲", MusicSource.NETEASE),
    Recommend("B站音乐区", "翻唱 · 原创", "原创音乐", MusicSource.BILIBILI)
)

@Composable
fun HomeScreen(vm: MusicViewModel, ui: UiState, playback: PlaybackState) {
    val downloads by vm.downloads.collectAsState()
    val progressMap by vm.downloadProgress.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.l)) {
        item {
            // 表达性时刻：主区用 primaryContainer 与 28dp 形状建立「从哪里开始听」的层级
            Card(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.page, vertical = Spacing.m),
                shape = AppShape.card,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(Spacing.l)) {
                    Text("把散落的音乐，收进同一处", style = AppType.hero,
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(Spacing.s))
                    Text("本地曲库、网易云、哔哩哔哩与备用音源，共用一条搜索与播放链路",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.page),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s)
            ) {
                QuickEntry("本地音乐", Icons.Filled.LibraryMusic, Modifier.weight(1f)) {
                    vm.setTab(Tab.LIBRARY); vm.refreshLocal()
                }
                QuickEntry("网易云", Icons.Filled.MusicNote, Modifier.weight(1f)) {
                    vm.setSource(MusicSource.NETEASE); vm.setTab(Tab.SEARCH)
                }
                QuickEntry("去搜索", Icons.Filled.Search, Modifier.weight(1f)) {
                    vm.setTab(Tab.SEARCH)
                }
            }
        }

        item { SectionHeader("推荐", trailing = "一键搜索") }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.page),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s)
            ) {
                items(recommends) { r ->
                    RecommendCard(r) { vm.quickSearch(r.keyword, r.source) }
                }
            }
        }

        item { Spacer(Modifier.height(Spacing.section)) }
        item {
            SectionHeader("最近播放", trailing = "${ui.recentSongs.size} 首",
                actionLabel = if (ui.recentSongs.isNotEmpty()) "清空" else null,
                onAction = if (ui.recentSongs.isNotEmpty()) vm::clearRecent else null)
        }

        if (ui.isLoading) {
            item { StateBlock(title = "正在查找", busy = true) }
        } else if (ui.recentSongs.isEmpty()) {
            item {
                StateBlock(
                    title = "还没有播放记录",
                    message = "去搜索一首歌，或从上面的推荐开始",
                    actionLabel = "去搜索",
                    onAction = { vm.setTab(Tab.SEARCH) }
                )
            }
        } else {
            items(ui.recentSongs.take(8), key = { it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }

        item {
            Text(
                "主音源不可用时会自动切换到备用音源；最近播放、队列与下载记录保存在本机",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.m)
            )
        }
    }
}

@Composable
private fun RecommendCard(r: Recommend, onClick: () -> Unit) {
    Column(
        Modifier
            .width(148.dp)
            .clip(AppShape.card)
            .clickable(onClickLabel = "搜索 ${r.title}") { onClick() }
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(AppShape.coverLarge)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.MusicNote, null, Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column(Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.s)) {
            Text(r.title, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${r.subtitle} · ${r.source.short}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun QuickEntry(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier.clickable(onClickLabel = label) { onClick() },
        shape = AppShape.group,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(Spacing.s))
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
