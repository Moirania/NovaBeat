package com.novabeat.music.ui.compose.screens

/*
 * 搜索页：筛选（音源）用 FilterChip，历史建议用 SuggestionChip，
 * 搜索输入用 OutlinedTextField + 明确的搜索动作。三者语义互不混用。
 */
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.data.repository.MusicSource
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.SectionHeader
import com.novabeat.music.ui.compose.components.SongListRow
import com.novabeat.music.ui.compose.components.StateBlock
import com.novabeat.music.ui.compose.theme.Spacing
import androidx.compose.ui.unit.dp

@Composable
fun SearchScreen(vm: MusicViewModel, ui: UiState) {
    val downloads by vm.downloads.collectAsState()
    val progressMap by vm.downloadProgress.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Spacing.l)) {
        item {
            Column(Modifier.padding(horizontal = Spacing.page, vertical = Spacing.m)) {
                OutlinedTextField(
                    value = ui.query,
                    onValueChange = vm::setQuery,
                    label = { Text("歌名或歌手") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.search() })
                )
                Spacer(Modifier.height(Spacing.s))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("音源", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Button(onClick = vm::search) { Text("搜索") }
                }
                Spacer(Modifier.height(Spacing.s))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    items(MusicSource.entries.filter { it != MusicSource.LOCAL }) { src ->
                        FilterChip(
                            selected = ui.source == src,
                            onClick = { vm.setSource(src) },
                            label = { Text(src.label) }
                        )
                    }
                }
                if (ui.source == MusicSource.BACKUP) {
                    Spacer(Modifier.height(Spacing.s))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        items(BackupMusicApiService.Platform.entries.toList()) { p ->
                            FilterChip(
                                selected = ui.backupPlatform == p,
                                onClick = { vm.setBackupPlatform(p) },
                                label = { Text(p.label) }
                            )
                        }
                    }
                }
                if (ui.source == MusicSource.BILIBILI) {
                    Spacer(Modifier.height(Spacing.s))
                    Text("B 站音源需在「我的」里填写 Cookie 才能播放较高码率音频",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (ui.searchHistory.isNotEmpty()) {
            item {
                SectionHeader("搜索历史", actionLabel = "清空", onAction = vm::clearHistory)
            }
            item {
                LazyRow(
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.page),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(ui.searchHistory) { h ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SuggestionChip(
                                onClick = { vm.useHistory(h) },
                                label = { Text(h, maxLines = 1) }
                            )
                            IconButton(onClick = { vm.removeHistory(h) },
                                modifier = Modifier.size(Spacing.touch)) {
                                Icon(Icons.Filled.Close, contentDescription = "删除「$h」",
                                    modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader("搜索结果", trailing = "${ui.results.size} 首") }

        when {
            ui.isLoading -> item { StateBlock(title = "正在搜索", busy = true) }
            ui.results.isEmpty() -> item {
                StateBlock(
                    title = if (ui.query.isBlank()) "输入关键词开始搜索" else "没有找到结果",
                    message = if (ui.query.isBlank()) "也可以从首页的推荐歌单开始"
                    else "换个关键词，或切换到其他音源试试",
                    actionLabel = "切换音源",
                    onAction = {
                        vm.setSource(
                            when (ui.source) {
                                MusicSource.NETEASE -> MusicSource.BILIBILI
                                MusicSource.BILIBILI -> MusicSource.BACKUP
                                else -> MusicSource.NETEASE
                            }
                        )
                    }
                )
            }
            else -> items(ui.results, key = { it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }
    }
}
