package com.novabeat.podcast.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.Episode
import com.novabeat.podcast.core.model.Podcast
import com.novabeat.podcast.core.theme.MiniPlayerShape
import com.novabeat.podcast.core.theme.NovaBeatDimens

@Composable
fun MiniPlayerBar(
    episode: Episode,
    podcast: Podcast,
    isPlaying: Boolean,
    fraction: Float,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onRewind15: () -> Unit,
) {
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
            PodcastCover(podcast.coverTint, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    podcast.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TouchIconButton(
                Icons.Filled.FastRewind,
                contentDescription = "跳回 15 秒",
                onClick = onRewind15,
            )
            TouchIconButton(
                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                onClick = onTogglePlay,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
