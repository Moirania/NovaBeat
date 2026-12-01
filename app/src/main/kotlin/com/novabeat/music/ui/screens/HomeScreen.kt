package com.novabeat.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.CategoryTile
import com.novabeat.music.ui.components.InlineState
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.NovaBeatFilterChip
import com.novabeat.music.ui.components.SectionTitle
import com.novabeat.music.ui.components.SongRow
import com.novabeat.music.ui.components.TouchIconButton

@Composable
fun HomeScreen(
    vm: NovaBeatViewModel,
    audioPermissionGranted: Boolean,
    onRequestAudioPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                greeting(),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                "本地、网易云、哔哩哔哩与备用音源，归于同一处聆听。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        item { SourceRow(vm) }

        item {
            SectionTitle("搜索音乐", trailing = {
                TouchIconButton(
                    Icons.Filled.Search,
                    contentDescription = "前往搜索",
                    onClick = { vm.selectDestination(Destination.SEARCH) },
                )
            })
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                vm.categories.chunked(2).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                        rowItems.forEach { category ->
                            Box(Modifier.weight(1f)) {
                                CategoryTile(category) {
                                    vm.updateQuery(category.query)
                                    vm.search(category.query)
                                    vm.selectDestination(Destination.SEARCH)
                                }
                            }
                        }
                        if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        item { SectionTitle("本地音乐") }
        item {
            if (!audioPermissionGranted) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "需要读取音频权限才能扫描设备里的音乐。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(10.dp))
                    Button(onClick = onRequestAudioPermission) {
                        Text("授权并扫描本地音乐")
                    }
                }
            } else if (vm.localSongs.isEmpty()) {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = "还没有扫描到本地音频，点下方按钮重新扫描。",
                )
            }
        }
        if (audioPermissionGranted) {
            item {
                Button(
                    onClick = { vm.loadLocal() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("重新扫描本地音乐") }
            }
            items(vm.localSongs.take(8), key = { it.id }) { song ->
                SongRow(
                    song = song,
                    onPlay = { vm.play(song, vm.localSongs) },
                    onMore = { vm.showInfo("已加入播放队列") },
                    onFavorite = { vm.toggleFavorite(song.id) },
                    favorite = song.id in vm.favoriteIds,
                )
            }
        }

        item { SectionTitle("最近播放") }
        if (vm.recentSongs.isEmpty()) {
            item {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = "还没有播放记录。去搜索一首歌，或扫描本地音乐开始聆听。",
                )
            }
        } else {
            items(vm.recentSongs.take(6), key = { it.id }) { song ->
                SongRow(
                    song = song,
                    onPlay = { vm.play(song, vm.recentSongs) },
                    onMore = { vm.showInfo("已加入播放队列") },
                    onFavorite = { vm.toggleFavorite(song.id) },
                    favorite = song.id in vm.favoriteIds,
                )
            }
        }

        item { Spacer(Modifier.size(NovaBeatDimens.MiniPlayerHeight)) }
    }
}

private fun greeting(): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when {
        h < 6 -> "夜深了"
        h < 11 -> "早上好"
        h < 14 -> "中午好"
        h < 18 -> "下午好"
        else -> "晚上好"
    }
}

@Composable
private fun HomeTopRow(vm: NovaBeatViewModel) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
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
                contentDescription = "打开个人设置",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        TouchIconButton(
            Icons.Filled.Settings,
            contentDescription = "设置",
            onClick = { vm.selectDestination(Destination.MINE) },
        )
    }
}

@Composable
private fun SourceRow(vm: NovaBeatViewModel) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            NovaBeatFilterChip("全部", vm.selectedSource == null) {
                vm.updateSelectedSource(null)
            }
        }
        items(MusicSource.entries.filter { it != MusicSource.LOCAL }) { source ->
            NovaBeatFilterChip(source.short, vm.selectedSource == source) {
                vm.updateSelectedSource(source)
            }
        }
    }
}
