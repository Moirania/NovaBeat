package com.novabeat.music.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.Track
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.theme.CardShape
import com.novabeat.music.ui.theme.HeroShape

/** 封面：真实 URL 走 Coil，缺失时用语义色几何占位，不伪造专辑图。 */
@Composable
fun Artwork(
    url: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    icon: ImageVector = Icons.Filled.MusicNote,
) {
    Box(
        modifier.size(size).clip(shape).background(
            Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.tertiaryContainer,
                ),
                start = Offset(0f, 0f), end = Offset(size.value * 4f, size.value * 4f),
            )
        )
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = "封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                modifier = Modifier.size(size * 0.38f).align(Alignment.Center),
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
        Spacer(Modifier.weight(1f))
        if (action != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAction).padding(8.dp),
            )
        }
    }
}

/** 表达性容器：32dp 大圆角、柔和渐变、单一强调信息，不逐行套卡片。 */
@Composable
fun ExpressiveHero(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(HeroShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.tertiary,
                    )
                )
            )
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier.size(180.dp).align(Alignment.BottomEnd)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f))
        )
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
            )
            Text(
                title,
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 2,
            )
        }
    }
}

@Composable
fun SampleBadge() {
    Text(
        "示例",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track.coverUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (track.sample) { Spacer(Modifier.width(6.dp)); SampleBadge() }
            }
            Text(
                buildString {
                    append(track.artist.ifBlank { "未知艺人" })
                    append(" · ")
                    append(track.source.label)
                    if (track.durationMs > 0) { append(" · "); append(track.durationMs.asClock()) }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        trailing()
    }
}

enum class InlineMode { LOADING, EMPTY, ERROR }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InlineStatus(mode: InlineMode, message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (mode == InlineMode.LOADING) {
            androidx.compose.material3.LoadingIndicator(progress = { 0.35f })
        }
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (mode == InlineMode.ERROR && actionLabel != null) {
            androidx.compose.material3.Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** M3E ButtonGroup：多个同组动作，放不下时自动进溢出菜单。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickActionGroup(labels: List<String>, onSelect: (Int) -> Unit) {
    ButtonGroup(
        overflowIndicator = { state -> ButtonGroupDefaults.OverflowIndicator(state) },
    ) {
        labels.forEachIndexed { index, label ->
            clickableItem(
                onClick = { onSelect(index) },
                label = label,
                icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
            )
        }
    }
}

/** 播放键形状 morph：播放时收成胶囊，暂停时回到圆形，走 MotionScheme 空间弹簧。 */
@Composable
fun morphPlayShape(playing: Boolean): Shape {
    val radius by animateDpAsState(
        targetValue = if (playing) 28.dp else 40.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>(),
        label = "playShapeMorph",
    )
    return RoundedCornerShape(radius)
}
