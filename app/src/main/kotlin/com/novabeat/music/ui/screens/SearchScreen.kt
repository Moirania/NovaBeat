package com.novabeat.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.SearchTarget
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow

@Composable
fun SearchScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val chipTone = if (widthDp < 360) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
                Text("搜索", style = MaterialTheme.typography.headlineSmallEmphasized)
            }
        }
        item {
            TextField(
                value = vm.query, onValueChange = { vm.updateQuery(it) },
                placeholder = { Text("歌曲、艺人、专辑、歌单、播客、主播", maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true, shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchTarget.entries.toList(), key = { it.name }) { t ->
                    FilterChip(selected = vm.searchTarget == t, onClick = { vm.chooseSearchTarget(t) },
                        label = { Text(t.label, style = chipTone, maxLines = 1) })
                }
            }
        }
        item { SectionHeader("搜索音源") }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MusicSource.entries.toList(), key = { it.name }) { s ->
                    FilterChip(selected = vm.selectedSource == s,
                        onClick = { vm.setSource(if (vm.selectedSource == s) null else s) },
                        label = { Text(s.label, style = chipTone, maxLines = 1) })
                }
            }
        }
        if (vm.query.isBlank()) {
            item { SectionHeader("搜索历史", "清空") { vm.clearSearchHistory() } }
            if (vm.searchHistory.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "还没有搜索历史。") }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(vm.searchHistory.take(8), key = { it }) { word ->
                            Row(
                                Modifier.heightIn(min = 40.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) }
                                    .padding(start = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(word, style = chipTone, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(112.dp))
                                IconButton(onClick = { vm.removeSearch(word) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "删除搜索记录 $word")
                                }
                            }
                        }
                    }
                }
            }
            item { SectionHeader("试试这样搜") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    vm.hotSearches.forEach { word ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(word, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.Search, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            // 只保留一个搜索输入框；输入时显示历史记录，可点可单条删除。
            item { SectionHeader("搜索历史", "清空") { vm.clearSearchHistory() } }
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .clickable(role = Role.Button) { vm.search() },
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("搜索「${vm.query}」", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1,
                        modifier = Modifier.weight(1f))
                }
            }
            if (vm.searchHistory.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "还没有搜索历史，检索一次后会记在这里。") }
            } else {
                items(vm.searchHistory.take(6), key = { "hist_$it" }) { word ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(word, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.removeSearch(word) }) {
                            Icon(Icons.Filled.Close, contentDescription = "删除搜索记录 $word")
                        }
                    }
                }
            }
            if (vm.resolving) {
                item { InlineStatus(InlineMode.LOADING, "正在解析播放链接…") }
            }
            item { SectionHeader("检索结果") }
            item {
                Text("按回车或点上方按钮发起检索；结果来自所选音源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.searching) {
                item { InlineStatus(InlineMode.LOADING, "正在检索音源…") }
            } else if (vm.searchResults.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "没有搜到内容，换个关键词或切换音源试试。") }
            } else {
                items(vm.searchResults, key = { it.id }) { t ->
                    TrackRow(t, { vm.playTrack(t, vm.searchResults) }, trailing = {
                        IconButton(onClick = { vm.downloadTrack(t) }) {
                            Icon(Icons.Filled.Download, contentDescription = "下载 ${t.title}")
                        }
                    })
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
