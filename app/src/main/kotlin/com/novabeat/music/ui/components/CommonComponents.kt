package com.novabeat.music.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.Track
import com.novabeat.music.core.model.asClock
import com.novabeat.music.ui.theme.CardShape
import com.novabeat.music.ui.theme.HeroShape
import kotlin.math.sin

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
                listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer),
                start = Offset(0f, 0f), end = Offset(size.value * 4f, size.value * 4f),
            )
        )
    ) {
        if (url.isNotBlank()) {
            AsyncImage(model = url, contentDescription = "封面", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize())
        } else {
            Icon(icon, contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                modifier = Modifier.size(size * 0.38f).align(Alignment.Center))
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineSmallEmphasized,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(8.dp))
        if (action != null) {
            Text(action, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, maxLines = 1,
                modifier = Modifier.clickable(role = Role.Button, onClick = onAction).padding(8.dp))
        }
    }
}

@Composable
fun ExpressiveHero(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(168.dp).clip(HeroShape)
            .background(Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.size(180.dp).align(Alignment.BottomEnd).clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)))
        Column(Modifier.align(Alignment.BottomStart).padding(22.dp)) {
            Text(subtitle, style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f), maxLines = 1)
            Text(title, style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onPrimary, maxLines = 2)
        }
    }
}

@Composable
fun TrackRow(track: Track, onClick: () -> Unit, modifier: Modifier = Modifier,
             trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().heightIn(min = 72.dp)
        .clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Artwork(track.coverUrl, 56.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text(buildString {
                append(track.artist.ifBlank { "未知艺人" }); append(" · "); append(track.source.label)
                if (track.durationMs > 0) { append(" · "); append(track.durationMs.asClock()) }
            }, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        trailing()
    }
}

enum class InlineMode { LOADING, EMPTY, ERROR }

/**
 * 加载指示：形状在 10dp 与 30dp 圆角间 morph，同时整体匀速旋转，
 * 内部三条音波按相位起伏。系统开启「移除动画」时退化为静态，
 * 满足 M3E 减弱动效的发布条件，不再是静止的多边形。
 */
@Composable
private fun AnimatedLoadingGlyph() {
    val context = LocalContext.current
    val reduced = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val infinite = rememberInfiniteTransition(label = "loading")
    val rotation by infinite.animateFloat(0f, 360f,
        infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "rotation")
    val phase by infinite.animateFloat(0f, 1f,
        infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "phase")
    val radius = (10f + 20f * (if (reduced) 0.5f else phase)).dp

    Box(
        Modifier.size(54.dp)
            .graphicsLayer { rotationZ = if (reduced) 0f else rotation }
            .clip(RoundedCornerShape(radius))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val f = if (reduced) 0.5f else (0.5f + 0.5f * sin((phase * Math.PI * 2 + i * 1.6f)).toFloat())
                Box(Modifier.size(5.dp, (9f + 18f * f).dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
fun InlineStatus(mode: InlineMode, message: String, actionLabel: String? = null,
                 onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (mode == InlineMode.LOADING) AnimatedLoadingGlyph()
        Text(message, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mode == InlineMode.ERROR && actionLabel != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QuickActionGroup(labels: List<String>, onSelect: (Int) -> Unit) {
    ButtonGroup(overflowIndicator = { state -> ButtonGroupDefaults.OverflowIndicator(state) }) {
        labels.forEachIndexed { index, label ->
            clickableItem(onClick = { onSelect(index) }, label = label,
                icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) })
        }
    }
}

@Composable
fun morphPlayShape(playing: Boolean): Shape {
    val radius by animateDpAsState(
        targetValue = if (playing) 28.dp else 40.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>(),
        label = "playShapeMorph",
    )
    return RoundedCornerShape(radius)
}
