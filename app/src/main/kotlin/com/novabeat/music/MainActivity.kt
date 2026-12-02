package com.novabeat.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novabeat.music.ui.theme.NovaBeatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NovaBeatTheme { ExpressiveProbeScreen() }
        }
    }
}

/**
 * 工具链探针：同时验证 MaterialExpressiveTheme、8 档 Shapes、
 * MotionScheme、强调排版槽位、Flexible AppBar、ShortNavigationBar、
 * FloatingToolbar、LoadingIndicator 与 Slider 在 1.5.0 线上确实可编译。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveProbeScreen() {
    var selected by remember { mutableIntStateOf(0) }
    var sliderValue by remember { mutableFloatStateOf(0.45f) }
    val motion = MaterialTheme.motionScheme

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        topBar = {
            MediumFlexibleTopAppBar(
                title = { Text("NovaBeat") },
                subtitle = { Text("Material 3 Expressive") },
                actions = {
                    IconButton(onClick = {}) {
                        Icon(Icons.Filled.Search, contentDescription = "搜索")
                    }
                },
            )
        },
        bottomBar = {
            ShortNavigationBar {
                listOf("首页", "发现", "播客", "音乐库").forEachIndexed { index, label ->
                    ShortNavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = {
                            Icon(
                                when (index) {
                                    0 -> Icons.Filled.Home
                                    1 -> Icons.Filled.Search
                                    2 -> Icons.Filled.Favorite
                                    else -> Icons.Filled.Person
                                },
                                contentDescription = null,
                            )
                        },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                " expressive 排版 ",
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "空间弹簧规格：${motion.fastSpatialSpec<Float>()::class.java.simpleName}",
                style = MaterialTheme.typography.bodyMedium,
            )
            LoadingIndicator(progress = { 0.45f })
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalFloatingToolbar(expanded = true) {
                IconButton(onClick = {}) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "播放")
                }
                IconButton(onClick = {}) {
                    Icon(Icons.Filled.Add, contentDescription = "添加")
                }
                Button(onClick = {}) { Text("试听") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("形状档位", style = MaterialTheme.typography.labelLarge)
                Text(
                    listOf(
                        MaterialTheme.shapes.extraSmall,
                        MaterialTheme.shapes.largeIncreased,
                        MaterialTheme.shapes.extraExtraLarge,
                    ).size.toString(),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
