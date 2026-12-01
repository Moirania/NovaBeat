package com.novabeat.music.ui.compose.screens

/*
 * 音乐库：四个内容分区，各自有加载 / 空 / 恢复状态。
 * 已下载是独立分区，不依赖 MediaStore 扫描结果，因此私有目录文件也一定可见。
 */
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.novabeat.music.download.DownloadPhase
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.DownloadProgressRow
import com.novabeat.music.ui.compose.components.SectionHeader
import com.novabeat.music.ui.compose.components.SongListRow
import com.novabeat.music.ui.compose.components.StateBlock
import com.novabeat.music.ui.compose.theme.Spacing

@Composable
fun LibraryScreen(vm: MusicViewModel, ui: UiState) {
    val downloads by vm.downloads.collectAsState()
    val progressMap by vm.downloadProgress.collectAsState()
    val context = LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.refreshLocal() }

    val favorites = (ui.results + ui.localSongs + ui.recentSongs + ui.playQueue + ui.downloadedSongs)
        .distinctBy { it.id }
        .filter { ui.favorites.contains(it.id) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Spacing.l)) {
        // 下载中的任务：状态与恢复路径内联展示，不弹窗、不堆叠模态层
        val running = progressMap.filter {
            it.value.phase == DownloadPhase.RUNNING || it.value.phase == DownloadPhase.QUEUED
        }
        if (running.isNotEmpty()) {
            item { SectionHeader("下载任务", trailing = "${running.size} 个") }
            running.forEach { (_, state) -> item { DownloadProgressRow(state) } }
        }

        item { SectionHeader("已下载", trailing = "${ui.downloadedSongs.size} 首") }
        if (ui.downloadedSongs.isEmpty()) {
            item {
                StateBlock(
                    title = "还没有下载歌曲",
                    message = "在歌曲右侧的更多菜单里选择「下载到本地」；存储位置可在「我的」里切换"
                )
            }
        } else {
            items(ui.downloadedSongs, key = { it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }

        item { SectionHeader("本地音乐", trailing = "${ui.localSongs.size} 首") }
        if (ui.localSongs.isEmpty()) {
            item {
                StateBlock(
                    title = "没有扫描到本地音频",
                    message = "请授予音频读取权限后重新扫描；Android 10+ 的公共下载文件会出现在这里",
                    actionLabel = "授权并扫描",
                    onAction = {
                        if (ContextCompat.checkSelfPermission(context, audioPermission) ==
                            PackageManager.PERMISSION_GRANTED
                        ) vm.refreshLocal()
                        else permissionLauncher.launch(audioPermission)
                    }
                )
            }
        } else {
            items(ui.localSongs, key = { it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }

        item { SectionHeader("我喜欢的", trailing = "${favorites.size} 首") }
        if (favorites.isEmpty()) {
            item { StateBlock(title = "还没有收藏", message = "在歌曲右侧点爱心即可收藏") }
        } else {
            items(favorites, key = { "fav_" + it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }

        item {
            SectionHeader("播放队列", trailing = "${ui.playQueue.size} 首",
                actionLabel = if (ui.playQueue.isNotEmpty()) "清空" else null,
                onAction = if (ui.playQueue.isNotEmpty()) vm::clearQueue else null)
        }
        if (ui.playQueue.isEmpty()) {
            item { StateBlock(title = "队列是空的", message = "播放任意歌曲后会自动加入队列") }
        } else {
            items(ui.playQueue, key = { "q_" + it.id }) { song ->
                SongListRow(vm, song, ui, downloads, progressMap)
            }
        }
    }
}
