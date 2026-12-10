package com.novabeat.music.ui.components

import coil.request.ImageRequest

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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.layout.Layout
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
import com.novabeat.music.ui.theme.LocalMotionLevel
import com.novabeat.music.ui.theme.MotionLevel
import com.novabeat.music.ui.theme.motionSpatial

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
fun ExpressiveHero(title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                   coverUrl: String = "") {
    Box(
        modifier.fillMaxWidth().height(168.dp).clip(HeroShape)
            .background(Brush.linearGradient(listOf(
                MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        // 继续聆听卡片：有封面就显示真实封面，没有才退回纯装饰圆，不虚构图案。
        if (coverUrl.isNotBlank()) {
            Box(Modifier.size(160.dp).align(Alignment.CenterEnd).padding(end = 12.dp)
                .clip(RoundedCornerShape(18.dp))) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(coverUrl)
                        .crossfade(true).build(),
                    contentDescription = "当前歌曲封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            Box(Modifier.size(180.dp).align(Alignment.BottomEnd).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.18f)))
        }
        Column(Modifier.align(Alignment.BottomStart).widthIn(max = 230.dp).padding(22.dp)) {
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
 * 自适应换行容器：子项按自身内容宽度排布，放不下自动折行。
 * 用于搜索历史 chip——不再把长词硬塞进固定 112dp 的胶囊里，也不会横向被裁切。
 */
@Composable
fun WrapRow(
    modifier: Modifier = Modifier,
    horizontalGap: Dp = 8.dp,
    verticalGap: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val h = horizontalGap.roundToPx()
        val v = verticalGap.roundToPx()
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val positions = mutableListOf<Pair<Int, Int>>()
        var x = 0
        var y = 0
        var rowHeight = 0
        var widest = 0
        placeables.forEach { p ->
            if (x > 0 && x + p.width > constraints.maxWidth) {
                x = 0; y += rowHeight + v; rowHeight = 0
            }
            positions += x to y
            x += p.width + h
            rowHeight = maxOf(rowHeight, p.height)
            widest = maxOf(widest, x - h)
        }
        val height = (y + rowHeight).coerceAtMost(constraints.maxHeight)
        layout(widest.coerceAtMost(constraints.maxWidth), height) {
            placeables.forEachIndexed { i, p -> p.placeRelative(positions[i].first, positions[i].second) }
        }
    }
}

/**
 * 饼干型加载指示：四块圆角形状在「圆角方 / 饼干 / 胶囊」之间错相 morph，
 * 整体匀速旋转并缩放，接近 Google Play 的容器形变语言，而不是静态音波柱。
 * 系统开启「移除动画」时退化为静态四宫格。
 */
@Composable
fun CookieLoadingGlyph(size: Dp = 54.dp) {
    val context = LocalContext.current
    val sysReduced = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    // 旧版 reduced 时只是不旋转，infinite transition 仍每帧重组 → 低内存设备白掉帧。
    // 手册 6.6-6「避免持续循环」、6.7「减少动态效果」：降级直接给静态 State。
    val reduced = sysReduced || LocalMotionLevel.current == MotionLevel.REDUCED
    val infinite = rememberInfiniteTransition(label = "cookie")
    val phaseState: State<Float> = if (reduced) remember { mutableStateOf(0.5f) }
    else infinite.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "cookiePhase",
    )
    val turnState: State<Float> = if (reduced) remember { mutableStateOf(0f) }
    else infinite.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "cookieTurn",
    )
    val phase by phaseState
    val turn by turnState
    val colors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.primaryContainer,
    )
    val cell = size / 2.35f
    Box(
        Modifier.size(size).graphicsLayer { rotationZ = if (reduced) 0f else turn },
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(size * 0.06f)) {
            repeat(2) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(size * 0.06f)) {
                    repeat(2) { col ->
                        val i = row * 2 + col
                        val p = if (reduced) 0.5f else ((phase + i * 0.21f) % 1f)
                        val wave = (kotlin.math.sin((p * Math.PI * 2).toFloat()) + 1f) / 2f
                        val corner = (10f + 30f * wave).dp.coerceAtMost(cell / 2f)
                        val scale = 0.70f + 0.30f * wave
                        Box(
                            Modifier.size(cell)
                                .graphicsLayer {
                                    scaleX = scale; scaleY = scale
                                    alpha = 0.78f + 0.22f * wave
                                }
                                .clip(RoundedCornerShape(corner))
                                .background(colors[i]),
                        )
                    }
                }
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
        if (mode == InlineMode.LOADING) CookieLoadingGlyph()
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
        // 空间形状变化走统一令牌：降级时 snap，静态形状仍区分播放/暂停。
        animationSpec = motionSpatial<Dp>(),
        label = "playShapeMorph",
    )
    return RoundedCornerShape(radius)
}
