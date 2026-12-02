package com.novabeat.music.ui.screens

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.core.model.SearchTarget
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SampleBadge
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow
import com.novabeat.music.ui.theme.CardShape

@Composable
fun SearchScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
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
                value = vm.query,
                onValueChange = { vm.updateQuery(it) },
                placeholder = { Text("歌曲、艺人、专辑、歌单、播客、主播") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchTarget.entries.forEach { t ->
                    FilterChip(selected = vm.searchTarget == t, onClick = { vm.chooseSearchTarget(t) },
                        label = { Text(t.label) })
                }
            }
        }
        item { SectionHeader("搜索音源") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.novabeat.music.core.model.MusicSource.entries.forEach { s ->
                    FilterChip(selected = vm.selectedSource == s,
                        onClick = { vm.setSource(if (vm.selectedSource == s) null else s) },
                        label = { Text(s.label) })
                }
            }
        }
        if (vm.query.isBlank()) {
            item { SectionHeader("搜索历史", "清空") { vm.clearSearchHistory() } }
            if (vm.searchHistory.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "还没有搜索历史。") }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.searchHistory.take(6).forEach { word ->
                            Row(
                                Modifier.heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) }
                                    .padding(start = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(word, style = MaterialTheme.typography.labelLarge)
                                IconButton(onClick = { }) {
                                    Icon(Icons.Filled.Close, contentDescription = "历史记录 $word")
                                }
                            }
                        }
                    }
                }
            }
            item { SectionHeader("热门搜索") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    vm.hotSearches.forEach { word ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(word, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            SampleBadge()
                        }
                    }
                }
            }
        } else {
            item {
                TextButton(onClick = { vm.search() }) { Text("搜索「${vm.query}」") }
            }
            item { SectionHeader("实时建议") }
            item {
                Text("按回车或点上方按钮发起检索；结果来自所选音源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.loading) {
                item { InlineStatus(InlineMode.LOADING, "正在搜索音源…") }
            } else if (vm.searchResults.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "没有搜到内容，换个关键词或切换音源试试。") }
            } else {
                items(vm.searchResults, key = { it.id }) { t ->
                    TrackRow(t, { vm.playTrack(t, vm.searchResults) })
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
