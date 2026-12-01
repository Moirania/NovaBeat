package com.novabeat.music.ui.compose

/*
 * 26.6.0 应用壳。信息架构：四个顶层目的地（首页 / 搜索 / 音乐库 / 我的），
 * 导航与动作严格分离；<600dp 用 NavigationBar，>=600dp 用 NavigationRail，
 * 目的地身份与顺序不随断点变化。所有屏幕只订阅低频状态，进度由独立流提供。
 */
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.music.download.DownloadPhase
import com.novabeat.music.ui.compose.components.FullPlayer
import com.novabeat.music.ui.compose.components.MiniPlayer
import com.novabeat.music.ui.compose.screens.HomeScreen
import com.novabeat.music.ui.compose.screens.LibraryScreen
import com.novabeat.music.ui.compose.screens.ProfileScreen
import com.novabeat.music.ui.compose.screens.SearchScreen
import com.novabeat.music.ui.compose.theme.AppMotion
import com.novabeat.music.ui.compose.theme.ColorPreset
import com.novabeat.music.ui.compose.theme.LocalReduceMotion
import com.novabeat.music.ui.compose.theme.NovaBeatTheme
import com.novabeat.music.ui.compose.theme.Spacing
import com.novabeat.music.ui.compose.theme.WindowClass
import com.novabeat.music.ui.compose.theme.windowClassOf

private data class Destination(val tab: Tab, val outlined: ImageVector, val filled: ImageVector)

private val destinations = listOf(
    Destination(Tab.HOME, Icons.Outlined.Home, Icons.Filled.Home),
    Destination(Tab.SEARCH, Icons.Outlined.Search, Icons.Filled.Search),
    Destination(Tab.LIBRARY, Icons.Outlined.LibraryMusic, Icons.Filled.LibraryMusic),
    Destination(Tab.PROFILE, Icons.Outlined.Person, Icons.Filled.Person)
)

@Composable
fun NovaBeatApp(vm: MusicViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    val customSeed = remember(ui.customSeedHex) {
        runCatching { Color(android.graphics.Color.parseColor(ui.customSeedHex)) }
            .getOrDefault(Color(0xFF006C4C))
    }
    NovaBeatTheme(
        themeMode = ui.themeMode,
        preset = ui.colorPreset,
        pureBlack = ui.pureBlack,
        dynamicColor = ui.dynamicColor && ui.colorPreset != ColorPreset.CUSTOM,
        customSeed = customSeed
    ) {
        CompositionLocalProvider(LocalReduceMotion provides ui.reduceMotion) {
            AppContent(vm, ui)
        }
    }
}

@Composable
private fun AppContent(vm: MusicViewModel, ui: UiState) {
    val playback by vm.playback.collectAsState()
    val playerError by vm.playerError.collectAsState()
    val lyric by vm.lyric.collectAsState()
    val downloadProgress by vm.downloadProgress.collectAsState()
    val reduceMotion = LocalReduceMotion.current
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current
    var notifiedFailures by remember { mutableStateOf(emptySet<String>()) }

    val permissions = buildList {
        add(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) vm.refreshLocal()
    }

    LaunchedEffect(Unit) {
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) vm.refreshLocal()
        else permissionLauncher.launch(missing.toTypedArray())
    }

    LaunchedEffect(ui.message) {
        ui.message?.let { snack.showSnackbar(it); vm.clearMessage() }
    }
    LaunchedEffect(playerError) {
        playerError?.let { snack.showSnackbar(it); vm.clearPlayerError() }
    }
    LaunchedEffect(downloadProgress) {
        downloadProgress.forEach { (id, state) ->
            if (state.phase == DownloadPhase.FAILED && id !in notifiedFailures) {
                notifiedFailures = notifiedFailures + id
                snack.showSnackbar("下载失败：${state.message.ifBlank { "请检查网络或换一个音源" }}")
            }
            if (state.phase == DownloadPhase.DONE && id !in notifiedFailures) {
                notifiedFailures = notifiedFailures + id
                snack.showSnackbar("下载完成，已加入「音乐库 → 已下载」")
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val windowClass = windowClassOf(maxWidth.value.toInt())
        val compact = windowClass == WindowClass.COMPACT

        Row(Modifier.fillMaxSize()) {
            if (!compact) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    destinations.forEach { d ->
                        NavigationRailItem(
                            selected = ui.tab == d.tab,
                            onClick = { vm.setTab(d.tab) },
                            icon = {
                                Icon(if (ui.tab == d.tab) d.filled else d.outlined,
                                    contentDescription = d.tab.label)
                            },
                            label = { Text(d.tab.label) },
                            alwaysShowLabel = true
                        )
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("NovaBeat", style = MaterialTheme.typography.titleLarge) },
                            actions = {
                                // 动作（切换音源）不是导航，用文本按钮而非 chip 或导航项
                                TextButton(onClick = { vm.setTab(Tab.SEARCH) }) {
                                    Text("音源：${ui.source.short}")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    },
                    snackbarHost = { SnackbarHost(snack) },
                    bottomBar = {
                        if (compact) {
                            Column {
                                AnimatedVisibility(
                                    visible = playback.currentSong != null && !ui.showPlayer,
                                    enter = if (reduceMotion) fadeIn(tween(0))
                                    else slideInVertically(tween(AppMotion.EnterMs, easing = AppMotion.EmphasizedDecelerate)) { it / 3 } + fadeIn(),
                                    exit = if (reduceMotion) fadeOut(tween(0))
                                    else slideOutVertically(tween(AppMotion.ExitMs, easing = AppMotion.EmphasizedAccelerate)) { it / 3 } + fadeOut()
                                ) {
                                    MiniPlayer(vm, ui, playback)
                                }
                                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                    destinations.forEach { d ->
                                        NavigationBarItem(
                                            selected = ui.tab == d.tab,
                                            onClick = { vm.setTab(d.tab) },
                                            icon = {
                                                Icon(if (ui.tab == d.tab) d.filled else d.outlined,
                                                    contentDescription = d.tab.label)
                                            },
                                            label = { Text(d.tab.label) },
                                            alwaysShowLabel = true
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        AnimatedContent(
                            targetState = ui.tab,
                            transitionSpec = {
                                if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                else (fadeIn(tween(AppMotion.UtilityMs)) +
                                    slideInVertically(tween(AppMotion.UtilityMs, easing = AppMotion.Standard)) { it / 32 })
                                    .togetherWith(fadeOut(tween(AppMotion.ExitMs)))
                            },
                            label = "主页面切换"
                        ) { tab ->
                            when (tab) {
                                Tab.HOME -> HomeScreen(vm, ui, playback)
                                Tab.SEARCH -> SearchScreen(vm, ui)
                                Tab.LIBRARY -> LibraryScreen(vm, ui)
                                Tab.PROFILE -> ProfileScreen(vm, ui)
                            }
                        }
                        if (ui.isResolving || ui.isLoading) {
                            LinearProgressIndicator(
                                Modifier.fillMaxWidth().height(3.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = ui.showPlayer && playback.currentSong != null,
                    enter = if (reduceMotion) fadeIn(tween(0))
                    else slideInVertically(tween(AppMotion.EnterMs, easing = AppMotion.EmphasizedDecelerate)) { it } + fadeIn(),
                    exit = if (reduceMotion) fadeOut(tween(0))
                    else slideOutVertically(tween(AppMotion.ExitMs, easing = AppMotion.EmphasizedAccelerate)) { it } + fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    FullPlayer(vm, ui, playback, lyric)
                }
            }
        }
    }
}
