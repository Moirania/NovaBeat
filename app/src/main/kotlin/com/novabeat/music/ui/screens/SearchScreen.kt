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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
fun SearchScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = NovaBeatDimens.PagePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("搜索", style = MaterialTheme.typography.headlineLarge)
        }

        item {
            TextField(
                value = vm.query,
                onValueChange = { vm.updateQuery(it) },
                placeholder = { Text("歌名、艺人或关键词") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.inverseSurface,
                    focusedTextColor = MaterialTheme.colorScheme.inverseOnSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.inverseOnSurface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaBeatFilterChip("全部", vm.selectedSource == null) { vm.updateSelectedSource(null) }
                MusicSource.entries.filter { it != MusicSource.LOCAL }.forEach { source ->
                    NovaBeatFilterChip(source.short, vm.selectedSource == source) {
                        vm.updateSelectedSource(source)
                    }
                }
            }
        }

        if (vm.query.isBlank()) {
            item { SectionTitle("浏览全部") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                    vm.categories.chunked(2).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                            rowItems.forEach { category ->
                                Box(Modifier.weight(1f)) {
                                    CategoryTile(category) {
                                        vm.updateQuery(category.query)
                                        vm.search(category.query)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (vm.history.isNotEmpty()) {
            item {
                SectionTitle("搜索历史", trailing = {
                    TextButton(onClick = { vm.clearHistory() }) { Text("清空") }
                })
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.history.take(6).forEach { word ->
                        Row(
                            Modifier
                                .heightIn(min = 40.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(20.dp),
                                )
                                .padding(start = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                word,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .padding(end = 2.dp)
                                    .weight(1f, fill = false),
                            )
                            TouchIconButton(
                                Icons.Filled.Close,
                                contentDescription = "删除搜索历史 $word",
                                onClick = { vm.removeHistory(word) },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionTitle(if (vm.query.isBlank()) "开始搜索" else "搜索结果")
        }

        if (vm.isLoading) {
            item { InlineStatus(state = InlineState.LOADING, message = "正在搜索四个音源…") }
        } else if (vm.songs.isEmpty()) {
            item {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = if (vm.query.isBlank()) {
                        "输入歌名、艺人，或点上方分类开始。结果来自网易云、哔哩哔哩与备用音源。"
                    } else {
                        "没有搜到相关歌曲，换个关键词或切换上方音源试试。"
                    },
                )
            }
        } else {
            items(vm.songs, key = { it.id }) { song ->
                SongRow(
                    song = song,
                    onPlay = { vm.play(song, vm.songs) },
                    onMore = { vm.showInfo("已加入播放队列") },
                    onFavorite = { vm.toggleFavorite(song.id) },
                    favorite = song.id in vm.favoriteIds,
                )
            }
        }

        item { Spacer(Modifier.size(NovaBeatDimens.MiniPlayerHeight)) }
    }
}
