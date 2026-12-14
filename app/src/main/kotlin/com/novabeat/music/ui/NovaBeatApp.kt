package com.novabeat.music.ui

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.music.R
import com.novabeat.music.core.model.Destination
import com.novabeat.music.data.remote.MfPluginStore
import com.novabeat.music.ui.components.MiniPlayer
import com.novabeat.music.ui.screens.AddFeedDialog
import com.novabeat.music.ui.screens.LyricEditorDialog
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
import com.novabeat.music.ui.theme.LocalMotionLevel
import com.novabeat.music.ui.theme.MotionLevel
import com.novabeat.music.ui.theme.LocalThemeRevealPreview
import com.novabeat.music.ui.theme.NovaBeatTheme

private fun audioPermission() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
    Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun NovaBeatApp(vm: NovaBeatViewModel = viewModel()) {
    // 圆形揭示的上层是预览层：一次性副作用只由下层执行，避免 220ms 内重复触发。
    val preview = LocalThemeRevealPreview.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    var lastBackAt by remember { mutableStateOf(0L) }
    val snackHost = remember { SnackbarHostState() }
    val activity = context.findActivity()

    // 返回层级：先关闭子页面，主页才走「两次退出 + 确认框」。
    // 这样系统手势从播放页/搜索页返回不会再一下跳到桌面。
    BackHandler(enabled = !preview) {
        when {
            vm.showWelcomeNotice -> vm.dismissWelcomeNotice()
            vm.showSponsor -> vm.closeSponsor()
            vm.showLyricEditor -> vm.closeLyricEditor()
            vm.showMusicPlayer -> vm.closeMusicPlayer()
            vm.showPodcastPlayer -> vm.closePodcastPlayer()
            vm.showSearch -> vm.closeSearch()
            vm.detailPodcast != null -> vm.closeDetail()
            showSettings -> showSettings = false
            vm.showQueue -> vm.closeQueue()
            vm.showAddFeed -> vm.closeAddFeed()
            vm.showAddToPlaylist -> vm.closeAddToPlaylist()
            vm.addTracksPlaylistId != null -> vm.closeAddTracks()
            vm.showVolume -> vm.closeVolume()
            vm.showOutput -> vm.closeOutput()
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackAt < 2000) {
                    vm.closeExitConfirm()
                    activity?.finish()
                } else {
                    lastBackAt = now
                    vm.openExitConfirm()
                }
            }
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.scanLocal() else vm.notify("未授予音频权限，本地音乐无法扫描；在线音源仍可使用")
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Android 9 写公共音乐目录需要 WRITE_EXTERNAL_STORAGE；API 29+ 走 MediaStore 不需要。
    val storageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.notify("未授予存储权限，Android 9 下载的歌曲会保存到应用私有目录")
    }
    LaunchedEffect(Unit) {
        if (preview) return@LaunchedEffect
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
    LaunchedEffect(vm.snack) {
        if (preview) return@LaunchedEffect
        vm.snack?.let { snackHost.showSnackbar(it); vm.clearSnack() }
    }

    NovaBeatTheme(
        themeMode = settings.themeMode,
        dynamicColor = settings.dynamicColor,
        themePreset = settings.themePreset,
        customSeed = settings.customSeed,
        pureBlack = settings.pureBlack,
        reduceMotion = settings.reduceMotion,
        fontPath = settings.lyricFontPath,   // 历史字段名，现按 fontScope 决定作用范围
        fontScope = settings.fontScope,
    ) {
        val motionReduced = LocalMotionLevel.current == MotionLevel.REDUCED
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
                    if (settings.reduceMotion || motionReduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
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
                    else -> MainScaffold(vm, snackHost, snackbarVisible = !showSettings) { showSettings = true }
                }
            }

            if (showSettings) SettingsSheet(vm, { showSettings = false }, { vm.openSponsor() }, snackHost)
            if (vm.showQueue) QueueSheet(vm) { vm.closeQueue() }
            if (vm.showAddFeed) AddFeedDialog(vm) { vm.closeAddFeed() }
            if (vm.showAddToPlaylist) AddToPlaylistDialog(vm) { vm.closeAddToPlaylist() }
            if (vm.addTracksPlaylistId != null) AddTracksDialog(vm) { vm.closeAddTracks() }
            if (vm.showVolume) VolumeDialog(vm) { vm.closeVolume() }
            if (vm.showOutput) OutputDialog(vm) { vm.closeOutput() }
            if (vm.showLyricEditor) LyricEditorDialog(vm) { vm.closeLyricEditor() }
            // 首次打开：先给一次开源与反馈提示，再排队权属声明，同意后才拉取订阅索引。
            if (vm.showWelcomeNotice) WelcomeNoticeDialog(vm)
            if (vm.showMfAgreement && !vm.showWelcomeNotice) MfAgreementDialog(vm)
            if (vm.showExitConfirm) {
                AlertDialog(
                    onDismissRequest = { vm.closeExitConfirm() },
                    title = { Text("退出 NekoTune？") },
                    text = { Text("再按一次返回，或点「退出」关闭应用。后台播放会一并停止。") },
                    confirmButton = {
                        Button(onClick = { vm.closeExitConfirm(); activity?.finish() }) { Text("退出") }
                    },
                    dismissButton = {
                        TextButton(onClick = { vm.closeExitConfirm() }) { Text("继续听") }
                    },
                )
            }
        }
    }
}

