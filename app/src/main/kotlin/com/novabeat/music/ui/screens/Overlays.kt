package com.novabeat.music.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.provider.Settings
import android.graphics.BitmapFactory
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.novabeat.music.ui.theme.LocalThemeReveal
import com.novabeat.music.ui.theme.motionEffects
import com.novabeat.music.ui.theme.motionSpatial
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.novabeat.music.service.OemLiveCapsule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.ActionBarSlot
import com.novabeat.music.core.model.PlayerActionBarConfig
import com.novabeat.music.core.model.SeekStyle
import com.novabeat.music.core.model.VideoAspect
import com.novabeat.music.core.model.SourceImportState
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.core.model.ThemePreset
import com.novabeat.music.data.remote.BackupMusicApi
import com.novabeat.music.core.model.LyricAlign
import com.novabeat.music.core.model.LyricAnimation
import com.novabeat.music.data.settings.FontManager
import com.novabeat.music.data.settings.LyricLayout
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.data.settings.UserSettings
import com.novabeat.music.ui.components.WrapRow
import com.novabeat.music.core.log.AppLog
import com.novabeat.music.ui.MfTestState
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.QrKind
import com.novabeat.music.ui.components.TrackRow
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.VolumeUp

/** M3E 8.1 间距 token：设置页只用这些档位，不出现例外值。 */
private object Spacing {
    val space50 = 4.dp
    val space100 = 8.dp
    val space150 = 12.dp
    val space200 = 16.dp
}

/** M3E 8.2 页边距：Compact 16dp，Medium 及以上 24dp；Expanded 以上内容限宽 640dp。 */
private const val COMPACT_PAGE_MARGIN = 16
private const val MEDIUM_PAGE_MARGIN = 24
private const val EXPANDED_CONTENT_MAX = 640

/** 两级目录：6 个大类收纳 20 组，默认全收起，一次只展开一类（设计决策，非 M3E token）。 */
private val SETTINGS_CATEGORIES: List<Pair<String, List<String>>> = listOf(
    "界面与个性化" to listOf("个人资料", "外观", "全局字体与歌词跳转"),
    "播放与歌词" to listOf("播放页与歌词", "播放页快捷按钮栏", "B站播放", "系统媒体卡片 / 流体云"),
    "音源与账号" to listOf("账号登录（扫码）", "YouTube Music 登录", "自建音乐服务器（Subsonic / Navidrome）", "音源配置", "自定义音源与本地文件", "星光音源 · MusicFree 插件", "插件用户变量", "洛雪 / LX 脚本音源"),
    "曲库与列表" to listOf("媒体库文件夹", "歌曲列表与推荐池", "B站 BV 号 / 收藏夹导入"),
    "诊断与调试" to listOf("连接测试与调试日志"),
    "关于与反馈" to listOf("关于"),
)

