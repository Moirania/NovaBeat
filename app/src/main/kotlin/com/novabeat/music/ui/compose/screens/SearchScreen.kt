package com.novabeat.music.ui.compose.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.EmptyHint
import com.novabeat.music.ui.compose.components.SectionTitle
import com.novabeat.music.ui.compose.components.SongRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(vm: MusicViewModel, ui: UiState) {
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("搜索歌曲、歌手或视频标题") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() })
        )

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            MusicSource.entries.filter { it != MusicSource.LOCAL }.forEach { src ->
                FilterChip(
                    selected = ui.source == src,
                    onClick = { vm.setSource(src) },
                    label = { Text(src.label) }
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.search() }) { Text("搜索") }
        }

        if (ui.source == MusicSource.BACKUP) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("平台", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                BackupMusicApiService.Platform.entries.forEach { p ->
                    FilterChip(
                        selected = ui.backupPlatform == p,
                        onClick = { vm.setBackupPlatform(p) },
                        label = { Text(p.label) }
                    )
                }
            }
            Text(
                "备用音源来自你提供的 QQ 插件 diang 协议：搜索返回列表，点击歌曲再取真实播放地址",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        if (ui.source == MusicSource.BILIBILI) {
            Text(
                "B 站音源已实现 WBI 签名 + dash 音频流 + 备用地址自动重试",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // 搜索历史：可点击直接搜，可单个删除或清空
        if (ui.searchHistory.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, null, Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(6.dp))
                Text("搜索历史", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = vm::clearHistory) { Text("清空") }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ui.searchHistory.forEach { h ->
                    InputChip(
                        selected = false,
                        onClick = { vm.useHistory(h) },
                        label = { Text(h) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close, "删除",
                                Modifier.size(16.dp).clickable { vm.removeHistory(h) },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.padding(0.dp)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Crossfade(
            targetState = ui.isLoading to ui.results.isEmpty(),
            animationSpec = tween(220),
            label = "搜索结果切换"
        ) { (loading, empty) ->
            when {
                loading -> Column(Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("正在搜索…", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    item { SectionTitle("搜索结果", if (empty) "0 首" else "${ui.results.size} 首") }
                    if (empty) {
                        item { EmptyHint("输入关键词开始搜索，或从上方历史记录里选一个") }
                    } else {
                        items(ui.results, key = { it.id }) { song ->
                            SongRow(
                                song, ui.favorites.contains(song.id),
                                onClick = { vm.play(song) },
                                onFavorite = { vm.toggleFavorite(song.id) },
                                modifier = Modifier.animateItemPlacement(tween(260))
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
