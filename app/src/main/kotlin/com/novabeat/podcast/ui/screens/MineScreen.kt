package com.novabeat.podcast.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novabeat.podcast.core.model.ThemeMode
import com.novabeat.podcast.core.theme.NovaBeatDimens
import com.novabeat.podcast.ui.NovaBeatViewModel

@Composable
fun MineScreen(vm: NovaBeatViewModel, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = NovaBeatDimens.PagePadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Text(
                "我的",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }

        item { GroupTitle("外观") }
        item {
            ThemeChoice("跟随系统", vm.themeMode == ThemeMode.SYSTEM) {
                vm.updateThemeMode(ThemeMode.SYSTEM)
            }
        }
        item {
            ThemeChoice("深色", vm.themeMode == ThemeMode.DARK) {
                vm.updateThemeMode(ThemeMode.DARK)
            }
        }
        item {
            ThemeChoice("浅色", vm.themeMode == ThemeMode.LIGHT) {
                vm.updateThemeMode(ThemeMode.LIGHT)
            }
        }

        item { GroupTitle("动效") }
        item {
            SettingSwitch(
                title = "减弱动态效果",
                summary = "开启后所有非必要动画退化为即时状态切换",
                checked = vm.reduceMotionByUser,
                onCheckedChange = { vm.updateReduceMotionByUser(it) },
            )
        }

        item { GroupTitle("下载位置") }
        item {
            SettingRadio("公共音乐目录", vm.downloadToPublic) { vm.updateDownloadToPublic(true) }
        }
        item {
            SettingRadio("应用私有目录", !vm.downloadToPublic) { vm.updateDownloadToPublic(false) }
        }

        item { GroupTitle("内容") }
        item {
            SettingAction(
                title = "订阅源管理",
                summary = "RSS / Atom 与 OPML 导入将在第二阶段接入",
            ) { vm.showInfo("RSS / OPML 订阅将在第二阶段接入") }
        }
        item {
            SettingAction(
                title = "关于 NovaBeat",
                summary = "26.7.0 · 播客界面原型 · 示例数据",
            ) { vm.showInfo("NovaBeat 26.7.0，第一阶段可交互 UI 原型") }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "设计稿与十类合规预检见仓库 docs 目录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ThemeChoice(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NovaBeatDimens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RadioButton(selected = selected, onClick = onSelect)
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NovaBeatDimens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingRadio(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NovaBeatDimens.TouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RadioButton(selected = selected, onClick = onSelect)
    }
}

@Composable
private fun SettingAction(title: String, summary: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NovaBeatDimens.TouchTarget)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
