package com.novabeat.music.ui.compose.components

/*
 * 迷你播放器：M3 filled card 作为「当前播放」这一个有意义的内容单元，
 * 而不是把每个控件都套进胶囊。进度只订阅独立高频流。
 */
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.theme.AppShape
import com.novabeat.music.ui.compose.theme.Spacing
import androidx.compose.ui.unit.dp

@Composable
fun MiniPlayer(vm: MusicViewModel, ui: UiState, playback: PlaybackState) {
    val song = playback.currentSong ?: return
    val progressPair by vm.progress.collectAsState()
    val position = progressPair.first
    val duration = progressPair.second
    // 圆环在 64dp 的迷你条里语义不清，退化为线性滑块
    val style = if (ui.progressStyle == ProgressStyle.RING) ProgressStyle.LINEAR else ui.progressStyle

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.page, vertical = Spacing.s)
            .height(72.dp),
        shape = AppShape.mini,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column {
            MusicProgressBar(
                positionMs = position,
                durationMs = duration,
                isPlaying = playback.isPlaying,
                style = style,
                animation = ui.progressAnimation,
                onSeek = vm::seek,
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(onClickLabel = "展开正在播放") { vm.setShowPlayer(true) }
                    .padding(horizontal = Spacing.m),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = coverModel(song.coverUrl),
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(AppShape.coverSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                    placeholder = painterResource(R.drawable.ic_music_note),
                    error = painterResource(R.drawable.ic_music_note),
                    fallback = painterResource(R.drawable.ic_music_note)
                )
                Column(
                    Modifier.weight(1f).padding(horizontal = Spacing.s)
                ) {
                    Text(song.title, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(Spacing.touch), contentAlignment = Alignment.Center) {
                    IconButton(onClick = vm::toggle) {
                        Icon(
                            if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (playback.isPlaying) "暂停" else "播放"
                        )
                    }
                }
                Box(Modifier.size(Spacing.touch), contentAlignment = Alignment.Center) {
                    IconButton(onClick = vm::next) {
                        Icon(Icons.Filled.SkipNext, contentDescription = "下一首")
                    }
                }
            }
        }
    }
}