private fun seedColor(hex: String): Color = runCatching {
    val t = hex.removePrefix("#")
    if (t.length == 6) Color((0xFF000000L or t.toLong(16)).toInt())
    else if (t.length == 8) Color(t.toLong(16).toInt())
    else Color(0xFF6750A4)
}.getOrDefault(Color(0xFF6750A4))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    vm: NovaBeatViewModel,
    onDismiss: () -> Unit,
    onSponsor: () -> Unit,
    snackHost: SnackbarHostState,
) {
    val s by vm.settings.collectAsState()
    val context = LocalContext.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val pageMarginDp = if (screenWidthDp >= 600) MEDIUM_PAGE_MARGIN.dp else COMPACT_PAGE_MARGIN.dp
    val sheetHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).coerceAtMost(760f).dp
    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.setAvatarUri(it.toString())
        }
    }
    // 媒体库文件夹：SAF 目录树 + 持久授权，扫描时只遍历用户选中的目录。
    // 用户导入的公开音源配置（.json 严格 JSON / .js 声明式配置）与本机音频文件。
    // MIME 用单值 */*：混合 MIME 在部分系统文件管理器里只按首项过滤，.js 会选不中。
    val sourceConfigLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }.orEmpty()
        }.getOrDefault(uri.lastPathSegment.orEmpty())
        vm.importCustomSourceFromUri(uri, name)
    }
    val localAudioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.importLocalFiles(uris)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            vm.addLibraryFolder(it.toString())
        }
    }
    // 手风琴目录：默认全收起，首屏只有 6 行大类；一次只展开一类。
    var expandedCategory by remember { mutableStateOf<String?>(null) }
    var showAddSource by remember { mutableStateOf(false) }
    var showPasteIndex by remember { mutableStateOf(false) }
    var pasteIndex by remember { mutableStateOf("") }
    // 全局调试日志导出：用户主动选路径，应用不自动上传任何内容。
    val logExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri?.let { vm.exportDebugLog(it) }
    }
    // 自定义歌词字体：只接受 .ttf / .otf，复制进应用私有目录。
    val fontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }.orEmpty()
        }.getOrDefault(uri.lastPathSegment.orEmpty())
        vm.importFont(uri, name)
    }
    // YouTube Music 网页登录：用户在内嵌 WebView 里完成登录后，读取该域 Cookie 存本机。
    var showYtWeb by remember { mutableStateOf(false) }
    var ytCookieInput by remember { mutableStateOf("") }
    var newSourceName by remember { mutableStateOf("") }
    var biliImportInput by remember { mutableStateOf("") }
    var poolKeywords by remember(s.customPoolKeywords) { mutableStateOf(s.customPoolKeywords) }
    var newSourceUrl by remember { mutableStateOf("") }
    var newSourceReferer by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        // 把 SnackbarHost 放进 BottomSheet 自己的窗口里，否则主 Scaffold 的 Snackbar
        // 会被 sheet 完全盖住，设置页里所有反馈看起来都像「没反应」。
        Box(Modifier.fillMaxWidth().height(sheetHeight)) {
            LazyColumn(
            Modifier.fillMaxWidth()
                .widthIn(max = if (screenWidthDp >= 840) EXPANDED_CONTENT_MAX.dp else Dp.Unspecified)
                .fillMaxSize()
                .padding(horizontal = pageMarginDp),
            verticalArrangement = Arrangement.spacedBy(Spacing.space100),
        ) {
            item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("设置", style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        TextButton(onClick = { expandedCategory = null }, enabled = expandedCategory != null) {
                            Text("收起全部")
                        }
                    }
                    Text("共 ${SETTINGS_CATEGORIES.size} 类 · ${SETTINGS_CATEGORIES.sumOf { it.second.size }} 组 · 点开一类查看",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "cat_界面与个性化") {
                SettingsCategoryCard("界面与个性化", 3, expandedCategory == "界面与个性化", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "界面与个性化") null else "界面与个性化"
                }
            }
            if (expandedCategory == "界面与个性化") {
                item(key = "sub_个人资料") { SettingsGroupHeader("个人资料", Modifier.animateItem()) }
            item { ProfileBlock(s, onPick = { avatarLauncher.launch("image/*") }, onClear = { vm.setAvatarUri("") }) }
            item { NameField(s.displayName) { vm.setDisplayName(it) } }
                item(key = "sub_外观") { SettingsGroupHeader("外观", Modifier.animateItem()) }
            items(ThemeMode.entries.toList(), key = { it.name }) { mode ->
                val reveal = LocalThemeReveal.current
                val selected = s.themeMode == mode
                // 选中态容器与文字色走 effects spec：无过冲，减弱动效时 snap()。
                val rowBg by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    motionEffects(), label = "themeModeBg",
                )
                val rowFg by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    motionEffects(), label = "themeModeFg",
                )
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small).background(rowBg)
                        .revealTap(reveal) { vm.setTheme(mode) }
                        .padding(horizontal = Spacing.space100),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(when (mode) { ThemeMode.SYSTEM -> "跟随系统"; ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色" },
                        color = rowFg, modifier = Modifier.weight(1f))
                    RadioButton(selected = selected, onClick = null)
                }
            }
            item { SubLabel("主题配色") }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(ThemePreset.entries.toList(), key = { it.name }) { preset ->
                        val selected = s.customSeed.isBlank() && s.themePreset == preset
                        val reveal = LocalThemeReveal.current
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(64.dp)
                                .revealTap(reveal) {
                                    vm.setCustomSeed(""); vm.setThemePreset(preset)
                                }) {
                            val ring by animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                motionEffects(), label = "presetRing",
                            )
                            Box(Modifier.size(44.dp).clip(CircleShape).background(seedColor(preset.seedHex))
                                .border(2.dp, ring, CircleShape),
                                contentAlignment = Alignment.Center) {
                                // 透明度走 effects spec（无过冲），缩放置走 spatial spec；
                                // 用 graphicsLayer 而非 AnimatedVisibility，避开 ColumnScope 隐式 receiver 歧义。
                                val checkAlpha by animateFloatAsState(
                                    if (selected) 1f else 0f, motionEffects(), label = "presetCheckAlpha",
                                )
                                val checkScale by animateFloatAsState(
                                    if (selected) 1f else 0.6f, motionSpatial(), label = "presetCheckScale",
                                )
                                Icon(Icons.Filled.Check,
                                    contentDescription = if (selected) "已选中" else null,
                                    tint = Color.White,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = checkAlpha
                                        scaleX = checkScale; scaleY = checkScale
                                    })
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(preset.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item { CustomSeedBlock(s) { vm.setCustomSeed(it) } }
            item { SettingToggle("纯黑背景（深色模式）", "深色下背景与表面使用纯黑", s.pureBlack) { vm.setPureBlack(it) } }
            item { SettingToggle("Android Monet 动态取色", "开启后主题预设与自定义色不生效", s.dynamicColor) { vm.setDynamic(it) } }
            item { SettingToggle("减弱动态效果", "非必要动画退化为即时状态", s.reduceMotion) { vm.setReduceMotion(it) } }
                item(key = "sub_全局字体与歌词跳转") { SettingsGroupHeader("全局字体与歌词跳转", Modifier.animateItem()) }
            item {
                SettingToggle("点击歌词跳到对应时间", "点某一行歌词即把进度条跳到该行起始时间；长按仍是复制 / 保存菜单",
                    s.lyricSeekOnTap) { vm.setLyricSeekOnTap(it) }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("全局字体", style = MaterialTheme.typography.titleSmall)
                    Text(if (s.lyricFontName.isBlank()) "当前：系统默认字体"
                    else "当前：${s.lyricFontName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { fontLauncher.launch(FontManager.ACCEPT_MIMES) }) { Text("导入 .ttf / .otf") }
                        if (s.lyricFontPath.isNotBlank()) {
                            TextButton(onClick = { vm.clearLyricFont() }) { Text("恢复默认") }
                        }
                    }
                    Text("作用范围", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = s.fontScope != "LYRIC", onClick = { vm.setFontScope("GLOBAL") },
                            label = { Text("整个应用") })
                        FilterChip(selected = s.fontScope == "LYRIC", onClick = { vm.setFontScope("LYRIC") },
                            label = { Text("仅歌词") })
                    }
                    Text(if (s.fontScope == "LYRIC")
                        "只作用于歌词正文与高亮行，界面仍用系统字体；切换即时生效，无需重启。"
                    else "作用于整套排版字阶（含各页面标题与歌词高亮行）；切换即时生效，无需重启。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("文件存应用私有目录，不上传；损坏文件会被拒绝。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Text("多格式歌词：导入支持 .lrc / .ttml / .vtt / .qrc / .yrc / .krc / 纯文本，"
                    + "导出时可选其中任意格式，文件名后缀与格式一致。QRC / KRC 只解析明文或已解密文本，"
                    + "不提供解密，也不绕过任何保护措施。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
            item(key = "cat_播放与歌词") {
                SettingsCategoryCard("播放与歌词", 4, expandedCategory == "播放与歌词", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "播放与歌词") null else "播放与歌词"
                }
            }
            if (expandedCategory == "播放与歌词") {
                item(key = "sub_播放页与歌词") { SettingsGroupHeader("播放页与歌词", Modifier.animateItem()) }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("封面与歌词显示方式", style = MaterialTheme.typography.titleSmall)
                    Text("并排：封面与歌词同屏；分开：封面与歌词各占一页，由你切换。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = s.lyricLayout == LyricLayout.SIDE_BY_SIDE,
                            onClick = { vm.setLyricLayout(LyricLayout.SIDE_BY_SIDE) },
                            label = { Text("并排") })
                        FilterChip(selected = s.lyricLayout == LyricLayout.SEPARATE,
                            onClick = { vm.setLyricLayout(LyricLayout.SEPARATE) },
                            label = { Text("分开") })
                    }
                }
            }
            item {
                SettingToggle("显示振假名", "JLREQ 行间注：把 TTML Ruby 或手写假名排在基文上方；不自动转换日文",
                    s.showFurigana) { vm.setShowFurigana(it) }
            }
            item {
                SettingToggle("显示拉丁音译", "每行歌词下方加一行音译：中文走拼音、日文假名走罗马字；TTML 音译轨优先。汉字读音不自动推断",
                    s.showRomaji) { vm.setShowRomaji(it) }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("歌词对齐", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LyricAlign.entries.forEach { a ->
                            FilterChip(selected = s.lyricAlign == a, onClick = { vm.setLyricAlign(a) },
                                label = { Text(when (a) {
                                    LyricAlign.START -> "左对齐"; LyricAlign.CENTER -> "居中"; LyricAlign.END -> "右对齐"
                                }) })
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("歌词动画", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LyricAnimation.entries.forEach { a ->
                            FilterChip(selected = s.lyricAnimation == a,
                                onClick = { vm.setLyricAnimation(a) },
                                label = { Text(a.label, maxLines = 1) })
                        }
                    }
                    Text("逐字同步 / 逐字擦亮按音节级时间戳推进；没有逐字时间时退化为整行渐进点亮。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("歌词滚动速度（当前 ${s.lyricScrollMs} ms）", style = MaterialTheme.typography.titleSmall)
                    Text("数值越大滚动越舒缓；0 为即时跳转。觉得快就往右调。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Slider(value = s.lyricScrollMs.toFloat(), onValueChange = { vm.setLyricScrollMs(it.toInt()) },
                        valueRange = 0f..1600f, steps = 15, modifier = Modifier.fillMaxWidth())
                }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("进度条样式", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SeekStyle.entries.toList(), key = { it.name }) { st ->
                            FilterChip(selected = s.seekStyle == st, onClick = { vm.setSeekStyle(st) },
                                label = { Text(st.label, maxLines = 1) })
                        }
                    }
                    Text("胶囊是 Material 3 默认 Slider；波浪、细线与波形柱为自绘形状（自定义表达，非 M3 规范数值）。"
                        + "四种样式都只在松手时跳转一次，不每帧触发播放器。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                SettingToggle("隐藏封面", "无封面或不想显示封面时不占封面列，歌词全宽；也可在播放页「更多」里导入本机图片",
                    s.hideCover) { vm.setHideCover(it) }
            }
            item { SubLabel("歌词文件与标注") }
            item {
                Text("导入 LRC 时会自动过滤正文里的【拼音 / 罗马音】块，避免与逐行拉丁音译重复；「副歌」等中文标注保留。播放页「更多」可导入 7 种格式歌词、复制或按格式导出歌词、导入封面。"
                    + "TTML 支持行级与逐字时间、tts:ruby 四层注音、翻译轨与音译轨。"
                    + "手写注音写法：漢字(かんじ)、漢字《かんじ》、漢字[かんじ]、漢字{かんじ}；"
                    + "假名由你自己写，应用只负责排版，不做自动注音。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
                item(key = "sub_播放页快捷按钮栏") { SettingsGroupHeader("播放页快捷按钮栏", Modifier.animateItem()) }
            item {
                SettingToggle("显示快捷按钮栏", "就是播放页底部那一排：下载 / 加入歌单 / 音量 / 输出设备 / 倍速 / 队列 / 更多",
                    s.actionBarVisible) { vm.setActionBarVisible(it) }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("显示位置", style = MaterialTheme.typography.titleSmall)
                    WrapRow(horizontalGap = 8.dp, verticalGap = 8.dp) {
                        ActionBarSlot.entries.forEach { slot ->
                            FilterChip(selected = PlayerActionBarConfig.slot(s.actionBarSlot) == slot,
                                onClick = { vm.setActionBarSlot(slot) }, label = { Text(slot.label) })
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("显示哪些按钮（按勾选顺序排列）", style = MaterialTheme.typography.titleSmall)
                    WrapRow(horizontalGap = 8.dp, verticalGap = 8.dp) {
                        val chosen = PlayerActionBarConfig.parse(s.actionBarItems)
                        PlayerActionBarConfig.ALL.forEach { a ->
                            val selected = chosen.contains(a)
                            FilterChip(selected = selected, onClick = { vm.toggleActionBarItem(a) },
                                leadingIcon = if (selected) { { Icon(Icons.Filled.Check, contentDescription = null) } } else null,
                                label = { Text(a.label) })
                        }
                    }
                    Text("取消勾选即隐藏该按钮；全部取消时整行自动隐藏。点选顺序决定左右顺序。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { vm.resetActionBarItems() }) { Text("恢复默认七个按钮") }
                }
            }
                item(key = "sub_B站播放") { SettingsGroupHeader("B站播放", Modifier.animateItem()) }
            item { SettingToggle("显示视频画面（音频 + 画面）",
                "关闭时只取 dash.audio 纯音频；开启时优先用合并流，拿不到就拼 dash 的 video+audio，避免黑屏。切换后重新点歌生效。部分高码率仍需 Cookie。",
                s.biliVideoMode) { vm.setBiliVideoMode(it) } }
            item {
                Column(Modifier.fillMaxWidth()) {
                    Text("视频画面比例", style = MaterialTheme.typography.bodyLarge)
                    Text("横屏默认 16:9；竖屏（刷视频那种）稿件自动按 9:16 识别，不拉伸。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VideoAspect.values().forEach { v ->
                            FilterChip(
                                selected = s.videoAspect == v,
                                onClick = { vm.setVideoAspect(v) },
                                label = { Text(v.label) },
                            )
                        }
                    }
                }
            }
            item { Text("搜索框直接输入 BV 号也能展开该视频的全部分 P。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item(key = "sub_系统媒体卡片 / 流体云") { SettingsGroupHeader("系统媒体卡片 / 流体云", Modifier.animateItem()) }
            item {
                val vendor = remember { OemLiveCapsule.detect() }
                SettingToggle("流体云 / 灵动岛 兼容模式",
                    "补全标准媒体会话与通知元数据（进度、计时、封面、常驻），供各厂商系统侧胶囊读取。当前设备：${vendor.label}。${vendor.hint}",
                    s.liveCapsule) { vm.setLiveCapsule(it) }
            }
            }
            item(key = "cat_音源与账号") {
                SettingsCategoryCard("音源与账号", 8, expandedCategory == "音源与账号", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "音源与账号") null else "音源与账号"
                }
            }
            if (expandedCategory == "音源与账号") {
                item(key = "sub_账号登录（扫码）") { SettingsGroupHeader("账号登录（扫码）", Modifier.animateItem()) }
            item {
                Text("扫码登录后 Cookie 只保存在本机，用于按你自己的账号权限取流。"
                    + "登录逻辑移植自 NeriPlayer（GPL-3.0），不上传任何凭据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.startQrLogin(QrKind.NETEASE) }) { Text("网易云扫码登录", maxLines = 1) }
                    Button(onClick = { vm.startQrLogin(QrKind.BILIBILI) }) { Text("B站扫码登录", maxLines = 1) }
                }
            }
            item {
                Text("已登录：" + buildString {
                    if (s.neteaseCookie.isNotBlank()) append("网易云 ")
                    if (s.biliCookie.isNotBlank()) append("B站 ")
                    if (isEmpty()) append("无（可继续手动填 Cookie）")
                }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
                item(key = "sub_YouTube Music 登录") { SettingsGroupHeader("YouTube Music 登录", Modifier.animateItem()) }
            item {
                Text("网页登录后读取该域 Cookie 存本机；也可手动粘贴 Cookie（支持 cookie: 开头的请求头）。"
                    + "Cookie 只用于你自己的账号会话请求，不上传、不写日志。"
                    + "注意：该地区若无法访问 music.youtube.com，此音源不可用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showYtWeb = !showYtWeb }) {
                        Text(if (showYtWeb) "收起网页" else "打开网页登录", maxLines = 1)
                    }
                    if (showYtWeb) {
                        Button(onClick = {
                            val cookie = CookieManager.getInstance()
                                .getCookie("https://music.youtube.com").orEmpty()
                            vm.saveYtWebViewCookie(cookie)
                            showYtWeb = false
                        }) { Text("保存登录状态", maxLines = 1) }
                    }
                }
            }
            if (showYtWeb) {
                item {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(420.dp),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString =
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                                        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = WebViewClient()
                                loadUrl("https://music.youtube.com/")
                            }
                        },
                        update = { },
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = ytCookieInput, onValueChange = { ytCookieInput = it },
                        label = { Text("手动粘贴 Cookie / 请求头") },
                        minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.importYtCookie(ytCookieInput); ytCookieInput = "" }) {
                            Text("导入 Cookie", maxLines = 1)
                        }
                        TextButton(onClick = { vm.setYtCookie("") }) { Text("清除", maxLines = 1) }
                    }
                    Text(if (s.ytCookie.isNotBlank()) "已保存 YouTube Music Cookie（本机）" else "未登录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
                item(key = "sub_自建音乐服务器（Subsonic / Navidrome）") { SettingsGroupHeader("自建音乐服务器（Subsonic / Navidrome）", Modifier.animateItem()) }
            item {
                Text("填自己的服务器地址和账号；检索走 search3、取流走 stream，凭据只发给该地址。"
                    + "NeriPlayer 用的是自研服务器协议，未逐文件移植，这里按公开 Subsonic 协议实现同类能力。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { ServerConfigBlock(s, vm) }
                item(key = "sub_音源配置") { SettingsGroupHeader("音源配置", Modifier.animateItem()) }
            item { Field("网易云 Cookie（可选）", s.neteaseCookie, "仅保存在本机") { vm.setNeteaseCookie(it) } }
            item { Field("哔哩哔哩 SESSDATA（可选）", s.biliCookie, "提高音频码率") { vm.setBiliCookie(it) } }
            item { Field("备用音源接口地址", s.backupBase, "第三方 HTTP 接口") { vm.setBackupBase(it) } }
            item { Text("备用音源平台", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BackupMusicApi.PLATFORMS, key = { it.first }) { (code, label) ->
                        FilterChip(selected = s.backupPlatform == code, onClick = { vm.setBackupPlatform(code) },
                            label = { Text(label, maxLines = 1) })
                    }
                }
            }
                item(key = "sub_自定义音源与本地文件") { SettingsGroupHeader("自定义音源与本地文件", Modifier.animateItem()) }
            if (vm.sourceImport != SourceImportState.IDLE) {
                item { SourceImportProgress(vm.sourceImport) { vm.dismissSourceImport() } }
            }
            item {
                Text("应用不内置未经验证的第三方接口。可导入 .json 严格配置、.js 声明式配置，"
                    + "或洛雪 / LX 音源脚本（见下一节）；也可把本机音频加进曲库。"
                    + "请求由本机直接发出，可用性由服务方决定。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { sourceConfigLauncher.launch(arrayOf("*/*")) }) {
                        Text("导入音源配置", maxLines = 1)
                    }
                    Button(onClick = { localAudioLauncher.launch(arrayOf("audio/*", "*/*")) }) {
                        Text("导入本机音频", maxLines = 1)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.copyText(vm.customSourceTemplate()) }) { Text("复制 JSON 模板") }
                    TextButton(onClick = { showAddSource = !showAddSource }) {
                        Text(if (showAddSource) "收起手动添加" else "手动添加音源")
                    }
                }
            }
            if (showAddSource) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = newSourceName, onValueChange = { newSourceName = it },
                            label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newSourceUrl, onValueChange = { newSourceUrl = it },
                            label = { Text("搜索地址，关键词用 {query} 占位") },
                            placeholder = { Text("https://example.com/search?q={query}") },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newSourceReferer, onValueChange = { newSourceReferer = it },
                            label = { Text("Referer（可选）") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            vm.addCustomSource(newSourceName, newSourceUrl, newSourceReferer)
                            newSourceName = ""; newSourceUrl = ""; newSourceReferer = ""
                            showAddSource = false
                        }) { Text("添加") }
                        Text("默认按 data 数组取 name / singer / pic / music 字段；结构不同请用 .json 或 .js 配置指定路径与字段名。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (vm.customSources.isEmpty()) {
                item {
                    Text("还没有自定义音源。搜索页的「自定义」筛选需要至少一个已导入的配置。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(vm.customSources, key = { it.id }) { src ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(src.search, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { vm.removeCustomSource(src.id) }) { Text("移除") }
                    }
                }
            }
                item(key = "sub_星光音源 · MusicFree 插件") { SettingsGroupHeader("星光音源 · MusicFree 插件", Modifier.animateItem()) }
            item {
                Text("导入公开订阅索引后，插件会同时提供搜索与播放直链；首页「为你推荐」"
                    + "不用手动搜索，进 App 就自动出一批可播曲目。"
                    + "应用只提供导入工具，不内置、不分发任何音源接口。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.mfImport != SourceImportState.IDLE) {
                item { SourceImportProgress(vm.mfImport) { vm.dismissSourceImportMf() } }
            }
            item {
                OutlinedTextField(
                    value = vm.mfSubUrl,
                    onValueChange = { vm.updateMfSubUrl(it) },
                    label = { Text("订阅索引地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.importMfSubscription(vm.mfSubUrl) }) { Text("导入订阅", maxLines = 1) }
                    TextButton(onClick = { vm.openMfAgreement() }) { Text("查看权属声明", maxLines = 1) }
                }
            }
                item(key = "sub_插件用户变量") { SettingsGroupHeader("插件用户变量", Modifier.animateItem()) }
            item {
                Text("WebDAV / Navidrome 这类插件要读服务器地址。每行一条 key=value，"
                    + "保存后重新搜索生效；只存本机，不会写进日志。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                var varsText by remember(vm.mfUserVars) { mutableStateOf(vm.mfUserVars) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = varsText, onValueChange = { varsText = it },
                        label = { Text("例如：url=https://nas.example.com") },
                        minLines = 2, maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = { vm.saveMfUserVars(varsText) }) { Text("保存用户变量") }
                }
            }
                item(key = "sub_洛雪 / LX 脚本音源") { SettingsGroupHeader("洛雪 / LX 脚本音源", Modifier.animateItem()) }
            item {
                Text("导入 .js 音源脚本时，会在隔离的 WebView 运行时里按官方自定义源协议执行："
                    + "脚本只获得「按它指定的 URL 发 HTTP 请求」和本地计算能力，不接触文件、账号或应用内部对象。"
                    + "这类脚本通常只声明 musicUrl（补播放直链），搜索仍由现有音源完成。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = vm.lxConfig.enabled,
                        onClick = { vm.setLxConfig(!vm.lxConfig.enabled, vm.lxConfig.defaultSource, vm.lxConfig.quality) },
                        label = { Text(if (vm.lxConfig.enabled) "已启用脚本音源" else "已停用脚本音源") },
                    )
                    Text("(${vm.lxSources.size} 个脚本)", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("默认平台（歌曲来自其它音源时使用）",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("wy" to "网易", "tx" to "企鹅", "kg" to "酷狗", "kw" to "酷我", "mg" to "咪咕"),
                            key = { it.first }) { (code, label) ->
                            FilterChip(selected = vm.lxConfig.defaultSource == code,
                                onClick = { vm.setLxConfig(vm.lxConfig.enabled, code, vm.lxConfig.quality) },
                                label = { Text(label, maxLines = 1) })
                        }
                    }
                    Text("默认音质", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("128k", "320k", "flac", "flac24bit"), key = { it }) { q ->
                            FilterChip(selected = vm.lxConfig.quality == q,
                                onClick = { vm.setLxConfig(vm.lxConfig.enabled, vm.lxConfig.defaultSource, q) },
                                label = { Text(q, maxLines = 1) })
                        }
                    }
                }
            }
            if (vm.lxSources.isEmpty()) {
                item {
                    Text("还没有脚本音源。点「导入音源配置」选中 .js 文件即可载入；"
                        + "脚本是否可用由它自己的服务端决定，不提供破解付费或绕过地区限制的能力。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(vm.lxSources, key = { it.id }) { src ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${src.name} ${src.version}".trim(),
                                style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text(
                                "来源：${src.sources.values.joinToString("、").ifBlank { "未声明" }}"
                                    + " · 动作：${src.actions.joinToString("、").ifBlank { "无" }}"
                                    + if (src.author.isNotBlank()) " · ${src.author}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        TextButton(onClick = { vm.removeLxSource(src.id) }) { Text("移除") }
                    }
                }
            }
            item { Text("在线内容遵循对应平台规则；应用不提供密钥、规避付费 / DRM / 地区限制的方案。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            item(key = "cat_曲库与列表") {
                SettingsCategoryCard("曲库与列表", 3, expandedCategory == "曲库与列表", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "曲库与列表") null else "曲库与列表"
                }
            }
            if (expandedCategory == "曲库与列表") {
                item(key = "sub_媒体库文件夹") { SettingsGroupHeader("媒体库文件夹", Modifier.animateItem()) }
            item {
                Text("默认扫描全部本地音频。添加文件夹后，只把这些目录作为媒体库，"
                    + "通过系统文件选择器授权，无需存储权限。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Button(onClick = { folderLauncher.launch(null) }) { Text("添加文件夹", maxLines = 1) }
            }
            if (s.libraryFolders.isEmpty()) {
                item { Text("未指定文件夹 · 当前扫描全部本地音频",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(s.libraryFolders, key = { it }) { folder ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(runCatching { Uri.parse(folder).lastPathSegment.orEmpty() }
                                .getOrDefault(folder).ifBlank { "已选目录" },
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                            Text(folder, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.removeLibraryFolder(folder) }) {
                            Icon(Icons.Filled.Close, contentDescription = "移除文件夹")
                        }
                    }
                }
            }
                item(key = "sub_歌曲列表与推荐池") { SettingsGroupHeader("歌曲列表与推荐池", Modifier.animateItem()) }
            item {
                Text("首页「为你推荐」与搜索列表的条数、来源都可以自己定；导入的 BV / 收藏夹曲目会存成本机列表，直接当首页推荐用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("为你推荐条数（当前 ${s.recommendCount} 首）", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 50, 100).forEach { n ->
                            FilterChip(selected = s.recommendCount == n,
                                onClick = { vm.setRecommendCount(n) }, label = { Text("$n 首") })
                        }
                    }
                    Text("搜索每页条数（当前 ${s.pageSize} 首）", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30, 50).forEach { n ->
                            FilterChip(selected = s.pageSize == n,
                                onClick = { vm.setPageSize(n) }, label = { Text("$n") })
                        }
                    }
                    Text("搜索结果一次拉 3 页，底部点「加载更多」逐页展开。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { SettingToggle("自定义推荐池", "用自己勾的音源 + 关键词生成首页推荐，也能把 BV / 收藏夹曲目钉进来",
                s.customPoolEnabled) { vm.setCustomPoolEnabled(it) } }
            if (s.customPoolEnabled) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("发现关键词（每行一个，留空用默认「热门」）", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(value = poolKeywords, onValueChange = { poolKeywords = it },
                            minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("热门\n周杰伦\n日语歌") })
                        Button(onClick = { vm.setCustomPoolKeywords(poolKeywords); vm.refreshRecommendations(force = true, user = true) }) {
                            Text("保存关键词并刷新", maxLines = 1)
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("参与检索的音源", style = MaterialTheme.typography.titleSmall)
                        WrapRow {
                            MusicSource.entries.filter { it != MusicSource.CUSTOM && it != MusicSource.MUSICFREE }
                                .forEach { src ->
                                    FilterChip(selected = src.name in s.customPoolSources,
                                        onClick = { vm.toggleCustomPoolSource(src.name) },
                                        label = { Text(src.label) })
                                }
                        }
                        Text("不选时默认用网易云 + B站。", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                item { SettingToggle("混入本地文件夹曲目", "把媒体库文件夹里的本地歌曲也放进推荐池",
                    s.customPoolLocal) { vm.setCustomPoolLocal(it) } }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("已钉入的本机曲目：${runCatching {
                            org.json.JSONArray(s.customPoolTracksJson).length()
                        }.getOrDefault(0)} 首", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.clearCustomPool() }) { Text("清空", maxLines = 1) }
                    }
                }
            }
                item(key = "sub_B站 BV 号 / 收藏夹导入") { SettingsGroupHeader("B站 BV 号 / 收藏夹导入", Modifier.animateItem()) }
            item {
                Text("粘贴 BV 号、视频链接、收藏夹链接（带 fid= 或 media_id=）或纯数字收藏夹 ID；"
                    + "多 P 视频会展开成逐 P 列表，勾选后加入推荐池或直接进播放队列。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = biliImportInput, onValueChange = { biliImportInput = it },
                        label = { Text("BV 号 / 收藏夹链接") }, singleLine = true,
                        modifier = Modifier.weight(1f))
                    Button(onClick = { vm.importBiliList(biliImportInput) },
                        enabled = !vm.biliImportBusy) { Text("解析", maxLines = 1) }
                }
            }
            if (vm.biliImportBusy) {
                item { CircularProgressIndicator(modifier = Modifier.padding(12.dp)) }
            }
            if (vm.biliImportResults.isNotEmpty()) {
                items(vm.biliImportResults, key = { it.id }) { t ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = t.id in vm.biliImportSelected,
                            onCheckedChange = { vm.toggleBiliImport(t.id) })
                        Column(Modifier.weight(1f)) {
                            Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium)
                            Text(t.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.addBiliImportToPool() }) { Text("加入推荐池", maxLines = 1) }
                        Button(onClick = { vm.addBiliImportToQueue() }) { Text("加入播放队列", maxLines = 1) }
                    }
                }
            }
            }
            item(key = "cat_诊断与调试") {
                SettingsCategoryCard("诊断与调试", 1, expandedCategory == "诊断与调试", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "诊断与调试") null else "诊断与调试"
                }
            }
            if (expandedCategory == "诊断与调试") {
                item(key = "sub_连接测试与调试日志") { SettingsGroupHeader("连接测试与调试日志", Modifier.animateItem()) }
            item {
                Text("搜不到歌时先跑一次连接测试，会逐段检查索引、脚本下载、运行时装载与 search 结果；"
                    + "完整过程可导出 .log 文件发回定位。日志不含账号、Cookie 与完整直链。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testMfConnections() }) { Text("连接测试", maxLines = 1) }
                    TextButton(onClick = {
                        logExportLauncher.launch(AppLog.exportName())
                    }) { Text("导出 .log", maxLines = 1) }
                    TextButton(onClick = { vm.clearDebugLog() }) { Text("清空", maxLines = 1) }
                }
            }
            if (vm.mfTest != MfTestState.IDLE || vm.mfTest.lines.isNotEmpty()) {
                item { MfTestCard(vm.mfTest) { vm.dismissMfTest() } }
            }
            item {
                TextButton(onClick = { showPasteIndex = !showPasteIndex }) {
                    Text(if (showPasteIndex) "收起手动粘贴" else "站点打不开？手动粘贴索引内容", maxLines = 1)
                }
            }
            if (showPasteIndex) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = pasteIndex, onValueChange = { pasteIndex = it },
                            label = { Text("plugins.json 内容") },
                            minLines = 3, maxLines = 8,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(onClick = { vm.importMfIndexText(pasteIndex) }) { Text("解析并导入插件") }
                        Text("索引里的脚本地址仍由本机直接下载；若站点有防盗链，可先只装能下载的插件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text("已安装 ${vm.mfPlugins.size} 个插件 · 搜索页可切到「插件」音源",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            if (vm.mfPlugins.isEmpty()) {
                item {
                    Text("还没有插件。点「导入订阅」或在首次弹窗里同意权属声明即可自动安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(vm.mfPlugins, key = { it.id }) { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${p.name} ${p.version}".trim(),
                                style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text("动作：${p.methods.joinToString("、").ifBlank { "无" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Switch(checked = p.enabled,
                            onCheckedChange = { vm.toggleMfPlugin(p.id, it) })
                        TextButton(onClick = { vm.removeMfPlugin(p.id) }) { Text("移除") }
                    }
                }
            }
            }
            item(key = "cat_关于与反馈") {
                SettingsCategoryCard("关于与反馈", 1, expandedCategory == "关于与反馈", Modifier.animateItem()) {
                    expandedCategory = if (expandedCategory == "关于与反馈") null else "关于与反馈"
                }
            }
            if (expandedCategory == "关于与反馈") {
                item(key = "sub_关于") { SettingsGroupHeader("关于", Modifier.animateItem()) }
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = { onDismiss(); vm.openWelcomeNotice() }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("开源声明与反馈群", modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = { onDismiss(); onSponsor() }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("支持作者", modifier = Modifier.weight(1f))
                }
            }
            item {
                val ver = remember { runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                }.getOrDefault("") }
                Text("NekoTune $ver · Material 3 Expressive",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Text("本产品使用了 NeriPlayer 的登录源码（GPL-3.0）。"
                    + "项目：https://github.com/cwuom/NeriPlayer · 原作者：cwuom / ouom。"
                    + "NeriPlayer 及原作者不为本项目提供背书、认证或担保。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { Spacer(Modifier.height(32.dp)) }
            }
            }
            if (vm.qrKind != null) {
                AlertDialog(
                    onDismissRequest = { vm.cancelQrLogin() },
                    title = { Text(if (vm.qrKind == QrKind.NETEASE) "网易云扫码登录" else "B站扫码登录") },
                    text = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()) {
                            vm.qrBitmap?.let { bmp ->
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = "登录二维码",
                                    modifier = Modifier.size(220.dp))
                            } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(12.dp))
                            Text(vm.qrStatus, style = MaterialTheme.typography.bodyMedium)
                            if (vm.qrDone) {
                                Spacer(Modifier.height(6.dp))
                                Text("关闭后重新搜索即可用账号权限取流",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { vm.refreshQrLogin() }) { Text("刷新二维码", maxLines = 1) }
                    },
                    dismissButton = {
                        TextButton(onClick = { vm.cancelQrLogin() }) { Text(if (vm.qrDone) "完成" else "取消", maxLines = 1) }
                    },
                )
            }
            SnackbarHost(snackHost, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }
    }
}

