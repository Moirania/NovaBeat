package com.novabeat.music.service

import android.os.Build
import androidx.core.app.NotificationCompat

/**
 * 流体云 / 灵动岛 / 实况窗兼容层。
 *
 * 边界（必须如实说明）：各家「实时活动」胶囊（vivo 流体云、OPPO 流体云、小米焦点通知、
 * 荣耀灵动胶囊、华为实况窗、Samsung Now Bar）都由**系统侧**渲染，私有样式需要厂商 SDK、
 * 应用签名白名单与后台权限，第三方应用无法自行绘制。本类不伪造任何私有 extras 键。
 *
 * 能做的是把各厂商共同读取的**标准媒体会话 / 通知元数据**补到最完整：
 * 唯一 active 的 MediaSessionCompat、带 position/speed 的 PlaybackStateCompat、
 * CATEGORY_TRANSPORT、chronometer、常驻且公开的通知、320×320 方形封面与 DISPLAY_* 字段。
 * 部分厂商会把这套标准数据提升成状态栏胶囊，这就是「对其他设备适配」的实际可达范围。
 */
object OemLiveCapsule {

    enum class Vendor(val label: String, val hint: String) {
        VIVO("vivo / iQOO · 流体云、原子组件",
            "标准媒体胶囊可用。流体云的「实时活动」样式需 vivo 开放平台 SDK 与应用白名单，本版不内置私有 SDK。"),
        OPPO("OPPO / 一加 / realme · 流体云",
            "标准媒体胶囊可用。折叠/胶囊样式由 ColorOS 按媒体会话元数据渲染。"),
        XIAOMI("小米 / Redmi / POCO · 焦点通知",
            "标准媒体胶囊可用。HyperOS 焦点通知需接入小米开放平台能力，本版不内置私有 SDK。"),
        HONOR("荣耀 / 华为 · 灵动胶囊、实况窗",
            "标准媒体胶囊可用。实况窗需厂商 SDK 与白名单，本版不内置私有 SDK。"),
        SAMSUNG("Samsung · Now Bar",
            "锁屏 Now Bar 读取标准媒体会话，本版元数据已补齐。"),
        GENERIC("通用 Android · 标准媒体胶囊",
            "通知栏与锁屏媒体控制由系统渲染；无厂商私有胶囊。"),
    }

    fun detect(): Vendor {
        val b = (Build.BRAND + " " + Build.MANUFACTURER + " " + Build.DISPLAY).lowercase()
        return when {
            b.contains("vivo") || b.contains("iqoo") || b.contains("bbk") -> Vendor.VIVO
            b.contains("oppo") || b.contains("oneplus") || b.contains("realme") -> Vendor.OPPO
            b.contains("xiaomi") || b.contains("redmi") || b.contains("poco") || b.contains("miui") -> Vendor.XIAOMI
            b.contains("honor") || b.contains("huawei") || b.contains("harmony") -> Vendor.HONOR
            b.contains("samsung") -> Vendor.SAMSUNG
            else -> Vendor.GENERIC
        }
    }

    /** 把通知补成各家媒体胶囊都愿意读的标准形态；不写任何私有字段。 */
    fun applyNotification(builder: NotificationCompat.Builder, playing: Boolean, positionMs: Long) {
        builder
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_NONE)
            .setColorized(false)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis() - positionMs.coerceAtLeast(0L))
            .setUsesChronometer(playing)
    }
}
