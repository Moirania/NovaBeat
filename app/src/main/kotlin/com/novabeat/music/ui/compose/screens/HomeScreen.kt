package com.novabeat.music.ui.compose.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.Tab
import com.novabeat.music.ui.compose.components.EmptyHint
import com.novabeat.music.ui.compose.components.SectionTitle
import com.novabeat.music.ui.compose.components.SongRow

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
fun HomeScreen(vm: MusicViewModel, ui: com.novabeat.music.ui.compose.UiState, playback: PlaybackState) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            // 顶部 Banner —— QQ音乐式首屏
            ElevatedCard(
                Modifier.fillMaxWidth().padding(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.GraphicEq, null, Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("听你想听的", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("本地 · 网易云 · 哔哩哔哩", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recommends) { r ->
                    Card(
                        Modifier.width(150.dp).height(96.dp).clickable {
                            vm.quickSearch(r.keyword, r.source)
                        },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                    ) {
                        Box(Modifier.fillMaxSize().padding(14.dp)) {
                            Column(Modifier.align(Alignment.TopStart)) {
                                Text(r.title, style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(4.dp))
                                Text(r.subtitle, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(r.source.short, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.BottomEnd))
                        }
                    }
                }
            }
        }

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
                "提示：主音源不可用时会自动切到备用音源；最近播放与队列已本地持久化",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

@Composable
private fun QuickEntry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
                       modifier: Modifier, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )) {
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
