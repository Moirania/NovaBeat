package com.novabeat.podcast.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.Episode
import com.novabeat.podcast.core.model.Podcast
import com.novabeat.podcast.core.model.asClock
import com.novabeat.podcast.core.theme.CategoryRole
import com.novabeat.podcast.core.theme.CategoryTileShape
import com.novabeat.podcast.core.theme.CoverShape
import com.novabeat.podcast.core.theme.GridCardShape
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.core.theme.NovaBeatMotion

/** 抽象几何封面：第一阶段不加载网络图片，避免图片解码干扰流畅度验证。 */
@Composable
fun PodcastCover(
    tint: Long,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CoverShape,
) {
    val base = Color(tint)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(base),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.toPx()
            drawCircle(
                color = Color.White.copy(alpha = 0.13f),
                radius = w * 0.44f,
                center = Offset(w * 0.80f, w * 0.16f),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.09f),
                topLeft = Offset(-w * 0.20f, w * 0.62f),
                size = Size(w * 0.98f, w * 0.52f),
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.12f),
                radius = w * 0.23f,
                center = Offset(w * 0.20f, w * 0.32f),
            )
        }
    }
}

@Composable
fun SectionTitle(
    text: String,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium)
        trailing()
    }
}

@Composable
fun NovaBeatFilterChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, style = MaterialTheme.typography.labelLarge) },
        shape = CircleShape,
        modifier = modifier.heightIn(min = NovaBeatDimens.TouchTarget),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = Color.Transparent,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}

@Composable
fun TouchIconButton(
    imageVector: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = Color.Transparent,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(NovaBeatDimens.TouchTarget),
    ) {
        Box(
            Modifier
                .size(NovaBeatDimens.TouchTarget)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** 细进度线：自绘，避免依赖进度组件的版本差异。 */
@Composable
fun ThinProgressLine(fraction: Float, modifier: Modifier = Modifier) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxWidth(clamped)
                .height(2.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun UnplayedDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .semantics { contentDescription = "未播放" },
    )
}

@Composable
fun CategoryTile(role: CategoryRole, onClick: () -> Unit) {
    Box(
        Modifier
            .height(112.dp)
            .fillMaxWidth()
            .clip(CategoryTileShape)
            .background(role.color)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            role.title,
            color = role.onColor,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(14.dp),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 18.dp, y = 18.dp)
                .rotate(18f),
        ) {
            PodcastCover(role.tint, 62.dp)
        }
    }
}

@Composable
fun PodcastGridCard(podcast: Podcast, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(GridCardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PodcastCover(podcast.coverTint, 56.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                podcast.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                podcast.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EpisodeRow(
    episode: Episode,
    podcast: Podcast,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onMore: () -> Unit = {},
    showProgress: Boolean = false,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PodcastCover(podcast.coverTint, NovaBeatDimens.CoverSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${episode.publishDate} · ${episode.durationMs.asClock()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!episode.played) UnplayedDot(Modifier.padding(top = 4.dp))
            }
            TouchIconButton(
                Icons.Filled.PlayArrow,
                contentDescription = "播放 ${episode.title}",
                onClick = onPlay,
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                tint = MaterialTheme.colorScheme.primary,
            )
            TouchIconButton(
                if (episode.downloaded) Icons.Filled.DownloadDone else Icons.Filled.Download,
                contentDescription = "下载 ${episode.title}",
                onClick = onDownload,
            )
            TouchIconButton(Icons.Filled.MoreVert, "更多操作", onMore)
        }
        if (showProgress && episode.positionMs > 0) {
            ThinProgressLine(
                episode.positionMs.toFloat() / episode.durationMs.toFloat(),
                Modifier.padding(start = 68.dp, top = 2.dp),
            )
        }
    }
}

@Composable
fun SubscribeButton(subscribed: Boolean, onClick: () -> Unit) {
    val corner by animateDpAsState(
        targetValue = if (subscribed) 12.dp else 24.dp,
        animationSpec = tween(NovaBeatMotion.Medium, easing = NovaBeatMotion.EmphasizedDecelerate),
        label = "subscribeShape",
    )
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (subscribed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
            contentColor = if (subscribed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
        ),
        modifier = Modifier.heightIn(min = NovaBeatDimens.TouchTarget),
    ) {
        Icon(
            if (subscribed) Icons.Filled.Check else Icons.Filled.PlayArrow,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(if (subscribed) "已订阅" else "订阅")
    }
}

enum class InlineState { LOADING, EMPTY, ERROR }

@Composable
fun InlineStatus(
    state: InlineState,
    message: String,
    onAction: () -> Unit = {},
    actionLabel: String = "重试",
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            InlineState.LOADING -> CircularProgressIndicator(Modifier.size(28.dp))
            InlineState.EMPTY -> Text(message, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            InlineState.ERROR -> {
                Text(message, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
        if (state == InlineState.LOADING) {
            Text(message, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
