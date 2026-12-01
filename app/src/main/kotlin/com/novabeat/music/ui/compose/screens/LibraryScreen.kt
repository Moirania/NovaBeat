package com.novabeat.music.ui.compose.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.EmptyHint
import com.novabeat.music.ui.compose.components.SectionTitle
import com.novabeat.music.ui.compose.components.SongRow

@Composable
fun LibraryScreen(vm: MusicViewModel, ui: UiState) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.refreshLocal() }

    val favorites = (ui.results + ui.localSongs + ui.recentSongs + ui.playQueue)
        .distinctBy { it.id }
        .filter { ui.favorites.contains(it.id) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            SectionTitle("本地音乐", "${ui.localSongs.size} 首")
            if (ui.localSongs.isEmpty()) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                            vm.refreshLocal()
                        } else {
                            permissionLauncher.launch(permission)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text("重新扫描 / 授予音频权限") }
            }
        }
        if (ui.localSongs.isEmpty()) {
            item { EmptyHint("未扫描到本地音乐。点击上方按钮重新扫描；若仍为空请在系统设置里授予音频读取权限") }
        } else {
            items(ui.localSongs, key = { it.id }) { song ->
                SongRow(song, ui.favorites.contains(song.id),
                    onClick = { vm.play(song) }, onFavorite = { vm.toggleFavorite(song.id) },
                    modifier = Modifier.animateItemPlacement(tween(260)))
            }
        }

        item { SectionTitle("我喜欢", "${favorites.size} 首") }
        if (favorites.isEmpty()) {
            item { EmptyHint("点歌曲右侧的心形即可收藏") }
        } else {
            items(favorites, key = { "fav_" + it.id }) { song ->
                SongRow(song, true,
                    onClick = { vm.play(song) }, onFavorite = { vm.toggleFavorite(song.id) },
                    modifier = Modifier.animateItemPlacement(tween(260)))
            }
        }

        item {
            SectionTitle("播放队列", "${ui.playQueue.size} 首")
            if (ui.playQueue.isNotEmpty()) {
                androidx.compose.material3.TextButton(
                    onClick = vm::clearQueue,
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text("清空队列") }
            }
        }
        if (ui.playQueue.isEmpty()) {
            item { EmptyHint("播放队列为空，播放任意歌曲后会自动记录") }
        } else {
            items(ui.playQueue, key = { "q_" + it.id }) { song ->
                SongRow(song, ui.favorites.contains(song.id),
                    onClick = { vm.play(song) }, onFavorite = { vm.toggleFavorite(song.id) },
                    modifier = Modifier.animateItemPlacement(tween(260)))
            }
        }

        item {
            Text(
                "本地音乐通过 MediaStore 扫描（已放宽 IS_MUSIC 过滤），完全离线可播",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
