package com.novabeat.music.ui.compose.screens

/*
 * 首页分区与歌单卡片结构取自 NeriPlayer 的 HomeScreen / PlaylistCard（GPL-3.0）：
 * https://github.com/cwuom/NeriPlayer
 * 横滑 1:1 封面卡片、两行标题、卡片圆角 20dp、分区间距 12dp / 28dp。
 */
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.Tab
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.EmptyHint
import com.novabeat.music.ui.compose.components.SectionTitle
import com.novabeat.music.ui.compose.components.SongRow
import com.novabeat.music.ui.compose.components.coverModel
import com.novabeat.music.ui.compose.theme.NeriDesign

private data class Recommend(
    val title: String, val subtitle: String, val keyword: String, val source: MusicSource
)

private val recommends = listOf(
    Recommend("华语流行", "本周热歌", "热门华语歌曲", MusicSource.BILIBILI),
    Recommend("治愈轻音乐", "深夜电台", "治愈 轻音乐", MusicSource.BILIBILI),
    Recommend("网易云热歌", "官方榜单", "热门华语歌曲", MusicSource.NETEASE),
    Recommend("B站音乐区", "翻唱 · 原创", "原创音乐", MusicSource.BILIBILI)
)

@Composable
fun HomeScreen(vm: MusicViewModel, ui: UiState, playback: PlaybackState) {
    val pagePadding = NeriDesign.tokens.pageHorizontalPadding
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            // NeriPlayer 首页顶部标题区
            Column(Modifier.fillMaxWidth().padding(horizontal = pagePadding, vertical = 20.dp)) {
                Text("NovaBeat", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("本地 · 网易云 · 哔哩哔哩 · 备用音源",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = pagePadding),
                shape = NeriDesign.tokens.cardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, null, Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("听你想听的", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("聚合音源，归于同一处聆听", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(NeriDesign.tokens.sectionSpacing)) }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = pagePadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickEntry("本地音乐", Icons.Default.LibraryMusic, Modifier.weight(1f)) {
                    vm.setTab(Tab.LIBRARY); vm.refreshLocal()
                }
                QuickEntry("网易云", Icons.Default.MusicNote, Modifier.weight(1f)) {
                    vm.setSource(MusicSource.NETEASE); vm.setTab(Tab.SEARCH)
                }
                QuickEntry("B站音源", Icons.Default.Search, Modifier.weight(1f)) {
                    vm.setSource(MusicSource.BILIBILI); vm.setTab(Tab.SEARCH)
                }
            }
        }

        item { SectionTitle("推荐歌单", "一键搜索") }
        item {
            // NeriPlayer HomeScreen 的 LazyRow：spacedBy(12.dp)，卡片 1:1 封面
            LazyRow(
                contentPadding = PaddingValues(horizontal = pagePadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(recommends) { r ->
                    NeriPlaylistCard(r, onClick = { vm.quickSearch(r.keyword, r.source) })
                }
            }
        }

        item { Spacer(Modifier.height(NeriDesign.tokens.sectionSpacing)) }

        item { SectionTitle("最近播放", "${ui.recentSongs.size} 首 · 本地保存") }
        if (ui.recentSongs.isEmpty()) {
            item { EmptyHint("还没有播放记录，去搜索页找首歌吧") }
        } else {
            items(ui.recentSongs.take(8), key = { it.id }) { song ->
                SongRow(song, ui.favorites.contains(song.id),
                    onClick = { vm.play(song) }, onFavorite = { vm.toggleFavorite(song.id) },
                    modifier = Modifier.animateItemPlacement(tween(260)))
            }
        }

        item {
            Text(
                "主音源不可用时自动切到备用音源；最近播放与队列已本地持久化",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = pagePadding, vertical = 16.dp)
            )
        }
    }
}

/** 结构对应 NeriPlayer 的 PlaylistCard：1:1 封面 + 两行文字 + 20dp 卡片圆角 */
@Composable
private fun NeriPlaylistCard(r: Recommend, onClick: () -> Unit) {
    Column(
        Modifier
            .width(140.dp)
            .clip(NeriDesign.tokens.cardShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(NeriDesign.tokens.coverLargeShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MusicNote, null,
                Modifier.size(42.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Column(Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp, bottom = 4.dp)) {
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
        modifier.clickable(onClick = onClick),
        shape = NeriDesign.tokens.cardShape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
