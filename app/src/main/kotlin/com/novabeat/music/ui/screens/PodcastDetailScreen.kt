package com.novabeat.music.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.LibraryTab
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.InlineMode
import com.novabeat.music.ui.components.InlineStatus
import com.novabeat.music.ui.components.SectionHeader

@Composable
fun PodcastDetailScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val p = vm.detailPodcast ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = "返回") }
                Text("节目详情", style = MaterialTheme.typography.titleLarge)
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Artwork(p.coverUrl, 180.dp, shape = RoundedCornerShape(32.dp))
                Spacer(Modifier.height(16.dp))
                Text(p.title, style = MaterialTheme.typography.headlineMediumEmphasized, maxLines = 2)
                Text(p.author, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.category.isNotBlank()) Text(p.category, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.toggleSubscribe(p) }, modifier = Modifier.weight(1f)) {
                    Text(if (vm.subscriptions.any { it.id == p.id }) "已订阅" else "订阅节目", maxLines = 1)
                }
                Button(onClick = {
                    vm.chooseLibraryTab(LibraryTab.DOWNLOADS); vm.closeDetail()
                    vm.select(Destination.LIBRARY)
                }) { Text("下载管理", maxLines = 1) }
            }
        }
        if (p.description.isNotBlank()) {
            item { Text(p.description, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item { SectionHeader("单集列表", "刷新") { vm.loadEpisodes(p) } }
        if (vm.loading) {
            item { InlineStatus(InlineMode.LOADING, "正在读取订阅源…") }
        } else if (vm.episodes.isEmpty()) {
            item { InlineStatus(InlineMode.EMPTY, "没有读到带音频的单集。点「刷新」重试，或检查订阅源是否有效。") }
        } else {
            items(vm.episodes, key = { it.id }) { e ->
                Row(Modifier.fillMaxWidth().heightIn(min = 76.dp)
                    .clickable(role = Role.Button) { vm.playEpisode(e, vm.episodes) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Artwork(e.coverUrl, 56.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                        Text(e.published, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        if (e.progressMs > 0) Text("已听到 ${e.progressMs.asClock()}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { vm.downloadEpisode(e) }) {
                        Icon(Icons.Filled.Download, contentDescription = "下载 ${e.title}")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}
