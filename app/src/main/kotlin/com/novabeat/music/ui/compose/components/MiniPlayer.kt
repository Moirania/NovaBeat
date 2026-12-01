package com.novabeat.music.ui.compose.components

/*
 * 布局结构取自 NeriPlayer 的 NeriMiniPlayer（GPL-3.0）：
 * https://github.com/cwuom/NeriPlayer
 * 浮动卡片 64dp、封面 40dp、内容间距 12dp、控制按钮 48dp、顶部圆角 20dp。
 */
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.theme.NeriDesign
import com.novabeat.music.ui.compose.theme.NeriMiniPlayerDefaults

@Composable
fun MiniPlayer(vm: MusicViewModel, ui: UiState, playback: PlaybackState) {
    val song = playback.currentSong ?: return
    // 圆环在迷你条里过高，退化成流光渐变（NovaBeat 原有预设能力保留）
    val miniStyle = if (ui.progressStyle == ProgressStyle.RING) ProgressStyle.GRADIENT
    else ui.progressStyle

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 6.dp)
            .height(NeriMiniPlayerDefaults.Height)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column {
            MusicProgressBar(
                positionMs = playback.currentPositionMs,
                durationMs = playback.durationMs,
                isPlaying = playback.isPlaying,
                style = miniStyle,
                animation = ui.progressAnimation,
                onSeek = vm::seek,
                compact = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.setShowPlayer(true) }
                    .padding(
                        horizontal = NeriMiniPlayerDefaults.ContentHorizontalPadding,
                        vertical = NeriMiniPlayerDefaults.ContentVerticalPadding
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NeriMiniPlayerDefaults.ContentSpacing)
            ) {
                AsyncImage(
                    model = coverModel(song.coverUrl),
                    contentDescription = null,
                    modifier = Modifier
                        .size(NeriMiniPlayerDefaults.CoverSize)
                        .clip(NeriDesign.tokens.coverSmallShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                    placeholder = painterResource(R.drawable.ic_music_note),
                    error = painterResource(R.drawable.ic_music_note),
                    fallback = painterResource(R.drawable.ic_music_note)
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = vm::toggle,
                        modifier = Modifier.size(NeriMiniPlayerDefaults.ControlButtonSize)
                    ) {
                        Icon(
                            if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playback.isPlaying) "暂停" else "播放",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = vm::next,
                        modifier = Modifier.size(NeriMiniPlayerDefaults.ControlButtonSize)
                    ) {
                        Icon(
                            Icons.Default.SkipNext, "下一首",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
