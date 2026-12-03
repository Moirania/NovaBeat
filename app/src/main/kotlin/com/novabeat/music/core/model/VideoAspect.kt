package com.novabeat.music.core.model

/**
 * 播放页视频画面策略。横屏视频本来就是 16:9，不需要让用户手动选比例；
 * 真正会出问题的是 B站的竖屏（9:16）稿件，固定 16:9 容器会把它压扁或整屏黑边。
 *
 * AUTO：跟随播放器上报的真实宽高比——横屏按 16:9，竖屏按 9:16，自动识别，不拉伸。
 * FILL：像刷短视频那样铺满容器并裁剪四周，无黑边但会裁掉部分画面。
 */
enum class VideoAspect(val label: String) {
    AUTO("自适应"),
    FILL("铺满裁剪"),
    ;

    val isFill: Boolean get() = this == FILL
}
