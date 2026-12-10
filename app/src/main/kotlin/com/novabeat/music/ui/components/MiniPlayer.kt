package com.novabeat.music.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.Episode
import com.novabeat.music.core.model.Track
import com.novabeat.music.ui.theme.CardShape
import com.novabeat.music.ui.theme.motionSpatial
import kotlinx.coroutines.flow.StateFlow

/** 全局迷你播放器：进度条与胶囊共用同一个圆角裁剪，不再出现方角进度条戳出圆角。 */
@Composable
fun MiniPlayer(
    track: Track?,
    episode: Episode?,
    playing: Boolean,
    progress: StateFlow<Pair<Long, Long>>,
    onExpand: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    val title = track?.title ?: episode?.title ?: return
    val subtitle = track?.artist ?: episode?.podcastTitle.orEmpty()
    val cover = track?.coverUrl ?: episode?.coverUrl.orEmpty()
    val pair by progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: 1L
    val fraction = (pair.first.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(role = Role.Button, onClick = onExpand),
    ) {
        Column {
            // 轨道与进度都用胶囊圆角，且被外层 CardShape 统一裁剪，左右端点与胶囊边缘严格对齐。
            Box(
                Modifier.fillMaxWidth().height(3.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.12f)),
            ) {
                Box(
                    Modifier.fillMaxWidth(fraction).height(3.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(cover, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(
                        subtitle.ifBlank { "正在播放" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
                val iconScale by animateFloatAsState(
                    targetValue = if (playing) 1f else 0.92f,
                    animationSpec = motionSpatial<Float>(), label = "miniPlayIconScale",
                )
                IconButton(onClick = onToggle) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale; scaleY = iconScale
                        })
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "下一首")
                }
            }
        }
    }
}
