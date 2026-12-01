package com.novabeat.podcast.ui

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
import androidx.compose.material.icons.filled.List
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novabeat.podcast.core.model.Destination
import com.novabeat.podcast.core.model.SampleData
import com.novabeat.podcast.core.model.ThemeMode
import com.novabeat.podcast.core.theme.LocalReducedMotion
import com.novabeat.podcast.core.theme.NovaBeatMotion
import com.novabeat.podcast.core.theme.NovaBeatTheme
import com.novabeat.podcast.ui.components.MiniPlayerBar
import com.novabeat.podcast.ui.screens.HomeScreen
import com.novabeat.podcast.ui.screens.LibraryScreen
import com.novabeat.podcast.ui.screens.MineScreen
import com.novabeat.podcast.ui.screens.PlayerScreen
import com.novabeat.podcast.ui.screens.SearchScreen
import com.novabeat.podcast.ui.screens.ShowDetailScreen
import com.novabeat.podcast.ui.screens.SponsorScreen

@Composable
fun NovaBeatApp(vm: NovaBeatViewModel = viewModel()) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (vm.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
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
                if (showPlayer) PlayerScreen(vm) else MainScaffold(vm, reduced)
            }
        }
    }
}

@Composable
private fun MainScaffold(vm: NovaBeatViewModel, reduced: Boolean) {
    val snackbarHostState = remember { SnackbarHostState() }
    val compact = LocalConfiguration.current.screenWidthDp < 600
    val episode = SampleData.current
    val podcast = SampleData.podcastOf(episode.podcastId)
    val fraction = vm.positionMs.toFloat() / episode.durationMs.toFloat()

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
                MiniPlayerBar(
                    episode = episode,
                    podcast = podcast,
                    isPlaying = vm.isPlaying,
                    fraction = fraction,
                    onExpand = { vm.openPlayer() },
                    onTogglePlay = { vm.togglePlay() },
                    onRewind15 = { vm.skipBy(-15_000L) },
                )
                if (compact) NovaBeatNavigationBar(vm)
            }
        },
    ) { padding ->
        if (compact) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                ScreenHost(vm, reduced)
            }
        } else {
            Row(Modifier.fillMaxSize().padding(padding)) {
                NovaBeatNavigationRail(vm)
                Box(Modifier.weight(1f).fillMaxSize()) {
                    ScreenHost(vm, reduced)
                }
            }
        }
    }
}

@Composable
private fun ScreenHost(vm: NovaBeatViewModel, reduced: Boolean) {
    if (vm.showSponsor) {
        SponsorScreen(vm)
        return
    }
    val detailId = vm.detailPodcastId
    if (detailId != null) {
        ShowDetailScreen(SampleData.podcastOf(detailId), vm)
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
            Destination.HOME -> HomeScreen(vm)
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
    Destination.LIBRARY -> "播客库"
    Destination.MINE -> "我的"
}

private fun Destination.icon(): ImageVector = when (this) {
    Destination.HOME -> Icons.Filled.Home
    Destination.SEARCH -> Icons.Filled.Search
    Destination.LIBRARY -> Icons.Filled.List
    Destination.MINE -> Icons.Filled.Person
}
