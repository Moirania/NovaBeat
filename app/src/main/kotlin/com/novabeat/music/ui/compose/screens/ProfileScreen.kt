package com.novabeat.music.ui.compose.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.novabeat.music.data.remote.BackupMusicApiService
import com.novabeat.music.ui.compose.LyricAnimation
import com.novabeat.music.ui.compose.MusicViewModel
import com.novabeat.music.ui.compose.ProgressAnimation
import com.novabeat.music.ui.compose.ProgressStyle
import com.novabeat.music.ui.compose.UiState
import com.novabeat.music.ui.compose.components.SectionTitle
import com.novabeat.music.ui.compose.theme.ColorPreset
import com.novabeat.music.ui.compose.theme.ThemeMode

private data class Donation(val title: String, val asset: String)

private val donations = listOf(
    Donation("微信收款码", "donations/wechat.png"),
    Donation("支付宝收款码", "donations/alipay.png"),
    Donation("微信赞赏码", "donations/wechatappreciationcode.png")
)

private val quickSeeds = listOf(
    "#006C4C", "#00639B", "#6750A4", "#9C4146", "#8B5000", "#00696F", "#3F51B5", "#C2185B"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(vm: MusicViewModel, ui: UiState) {
    var netease by remember { mutableStateOf(ui.neteaseCookie) }
    var bili by remember { mutableStateOf(ui.biliCookie) }
    var backupBase by remember { mutableStateOf(ui.backupBase) }
    var enlarged by remember { mutableStateOf<Donation?>(null) }
    val context = LocalContext.current

    // 自定义主题：HSV 三滑块
    var hexInput by remember { mutableStateOf(ui.customSeedHex) }
    var hue by remember { mutableFloatStateOf(0f) }
    var sat by remember { mutableFloatStateOf(0.6f) }
    var value by remember { mutableFloatStateOf(0.5f) }
    val hsv = remember { FloatArray(3) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        runCatching {
            android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(ui.customSeedHex), hsv)
            hue = hsv[0]; sat = hsv[1]; value = hsv[2]
        }
    }
    val previewColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))
    val previewHex = "#%06X".format(previewColor.toArgb() and 0xFFFFFF)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // ---------- 外观与主题 ----------
        SectionTitle("外观与主题", "${ColorPreset.entries.size} 套配色")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                Text("明暗模式", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(selected = ui.themeMode == mode,
                            onClick = { vm.setThemeMode(mode) }, label = { Text(mode.label) })
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("配色方案（两列）", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                // 两列网格，避免在可滚动 Column 里嵌套 LazyVerticalGrid 造成高度冲突
                ColorPreset.entries.toList().chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { preset ->
                            Row(
                                Modifier.weight(1f).padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (ui.colorPreset == preset)
                                            MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    )
                                    .clickable { vm.setColorPreset(preset) }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(26.dp).clip(CircleShape)
                                    .background(if (preset == ColorPreset.CUSTOM) previewColor else preset.seed))
                                Spacer(Modifier.width(8.dp))
                                Text(preset.label, style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface)
                                if (ui.colorPreset == preset) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Default.Check, null, Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("自定义主题色", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))
                        .background(previewColor))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(previewHex, style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("拖动下方滑块实时预览", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                SliderLabel("色相", "${hue.toInt()}°")
                Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                SliderLabel("饱和度", "${(sat * 100).toInt()}%")
                Slider(value = sat, onValueChange = { sat = it }, valueRange = 0f..1f)
                SliderLabel("明度", "${(value * 100).toInt()}%")
                Slider(value = value, onValueChange = { value = it }, valueRange = 0.15f..1f)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickSeeds.forEach { h ->
                        Box(Modifier.size(30.dp).clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor(h)))
                            .clickable {
                                hexInput = h
                                android.graphics.Color.colorToHSV(
                                    android.graphics.Color.parseColor(h), hsv
                                )
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                vm.setCustomSeed(h)
                            })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = hexInput, onValueChange = { hexInput = it },
                    label = { Text("HEX 色值（#RRGGBB）") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    val typed = hexInput.trim()
                    vm.setCustomSeed(
                        if (typed.matches(Regex("#[0-9a-fA-F]{6}"))) typed else previewHex
                    )
                }, Modifier.fillMaxWidth()) {
                    Text("应用自定义配色")
                }
                Text("也可直接点上方色板，或输入 HEX 后手动应用",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))

                Spacer(Modifier.height(12.dp))
                SettingSwitch("纯黑背景（深色模式下）", ui.pureBlack, vm::setPureBlack)
                SettingSwitch("动态取色（Android 12+ 取壁纸颜色）", ui.dynamicColor, vm::setDynamicColor)
            }
        }

        // ---------- 播放动效预设 ----------
        SectionTitle("播放与动效")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                PresetRow("进度条外观", ProgressStyle.entries.map { it.label to it.name },
                    ui.progressStyle.name) { vm.setProgressStyle(ProgressStyle.valueOf(it)) }
                PresetRow("进度条动画", ProgressAnimation.entries.map { it.label to it.name },
                    ui.progressAnimation.name) { vm.setProgressAnimation(ProgressAnimation.valueOf(it)) }
                PresetRow("歌词动画", LyricAnimation.entries.map { it.label to it.name },
                    ui.lyricAnimation.name) { vm.setLyricAnimation(LyricAnimation.valueOf(it)) }
                Text("全屏播放器底部也能一键循环切换这些预设；进度条拖动已改为松手才跳转",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }

        // ---------- 备用音源 ----------
        SectionTitle("备用音源（你提供的 diang 协议）")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                Text("搜索页选「备用」后可切平台；主音源解析失败时自动兜底",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BackupMusicApiService.Platform.entries.forEach { p ->
                        FilterChip(selected = ui.backupPlatform == p,
                            onClick = { vm.setBackupPlatform(p) }, label = { Text(p.label) })
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = backupBase, onValueChange = { backupBase = it },
                    label = { Text("API 地址") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setBackupBase(backupBase) }, Modifier.weight(1f)) {
                        Text("保存地址")
                    }
                    TextButton(onClick = {
                        backupBase = BackupMusicApiService.DEFAULT_BASE
                        vm.setBackupBase(backupBase)
                    }) { Text("恢复默认") }
                }
                SettingSwitch("主音源失败时自动切换备用音源", ui.autoFallback, vm::setAutoFallback)
                Text("该服务为第三方 HTTP 接口，可用性由服务方决定；应用只做客户端解析",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }

        // ---------- 赞助 ----------
        SectionTitle("支持作者")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Favorite, null, tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("如果 NovaBeat 帮到了你，可以请作者喝杯咖啡",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    donations.forEach { d ->
                        val bitmap = remember(d.asset) {
                            runCatching { BitmapFactory.decodeStream(context.assets.open(d.asset)) }.getOrNull()
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            bitmap?.let { bmp ->
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = d.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(10.dp))
                                        .background(Color.White).clickable { enlarged = d })
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(d.title, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("点击收款码可放大 · 图片来自应用内置 assets，不联网",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---------- 凭据 ----------
        SectionTitle("音源凭据（可选）")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "两个音源都能匿名使用。填 Cookie 只用于提升可用率：\n" +
                        "· 网易云：登录后可取更高码率与部分 VIP 曲目\n" +
                        "· B站：SESSDATA 可解锁高码率音轨\n" +
                        "凭据仅存本机，保存后下一次请求立即生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = netease, onValueChange = { netease = it },
                    label = { Text("网易云 Cookie") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = bili, onValueChange = { bili = it },
                    label = { Text("B站 Cookie / SESSDATA") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, visualTransformation = PasswordVisualTransformation())
                Spacer(Modifier.height(12.dp))
                Button(onClick = { vm.saveCredentials(netease, bili) }, Modifier.fillMaxWidth()) {
                    Text("保存到本机")
                }
            }
        }

        SectionTitle("关于")
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.padding(16.dp)) {
                Text("NovaBeat 26.4.0", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                Text(
                    "· 固定签名，后续版本可直接覆盖安装\n" +
                        "· 网易云封面多通道补齐 + 备用音源 cover 兜底\n" +
                        "· 最近播放 / 播放队列本地持久化\n" +
                        "· 本地音乐扫描修复（补 READ_EXTERNAL_STORAGE 声明）\n" +
                        "· 6 种进度条外观 × 5 种动画、6 种歌词动画\n" +
                        "· 倍速 / 循环 / 随机、官方歌词\n" +
                        "· 备用音源：你提供的 diang 协议（QQ / 网易 / 酷狗）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    enlarged?.let { d ->
        val bitmap = remember(d.asset) {
            runCatching { BitmapFactory.decodeStream(context.assets.open(d.asset)) }.getOrNull()
        }
        Dialog(onDismissRequest = { enlarged = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black),
                contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    bitmap?.let { bmp ->
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = d.title,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                                .clip(RoundedCornerShape(12.dp)))
                    }
                    TextButton(onClick = { enlarged = null }) {
                        Text("点击关闭", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderLabel(text: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Text(title, style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (label, name) ->
            FilterChip(selected = selected == name,
                onClick = { onSelect(name) }, label = { Text(label) })
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
