package com.tacz.legacy.client.config

/**
 * 设置界面控件类型。
 *
 * - [BOOL]：开关，绑定 Boolean。
 * - [INT]：整数滑块，绑定 Int。
 * - [FLOAT]：小数滑块，绑定 Float。
 * - [DROPDOWN]：下拉选择，绑定 String，可选值见 [ConfigEntry.options]。
 */
internal enum class ConfigControl {
    BOOL,
    INT,
    FLOAT,
    DROPDOWN,
}

/**
 * 设置屏左侧分组。translationKey 指向语言文件中的分组标题。
 */
internal enum class ConfigCategory(
    val translationKey: String,
) {
    KEY("config.tacz.client.tab.key"),
    RENDER("config.tacz.client.tab.render"),
    ZOOM("config.tacz.client.tab.zoom"),
    HUD_FEED("config.tacz.client.tab.hud_feed"),
    PARTICLE("config.tacz.client.tab.particle"),
    SCOPE("config.tacz.client.tab.scope"),
}
