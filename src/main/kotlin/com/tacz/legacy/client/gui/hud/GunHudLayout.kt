package com.tacz.legacy.client.gui.hud

import com.tacz.legacy.client.foundation.TACZAsciiFontHelper
import net.minecraft.client.gui.FontRenderer

/**
 * HUD 弹药卡片布局度量。
 *
 * 阶段一保持与现有渲染逐像素对齐：坐标表达式沿用原硬编码偏移，先集中到布局层，
 * 渲染器只按度量结果绘制；后续自适应宽度/槽位横排在布局层迭代。
 */
internal data class GunHudLayout(
    val lineX: Int,
    val lineTop: Int,
    val lineBottom: Int,
    val ammoTextX: Int,
    val ammoTextY: Int,
    val reserveTextX: Int,
    val reserveTextY: Int,
    val hudIconX: Int,
    val hudIconY: Int,
    val hudIconCenterX: Float,
    val hudIconCenterY: Float,
    val fireModeX: Int,
    val fireModeY: Int,
    val slotSize: Int,
    val slotGap: Int,
    val slotStartX: Int,
    val slotStartY: Int,
) {
    companion object {
        // HUD 槽位图标尺寸/间距先取默认值，真机目测后微调。
        private const val SLOT_SIZE: Int = 8
        private const val SLOT_GAP: Int = 2

        fun measure(width: Int, height: Int, currentText: String, font: FontRenderer): GunHudLayout {
            val ammoWidth = TACZAsciiFontHelper.getStringWidth(font, currentText) * 1.5f
            val hudIconX = width - 117
            val hudIconY = height - 44
            return GunHudLayout(
                lineX = width - 75,
                lineTop = height - 43,
                lineBottom = height - 25,
                ammoTextX = ((width - 70) / 1.5f).toInt(),
                ammoTextY = ((height - 43) / 1.5f).toInt(),
                reserveTextX = ((width - 68 + ammoWidth) / 0.8f).toInt(),
                reserveTextY = ((height - 43) / 0.8f).toInt(),
                hudIconX = hudIconX,
                hudIconY = hudIconY,
                hudIconCenterX = hudIconX + 19.5f,
                hudIconCenterY = hudIconY + 6.5f,
                fireModeX = (width - 68.5f + ammoWidth).toInt(),
                fireModeY = height - 38,
                slotSize = SLOT_SIZE,
                slotGap = SLOT_GAP,
                slotStartX = hudIconX,
                slotStartY = height - 13,
            )
        }
    }
}
