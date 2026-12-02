package com.novabeat.music.core.model

/** 十套预设种子色。自定义 HEX 优先于预设；Monet 开启时两者都不参与。 */
enum class ThemePreset(val label: String, val seedHex: String) {
    VIOLET("紫罗兰", "#6750A4"),
    TEAL("青绿", "#006A6A"),
    OCEAN("海蓝", "#00639B"),
    ROSE("玫瑰", "#B23B63"),
    AMBER("琥珀", "#9A6200"),
    INDIGO("靛青", "#3F51B5"),
    FOREST("松绿", "#386641"),
    PLUM("梅紫", "#8E3B7A"),
    SLATE("石墨", "#4A5A68"),
    CRIMSON("绯红", "#B3261E"),
}