@Composable
private fun ServerConfigBlock(s: UserSettings, vm: NovaBeatViewModel) {
    var url by remember(s.serverUrl) { mutableStateOf(s.serverUrl) }
    var user by remember(s.serverUser) { mutableStateOf(s.serverUser) }
    var pass by remember(s.serverPass) { mutableStateOf(s.serverPass) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(value = url, onValueChange = { url = it },
            label = { Text("服务器地址，如 https://nas.example.com") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = user, onValueChange = { user = it },
            label = { Text("用户名") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = pass, onValueChange = { pass = it },
            label = { Text("密码") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            vm.setServerUrl(url.trim()); vm.setServerUser(user.trim()); vm.setServerPass(pass)
        }) { Text("保存服务器配置", maxLines = 1) }
        Text(if (s.serverUrl.isNotBlank()) "已配置：${s.serverUrl}" else "未配置",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ProfileBlock(s: UserSettings, onPick: () -> Unit, onClear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center) {
            if (s.avatarUri.isNotBlank()) {
                AsyncImage(model = s.avatarUri, contentDescription = "当前头像",
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text((s.displayName.firstOrNull() ?: 'N').toString(),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.displayName.ifBlank { "未设置名称" }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text("头像与名称只保存在本机", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPick) { Text("选择图片", maxLines = 1) }
        TextButton(onClick = onClear) { Text("清除", maxLines = 1) }
    }
}

@Composable
private fun CustomSeedBlock(s: UserSettings, onApply: (String) -> Unit) {
    var hex by remember(s.customSeed) { mutableStateOf(s.customSeed) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("自定义主题色", style = MaterialTheme.typography.titleSmall)
        Text("输入 6 位或 8 位 HEX，例如 #6750A4；点击应用后做圆形主题揭示。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(seedColor(hex)))
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(value = hex, onValueChange = { hex = it },
                placeholder = { Text("#RRGGBB") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val t = hex.trim().removePrefix("#")
                if (t.length == 6 || t.length == 8) onApply(hex.trim())
            }) { Text("应用", maxLines = 1) }
            TextButton(onClick = { hex = ""; onApply("") }) { Text("恢复预设", maxLines = 1) }
        }
    }
}

/** 音源导入的确定性进度与结果。放在面板内，不依赖会被遮住的全局 Snackbar。 */
@Composable
private fun SourceImportProgress(state: SourceImportState, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    !state.finished -> "正在导入"
                    state.success -> "导入完成"
                    else -> "导入失败"
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (state.finished && !state.success) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.weight(1f))
            Text("${(state.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.finished) TextButton(onClick = onDismiss) { Text("关闭") }
        }
        LinearProgressIndicator(
            progress = { state.progress },
            modifier = Modifier.fillMaxWidth(),
            color = if (state.finished && !state.success) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Text(
            if (state.finished) state.message else state.stage,
            style = MaterialTheme.typography.bodySmall,
            color = if (state.finished && !state.success) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 连接测试结果：逐项 ✓/✗，不依赖会被 BottomSheet 盖住的 Snackbar。 */
@Composable
private fun MfTestCard(state: MfTestState, onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (state.running) "连接测试中…" else "连接测试结果",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            if (!state.running) TextButton(onClick = onDismiss) { Text("关闭") }
        }
        if (state.running) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.stage.isNotBlank()) Text(state.stage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        state.lines.forEach { line ->
            Text(line, style = MaterialTheme.typography.bodySmall,
                color = if (line.startsWith("✗")) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** 一级大类卡片：M3E「用容器收纳」。收起 surfaceContainerLow，展开抬到 surfaceContainer；
 *  圆角取官方 shapes.medium（卡片 12dp），色值全部走角色，不写死 hex。
 *  设置页属工具型高密度界面，颜色过渡按 Standard 口径用 motionEffects()，无空间过冲。 */
@Composable private fun SettingsCategoryCard(
    text: String, groupCount: Int, expanded: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit,
) {
    val container by animateColorAsState(
        if (expanded) MaterialTheme.colorScheme.surfaceContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        motionEffects(), label = "categoryContainer",
    )
    // 展开 / 收起是空间运动：用官方 fastSpatialSpec，降级时 snap()，不做颜色过冲。
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, motionSpatial(), label = "categoryArrow")
    Surface(color = container, shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = Spacing.space200, vertical = Spacing.space150),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("$groupCount 组设置", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "收起「$text」" else "展开「$text」",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(arrowRotation),
            )
        }
    }
}

/** 二级组标签：———文字——— 居中对称。左右细线等宽（各 weight(1f)），
 *  surfaceContainerHigh 胶囊（shapes.small = chip 8dp）+ 变体色 labelLarge；
 *  细线用 outlineVariant，不加装饰形，不与一级卡片抢层级。 */
@Composable private fun SettingsGroupHeader(text: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp)
                .padding(horizontal = Spacing.space200, vertical = Spacing.space50),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.space150),
        ) {
            Box(Modifier.weight(1f).height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant))
            Text(text, style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Box(Modifier.weight(1f).height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant))
        }
    }
}

/** 组内的次级小标题：与分组标题拉开层级，不再用 primary 色到处标。 */
/**
 * 把「真实触点」换算成根布局坐标后交给主题层，再执行原本的切换动作。
 * 顺序固定：先写触点、再改配置，圆形揭示才能拿到正确的圆心。
 */
@Composable
private fun Modifier.revealTap(trigger: (Offset) -> Unit, action: () -> Unit): Modifier {
    val origin = remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin.value = it.positionInRoot() }
        .pointerInput(trigger, action) {
            detectTapGestures(onTap = { local -> trigger(origin.value + local); action() })
        }
}

@Composable private fun SubLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.space100))
}
@Composable private fun SettingToggle(title: String, summary: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
@Composable private fun Field(label: String, value: String, hint: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(value = text, onValueChange = { text = it; onChange(it) },
            placeholder = { Text(hint, style = MaterialTheme.typography.bodySmall) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

/** 昵称不再逐字写盘：本地编辑 + 明确保存，避免 DataStore 回写把输入打断。 */
@Composable
private fun NameField(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    Column(Modifier.padding(vertical = 4.dp)) {
        Text("显示名称", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(value = text, onValueChange = { text = it },
            placeholder = { Text("留空则显示 NekoTune", style = MaterialTheme.typography.bodySmall) },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("主页预览：${text.ifBlank { "NekoTune" }}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button(onClick = { onSave(text.trim()) }) { Text("保存", maxLines = 1) }
        }
    }
}

/** 把当前歌曲加入已有歌单，或新建歌单并加入。 */
@Composable
fun AddToPlaylistDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    val track = vm.currentTrack ?: return
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("加入歌单") },
        text = {
            Column {
                Text("「${track.title}」", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                if (vm.playlists.isEmpty()) {
                    Text("还没有歌单，可以直接新建一个并加入。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 240.dp)) {
                        items(vm.playlists, key = { it.id }) { pl ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    vm.addTrackToPlaylist(pl.id, track); vm.closeAddToPlaylist(); onDismiss()
                                }, verticalAlignment = Alignment.CenterVertically) {
                                Text(pl.name, style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1, modifier = Modifier.weight(1f))
                                Text("${pl.trackIds.size} 首", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(value = newName, onValueChange = { newName = it },
                    placeholder = { Text("新歌单名称", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.createPlaylistAndAdd(newName, track); vm.closeAddToPlaylist(); onDismiss()
            }) { Text("新建并加入", maxLines = 1) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", maxLines = 1) } },
    )
}

/** 音乐库里给歌单批量加歌：候选来自最近播放、本地、收藏、下载与搜索结果。 */
@Composable
fun AddTracksDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    val plId = vm.addTracksPlaylistId ?: return
    val pl = vm.playlists.firstOrNull { it.id == plId }
    var added by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("给「${pl?.name ?: "歌单"}」加歌") },
        text = {
            Column {
                Text("点一首即加入，可连续添加。", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                if (vm.candidateTracks.isEmpty()) {
                    Text("还没有可选歌曲。先去搜索、扫描本地音乐或播放几首。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(vm.candidateTracks, key = { it.id }) { t ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .clickable(role = Role.Button) {
                                    vm.addTrackToPlaylist(plId, t); added++
                                }, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(t.artist.ifBlank { t.source.label }, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                Icon(Icons.Filled.Add, contentDescription = "加入 ${t.title}",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                if (added > 0) Text("本次已加入 $added 首", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
        },
        confirmButton = { Button(onClick = { vm.closeAddTracks(); onDismiss() }) { Text("完成", maxLines = 1) } },
        dismissButton = { TextButton(onClick = { vm.closeAddTracks(); onDismiss() }) { Text("关闭", maxLines = 1) } },
    )
}

/** 音量：直接调播放器增益，并给出系统音量入口。 */
@Composable
fun VolumeDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val current = remember { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("音量") },
        text = {
            Column {
                Text("应用内增益 ${(vm.volume * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                Slider(value = vm.volume, onValueChange = { vm.changeVolume(it) }, valueRange = 0f..1f)
                Text("系统媒体音量 $current / $max", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("打开系统声音设置", maxLines = 1) }
            }
        },
        confirmButton = { Button(onClick = { vm.changeVolume(1f); onDismiss() }) { Text("恢复 100%", maxLines = 1) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭", maxLines = 1) } },
    )
}

/** 输出设备：真实蓝牙设备列表、权限、主动切换与系统设置入口。 */
@SuppressLint("MissingPermission")
@Composable
fun OutputDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val btPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { }
    var refresh by remember { mutableStateOf(0) }
    val devices = remember(refresh) {
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).distinctBy { it.type }
    }

    fun deviceLabel(d: AudioDeviceInfo): String = when (d.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "内置扬声器"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "听筒"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "有线耳机"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "蓝牙 A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "蓝牙 SCO"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE 耳机"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE 音箱"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB 音频"
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI 音频"
        else -> "输出设备 ${d.productName?.toString().orEmpty()}".trim()
    }
    fun isBluetooth(d: AudioDeviceInfo) = d.type in listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST)
    fun name(d: AudioDeviceInfo): String =
        if (isBluetooth(d) && !btPermission && d.productName != null)
            "${deviceLabel(d)} · ${d.productName}"
        else deviceLabel(d)

    fun openBtSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        vm.notify("在系统蓝牙设置里连接设备后，音频会自动切过去")
    }
    fun switchTo(d: AudioDeviceInfo) {
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audio.setCommunicationDevice(d)
            } else {
                // A2DP 由系统路由；低版本只能引导到系统设置，不做 SCO 通话质量强切。
                false
            }
        }.getOrDefault(false)
        if (ok) { vm.notify("已切到${deviceLabel(d)}"); refresh++ }
        else { openBtSettings(); vm.notify("当前系统由蓝牙 A2DP 自动路由，也可在系统设置里切换") }
    }
    fun useSpeaker() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audio.clearCommunicationDevice()
            else {
                @Suppress("DEPRECATION")
                if (audio.isBluetoothScoOn) audio.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audio.isSpeakerphoneOn = true
            }
        }
        vm.notify("已切回内置扬声器"); refresh++
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("输出设备") },
        text = {
            Column {
                if (btPermission) {
                    Text("开启「附近的设备」权限后可显示蓝牙设备名称。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                            btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }) { Text("授予蓝牙权限") }
                }
                if (devices.isEmpty()) {
                    Text("没有检测到输出设备。", style = MaterialTheme.typography.bodySmall)
                } else {
                    devices.forEach { d ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(role = Role.Button) {
                                when {
                                    isBluetooth(d) -> switchTo(d)
                                    d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> useSpeaker()
                                    else -> vm.notify("${deviceLabel(d)} 由系统自动路由")
                                }
                                onDismiss()
                            }, verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (isBluetooth(d)) Icons.Filled.Bluetooth else Icons.Filled.VolumeUp,
                                contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(name(d), style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            if (isBluetooth(d)) Text("蓝牙", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { openBtSettings(); onDismiss() }) { Text("蓝牙设置") }
                    TextButton(onClick = { useSpeaker(); onDismiss() }) { Text("切回扬声器") }
                }
                Text("蓝牙 A2DP 输出由系统路由；Android 12+ 可点列表里的设备主动切换。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", maxLines = 1) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            item { Text("播放队列", style = MaterialTheme.typography.headlineSmallEmphasized) }
            if (vm.currentEpisode != null) {
                items(vm.episodeQueue, key = { "q_${it.id}" }) { e ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .clickable(role = Role.Button) { vm.playEpisode(e, vm.episodeQueue); onDismiss() },
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(e.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                }
            } else if (vm.queue.isEmpty()) {
                item { Text("队列是空的，去搜索或本地列表点一首歌。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(vm.queue, key = { "q_${it.id}" }) { t ->
                    TrackRow(t, { vm.playTrack(t, vm.queue); onDismiss() })
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun AddFeedDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加播客订阅") },
        text = {
            Column {
                Text("填入公开的 RSS / Atom 地址，应用只做本地解析，不内置节目目录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = url, onValueChange = { url = it },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { if (url.isNotBlank()) { vm.addFeed(url); onDismiss() } }) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private data class SponsorImage(val path: String, val label: String)
private val SponsorImages = listOf(
    SponsorImage("donations/alipay.png", "支付宝"),
    SponsorImage("donations/wechat.png", "微信"),
    SponsorImage("donations/wechatappreciationcode.png", "微信赞赏码"),
)

@Composable
private fun rememberAssetBitmap(path: String): ImageBitmap? {
    val context = LocalContext.current
    return remember(path) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        runCatching {
            context.assets.open(path).use { BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
        }.getOrNull()
    }
}

@Composable
fun SponsorScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    var enlarged by remember { mutableStateOf<SponsorImage?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, contentDescription = "关闭") }
                Text("支持作者", style = MaterialTheme.typography.headlineMediumEmphasized)
            }
        }
        item {
            Text("如果它陪你多听完了一集，可以请作者喝杯咖啡。三张都是原图，点开可放大。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(SponsorImages, key = { it.path }) { img ->
            val bitmap = rememberAssetBitmap(img.path)
            Column {
                Text(img.label, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(280.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) { enlarged = img },
                    contentAlignment = Alignment.Center,
                ) {
                    if (bitmap != null) {
                        Image(bitmap, contentDescription = "${img.label}收款码，点击放大",
                            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(12.dp))
                    } else Text("图片未能载入", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("量力而行，不必勉强。收听本身已经是最好的支持。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    enlarged?.let { img ->
        val bitmap = rememberAssetBitmap(img.path)
        AlertDialog(
            onDismissRequest = { enlarged = null },
            confirmButton = { TextButton(onClick = { enlarged = null }) { Text("关闭") } },
            text = {
                Box(Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                    if (bitmap != null) Image(bitmap, contentDescription = "${img.label}全屏预览",
                        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
            },
        )
    }
}


/** 手动歌词标注：用户粘贴带振假名标记的文本，按当前曲目覆盖在线歌词。 */
@Composable
fun LyricEditorDialog(vm: NovaBeatViewModel, onDismiss: () -> Unit) {
    val track = vm.currentTrack ?: return
    var text by remember(track.id, vm.lyrics) { mutableStateOf(vm.lyrics) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动标注歌词") },
        text = {
            Column {
                Text("「${track.title}」", style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                Text("支持 LRC、增强 LRC 词级时间戳、TTML / Apple Music 风格 XML（行级与逐字时间、"
                    + "tts:ruby 四层注音、翻译轨与音译轨）；手写振假名：漢字(かんじ)、漢字《かんじ》、"
                    + "漢字[かんじ]、漢字{かんじ}。留空保存则恢复在线歌词。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("[00:12.00]夜(よる)の空(そら)", style = MaterialTheme.typography.bodySmall) },
                    singleLine = false, maxLines = 12,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                vm.saveLyricOverride(track.id, text)
                vm.closeLyricEditor(); onDismiss()
            }) { Text("保存", maxLines = 1) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    vm.saveLyricOverride(track.id, "")
                    vm.closeLyricEditor(); onDismiss()
                }) { Text("清除标注", maxLines = 1) }
                TextButton(onClick = onDismiss) { Text("取消", maxLines = 1) }
            }
        },
    )
}
