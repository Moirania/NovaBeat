package com.novabeat.music.ui.screens

import android.content.Context
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.SurfaceView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import com.novabeat.music.core.model.MusicSource
import com.novabeat.music.core.model.DownloadMode
import com.novabeat.music.core.model.VideoAspect
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.novabeat.music.ui.theme.LocalMotionLevel
import com.novabeat.music.ui.theme.MotionLevel
import com.novabeat.music.ui.theme.motionSpatial
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.novabeat.music.core.model.LyricAlign
import com.novabeat.music.core.model.LyricAnimation
import com.novabeat.music.core.model.ActionBarSlot
import com.novabeat.music.core.model.LyricDocument
import com.novabeat.music.core.model.LyricFormat
import com.novabeat.music.core.model.PlayerAction
import com.novabeat.music.core.model.PlayerActionBarConfig
import com.novabeat.music.core.model.RepeatMode
import com.novabeat.music.core.model.asClock
import com.novabeat.music.data.lyrics.LyricFormats
import com.novabeat.music.data.settings.FontManager
import com.novabeat.music.data.settings.LyricLayout
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.Artwork
import com.novabeat.music.ui.components.RubyText
import com.novabeat.music.ui.components.StyledSeekBar
import com.novabeat.music.ui.components.formatSpeed
import com.novabeat.music.ui.components.morphPlayShape
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicPlayerScreen(vm: NovaBeatViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val track = vm.currentTrack
    val pair by vm.progress.collectAsState()
    val duration = pair.second.takeIf { it > 0 } ?: track?.durationMs ?: 0L
    val pos = pair.first.coerceAtLeast(0L)
    var preview by remember { mutableStateOf<Float?>(null) }
    var speedOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var downloadChoice by remember { mutableStateOf(false) }
    var actionText by remember { mutableStateOf<String?>(null) }
    var separatePane by remember { mutableStateOf(false) } // false=封面, true=歌词
    var exportFormatOpen by remember { mutableStateOf(false) }
    var pendingLyricText by remember { mutableStateOf("") }
    var pendingLyricName by remember { mutableStateOf("lyrics.lrc") }

    val doc = remember(vm.lyrics, duration) { LyricFormats.parse(vm.lyrics, duration) }
    val active = doc.activeIndex(pos, if (doc.lines.isEmpty()) -1 else 0)
    val listState = rememberLazyListState()
    val separate = settings.lyricLayout == LyricLayout.SEPARATE
    val showLyricsPane = !separate || separatePane
    val wordSync = settings.lyricAnimation == LyricAnimation.WORD ||
        settings.lyricAnimation == LyricAnimation.KARAOKE

    // SAF：导入 LRC / TTML / VTT / QRC / YRC / KRC / 纯文本歌词。
    val importLyric = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
        }.getOrDefault("")
        var displayName = uri.lastPathSegment.orEmpty()
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val n = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                    if (!n.isNullOrBlank()) displayName = n
                }
            }
        }
        track?.let { vm.importLyric(it.id, text, displayName) }
    }
    // SAF：导入封面图片。
    val importCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        track?.let { vm.setCoverOverride(it.id, uri) }
    }
    // SAF：导出当前歌词。旧版用 text/plain，DocumentsUI 会按 MIME 给 "xxx.lrc" 追加 .txt，
    // 于是得到 .lrc.txt。改用 octet-stream 不推断扩展名，写完再校正一次显示名兜底。
    val saveLyric = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(pendingLyricText.toByteArray(Charsets.UTF_8)) }
            // 部分厂商 DocumentsUI 仍可能补后缀；provider 支持重命名时改回目标名。
            runCatching {
                val actual = context.contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
                }
                if (!actual.isNullOrBlank() && actual != pendingLyricName) {
                    DocumentsContract.renameDocument(context.contentResolver, uri, pendingLyricName)
                }
            }
            vm.notify("歌词已保存：${pendingLyricName}")
        }.onFailure { vm.notify("保存失败：${it.message.orEmpty()}") }
    }

    fun exportAs(format: LyricFormat) {
        pendingLyricText = LyricFormats.export(doc, format)
        pendingLyricName = LyricFormats.fileName(track?.title ?: "lyrics", format)
        saveLyric.launch(pendingLyricName)
    }

    LaunchedEffect(active, showLyricsPane, doc, settings.lyricScrollMs) {
        if (!showLyricsPane || active < 0 || doc.lines.isEmpty()) return@LaunchedEffect
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == active }
        if (info == null) {
            listState.scrollToItem(active, 0)
        } else {
            val viewport = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
            val delta = info.offset - viewport * 0.40f
            if (abs(delta) > 4f) {
                if (settings.lyricScrollMs <= 0) listState.scrollBy(delta)
                else listState.animateScrollBy(delta, tween<Float>(settings.lyricScrollMs))
            }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
                    MaterialTheme.colorScheme.surface,
                )
            )
        )
    ) {
        val coverSide = minOf(maxWidth * 0.42f, maxHeight * 0.28f).coerceIn(120.dp, 280.dp)
        val coverSeparate = minOf(maxWidth * 0.74f, maxHeight * 0.40f).coerceIn(160.dp, 380.dp)
        val gap = (maxHeight * 0.010f).coerceIn(4.dp, 12.dp)
        val narrow = maxWidth < 380.dp
        // 分开模式字号显著放大，解决「歌词太小、上面太空」。
        // 仅歌词范围：局部套用；全局范围：主题已套同一字体，此处同源覆盖不改变字阶。
        val lyricFontFamily: FontFamily? = remember(settings.lyricFontPath) {
            FontManager.typeface(settings.lyricFontPath)?.let { runCatching { FontFamily(it) }.getOrNull() }
        }
        val lyricBody = (when {
            separate && !narrow -> MaterialTheme.typography.titleLarge
            separate -> MaterialTheme.typography.titleMedium
            narrow -> MaterialTheme.typography.bodySmall
            else -> MaterialTheme.typography.bodyMedium
        }).let { if (lyricFontFamily != null) it.copy(fontFamily = lyricFontFamily) else it }
        val lyricActive = (when {
            separate && !narrow -> MaterialTheme.typography.headlineSmallEmphasized
            separate -> MaterialTheme.typography.titleLargeEmphasized
            narrow -> MaterialTheme.typography.titleSmall
            else -> MaterialTheme.typography.titleMediumEmphasized
        }).let { if (lyricFontFamily != null) it.copy(fontFamily = lyricFontFamily) else it }
        val actionItems = PlayerActionBarConfig.parse(settings.actionBarItems)
        val actionSlot = PlayerActionBarConfig.slot(settings.actionBarSlot)
        val showActionBar = settings.actionBarVisible && actionItems.isNotEmpty()
        val cover = vm.effectiveCover(track, settings.hideCover)
        val hasCover = cover.isNotBlank()

        if (hasCover && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = cover, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(70.dp)
                    .graphicsLayer { alpha = 0.10f },
            )
        }

        // 设备方向适配：横屏时把主视觉（封面/视频/歌词）放左、控制区放右分栏，
        // 不再把所有内容塞进一根竖列导致底部按钮被高度裁掉；竖屏保持原来的单列。
        val landscape = maxWidth > maxHeight * 1.15f
        val controlWidth = minOf(maxWidth * 0.42f, 360.dp)

        // 可配置快捷按钮栏：勾选哪些按钮、按勾选顺序排列、整行可隐藏、位置可换。
        val actionBar: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                actionItems.forEach { action ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        when (action) {
                            PlayerAction.DOWNLOAD -> {
                                // B站曲目给「音频 / 视频」二选一；其他音源直接下音频。
                                EqualAction(Modifier.fillMaxWidth(), Icons.Filled.Download, "下载") {
                                    if (track != null && track.source == MusicSource.BILIBILI) downloadChoice = true
                                    else track?.let { vm.downloadTrack(it) }
                                }
                                DropdownMenu(expanded = downloadChoice, onDismissRequest = { downloadChoice = false }) {
                                    DropdownMenuItem(text = { Text("下载音频（只存声音）") },
                                        leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                        onClick = { downloadChoice = false; track?.let { vm.downloadTrack(it, DownloadMode.AUDIO) } })
                                    DropdownMenuItem(text = { Text("下载视频（含画面）") },
                                        leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                        onClick = { downloadChoice = false; track?.let { vm.downloadTrack(it, DownloadMode.VIDEO) } })
                                }
                            }
                            PlayerAction.PLAYLIST -> EqualAction(Modifier.fillMaxWidth(), Icons.Filled.PlaylistAdd, "加入歌单") {
                                if (track != null) vm.openAddToPlaylist()
                            }
                            PlayerAction.VOLUME -> EqualAction(Modifier.fillMaxWidth(), Icons.Filled.VolumeUp, "音量") { vm.openVolume() }
                            PlayerAction.OUTPUT -> EqualAction(Modifier.fillMaxWidth(), Icons.Filled.Devices, "输出设备") { vm.openOutput() }
                            PlayerAction.SPEED -> {
                                IconButton(onClick = { speedOpen = true }) {
                                    Text(formatSpeed(vm.speed), style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                }
                                DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { v ->
                                        DropdownMenuItem(text = { Text(formatSpeed(v)) },
                                            onClick = { vm.changeSpeed(v); speedOpen = false })
                                    }
                                }
                            }
                            PlayerAction.QUEUE -> EqualAction(Modifier.fillMaxWidth(), Icons.Filled.QueueMusic, "播放队列") { vm.toggleQueue() }
                            PlayerAction.MORE -> {
                                IconButton(onClick = { moreOpen = true }) {
                                    Icon(Icons.Filled.MoreHoriz, contentDescription = "更多歌词与封面操作")
                                }
                                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                                    DropdownMenuItem(text = { Text("导入歌词文件（LRC / TTML / VTT / QRC / YRC / KRC）") },
                                        leadingIcon = { Icon(Icons.Filled.AttachFile, contentDescription = null) },
                                        onClick = { moreOpen = false; importLyric.launch(LyricFormats.IMPORT_MIMES) })
                                    DropdownMenuItem(text = { Text("手动编辑 / 振假名标注") },
                                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                        onClick = { moreOpen = false; vm.openLyricEditor() })
                                    DropdownMenuItem(text = { Text("复制当前歌词") },
                                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                        onClick = { moreOpen = false; vm.copyText(vm.lyrics) })
                                    if (track?.source == MusicSource.BILIBILI) {
                                        DropdownMenuItem(text = { Text("下载 B站视频（含画面）") },
                                            leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                            onClick = { moreOpen = false; track?.let { vm.downloadTrack(it, DownloadMode.VIDEO) } })
                                    }
                                    DropdownMenuItem(text = { Text("保存歌词到文件（选格式）") },
                                        leadingIcon = { Icon(Icons.Filled.Save, contentDescription = null) },
                                        onClick = { moreOpen = false; exportFormatOpen = true })
                                    DropdownMenuItem(text = { Text("导入封面图片") },
                                        leadingIcon = { Icon(Icons.Filled.Photo, contentDescription = null) },
                                        onClick = { moreOpen = false; importCover.launch(arrayOf("image/*")) })
                                    DropdownMenuItem(text = { Text(if (settings.hideCover) "显示封面" else "隐藏封面") },
                                        leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                                        onClick = { moreOpen = false; vm.setHideCover(!settings.hideCover) })
                                    if (track != null && vm.coverOverrides.containsKey(track.id)) {
                                        DropdownMenuItem(text = { Text("清除导入的封面") },
                                            onClick = { moreOpen = false; vm.clearCoverOverride(track.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val mainContent: @Composable ColumnScope.() -> Unit = {

            // 顶栏用 Box 让标题绝对居中。旧写法是「左 1 图标 + 右 2 图标 + 两个 weight(1f)」，
            // 左右图标不等宽会把标题推到 W/2 - 24dp，chip 组却在 W/2，于是看着永远差一截。
            Box(Modifier.fillMaxWidth().height(48.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Filled.ExpandMore, contentDescription = "收起播放页")
                }
                Text("正在播放", style = MaterialTheme.typography.labelLargeEmphasized,
                    modifier = Modifier.align(Alignment.Center))
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { track?.let { vm.shareTrack(it) } }) {
                        Icon(Icons.Filled.Share, contentDescription = "分享歌曲")
                    }
                    IconButton(onClick = { vm.toggleQueue() }) {
                        Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列")
                    }
                }
            }

            if (showActionBar && actionSlot == ActionBarSlot.TOP) actionBar()

            if (separate) {
                // chip 组作为整体居中，与顶栏「正在播放」共用同一条屏幕中轴；
                // 不是靠左，也不是把两个 chip 拆到屏幕两端破坏分组语义。
                Box(Modifier.fillMaxWidth().padding(vertical = gap * 0.5f),
                    contentAlignment = Alignment.Center) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(selected = !separatePane, onClick = { separatePane = false },
                            label = { Text("封面") })
                        FilterChip(selected = separatePane, onClick = { separatePane = true },
                            label = { Text("歌词") })
                    }
                }
            }

            // 歌词/封面主区吃满全部剩余高度，不再固定高度后居中，避免上下大片留白。
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    separate && !separatePane -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (hasCover) {
                                AnimatedContent(targetState = track?.id.orEmpty(),
                                    transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sepCover") {
                                    Artwork(cover, coverSeparate,
                                        modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                                        shape = RoundedCornerShape(20.dp))
                                }
                            } else {
                                Box(Modifier.size(coverSeparate).clip(RoundedCornerShape(20.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center) {
                                    Text("封面已隐藏", style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(gap))
                            Text("点上方「歌词」查看同步歌词", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            // 隐藏封面 / 无封面时不占列，歌词全宽。
                            if (!separate && hasCover && !settings.hideCover) {
                                AnimatedContent(targetState = track?.id.orEmpty(),
                                    transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sideCover",
                                    modifier = Modifier.size(coverSide)) {
                                    Artwork(cover, coverSide,
                                        modifier = Modifier.clip(RoundedCornerShape(20.dp)),
                                        shape = RoundedCornerShape(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                            }
                            LyricPane(
                                modifier = Modifier.weight(1f).fillMaxSize(),
                                doc = doc, active = active, pos = pos, listState = listState,
                                settings = settings, lyricBody = lyricBody, lyricActive = lyricActive,
                                gap = gap, wordSync = wordSync,
                                onLongClick = { actionText = it },
                                onSeek = { ms -> vm.seekTo(ms) },
                                seekOnTap = settings.lyricSeekOnTap,
                            )
                        }
                    }
                }
                // B站视频模式：合并流带画面，SurfaceView 覆盖在封面/歌词之上。
                // 关闭开关或切到别的音源时该层消失，startPlayback 会解绑上一块画面。
                if (settings.biliVideoMode && track?.source == MusicSource.BILIBILI && vm.playbackError == null) {
                    // 比例交给 Compose 自己按父约束算最大内接矩形：
                    // 横屏 16:9 上下留边，竖屏 9:16 竖向铺开，平板/横屏分栏下也不会用
                    // 满屏 Dp 去 hardcode 尺寸导致裁切或拉伸。
                    val ratio by vm.videoRatio.collectAsState()
                    val target = (ratio ?: (16f / 9f)).coerceIn(0.30f, 3.20f)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AndroidView(
                            factory = { ctx -> SurfaceView(ctx).apply {
                                // 部分平板 / GPU 合成下 SurfaceView 会被窗口背景盖住；
                                // 放到媒体叠层，保证画面在背景之上、UI 之下。
                                setZOrderMediaOverlay(true)
                            }.also { vm.attachVideoSurface(it) } },
                            update = { sv -> vm.attachVideoSurface(sv) },
                            modifier = if (settings.videoAspect.isFill)
                                Modifier.fillMaxSize().background(Color.Black)
                            else Modifier.aspectRatio(target).background(Color.Black),
                        )
                        // 视频画面是纯黑底，且 SurfaceView 是独立窗口层，原顶栏文字容易被吞掉。
                        // 在视频层内补一枚悬浮返回键（48dp 触控区 + 半透明语义容器），
                        // 保证竖屏/横屏/平板都能退回去。M3E：IconButton 语义、状态不单靠颜色。
                        Box(Modifier.align(Alignment.TopStart)
                            .statusBarsPadding().padding(8.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                            .clickable(role = Role.Button, onClick = onBack)) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "返回",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.align(Alignment.Center).size(22.dp))
                        }
                        Box(Modifier.align(Alignment.TopEnd)
                            .statusBarsPadding().padding(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("视频播放", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        val controlContent: @Composable ColumnScope.() -> Unit = {
            if (showActionBar && actionSlot == ActionBarSlot.ABOVE_CONTROLS) actionBar()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "还没有播放歌曲",
                        style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 1)
                    Text(track?.artist?.ifBlank { "未知艺人" } ?: "去搜索或本地列表点一首歌",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = { track?.let { vm.toggleFavorite(it) } }) {
                    Icon(if (track != null && vm.favorites.any { it.id == track.id })
                        Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "收藏", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(gap * 0.6f))

            // 换样式时做淡入淡出过渡；减弱动效下退化为即时替换。
            val seekMotionReduced = LocalMotionLevel.current == MotionLevel.REDUCED
            AnimatedContent(
                targetState = settings.seekStyle,
                transitionSpec = {
                    if (settings.reduceMotion || seekMotionReduced)
                        fadeIn(tween<Float>(0)) togetherWith fadeOut(tween<Float>(0))
                    else fadeIn(tween<Float>(220)) togetherWith fadeOut(tween<Float>(220))
                },
                label = "seekStyle",
            ) { st ->
                StyledSeekBar(
                    value = preview ?: pos.toFloat(),
                    max = duration.coerceAtLeast(1L).toFloat(),
                    style = st,
                    onPreview = { preview = it },
                    onSeek = { vm.seekTo(it.toLong()); preview = null },
                    modifier = Modifier.fillMaxWidth(),
                    playing = vm.isPlaying,
                    reduceMotion = settings.reduceMotion || seekMotionReduced,
                )
            }
            // 播放失败时给一个真正能点的入口，而不是只留一句「正在尝试自动换源」。
            if (vm.playbackError != null) {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(vm.playbackError!!, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f), maxLines = 2)
                    TextButton(onClick = { vm.retryCurrent() }) { Text("重试") }
                }
                Spacer(Modifier.height(gap * 0.4f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(((preview ?: pos.toFloat()).toLong()).asClock(), style = MaterialTheme.typography.labelSmall)
                Text(duration.asClock(), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(gap * 0.4f))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, contentDescription = "随机播放",
                        tint = if (vm.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.prev() }) { Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首") }
                val shape = morphPlayShape(vm.isPlaying)
                // 空间属性用官方 spatial spec；只缩图标不动 68dp 点击区（手册 7.2）。
                // 静态仍由 Play/Pause 图标 + 形状表达状态（手册 6.6-7）。
                val iconScale by animateFloatAsState(
                    targetValue = if (vm.isPlaying) 1f else 0.92f,
                    animationSpec = motionSpatial<Float>(), label = "playIconScale",
                )
                Box(Modifier.size(68.dp).clip(shape).background(MaterialTheme.colorScheme.primary)
                    .clickable(role = Role.Button) { vm.togglePlay() }, contentAlignment = Alignment.Center) {
                    Icon(if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (vm.isPlaying) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp).graphicsLayer {
                            scaleX = iconScale; scaleY = iconScale
                        })
                }
                IconButton(onClick = { vm.next() }) { Icon(Icons.Filled.SkipNext, contentDescription = "下一首") }
                IconButton(onClick = {
                    vm.changeRepeat(when (vm.repeat) {
                        RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF
                    })
                }) {
                    Icon(if (vm.repeat == RepeatMode.ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "循环模式",
                        tint = if (vm.repeat == RepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(gap * 0.4f))

            if (showActionBar && actionSlot == ActionBarSlot.BOTTOM) actionBar()
            if (vm.downloadProgress != null) {
                Text("正在保存到音乐目录 ${((vm.downloadProgress ?: 0f) * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(gap * 0.5f))
        
        }

        if (landscape) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight()) { mainContent() }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.width(controlWidth).fillMaxHeight()) { controlContent() }
            }
        } else {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                mainContent()
                controlContent()
            }
        }

    }

    // 长按歌词行：复制本行 / 复制全部 / 保存歌词。
    actionText?.let { line ->
        AlertDialog(
            onDismissRequest = { actionText = null },
            title = { Text("歌词操作") },
            text = { Text(line, style = MaterialTheme.typography.bodyMedium, maxLines = 4) },
            confirmButton = {
                TextButton(onClick = { vm.copyText(line); actionText = null }) { Text("复制本行") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.copyText(vm.lyrics); actionText = null }) { Text("复制全部") }
                    TextButton(onClick = { actionText = null; exportFormatOpen = true }) { Text("保存") }
                }
            },
        )
    }

    // 导出格式选择：同一份 LyricDocument 转成所选格式，文件名后缀与格式一致。
    if (exportFormatOpen) {
        AlertDialog(
            onDismissRequest = { exportFormatOpen = false },
            title = { Text("导出歌词格式") },
            text = {
                Column {
                    Text("当前 ${doc.lines.size} 行；逐字时间、翻译与音译按目标格式能力保留。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    LyricFormats.EXPORT_OPTIONS.forEach { opt ->
                        TextButton(onClick = { exportFormatOpen = false; exportAs(opt.format) }) {
                            Text("${opt.label}  ·  .${opt.ext}")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { exportFormatOpen = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun EqualAction(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricPane(
    modifier: Modifier,
    doc: LyricDocument,
    active: Int,
    pos: Long,
    listState: androidx.compose.foundation.lazy.LazyListState,
    settings: com.novabeat.music.data.settings.UserSettings,
    lyricBody: androidx.compose.ui.text.TextStyle,
    lyricActive: androidx.compose.ui.text.TextStyle,
    gap: androidx.compose.ui.unit.Dp,
    wordSync: Boolean,
    onLongClick: (String) -> Unit,
    onSeek: (Long) -> Unit,
    seekOnTap: Boolean,
) {
    val align = settings.lyricAlign
    val textAlign = when (align) {
        LyricAlign.START -> TextAlign.Start
        LyricAlign.CENTER -> TextAlign.Center
        LyricAlign.END -> TextAlign.End
    }
    Box(modifier) {
        if (doc.lines.isEmpty()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("暂无歌词", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("可在「更多」里导入多种格式歌词，或手动粘贴并加振假名；点歌词行可跳转",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 44.dp),
                verticalArrangement = Arrangement.spacedBy(gap * 1.6f),
            ) {
                itemsIndexed(doc.lines, key = { i, _ -> i }) { index, line ->
                    val isActive = index == active
                    val distance = abs(index - active)
                    val alpha = when (distance) { 0 -> 1f; 1 -> 0.78f; 2 -> 0.52f; else -> 0.32f }
                    val emphasis by animateFloatAsState(if (isActive) 1f else 0f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f), label = "lyricEm")
                    val blurRadius = if (distance >= 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 1.1.dp else 0.dp
                    val style = if (isActive) lyricActive else lyricBody
                    val baseColor = if (isActive) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    val lineModifier = Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = { if (seekOnTap && line.startMs >= 0) onSeek(line.startMs) },
                            onLongClick = { onLongClick(line.plainText) },
                        )
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = 0.97f + 0.03f * emphasis
                            scaleY = 0.97f + 0.03f * emphasis
                        }
                        .then(if (blurRadius > 0.dp) Modifier.blur(blurRadius) else Modifier)
                        .padding(horizontal = 4.dp)

                    AnimatedContent(targetState = line.plainText,
                        transitionSpec = {
                            if (settings.lyricAnimation == LyricAnimation.NONE)
                                fadeIn(tween<Float>(0)) togetherWith
                                    fadeOut(tween<Float>(0))
                            else fadeIn() togetherWith fadeOut()
                        }, label = "lyricLine") {
                        Column(lineModifier, horizontalAlignment = when (align) {
                            LyricAlign.START -> Alignment.Start
                            LyricAlign.CENTER -> Alignment.CenterHorizontally
                            LyricAlign.END -> Alignment.End
                        }) {
                            RubyText(
                                text = line.plainText,
                                style = style,
                                color = baseColor,
                                modifier = Modifier.fillMaxWidth(),
                                segments = line.segments,
                                rubyEnabled = settings.showFurigana,
                                align = align,
                                posMs = if (isActive && wordSync) pos else -1L,
                                wordSync = wordSync,
                                activeColor = MaterialTheme.colorScheme.primary,
                            )
                            if (settings.showRomaji && line.romaji.isNotBlank()) {
                                Text(line.romaji.uppercase(),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        letterSpacing = 1.1.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    textAlign = textAlign, modifier = Modifier.fillMaxWidth())
                            }
                            if (line.translation.isNotBlank()) {
                                Text(line.translation, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                    textAlign = textAlign, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }
}
