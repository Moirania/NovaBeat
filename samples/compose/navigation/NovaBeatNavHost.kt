package com.novabeat.music.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.novabeat.music.R
import com.novabeat.music.ui.theme.NovaBeatSpacing

/**
 * 自适应导航骨架，替代 activity_main.xml 里的 TabLayout + ViewPager2。
 *
 * 反模式依据：skills/material-design-3-ui/references/anti-patterns.md
 * 「Tabs used for unrelated top-level destinations」—— 播放器 / 音乐库 / 搜索 /
 * 均衡器是互不相关的顶层目的地，不应塞进 tab。
 *
 * 断点：compact < 600dp → NavigationBar；600–1200dp → NavigationRail；
 * ≥ 1200dp → PermanentNavigationDrawer。生产环境建议改用
 * androidx.compose.material3.adaptive 的 currentWindowAdaptiveInfo() / WindowSizeClass，
 * 这里用 BoxWithConstraints 是为了让骨架在最小依赖集下即可编译。
 *
 * 目的地顺序在所有断点保持一致，切换导航形态时不丢失任何主要操作。
 */
private const val MEDIUM_BREAKPOINT_DP = 600
private const val LARGE_BREAKPOINT_DP = 1200

data class NovaBeatDestination(
    val label: String,
    @DrawableRes val iconRes: Int,
)

@Composable
private fun rememberDestinations(): List<NovaBeatDestination> = listOf(
    NovaBeatDestination(stringResource(R.string.nav_player), R.drawable.ic_queue_music),
    NovaBeatDestination(stringResource(R.string.nav_library), R.drawable.ic_library_music),
    NovaBeatDestination(stringResource(R.string.nav_search), R.drawable.ic_search),
    NovaBeatDestination(stringResource(R.string.nav_equalizer), R.drawable.ic_equalizer),
)

@Composable
fun NovaBeatAppShell(
    modifier: Modifier = Modifier,
    content: @Composable (destinationIndex: Int, innerPadding: PaddingValues) -> Unit,
) {
    val destinations = rememberDestinations()
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        when {
            maxWidth.value < MEDIUM_BREAKPOINT_DP.toFloat() -> {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            destinations.forEachIndexed { index, destination ->
                                NavigationBarItem(
                                    selected = selectedIndex == index,
                                    onClick = { selectedIndex = index },
                                    icon = { DestinationIcon(destination) },
                                    label = { Text(destination.label) },
                                    alwaysShowLabel = true,
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    content(selectedIndex, innerPadding)
                }
            }

            maxWidth.value < LARGE_BREAKPOINT_DP.toFloat() -> {
                Row(Modifier.fillMaxSize()) {
                    NavigationRail {
                        Spacer(Modifier.height(NovaBeatSpacing.s))
                        destinations.forEachIndexed { index, destination ->
                            NavigationRailItem(
                                selected = selectedIndex == index,
                                onClick = { selectedIndex = index },
                                icon = { DestinationIcon(destination) },
                                label = { Text(destination.label) },
                                alwaysShowLabel = true,
                            )
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        content(selectedIndex, PaddingValues(NovaBeatSpacing.m))
                    }
                }
            }

            else -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet {
                            Spacer(Modifier.height(NovaBeatSpacing.m))
                            destinations.forEachIndexed { index, destination ->
                                NavigationDrawerItem(
                                    label = { Text(destination.label) },
                                    icon = { DestinationIcon(destination) },
                                    selected = selectedIndex == index,
                                    onClick = { selectedIndex = index },
                                    modifier = Modifier.padding(horizontal = NovaBeatSpacing.s),
                                )
                            }
                        }
                    },
                ) {
                    content(selectedIndex, PaddingValues(NovaBeatSpacing.l))
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(destination: NovaBeatDestination) {
    Icon(
        painter = painterResource(destination.iconRes),
        // 图标随文字标签一起出现时仅作装饰，不重复朗读标签。
        contentDescription = null,
        modifier = Modifier.padding(NovaBeatSpacing.xs),
    )
}
