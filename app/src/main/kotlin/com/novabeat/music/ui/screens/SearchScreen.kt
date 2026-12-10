package com.novabeat.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.novabeat.music.ui.components.CookieLoadingGlyph
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader
import com.novabeat.music.ui.components.TrackRow
import com.novabeat.music.ui.components.WrapRow

/** 历史 chip：宽度跟着文字走，超长词用省略号，放不下自动折到下一行。 */
@Composable
private fun HistoryChip(word: String, compact: Boolean, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.heightIn(min = 40.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            word,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 190.dp),
        )
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "删除搜索记录 $word",
                modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * 筛选组容器：M3E 的 container grouping。成对语义角色，外层 20dp 圆角、
 * 内层 12dp padding（inner = outer − padding 的形状层级）；具体 dp 为设计决策，非 M3 规范值。
 * 组内用 WrapRow 自动折行，保证窄屏下「YT Music」这类长标签完整可见，不再被横向裁切。
 */
@Composable
private fun FilterGroup(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
fun SearchScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val widthDp = LocalConfiguration.current.screenWidthDp
    val chipTone = if (widthDp < 360) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        // 16dp 内容边距 + 12dp 组间距：列表保持冷静，表达只留给首屏与播放页。
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                }
                Spacer(Modifier.width(8.dp))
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
            FilterGroup {
                Text("搜索类型", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                WrapRow(horizontalGap = 8.dp, verticalGap = 8.dp) {
                    SearchTarget.entries.forEach { t ->
                        FilterChip(selected = vm.searchTarget == t, onClick = { vm.chooseSearchTarget(t) },
                            label = { Text(t.label, style = chipTone, maxLines = 1) },
                            leadingIcon = {
                                if (vm.searchTarget == t) Icon(Icons.Filled.Check,
                                    contentDescription = "已选中", modifier = Modifier.size(16.dp))
                            })
                    }
                }
            }
        }
        item {
            FilterGroup {
                Text("搜索音源", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                WrapRow(horizontalGap = 8.dp, verticalGap = 8.dp) {
                    MusicSource.entries.forEach { s ->
                        FilterChip(selected = vm.selectedSource == s,
                            onClick = { vm.setSource(if (vm.selectedSource == s) null else s) },
                            label = { Text(s.label, style = chipTone, maxLines = 1) },
                            leadingIcon = {
                                if (vm.selectedSource == s) Icon(Icons.Filled.Check,
                                    contentDescription = "已选中", modifier = Modifier.size(16.dp))
                            })
                    }
                }
            }
        }

        // 单一历史区：空闲时是 chip，输入时一样是 chip，不再出现两套样式。
        item { SectionHeader("搜索历史", "清空") { vm.clearSearchHistory() } }
        if (vm.searchHistory.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "还没有搜索历史，检索一次后会记在这里。") }
        } else {
            item {
                WrapRow(horizontalGap = 8.dp, verticalGap = 8.dp) {
                    vm.searchHistory.take(10).forEach { word ->
                        HistoryChip(word, widthDp < 360,
                            onClick = { vm.updateQuery(word); vm.search(word) },
                            onRemove = { vm.removeSearch(word) })
                    }
                }
            }
        }

        if (vm.query.isBlank()) {
            item { SectionHeader("试试这样搜") }
            item {
                // M3E list item 语义：48dp 最小触控区、成对语义色、冷静无装饰。
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    vm.hotSearches.forEach { word ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { vm.updateQuery(word); vm.search(word) }
                            .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(word, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.Search, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { vm.search() }
                    .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("搜索「${vm.query}」", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            item { SectionHeader("检索结果") }
            item {
                Text("按回车或点上方按钮发起检索；结果来自所选音源。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.searching) {
                // 检索中的饼干型形变指示，不再用静态音波柱。
                item {
                    Row(Modifier.fillMaxWidth().heightIn(min = 96.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically) {
                        CookieLoadingGlyph(48.dp)
                        Spacer(Modifier.width(14.dp))
                        Text("正在检索音源…", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (vm.searchResults.isEmpty()) {
                item { InlineStatus(InlineMode.EMPTY, "没有搜到内容，换个关键词或切换音源试试。") }
            } else {
                // 每一行都从「未展开」状态开始，错相做容器形变：缩放 + 上滑 + 淡入，
                // 视觉上像从搜索框剥出一块块饼干，而不是整页静态音波柱。
                itemsIndexed(vm.searchResults.take(vm.searchVisibleCount),
                    key = { _, t -> "r_${vm.query}_${t.id}" }) { index, t ->
                    val reveal = remember(t.id, vm.query) {
                        MutableTransitionState(false).apply { targetState = true }
                    }
                    AnimatedVisibility(
                        visibleState = reveal,
                        enter = scaleIn(initialScale = 0.94f, animationSpec = tween(260)) +
                            slideInVertically(tween(260)) { it / 4 } +
                            fadeIn(tween(220, delayMillis = (index % 6) * 35)),
                        exit = fadeOut(),
                    ) {
                        TrackRow(t, { vm.playTrack(t, vm.searchResults) }, trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (vm.resolvingId == t.id) {
                                    CookieLoadingGlyph(28.dp)
                                    Spacer(Modifier.width(6.dp))
                                }
                                IconButton(onClick = { vm.shareTrack(t) }) {
                                    Icon(Icons.Filled.Share, contentDescription = "分享 ${t.title}")
                                }
                                IconButton(onClick = { vm.downloadTrack(t) }) {
                                    Icon(Icons.Filled.Download, contentDescription = "下载 ${t.title}")
                                }
                            }
                        })
                    }
                }
            }
            if (vm.searchResults.size > vm.searchVisibleCount) {
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center) {
                        Button(onClick = { vm.loadMoreSearch() }) {
                            Text("加载更多（还有 ${vm.searchResults.size - vm.searchVisibleCount} 首）", maxLines = 1)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
