package com.novabeat.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.theme.NovaBeatDimens
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.ui.NovaBeatViewModel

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

        item { GroupTitle("音源") }
        item {
            SettingField(
                label = "网易云 Cookie（可选）",
                value = vm.neteaseCookie,
                hint = "仅保存在本机，用于提高可用率；不内置任何账号",
                onValueChange = { vm.updateNeteaseCookie(it) },
            )
        }
        item {
            SettingField(
                label = "哔哩哔哩 SESSDATA（可选）",
                value = vm.biliCookie,
                hint = "填写后可获取更高码率音频流",
                onValueChange = { vm.updateBiliCookie(it) },
            )
        }
        item {
            SettingField(
                label = "备用音源接口地址",
                value = vm.backupBase,
                hint = "默认 http://qqfun.cn/api/",
                onValueChange = { vm.updateBackupBase(it) },
            )
        }
        item { BackupPlatformRow(vm) }
        item {
            Text(
                "四个音源：本地音乐、网易云、哔哩哔哩、备用音源。在线内容遵循平台规则，不提供密钥或规避限制的方案。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        item { GroupTitle("外观") }
        item { ThemeChoice("跟随系统", vm.themeMode == ThemeMode.SYSTEM) { vm.updateThemeMode(ThemeMode.SYSTEM) } }
        item { ThemeChoice("深色", vm.themeMode == ThemeMode.DARK) { vm.updateThemeMode(ThemeMode.DARK) } }
        item { ThemeChoice("浅色", vm.themeMode == ThemeMode.LIGHT) { vm.updateThemeMode(ThemeMode.LIGHT) } }

        item { GroupTitle("动效") }
        item {
            SettingSwitch(
                title = "减弱动态效果",
                summary = "开启后非必要动画退化为即时状态切换",
                checked = vm.reduceMotionByUser,
                onCheckedChange = { vm.updateReduceMotionByUser(it) },
            )
        }

        item { GroupTitle("关于与支持") }
        item {
            SettingAction(
                title = "支持作者",
                summary = "支付宝、微信与微信赞赏码，点开可放大",
            ) { vm.openSponsor() }
        }
        item {
            SettingAction(
                title = "关于 NovaBeat",
                summary = "26.8.0 · 四音源音乐播放器 · 固定签名",
            ) { vm.showInfo("NovaBeat 26.8.0，本地 / 网易云 / 哔哩哔哩 / 备用音源") }
        }

        item {
            Text(
                "设计稿与十类合规预检见仓库 docs 目录。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun BackupPlatformRow(vm: NovaBeatViewModel) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = NovaBeatDimens.TouchTarget)
            .clickable(role = Role.Button, onClick = { expanded = true }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("备用音源平台", style = MaterialTheme.typography.bodyLarge)
            Text(
                vm.backupPlatform.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BackupMusicApiService.Platform.entries.forEach { platform ->
                DropdownMenuItem(
                    text = { Text(platform.label) },
                    onClick = {
                        vm.updateBackupPlatform(platform)
                        expanded = false
                    },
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

@Composable
private fun SettingField(
    label: String,
    value: String,
    hint: String,
    onValueChange: (String) -> Unit,
) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(hint, style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = MaterialTheme.colorScheme.primary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}
