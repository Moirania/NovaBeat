package com.novabeat.music.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novabeat.music.R
import com.novabeat.music.ui.theme.NovaBeatSpacing

/**
 * 正在播放 —— M3 Compose 参考实现，替代 fragment_player.xml。
 *
 * 遵循 skills/material-design-3-ui 的决策顺序：
 * 任务 → 层级 → 自适应结构 → 语义 token → 组件 → 状态 → 无障碍 → 表达。
 *
 * 关键修正（对照旧 XML）：
 * - CardView 8dp 阴影 → tonal surface（surfaceContainerHigh），层级由色调而非投影表达
 * - 硬编码 24dp 圆角 → MaterialTheme.shapes.extraLarge
 * - 硬编码 20/14/12sp → MaterialTheme.typography 语义角色
 * - 平台 SeekBar → M3 Slider
 * - icon-only 按钮 → 48dp 触控区 + contentDescription
 * - 单行 marquee → 最多两行 + Ellipsis，支持字体缩放
 * - 补齐 buffering / error(含重试) / empty / disabled 状态
 * - 固定手机画布 → 600dp 断点切换为双栏，宽屏限宽
 *
 * 刻意不做：装饰性频谱动画、全屏大圆角、所有组件都 expressive。
 * 动画应解释状态而非炫技，且需尊重系统的减少动态效果偏好。
 */
data class NowPlayingUiState(
    val title: String = "",
    val artist: String = "",
    val artworkRes: Int? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isQueueEmpty: Boolean = true,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: NowPlayingUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (fraction: Float) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val retryLabel = stringResource(R.string.retry)

    // 错误必须可恢复：Snackbar 带明确动作，而不是只把图标染红。
    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = retryLabel,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) onRetry()
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.now_playing)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(NovaBeatSpacing.minTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        // Scaffold 已消费 WindowInsets；调用方需配合 enableEdgeToEdge()。
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isExpanded = maxWidth >= 600.dp
            val bounded = Modifier.widthIn(max = NovaBeatSpacing.maxContentWidth)

            if (isExpanded) {
                // 宽窗口用来增加上下文，而不是把手机界面拉宽。
                Row(
                    modifier = bounded
                        .align(Alignment.Center)
                        .padding(NovaBeatSpacing.l),
                    horizontalArrangement = Arrangement.spacedBy(NovaBeatSpacing.xl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkSection(state, isExpanded, Modifier.weight(1f))
                    ControlsSection(
                        state = state,
                        onPlayPause = onPlayPause,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        onSeek = onSeek,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(
                    modifier = bounded
                        .align(Alignment.Center)
                        .padding(NovaBeatSpacing.l),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtworkSection(state, isExpanded, Modifier)
                    Spacer(Modifier.height(NovaBeatSpacing.l))
                    ControlsSection(
                        state = state,
                        onPlayPause = onPlayPause,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        onSeek = onSeek,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtworkSection(
    state: NowPlayingUiState,
    isExpanded: Boolean,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.size(if (isExpanded) 280.dp else 240.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
    ) {
        // 有封面时它是内容；无封面时占位图同样给出可访问名称，不产生噪声语义。
        Image(
            painter = painterResource(state.artworkRes ?: R.drawable.ic_music_note),
            contentDescription = stringResource(
                R.string.cd_album_art,
                state.title.ifBlank { stringResource(R.string.now_playing) },
            ),
            modifier = Modifier
                .fillMaxSize()
                .padding(NovaBeatSpacing.m),
        )
    }
}

@Composable
private fun ControlsSection(
    state: NowPlayingUiState,
    onPlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeek: (fraction: Float) -> Unit,
    modifier: Modifier,
) {
    val controlsEnabled = !state.isBuffering && state.errorMessage == null
    val duration = state.durationMs.coerceAtLeast(1L).toFloat()
    val fraction = (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = state.title.ifBlank { stringResource(R.string.now_playing) },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(NovaBeatSpacing.xs))
        Text(
            text = state.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(NovaBeatSpacing.l))

        if (state.isBuffering) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(NovaBeatSpacing.s))
            // 状态不只靠颜色：同时给出文字。
            Text(
                text = stringResource(R.string.buffering),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(NovaBeatSpacing.s))
        }

        Slider(
            value = fraction,
            onValueChange = onSeek,
            enabled = controlsEnabled,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                formatTime(state.positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatTime(state.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(NovaBeatSpacing.s))

        Row(
            horizontalArrangement = Arrangement.spacedBy(
                NovaBeatSpacing.s,
                Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onSkipPrevious,
                enabled = controlsEnabled,
                modifier = Modifier.size(NovaBeatSpacing.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_previous),
                    contentDescription = stringResource(R.string.prev),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 主操作用 filled 变体，与上一首/下一首形成明确层级。
            FilledIconButton(
                onClick = onPlayPause,
                enabled = controlsEnabled,
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    ),
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.pause else R.string.play,
                    ),
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(
                onClick = onSkipNext,
                enabled = controlsEnabled,
                modifier = Modifier.size(NovaBeatSpacing.minTouchTarget),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_skip_next),
                    contentDescription = stringResource(R.string.next),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isQueueEmpty && !state.isBuffering && state.errorMessage == null) {
            Spacer(Modifier.height(NovaBeatSpacing.l))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Text(
                    text = stringResource(R.string.empty_queue),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(NovaBeatSpacing.m),
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
