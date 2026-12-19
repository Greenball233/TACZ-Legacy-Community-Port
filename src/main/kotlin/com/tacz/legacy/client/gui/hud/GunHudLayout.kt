package com.tacz.legacy.client.gui.hud

import net.minecraft.client.gui.FontRenderer

/**
 * HUD 弹药卡片布局度量。
 *
 * 卡片锚定屏幕右下：左侧 3D 枪模展示区，右侧当前弹药 / 备弹 / 射击模式，底部一排配件槽。
 * 所有坐标集中在本层，渲染器只按度量结果绘制；尺寸常量集中在此便于真机微调。
 */
internal data class GunHudLayout(
    val cardLeft: Int,
    val cardTop: Int,
    val cardW: Int,
    val cardH: Int,
    val modelCenterX: Float,
    val modelCenterY: Float,
    val ammoX: Int,
    val ammoY: Int,
    val reserveX: Int,
    val reserveY: Int,
    val fireModeX: Int,
    val fireModeY: Int,
    val slotSize: Int,
    val slotGap: Int,
    val slotStartX: Int,
    val slotStartY: Int,
) {
    companion object {
        private const val MARGIN = 6
        private const val PAD = 7
        private const val CARD_W = 128
        private const val CARD_H = 52
        private const val MODEL_AREA_W = 52
        private const val MODEL_AREA_H = 30
        const val SLOT_SIZE = 14
        private const val SLOT_GAP = 2

        fun measure(width: Int, height: Int, currentText: String, font: FontRenderer): GunHudLayout {
            val cardLeft = width - MARGIN - CARD_W
            val cardTop = height - MARGIN - CARD_H
            val modelCenterX = cardLeft + PAD + MODEL_AREA_W / 2.0f
            val modelCenterY = cardTop + PAD + MODEL_AREA_H / 2.0f
            val ammoX = cardLeft + CARD_W - PAD
            val ammoY = cardTop + PAD + 2
            val reserveX = cardLeft + CARD_W - PAD
            val reserveY = ammoY + 16
            val fireModeX = reserveX - 12
            val fireModeY = reserveY + 2
            val slotStartX = cardLeft + PAD
            val slotStartY = cardTop + CARD_H - PAD - SLOT_SIZE
            return GunHudLayout(
                cardLeft = cardLeft,
                cardTop = cardTop,
                cardW = CARD_W,
                cardH = CARD_H,
                modelCenterX = modelCenterX,
                modelCenterY = modelCenterY,
                ammoX = ammoX,
                ammoY = ammoY,
                reserveX = reserveX,
                reserveY = reserveY,
                fireModeX = fireModeX,
                fireModeY = fireModeY,
                slotSize = SLOT_SIZE,
                slotGap = SLOT_GAP,
                slotStartX = slotStartX,
                slotStartY = slotStartY,
            )
        }
    }
}
