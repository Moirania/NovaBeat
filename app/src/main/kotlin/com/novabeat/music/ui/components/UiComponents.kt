package com.novabeat.music.ui.components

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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.MusicCategory
import com.novabeat.music.core.model.asClock
import com.novabeat.music.core.theme.CategoryTileShape
import com.novabeat.music.core.theme.CoverShape
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.data.model.Song
import com.novabeat.music.data.repository.MusicSource

fun sourceLabel(source: String): String = when (source) {
    "local" -> "本地"
    "netease" -> "网易云"
    "bilibili" -> "B站"
    "backup" -> "备用"
    else -> "音乐"
}

/** 网络封面 + 本地占位几何。无图时不显示伪造的专辑图。 */
@Composable
fun AlbumCover(
    coverUrl: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = CoverShape,
) {
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (coverUrl.isNotBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = "专辑封面",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = w * 0.42f,
                    center = Offset(w * 0.78f, w * 0.20f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.07f),
                    topLeft = Offset(-w * 0.18f, w * 0.64f),
                    size = Size(w * 0.96f, w * 0.5f),
                    cornerRadius = CornerRadius(w * 0.2f, w * 0.2f),
                )
            }
            Icon(
                Icons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(size * 0.38f)
                    .align(Alignment.Center),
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
fun CategoryTile(category: MusicCategory, onClick: () -> Unit) {
    Box(
        Modifier
            .height(112.dp)
            .fillMaxWidth()
            .clip(CategoryTileShape)
            .background(category.color)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            category.title,
            color = category.onColor,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(14.dp),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 18.dp, y = 18.dp)
                .rotate(18f)
                .size(62.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.12f)),
        )
    }
}

@Composable
fun SongRow(
    song: Song,
    onPlay: () -> Unit,
    onMore: () -> Unit,
    onFavorite: () -> Unit = {},
    favorite: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onPlay),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumCover(song.coverUrl, NovaBeatDimens.CoverSmall)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(song.artist.ifBlank { "未知艺人" })
                    append(" · ")
                    append(sourceLabel(song.source))
                    if (song.durationMs > 0) {
                        append(" · ")
                        append(song.durationMs.asClock())
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TouchIconButton(
            if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = if (favorite) "取消收藏 ${song.title}" else "收藏 ${song.title}",
            onClick = onFavorite,
            tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TouchIconButton(
            Icons.Filled.PlayArrow,
            contentDescription = "播放 ${song.title}",
            onClick = onPlay,
            tint = MaterialTheme.colorScheme.primary,
        )
        TouchIconButton(Icons.Filled.MoreVert, "更多操作", onMore)
    }
}

enum class InlineState { LOADING, EMPTY, ERROR }

@Composable
fun InlineStatus(
    state: InlineState,
    message: String,
    modifier: Modifier = Modifier,
    onAction: () -> Unit = {},
    actionLabel: String = "重试",
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            InlineState.LOADING -> CircularProgressIndicator(Modifier.size(28.dp))
            InlineState.EMPTY -> Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            InlineState.ERROR -> {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
        if (state == InlineState.LOADING) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
