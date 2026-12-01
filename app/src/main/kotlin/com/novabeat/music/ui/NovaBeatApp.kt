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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.music.core.model.Destination
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.theme.LocalReducedMotion
import com.novabeat.music.core.theme.NovaBeatMotion
import com.novabeat.music.core.theme.NovaBeatTheme
import com.novabeat.music.ui.components.MiniPlayerBar
import com.novabeat.music.ui.screens.HomeScreen
import com.novabeat.music.ui.screens.LibraryScreen
import com.novabeat.music.ui.screens.MineScreen
import com.novabeat.music.ui.screens.PlayerScreen
import com.novabeat.music.ui.screens.SearchScreen
import com.novabeat.music.ui.screens.SponsorScreen

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun NovaBeatApp(vm: NovaBeatViewModel = viewModel()) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (vm.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission()) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val audioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        granted = ok
        if (ok) vm.loadLocal()
        else vm.showInfo("未授予音频权限，本地音乐无法扫描；在线音源仍可使用")
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 通知权限不阻断播放 */ }

    LaunchedEffect(Unit) {
        if (granted) vm.loadLocal()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    NovaBeatTheme(darkTheme = darkTheme) {
        val reduced = LocalReducedMotion.current || vm.reduceMotionByUser
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
        ) {
            AnimatedContent(
                targetState = vm.showPlayer,
                transitionSpec = {
                    if (reduced) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else if (targetState) {
                        (
                            slideInVertically(
                                tween(NovaBeatMotion.Container, easing = NovaBeatMotion.EmphasizedDecelerate),
                            ) { it } + fadeIn(tween(NovaBeatMotion.Container))
                            ) togetherWith fadeOut(tween(NovaBeatMotion.Short))
                    } else {
                        fadeIn(tween(NovaBeatMotion.Short)) togetherWith (
                            slideOutVertically(
                                tween(NovaBeatMotion.Container, easing = NovaBeatMotion.EmphasizedAccelerate),
                            ) { it } + fadeOut(tween(NovaBeatMotion.Short))
                            )
                    }
                },
                label = "playerContainer",
            ) { showPlayer ->
                if (showPlayer) {
                    PlayerScreen(vm)
                } else {
                    MainScaffold(vm, reduced, granted) {
                        audioLauncher.launch(audioPermission())
                    }
                }
            }
        }
    }
}

@Composable
private fun MainScaffold(
    vm: NovaBeatViewModel,
    reduced: Boolean,
    audioGranted: Boolean,
    onRequestAudioPermission: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val compact = LocalConfiguration.current.screenWidthDp < 600

    LaunchedEffect(vm.infoText) {
        vm.infoText?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearInfo()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                vm.currentSong?.let { song ->
                    MiniPlayerBar(
                        song = song,
                        isPlaying = vm.isPlaying,
                        progress = vm.progress,
                        onExpand = { vm.openPlayer() },
                        onTogglePlay = { vm.togglePlay() },
                        onNext = { vm.playNext() },
                    )
                }
                if (compact) NovaBeatNavigationBar(vm)
            }
        },
    ) { padding ->
        if (compact) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                ScreenHost(vm, reduced, audioGranted, onRequestAudioPermission)
            }
        } else {
            Row(Modifier.fillMaxSize().padding(padding)) {
                NovaBeatNavigationRail(vm)
                Box(Modifier.weight(1f).fillMaxSize()) {
                    ScreenHost(vm, reduced, audioGranted, onRequestAudioPermission)
                }
            }
        }
    }
}

@Composable
private fun ScreenHost(
    vm: NovaBeatViewModel,
    reduced: Boolean,
    audioGranted: Boolean,
    onRequestAudioPermission: () -> Unit,
) {
    if (vm.showSponsor) {
        SponsorScreen(vm)
        return
    }
    AnimatedContent(
        targetState = vm.destination,
        transitionSpec = {
            if (reduced) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (
                    fadeIn(tween(NovaBeatMotion.Standard, easing = NovaBeatMotion.StandardEasing)) +
                        slideInVertically(tween(NovaBeatMotion.Standard)) { 24 }
                    ) togetherWith fadeOut(tween(NovaBeatMotion.Short))
            }
        },
        label = "destination",
    ) { destination ->
        when (destination) {
            Destination.HOME -> HomeScreen(
                vm = vm,
                audioPermissionGranted = audioGranted,
                onRequestAudioPermission = onRequestAudioPermission,
            )
            Destination.SEARCH -> SearchScreen(vm)
            Destination.LIBRARY -> LibraryScreen(vm)
            Destination.MINE -> MineScreen(vm)
        }
    }
}

@Composable
private fun NovaBeatNavigationBar(vm: NovaBeatViewModel) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        Destination.entries.forEach { destination ->
            NavigationBarItem(
                selected = vm.destination == destination,
                onClick = { vm.selectDestination(destination) },
                icon = { Icon(destination.icon(), contentDescription = null) },
                label = { Text(destination.label()) },
                alwaysShowLabel = true,
            )
        }
    }
}

@Composable
private fun NovaBeatNavigationRail(vm: NovaBeatViewModel) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
        Destination.entries.forEach { destination ->
            NavigationRailItem(
                selected = vm.destination == destination,
                onClick = { vm.selectDestination(destination) },
                icon = { Icon(destination.icon(), contentDescription = null) },
                label = { Text(destination.label()) },
            )
        }
    }
}

private fun Destination.label(): String = when (this) {
    Destination.HOME -> "首页"
    Destination.SEARCH -> "搜索"
    Destination.LIBRARY -> "音乐库"
    Destination.MINE -> "我的"
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.HOME -> Icons.Filled.Home
    Destination.SEARCH -> Icons.Filled.Search
    Destination.LIBRARY -> Icons.Filled.LibraryMusic
    Destination.MINE -> Icons.Filled.Person
}
