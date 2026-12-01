package com.novabeat.music.ui.compose.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.R
import com.novabeat.music.data.model.LyricResult
import com.novabeat.music.data.model.PlaybackState
import com.novabeat.music.data.model.RepeatMode
import com.novabeat.music.ui.compose.LyricAnimation
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.ProgressAnimation
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.UiState

private val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@Composable
fun FullPlayer(
    vm: MusicViewModel,
    ui: UiState,
    playback: PlaybackState,
    lyric: LyricResult
) {
    val s = playback.currentSong ?: return

    // 暂停平滑停在当前角度，恢复后接着转
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playback.isPlaying) {
        if (playback.isPlaying) {
            while (true) {
                val start = rotation.value
                rotation.animateTo(start + 360f, tween(20_000, easing = LinearEasing))
                rotation.snapTo(start)
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            // ---------- 顶部栏 ----------
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.setShowPlayer(false) }) {
                    Icon(Icons.Default.ArrowBack, "收起", tint = MaterialTheme.colorScheme.onSurface)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when (s.source) {
                            "bilibili" -> "哔哩哔哩音源"
                            "backup" -> "备用音源"
                            "local" -> "本地音乐"
                            else -> "网易云音乐"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { vm.setShowLyrics(!ui.showLyrics) }) {
                    Icon(Icons.Default.Subtitles, "歌词",
                        tint = if (ui.showLyrics) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.toggleFavorite(s.id) }) {
                    Icon(
                        if (ui.favorites.contains(s.id)) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        "收藏",
                        tint = if (ui.favorites.contains(s.id)) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------- 封面 / 歌词（占据剩余空间） ----------
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Crossfade(targetState = ui.showLyrics, label = "封面歌词切换") { showLyrics ->
                    if (showLyrics) {
                        LyricsView(
                            lyric = lyric,
                            positionMs = playback.currentPositionMs,
                            animation = ui.lyricAnimation,
                            onSeek = vm::seek,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            Modifier.fillMaxSize().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                        Box(
                            Modifier.fillMaxWidth(0.86f).aspectRatio(1f).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .graphicsLayer { rotationZ = rotation.value },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = coverModel(s.coverUrl),
                                contentDescription = "专辑封面",
                                modifier = Modifier.fillMaxSize(0.88f).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                                placeholder = painterResource(R.drawable.ic_music_note),
                                error = painterResource(R.drawable.ic_music_note),
                                fallback = painterResource(R.drawable.ic_music_note)
                            )
                            Box(Modifier.size(40.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface))
                        }
                        }
                    }
                }
            }

            // ---------- 歌曲信息 ----------
            Text(s.title, style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            Text(s.artist, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))

            // ---------- 进度条（拖动只在松手时 seek，不再卡顿） ----------
            MusicProgressBar(
                positionMs = playback.currentPositionMs,
                durationMs = playback.durationMs,
                isPlaying = playback.isPlaying,
                style = ui.progressStyle,
                animation = ui.progressAnimation,
                onSeek = vm::seek,
                modifier = Modifier.fillMaxWidth()
            )
            if (ui.progressStyle != ProgressStyle.RING) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatTime(playback.currentPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatTime(playback.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ---------- 主控制行 ----------
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::prev, Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipPrevious, "上一首", Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.size(12.dp))
                FilledIconButton(
                    onClick = vm::toggle, modifier = Modifier.size(64.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        if (playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (playback.isPlaying) "暂停" else "播放", Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.size(12.dp))
                IconButton(onClick = vm::next, Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipNext, "下一首", Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                }
            }

            // ---------- 倍速 / 循环 / 随机 / 动画预设 ----------
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                AssistChip(onClick = {
                    val i = speeds.indexOfFirst { it == ui.playbackSpeed }
                    vm.setPlaybackSpeed(speeds[(i + 1) % speeds.size])
                }, label = { Text("${ui.playbackSpeed}×") },
                    leadingIcon = { Icon(Icons.Default.Speed, null, Modifier.size(16.dp)) })

                AssistChip(onClick = {
                    vm.setRepeatMode(
                        when (ui.repeatMode) {
                            RepeatMode.OFF -> RepeatMode.ALL
                            RepeatMode.ALL -> RepeatMode.ONE
                            RepeatMode.ONE -> RepeatMode.OFF
                        }
                    )
                }, label = {
                    Text(
                        when (ui.repeatMode) {
                            RepeatMode.OFF -> "顺序"
                            RepeatMode.ALL -> "列表"
                            RepeatMode.ONE -> "单曲"
                        }
                    )
                }, leadingIcon = {
                    Icon(
                        when (ui.repeatMode) {
                            RepeatMode.OFF -> Icons.Default.Repeat
                            RepeatMode.ALL -> Icons.Default.Repeat
                            RepeatMode.ONE -> Icons.Default.RepeatOne
                        }, null, Modifier.size(16.dp),
                        tint = if (ui.repeatMode == RepeatMode.OFF)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary
                    )
                })

                AssistChip(onClick = vm::toggleShuffle,
                    label = { Text("随机") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Shuffle, null, Modifier.size(16.dp),
                            tint = if (ui.shuffle) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    })
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                AssistChip(onClick = {
                    val all = ProgressStyle.entries.toList()
                    vm.setProgressStyle(all[(all.indexOf(ui.progressStyle) + 1) % all.size])
                }, label = { Text("进度·${ui.progressStyle.label}") })
                AssistChip(onClick = {
                    val all = ProgressAnimation.entries.toList()
                    vm.setProgressAnimation(all[(all.indexOf(ui.progressAnimation) + 1) % all.size])
                }, label = { Text("动效·${ui.progressAnimation.label}") })
                AssistChip(onClick = {
                    val all = LyricAnimation.entries.toList()
                    vm.setLyricAnimation(all[(all.indexOf(ui.lyricAnimation) + 1) % all.size])
                }, label = { Text("歌词·${ui.lyricAnimation.label}") })
            }
        }
    }
}
