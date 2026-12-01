package com.novabeat.music.ui.compose

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.music.ui.compose.components.FullPlayer
import com.novabeat.music.ui.compose.components.MiniPlayer
import com.novabeat.music.ui.compose.screens.HomeScreen
import com.novabeat.music.ui.compose.screens.LibraryScreen
import com.novabeat.music.ui.compose.screens.ProfileScreen
import com.novabeat.music.ui.compose.screens.SearchScreen
import com.novabeat.music.ui.compose.theme.NovaBeatTheme
import com.novabeat.music.ui.compose.theme.ColorPreset
import com.novabeat.music.ui.compose.theme.NeriMotion

private data class NeriTab(val tab: Tab, val outlined: ImageVector, val filled: ImageVector)

/** 取自 NeriPlayer NeriBottomBar：未选中用线形字形，选中换填充字形 */
private val tabs = listOf(
    NeriTab(Tab.HOME, Icons.Outlined.Home, Icons.Default.Home),
    NeriTab(Tab.SEARCH, Icons.Outlined.Search, Icons.Default.Search),
    NeriTab(Tab.LIBRARY, Icons.Outlined.LibraryMusic, Icons.Default.LibraryMusic),
    NeriTab(Tab.PROFILE, Icons.Outlined.Person, Icons.Default.Person)
)

private val pageSpec = tween<Float>(240)
private val pageOffsetSpec = tween<androidx.compose.ui.unit.IntOffset>(260)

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
        AppContent(vm, ui)
    }
}

@Composable
private fun AppContent(vm: MusicViewModel, ui: UiState) {
    val playback by vm.playback.collectAsState()
    val playerError by vm.playerError.collectAsState()
    val lyric by vm.lyric.collectAsState()
    val snack = remember { SnackbarHostState() }
    val context = LocalContext.current

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) vm.refreshLocal() }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) {
            vm.refreshLocal()
        } else {
            permissionLauncher.launch(audioPermission)
        }
    }

    LaunchedEffect(ui.message) {
        ui.message?.let {
            snack.showSnackbar(it)
            vm.clearMessage()
        }
    }
    LaunchedEffect(playerError) {
        playerError?.let {
            snack.showSnackbar(it)
            vm.clearPlayerError()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("NovaBeat", style = MaterialTheme.typography.titleLarge)
                            Text("Compose · Material 3", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        AssistChip(
                            onClick = { vm.setTab(Tab.SEARCH) },
                            label = { Text(ui.source.short) }
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column {
                    AnimatedVisibility(
                        visible = playback.currentSong != null,
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) { it } + fadeIn(pageSpec),
                        exit = slideOutVertically(
                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                        ) { it } + fadeOut(pageSpec)
                    ) {
                        MiniPlayer(vm, ui, playback)
                    }
                    NeriNavigationBar(current = ui.tab, onSelect = vm::setTab)
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = ui.tab,
                    transitionSpec = {
                        (fadeIn(pageSpec) + slideInVertically(pageOffsetSpec) { it / 28 })
                            .togetherWith(fadeOut(tween(160)))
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
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = ui.showPlayer,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(pageSpec),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            ) + fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            FullPlayer(vm, ui, playback, lyric)
        }
    }
}

/**
 * 底部导航，结构取自 NeriPlayer 的 NeriBottomBar（GPL-3.0）：
 * 透明容器、无 tonal 高度、选中态 secondaryContainer 指示器（alpha 0.72）、
 * 图标 180ms Crossfade + 填充字形切换 + spring 弹跳、选中标签 SemiBold。
 */
@Composable
private fun NeriNavigationBar(current: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp
    ) {
        tabs.forEach { item ->
            val selected = current == item.tab
            val pop = remember { Animatable(1f) }
            LaunchedEffect(selected) {
                if (selected) {
                    pop.snapTo(0.84f)
                    pop.animateTo(1f, NeriMotion.bouncy())
                }
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(item.tab) },
                icon = {
                    Crossfade(targetState = selected, animationSpec = tween(180), label = "tab-icon") { isSelected ->
                        Icon(
                            imageVector = if (isSelected) item.filled else item.outlined,
                            contentDescription = item.tab.label,
                            modifier = Modifier.graphicsLayer {
                                scaleX = pop.value
                                scaleY = pop.value
                            }
                        )
                    }
                },
                label = {
                    Text(
                        item.tab.label,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}
