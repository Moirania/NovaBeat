package com.novabeat.podcast.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.theme.CategoryRoles
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel
import com.novabeat.podcast.ui.components.CategoryTile
import com.novabeat.podcast.ui.components.InlineState
import com.novabeat.podcast.ui.components.InlineStatus
import com.novabeat.podcast.ui.components.PodcastCover
import com.novabeat.podcast.ui.components.SectionTitle
import com.novabeat.podcast.ui.components.TouchIconButton

@Composable
fun SearchScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    val results = if (vm.query.isBlank()) {
        SampleData.podcasts.take(3)
    } else {
        SampleData.podcasts.filter {
            it.title.contains(vm.query, ignoreCase = true) ||
                it.author.contains(vm.query, ignoreCase = true) ||
                it.category.contains(vm.query, ignoreCase = true)
        }
    }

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
                placeholder = { Text("节目、单集或主播") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.addHistory(vm.query) }),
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

        if (vm.query.isBlank()) {
            item { SectionTitle("浏览全部") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                    CategoryRoles.chunked(2).forEach { rowRoles ->
                        Row(horizontalArrangement = Arrangement.spacedBy(NovaBeatDimens.ItemGap)) {
                            rowRoles.forEach { role ->
                                Box(Modifier.weight(1f)) {
                                    CategoryTile(role) { vm.updateQuery(role.title) }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionTitle(if (vm.query.isBlank()) "热门播客" else "搜索结果")
        }

        if (results.isEmpty()) {
            item {
                InlineStatus(
                    state = InlineState.EMPTY,
                    message = "没有找到相关节目，换个关键词试试。",
                )
            }
        } else {
            items(results, key = { it.id }) { podcast ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PodcastCover(podcast.coverTint, NovaBeatDimens.CoverSmall)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(podcast.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(
                            podcast.author,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    TouchIconButton(
                        Icons.Filled.Add,
                        contentDescription = "订阅 ${podcast.title}",
                        onClick = { vm.toggleSubscribe(podcast.id) },
                        tint = MaterialTheme.colorScheme.onPrimary,
                        containerColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item { SectionTitle("搜索历史") }
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                vm.history.forEach { word ->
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
                            modifier = Modifier.padding(end = 2.dp),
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
}
