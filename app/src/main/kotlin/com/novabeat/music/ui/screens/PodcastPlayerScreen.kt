package com.novabeat.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork

@Composable
fun PodcastPlayerScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val ep = vm.currentEpisode
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: ep?.durationMs ?: 0L
    val pos = pair.first.coerceAtLeast(0L)
    var preview by remember { mutableStateOf<Float?>(null) }
    var speedOpen by remember { mutableStateOf(false) }
    var sleepOpen by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.surface),
                start = Offset(0f, 0f), end = Offset(1200f, 1600f)
            )
        )
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    vm.savePodcastProgress(); onBack()
                }) { Icon(Icons.Filled.ExpandMore, contentDescription = "收起播客播放页") }
                Spacer(Modifier.weight(1f))
                Text("播客播放", style = MaterialTheme.typography.labelLargeEmphasized)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.toggleQueue() }) { Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列") }
            }
            Spacer(Modifier.height(16.dp))
            Artwork(ep?.coverUrl.orEmpty(), 220.dp, shape = RoundedCornerShape(28.dp))
            Spacer(Modifier.height(20.dp))
            Text(ep?.podcastTitle ?: "播客节目", style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary)
            Text(ep?.title ?: "还没有播放单集", style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(ep?.author?.ifBlank { "未知主播" } ?: "", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Slider(
                value = preview ?: pos.toFloat(),
                onValueChange = { preview = it },
                onValueChangeFinished = { preview?.let { vm.seekTo(it.toLong()) }; preview = null },
                valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(((preview ?: pos.toFloat()).toLong()).asClock(), style = MaterialTheme.typography.labelSmall)
                Text(duration.asClock(), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.skipBy(-15_000L) }) { Icon(Icons.Filled.FastRewind, contentDescription = "快退 15 秒") }
                Box(
                    Modifier.size(72.dp).clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(onClick = { vm.togglePlay() }) {
                        Icon(if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (vm.isPlaying) "暂停" else "播放",
                            tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                IconButton(onClick = { vm.skipBy(30_000L) }) { Icon(Icons.Filled.FastForward, contentDescription = "快进 30 秒") }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Filled.SkipNext, contentDescription = "下一集") }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Box {
                    IconButton(onClick = { speedOpen = true }) { Icon(Icons.Filled.Speed, contentDescription = "播放速度") }
                    DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { v ->
                            DropdownMenuItem(text = { Text("%.2f×".format(v)) },
                                onClick = { vm.changeSpeed(v); speedOpen = false })
                        }
                    }
                }
                Text("%.2f×".format(vm.speed), style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.CenterVertically))
                Box {
                    IconButton(onClick = { sleepOpen = true }) { Icon(Icons.Filled.Timer, contentDescription = "睡眠定时") }
                    DropdownMenu(expanded = sleepOpen, onDismissRequest = { sleepOpen = false }) {
                        listOf(0, 5, 15, 30, 45, 60).forEach { m ->
                            DropdownMenuItem(text = { Text(if (m == 0) "关闭" else "$m 分钟") },
                                onClick = { vm.setSleep(m); sleepOpen = false })
                        }
                    }
                }
                Text(if (vm.sleepMinutes > 0) "${vm.sleepMinutes} 分钟后停止" else "睡眠定时",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.CenterVertically))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                ep?.description?.ifBlank { "这一集没有提供文字简介。" } ?: "还没有播放单集",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text("点「下一集」或播放队列切换单集；退出时自动记录断点。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