@Composable
private fun MainScaffold(
    vm: NovaBeatViewModel,
    snackHost: SnackbarHostState,
    snackbarVisible: Boolean,
    onSettings: () -> Unit,
) {
    // 设计决策（非 M3 数值）：用可用宽度切三档；不引入 adaptive artifact 以降低工具链风险。
    val widthDp = LocalConfiguration.current.screenWidthDp
    val compact = widthDp < 600

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        // 设置面板打开时由面板内的 SnackbarHost 接管，避免两个宿主同时观察同一 state 抢消息。
        snackbarHost = { if (snackbarVisible) SnackbarHost(snackHost) },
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


private fun android.content.Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}


/** 首启一次：免费开源、请勿倒卖商用、更新与反馈交流群与二维码。关闭即写入标志，不再自动弹出。 */
@Composable
private fun WelcomeNoticeDialog(vm: NovaBeatViewModel) {
    // 设计决策（非 M3 规范值）：12 / 8 / 4dp 段落间距、200dp 二维码、16dp 圆角、文本区可垂直滚动。
    AlertDialog(
        onDismissRequest = { vm.dismissWelcomeNotice() },
        title = { Text("欢迎使用 NekoTune") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("本软件为免费开源软件，请勿倒卖、商用或以任何形式用于牟利。",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text("更新与反馈交流群（QQ）", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                // 内置群二维码截图（裁剪后 480×480 WebP，约 49KB）。点「复制群号」仍可手动搜群号。
                Image(
                    painter = painterResource(R.drawable.qq_group_qr),
                    contentDescription = "NekoTune 反馈交流群二维码，群号 ${NovaBeatViewModel.FEEDBACK_QQ}",
                    modifier = Modifier.size(200.dp).align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(16.dp)),
                )
                Spacer(Modifier.height(8.dp))
                Text(NovaBeatViewModel.FEEDBACK_QQ,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("扫码或搜群号进群，版本更新与问题反馈都在群里。此提示仅显示一次，之后可在「设置 → 关于」再查看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(onClick = { vm.dismissWelcomeNotice() }) { Text("我知道了") }
        },
        dismissButton = {
            TextButton(onClick = { vm.copyFeedbackQq() }) { Text("复制群号") }
        },
    )
}

/** 首次启动的权属声明：未同意前不拉取、不安装任何第三方音源。 */
@Composable
private fun MfAgreementDialog(vm: NovaBeatViewModel) {
    AlertDialog(
        onDismissRequest = { vm.closeMfAgreement() },
        title = { Text("导入音源") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("音源链接（复制后粘贴到设置里的订阅地址）：",
                    style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Text(MfPluginStore.SUBSCRIPTION_URL,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(MfPluginStore.AGREEMENT, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = { vm.acceptMfAgreementAndImport() }) { Text("同意并导入") }
        },
        dismissButton = {
            TextButton(onClick = { vm.closeMfAgreement() }) { Text("暂不导入") }
        },
    )
}
