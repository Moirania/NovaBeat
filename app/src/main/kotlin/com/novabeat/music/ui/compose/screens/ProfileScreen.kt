package com.novabeat.music.ui.compose.screens

/*
 * 我的 / 设置。独立开关用 Switch，互斥单选用 RadioButton，筛选/模式用 FilterChip；
 * 不再把设置项塞进卡片堆里。新增：下载存储位置、按歌名自动匹配歌词、动效预设。
 */
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.novabeat.music.R
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.download.DownloadLocation
import com.novabeat.music.ui.compose.LyricAnimation
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.ProgressAnimation
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.SectionHeader
import com.novabeat.music.ui.compose.theme.AppShape
import com.novabeat.music.ui.compose.theme.ColorPreset
import com.novabeat.music.ui.compose.theme.Spacing
import com.novabeat.music.ui.compose.theme.ThemeMode
import java.util.Locale

@Composable
fun ProfileScreen(vm: MusicViewModel, ui: UiState) {
    var netease by remember { mutableStateOf(ui.neteaseCookie) }
    var bili by remember { mutableStateOf(ui.biliCookie) }
    var backupBase by remember { mutableStateOf(ui.backupBase) }
    var hexInput by remember { mutableStateOf(ui.customSeedHex) }
    var hsv by remember {
        val arr = FloatArray(3)
        AndroidColor.colorToHSV(AndroidColor.parseColor(ui.customSeedHex), arr)
        mutableStateOf(arr)
    }
    var sponsorImage by remember { mutableStateOf<Int?>(null) }
    val downloadLocation by vm.downloadLocation.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = Spacing.xl)) {
        item { SectionHeader("外观") }
        item {
            Column(Modifier.padding(horizontal = Spacing.page)) {
                Text("主题模式", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(selected = ui.themeMode == mode,
                            onClick = { vm.setThemeMode(mode) }, label = { Text(mode.label) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(Spacing.m)) }
        item {
            Text("配色方案", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.page))
        }
        item {
            val presets = ColorPreset.entries.filter { it != ColorPreset.CUSTOM }
            Column(Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s)) {
                presets.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        row.forEach { preset ->
                            PresetTile(
                                label = preset.label, color = preset.seed,
                                selected = ui.colorPreset == preset,
                                modifier = Modifier.weight(1f),
                                onClick = { vm.setColorPreset(preset) }
                            )
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(Spacing.s))
                }
            }
        }
        item {
            SettingSwitch("纯黑背景（深色模式）", ui.pureBlack, vm::setPureBlack)
            SettingSwitch("动态取色（Android 12+）", ui.dynamicColor, vm::setDynamicColor)
        }
        item {
            Column(Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s)) {
                Text("自定义主题色", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.s))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(AppShape.coverSmall)
                        .background(Color(AndroidColor.HSVToColor(hsv))))
                    Spacer(Modifier.width(Spacing.m))
                    Text("色相 H", style = MaterialTheme.typography.labelMedium)
                    Slider(value = hsv[0], onValueChange = { v ->
                        val next = hsv.copyOf().also { a -> a[0] = v }
                        hsv = next
                        applyHsv(vm, next) { hexInput = it }
                    }, valueRange = 0f..360f, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("饱和 S", style = MaterialTheme.typography.labelMedium)
                    Slider(value = hsv[1], onValueChange = { v ->
                        val next = hsv.copyOf().also { a -> a[1] = v }
                        hsv = next
                        applyHsv(vm, next) { hexInput = it }
                    }, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("明度 V", style = MaterialTheme.typography.labelMedium)
                    Slider(value = hsv[2], onValueChange = { v ->
                        val next = hsv.copyOf().also { a -> a[2] = v }
                        hsv = next
                        applyHsv(vm, next) { hexInput = it }
                    }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = {
                        hexInput = it
                        if (it.matches(Regex("#[0-9a-fA-F]{6}"))) vm.setCustomSeed(it)
                    },
                    label = { Text("HEX 色值") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item { SectionHeader("播放与歌词") }
        item {
            SettingSwitch(
                "按歌名自动匹配歌词",
                ui.autoMatchLyrics,
                vm::setAutoMatchLyrics,
                "关闭后，只有音源自带歌词的歌曲才显示歌词；可避免近似匹配配错版本"
            )
        }
        item {
            SettingSwitch("主音源失败时自动切换备用音源", ui.autoFallback, vm::setAutoFallback)
        }
        item { PresetSelector("进度条外观", ProgressStyle.entries.map { it.name to it.label },
            ui.progressStyle.name) { vm.setProgressStyle(ProgressStyle.valueOf(it)) } }
        item { PresetSelector("进度条动效", ProgressAnimation.entries.map { it.name to it.label },
            ui.progressAnimation.name) { vm.setProgressAnimation(ProgressAnimation.valueOf(it)) } }
        item { PresetSelector("歌词动效", LyricAnimation.entries.map { it.name to it.label },
            ui.lyricAnimation.name) { vm.setLyricAnimation(LyricAnimation.valueOf(it)) } }
        item {
            Text(
                if (ui.reduceMotion) "系统已开启「减弱动态效果」，非必要动画已自动关闭"
                else "动画只在播放时运行；暂停、静态预设或系统减弱动效时零刷新",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s)
            )
        }

        item { SectionHeader("下载") }
        item {
            Column(Modifier.padding(horizontal = Spacing.page)) {
                Text("存储位置", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.s))
                DownloadLocation.entries.forEach { loc ->
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.setDownloadLocation(loc) }
                            .padding(vertical = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = downloadLocation == loc,
                            onClick = { vm.setDownloadLocation(loc) })
                        Column(Modifier.weight(1f)) {
                            Text(loc.label, style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(loc.hint, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("切换只对之后的下载生效，已有文件不受影响",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item { SectionHeader("备用音源") }
        item {
            Column(Modifier.padding(horizontal = Spacing.page)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    BackupMusicApiService.Platform.entries.forEach { p ->
                        FilterChip(selected = ui.backupPlatform == p,
                            onClick = { vm.setBackupPlatform(p) }, label = { Text(p.label) })
                    }
                }
                Spacer(Modifier.height(Spacing.s))
                OutlinedTextField(value = backupBase, onValueChange = { backupBase = it },
                    label = { Text("API 地址") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Spacing.s))
                Button(onClick = { vm.setBackupBase(backupBase) }) { Text("保存地址") }
            }
        }

        item { SectionHeader("账号凭据（仅存本机）") }
        item {
            Column(Modifier.padding(horizontal = Spacing.page)) {
                OutlinedTextField(value = netease, onValueChange = { netease = it },
                    label = { Text("网易云 Cookie") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Spacing.s))
                OutlinedTextField(value = bili, onValueChange = { bili = it },
                    label = { Text("B 站 SESSDATA / Cookie") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Spacing.s))
                Button(onClick = { vm.saveCredentials(netease, bili) }, Modifier.fillMaxWidth()) {
                    Text("保存")
                }
            }
        }

        item { SectionHeader("支持作者") }
        item {
            Column(Modifier.padding(horizontal = Spacing.page)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    TextButton(onClick = { sponsorImage = R.drawable.wechatpay }) { Text("微信") }
                    TextButton(onClick = { sponsorImage = R.drawable.alipay }) { Text("支付宝") }
                    TextButton(onClick = { sponsorImage = R.drawable.wechatappreciationcode }) { Text("赞赏码") }
                }
                Text("收款码图片来自仓库历史资源，点按可放大查看",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item { SectionHeader("关于") }
        item {
            Text(
                "NovaBeat 26.6.0 · Jetpack Compose + Material 3 Expressive\n" +
                    "界面与动效规则参考 hamen/material-3-skill 与 skydashnet/material-design-3-ui-skill；" +
                    "下载仅保存已可播放的直链，不绕过会员、DRM 或地区限制。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.page, vertical = Spacing.s)
            )
        }
    }

    sponsorImage?.let { res ->
        Dialog(onDismissRequest = { sponsorImage = null }) {
            Box(
                Modifier.fillMaxWidth().padding(Spacing.l)
                    .clip(AppShape.card)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { sponsorImage = null },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(res), contentDescription = "收款码，点按关闭",
                    modifier = Modifier.fillMaxWidth().padding(Spacing.m),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

private fun applyHsv(vm: MusicViewModel, hsv: FloatArray, onHex: (String) -> Unit) {
    val argb = AndroidColor.HSVToColor(hsv)
    val hex = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
    onHex(hex)
    vm.setCustomSeed(hex)
}

@Composable
private fun PresetTile(
    label: String, color: Color, selected: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Row(
        modifier
            .clip(AppShape.group)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClickLabel = label) { onClick() }
            .padding(Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(24.dp).clip(AppShape.coverSmall).background(color))
        Spacer(Modifier.width(Spacing.s))
        Text(label, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, "已选中",
            Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun PresetSelector(title: String, options: List<Pair<String, String>>,
                           selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.page, vertical = Spacing.xs)) {
        Text(title, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.s))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            options.forEach { (name, label) ->
                item {
                    FilterChip(selected = selected == name, onClick = { onSelect(name) },
                        label = { Text(label) })
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit,
                           hint: String? = null) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }
            .padding(horizontal = Spacing.page, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
