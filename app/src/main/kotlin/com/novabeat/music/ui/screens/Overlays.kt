package com.novabeat.music.ui.screens

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.novabeat.music.core.model.ThemeMode
import com.novabeat.music.ui.NovaBeatViewModel
import com.novabeat.music.ui.components.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(vm: NovaBeatViewModel, onDismiss: () -> Unit, onSponsor: () -> Unit) {
    val s by vm.settings.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item { Text("设置", style = MaterialTheme.typography.headlineSmallEmphasized) }
            item { GroupLabel("外观") }
            items(ThemeMode.entries.toList(), key = { it.name }) { mode ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(when (mode) { ThemeMode.SYSTEM -> "跟随系统"; ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色" },
                        modifier = Modifier.weight(1f))
                    RadioButton(selected = s.themeMode == mode, onClick = { vm.setTheme(mode) })
                }
            }
            item { SettingToggle("Android Monet 动态取色", "Android 12 及以上可用", s.dynamicColor) { vm.setDynamic(it) } }
            item { SettingToggle("减弱动态效果", "非必要动画退化为即时状态", s.reduceMotion) { vm.setReduceMotion(it) } }
            item { GroupLabel("音源配置") }
            item { Field("网易云 Cookie（可选）", s.neteaseCookie, "仅保存在本机") { vm.setNeteaseCookie(it) } }
            item { Field("哔哩哔哩 SESSDATA（可选）", s.biliCookie, "提高音频码率") { vm.setBiliCookie(it) } }
            item { Field("备用音源接口地址", s.backupBase, "第三方 HTTP 接口") { vm.setBackupBase(it) } }
            item { Text("在线内容遵循对应平台规则；应用不提供密钥、规避付费 / DRM / 地区限制的方案。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { GroupLabel("关于") }
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = { onDismiss(); onSponsor() }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("支持作者", modifier = Modifier.weight(1f))
                }
            }
            item { Text("NovaBeat 27.0.0 · Material 3 Expressive",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable private fun GroupLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp))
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
        OutlinedTextField(
            value = text, onValueChange = { text = it; onChange(it) },
            placeholder = { Text(hint, style = MaterialTheme.typography.bodySmall) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
    }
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
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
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
