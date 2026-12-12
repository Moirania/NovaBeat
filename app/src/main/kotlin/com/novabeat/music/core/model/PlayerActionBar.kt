package com.novabeat.music.core.model

/** 播放页那一排快捷按钮的显示位置。 */
enum class ActionBarSlot(val label: String) {
    BOTTOM("控制区下方（默认）"),
    ABOVE_CONTROLS("控制区上方"),
    TOP("顶栏下方"),
}

/** 可单独勾选、按勾选顺序排列的快捷按钮。 */
enum class PlayerAction(val id: String, val label: String) {
    DOWNLOAD("download", "下载"),
    PLAYLIST("playlist", "加入歌单"),
    VOLUME("volume", "音量"),
    OUTPUT("output", "输出设备"),
    SPEED("speed", "倍速"),
    QUEUE("queue", "播放队列"),
    MORE("more", "更多"),
}

object PlayerActionBarConfig {
    val DEFAULT_IDS: String = PlayerAction.values().joinToString(",") { it.id }
    val ALL: List<PlayerAction> = PlayerAction.values().toList()

    /** 只保留仍存在的 id，去重，空串时返回空列表（整行隐藏）。 */
    fun parse(raw: String): List<PlayerAction> {
        val known = PlayerAction.values().associateBy { it.id }
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .mapNotNull { known[it] }.distinct()
    }

    fun encode(items: List<PlayerAction>): String = items.joinToString(",") { it.id }

    fun slot(raw: String): ActionBarSlot =
        runCatching { ActionBarSlot.valueOf(raw) }.getOrDefault(ActionBarSlot.BOTTOM)
}
