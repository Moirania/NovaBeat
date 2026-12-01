package com.novabeat.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.theme.MiniPlayerShape
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.data.model.Song

@Composable
fun MiniPlayerBar(
    song: Song,
    isPlaying: Boolean,
    progress: kotlinx.coroutines.flow.StateFlow<Pair<Long, Long>>,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val pair by progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: song.durationMs
    val fraction = if (duration > 0) pair.first.toFloat() / duration.toFloat() else 0f

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, MiniPlayerShape)
            .clickable(role = Role.Button, onClick = onExpand),
    ) {
        ThinProgressLine(fraction)
        Row(
            Modifier
                .fillMaxWidth()
                .height(NovaBeatDimens.MiniPlayerHeight)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumCover(song.coverUrl, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist.ifBlank { sourceLabel(song.source) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TouchIconButton(
                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                onClick = onTogglePlay,
                tint = MaterialTheme.colorScheme.primary,
            )
            TouchIconButton(
                Icons.Filled.SkipNext,
                contentDescription = "下一首",
                onClick = onNext,
            )
        }
    }
}
