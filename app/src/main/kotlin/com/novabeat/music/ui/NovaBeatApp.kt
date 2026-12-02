package com.novabeat.music.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.music.core.model.Destination
import com.novabeat.music.ui.components.MiniPlayer
import com.novabeat.music.ui.screens.AddFeedDialog
import com.novabeat.music.ui.screens.AddToPlaylistDialog
import com.novabeat.music.ui.screens.AddTracksDialog
import com.novabeat.music.ui.screens.VolumeDialog
import com.novabeat.music.ui.screens.OutputDialog
import com.novabeat.music.ui.screens.DiscoverScreen
import com.novabeat.music.ui.screens.HomeScreen
import com.novabeat.music.ui.screens.LibraryScreen
import com.novabeat.music.ui.screens.MusicPlayerScreen
import com.novabeat.music.ui.screens.PodcastDetailScreen
import com.novabeat.music.ui.screens.PodcastPlayerScreen
import com.novabeat.music.ui.screens.PodcastScreen
import com.novabeat.music.ui.screens.QueueSheet
import com.novabeat.music.ui.screens.SearchScreen
import com.novabeat.music.ui.screens.SettingsSheet
import com.novabeat.music.ui.screens.SponsorScreen
import com.novabeat.music.ui.theme.NovaBeatTheme

private fun audioPermission() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun NovaBeatApp(vm: NovaBeatViewModel = viewModel()) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    val snackHost = remember { SnackbarHostState() }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.scanLocal() else vm.notify("未授予音频权限，本地音乐无法扫描；在线音源仍可使用")
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Android 9 写公共音乐目录需要 WRITE_EXTERNAL_STORAGE；API 29+ 走 MediaStore 不需要。
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.notify("未授予存储权限，Android 9 下载的歌曲会保存到应用私有目录")
    }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED) {
            vm.scanLocal()
        } else {
            audioLauncher.launch(audioPermission())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
    LaunchedEffect(vm.snack) { vm.snack?.let { snackHost.showSnackbar(it); vm.clearSnack() } }

    NovaBeatTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColor,
        themePreset = settings.themePreset,
        customSeed = settings.customSeed,
        pureBlack = settings.pureBlack,
        reduceMotion = settings.reduceMotion,
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            // 全屏播放页 / 搜索 / 详情 / 赞助 与主框架之间用容器转场。
            AnimatedContent(
                targetState = when {
                    vm.showSponsor -> "sponsor"
                    vm.showMusicPlayer -> "musicPlayer"
                    vm.showPodcastPlayer -> "podcastPlayer"
                    vm.showSearch -> "search"
                    vm.detailPodcast != null -> "detail"
                    else -> "main"
                },
                transitionSpec = {
                    if (settings.reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else if (targetState in listOf("musicPlayer", "podcastPlayer", "search")) {
                        (slideInVertically(tween(400)) { it } + fadeIn(tween(300))) togetherWith fadeOut(tween(150))
                    } else {
                        fadeIn(tween(250)) togetherWith (slideOutVertically(tween(350)) { it } + fadeOut(tween(200)))
                    }
                },
                label = "screenContainer",
            ) { screen ->
                when (screen) {
                    "sponsor" -> SponsorScreen(vm) { vm.closeSponsor() }
                    "musicPlayer" -> MusicPlayerScreen(vm) { vm.closeMusicPlayer() }
                    "podcastPlayer" -> PodcastPlayerScreen(vm) { vm.closePodcastPlayer() }
                    "search" -> SearchScreen(vm) { vm.closeSearch() }
                    "detail" -> PodcastDetailScreen(vm) { vm.closeDetail() }
                    else -> MainScaffold(vm, snackHost) { showSettings = true }
                }
            }

            if (showSettings) SettingsSheet(vm, { showSettings = false }, { vm.openSponsor() })
            if (vm.showQueue) QueueSheet(vm) { vm.closeQueue() }
            if (vm.showAddFeed) AddFeedDialog(vm) { vm.closeAddFeed() }
            if (vm.showAddToPlaylist) AddToPlaylistDialog(vm) { vm.closeAddToPlaylist() }
            if (vm.addTracksPlaylistId != null) AddTracksDialog(vm) { vm.closeAddTracks() }
            if (vm.showVolume) VolumeDialog(vm) { vm.closeVolume() }
            if (vm.showOutput) OutputDialog(vm) { vm.closeOutput() }
        }
    }
}

@Composable
private fun MainScaffold(vm: NovaBeatViewModel, snackHost: SnackbarHostState, onSettings: () -> Unit) {
    // 设计决策（非 M3 数值）：用可用宽度切三档；不引入 adaptive artifact 以降低工具链风险。
    val widthDp = LocalConfiguration.current.screenWidthDp
    val compact = widthDp < 600

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(snackHost) },
        bottomBar = {
            if (compact) {
                Column {
                    MiniPlayer(
                        track = vm.currentTrack,
                        episode = vm.currentEpisode,
                        playing = vm.isPlaying,
                        progress = vm.progress,
                        onExpand = { if (vm.currentEpisode != null) vm.openPodcastPlayer() else vm.openMusicPlayer() },
                        onToggle = { vm.togglePlay() },
                        onNext = { vm.next() },
                    )
                    ShortNavigationBar {
                        Destination.entries.forEach { d ->
                            ShortNavigationBarItem(
                                selected = vm.destination == d,
                                onClick = { vm.select(d) },
                                icon = { Icon(d.icon(), contentDescription = null) },
                                label = { Text(d.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (compact) {
            Box(Modifier.fillMaxSize().padding(padding)) { ScreenContent(vm, onSettings) }
        } else {
            Row(Modifier.fillMaxSize().padding(padding)) {
                NavigationRail {
                    Destination.entries.forEach { d ->
                        NavigationRailItem(
                            selected = vm.destination == d,
                            onClick = { vm.select(d) },
                            icon = { Icon(d.icon(), contentDescription = null) },
                            label = { Text(d.label) },
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                    Column {
                        Box(Modifier.weight(1f)) { ScreenContent(vm, onSettings) }
                        MiniPlayer(
                            track = vm.currentTrack, episode = vm.currentEpisode,
                            playing = vm.isPlaying, progress = vm.progress,
                            onExpand = { if (vm.currentEpisode != null) vm.openPodcastPlayer() else vm.openMusicPlayer() },
                            onToggle = { vm.togglePlay() }, onNext = { vm.next() },
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenContent(vm: NovaBeatViewModel, onSettings: () -> Unit) {
    AnimatedContent(
        targetState = vm.destination,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "destination",
    ) { d ->
        when (d) {
            Destination.HOME -> HomeScreen(vm, onSettings)
            Destination.DISCOVER -> DiscoverScreen(vm)
            Destination.PODCAST -> PodcastScreen(vm)
            Destination.LIBRARY -> LibraryScreen(vm)
        }
    }
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.HOME -> Icons.Filled.Home
    Destination.DISCOVER -> Icons.Filled.Explore
    Destination.PODCAST -> Icons.Filled.Podcasts
    Destination.LIBRARY -> Icons.Filled.LibraryMusic
}
