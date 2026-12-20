package com.tacz.legacy.client.gui.hud

import com.tacz.legacy.api.item.attachment.AttachmentType
import com.tacz.legacy.api.item.gun.FireMode
import com.tacz.legacy.client.foundation.TACZAsciiFontHelper
import com.tacz.legacy.client.gui.TACZGuiModelPreviewRenderer
import com.tacz.legacy.client.resource.TACZClientAssetManager
import com.tacz.legacy.common.item.LegacyRuntimeTooltipSupport
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Gui
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.RenderHelper
import net.minecraft.util.ResourceLocation
import net.minecraft.util.math.MathHelper
import net.minecraft.util.text.translation.I18n
import java.text.DecimalFormat

/**
 * HUD 弹药卡片渲染组件。
 *
 * 消费 [GunHudSnapshot] 与 [GunHudLayout]，只负责绘制；取数在快照层，坐标在布局层。
 * 冷蓝亚克力卡片：左侧 3D 枪模，右侧弹药 / 备弹 / 射击模式，底部一排 16px 配件槽。
 * 配件槽用 2D 物品图标（低配流畅、小格内清晰）；空槽 / 不可用槽画半透明类型图标。
 */
internal object GunHudRenderer {
    private val SEMI: ResourceLocation = ResourceLocation("tacz", "textures/hud/fire_mode_semi.png")
    private val AUTO: ResourceLocation = ResourceLocation("tacz", "textures/hud/fire_mode_auto.png")
    private val BURST: ResourceLocation = ResourceLocation("tacz", "textures/hud/fire_mode_burst.png")
    private val HEAT_BASE: ResourceLocation = ResourceLocation("tacz", "textures/hud/heat_base.png")

    private val SLOT_FRAME: ResourceLocation = ResourceLocation("tacz", "textures/gui/refit_slot.png")
    private val SLOT_ICONS: ResourceLocation = ResourceLocation("tacz", "textures/gui/refit_slot_icons.png")
    private const val SLOT_ICON_UV: Int = 32
    private const val SLOT_ICON_TEX_WIDTH: Int = SLOT_ICON_UV * 7

    private val heatPercentFormat: DecimalFormat = DecimalFormat("0.0%")
    private var heatScale: Float = 0.75f

    // HUD 枪模 3D 预览参数：模型顶点已 /16 归一，可见边长 ≈ scale 像素；真机目测微调。
    private const val GUN_PREVIEW_SCALE: Float = 6.5f
    private const val GUN_PREVIEW_YAW: Float = -26.0f
    private const val GUN_PREVIEW_PITCH: Float = 10.0f

    fun render(snapshot: GunHudSnapshot, width: Int, height: Int) {
        val mc = Minecraft.getMinecraft()
        val font = mc.fontRenderer
        val layout = GunHudLayout.measure(width, height, snapshot.currentAmmoText, font)

        drawCard(layout)

        // 当前弹药大字（右对齐到卡片右边界）。
        val ammoText = snapshot.currentAmmoText
        val ammoW = TACZAsciiFontHelper.getStringWidth(font, ammoText)
        GlStateManager.pushMatrix()
        GlStateManager.scale(1.35f, 1.35f, 1f)
        TACZAsciiFontHelper.drawString(
            font, ammoText,
            (layout.ammoX - ammoW * 1.35f) / 1.35f, (layout.ammoY / 1.35f).toFloat(),
            snapshot.ammoCountColor, false,
        )
        GlStateManager.popMatrix()

        // 备弹小字（右对齐）。
        val reserveText = snapshot.reserveText
        val reserveW = TACZAsciiFontHelper.getStringWidth(font, reserveText)
        GlStateManager.pushMatrix()
        GlStateManager.scale(0.75f, 0.75f, 1f)
        TACZAsciiFontHelper.drawString(
            font,
            reserveText,
            (layout.reserveX - reserveW * 0.75f) / 0.75f,
            (layout.reserveY / 0.75f).toFloat(),
            snapshot.reserveColor, false,
        )
        GlStateManager.popMatrix()

        // 优先 3D 枪模预览；模型解析/渲染失败时回退枪包 2D HUD 贴图。
        val rendered3d = TACZGuiModelPreviewRenderer.renderStackPreview(
            snapshot.gunStack,
            layout.modelCenterX,
            layout.modelCenterY,
            GUN_PREVIEW_SCALE,
            GUN_PREVIEW_YAW,
            GUN_PREVIEW_PITCH,
            AttachmentType.NONE,
            fitWidth = GunHudLayout.MODEL_AREA_W - 6.0f,
            fitHeight = GunHudLayout.MODEL_AREA_H - 6.0f,
        )
        if (!rendered3d) {
            val hudTexture = when {
                snapshot.currentAmmo <= 0 || snapshot.overheatLocked -> snapshot.hudEmpty ?: snapshot.hudPrimary
                else -> snapshot.hudPrimary
            }
            if (hudTexture != null) {
                mc.textureManager.bindTexture(hudTexture)
                if ((snapshot.currentAmmo <= 0 || snapshot.overheatLocked) && snapshot.hudEmpty == null) {
                    GlStateManager.color(1f, 0.3f, 0.3f, 1f)
                } else {
                    GlStateManager.color(1f, 1f, 1f, 1f)
                }
                val iconW = 34
                val iconH = 11
                val iconX = (layout.modelCenterX - iconW / 2.0f).toInt()
                val iconY = (layout.modelCenterY - iconH / 2.0f).toInt()
                Gui.drawModalRectWithCustomSizedTexture(iconX, iconY, 0f, 0f, iconW, iconH, iconW.toFloat(), iconH.toFloat())
                GlStateManager.color(1f, 1f, 1f, 1f)
            }
        }

        val fireModeTexture = when (snapshot.fireMode) {
            FireMode.AUTO -> AUTO
            FireMode.BURST -> BURST
            else -> SEMI
        }
        mc.textureManager.bindTexture(fireModeTexture)
        Gui.drawModalRectWithCustomSizedTexture(
            layout.fireModeX,
            layout.fireModeY,
            0f,
            0f,
            10,
            10,
            10f,
            10f,
        )

        snapshot.heatInfo?.let { heat ->
            renderHeatBar(mc, width, height, heat.current / heat.max, heat.locked)
        }

        renderAttachmentSlots(mc, layout, snapshot.slots)
    }

    private fun drawCard(layout: GunHudLayout) {
        val l = layout.cardLeft
        val t = layout.cardTop
        val w = layout.cardW
        val h = layout.cardH
        Gui.drawRect(l, t, l + w, t + h, CARD_PANEL)
        // 顶部 / 左侧内高光，底部 / 右侧阴影边。
        Gui.drawRect(l, t, l + w, t + 1, CARD_HIGHLIGHT)
        Gui.drawRect(l, t, l + 1, t + h, CARD_HIGHLIGHT)
        Gui.drawRect(l, t + h - 1, l + w, t + h, CARD_SHADOW)
        Gui.drawRect(l + w - 1, t, l + w, t + h, CARD_SHADOW)
    }

    private fun renderAttachmentSlots(mc: Minecraft, layout: GunHudLayout, slots: List<HudAttachmentSlot>) {
        val size = layout.slotSize
        var x = layout.slotStartX
        val y = layout.slotStartY
        for (slot in slots) {
            drawSlotFrame(x, y, size, slot.allowed)

            if (!slot.installed.isEmpty) {
                // 槽内用 2D 物品图标：低配流畅且图标清晰；原版物品按 16px 绘制，这里缩放到槽位尺寸。
                val iconScale = size / 16f
                GlStateManager.pushMatrix()
                GlStateManager.translate(x.toFloat(), y.toFloat(), 0f)
                GlStateManager.scale(iconScale, iconScale, 1f)
                RenderHelper.enableGUIStandardItemLighting()
                mc.renderItem.renderItemAndEffectIntoGUI(slot.installed, 0, 0)
                RenderHelper.disableStandardItemLighting()
                GlStateManager.popMatrix()
            } else {
                drawTypeIcon(mc, x, y, size, slot.type, slot.allowed)
            }
            x += size + layout.slotGap
        }
    }

    private fun drawSlotFrame(x: Int, y: Int, size: Int, allowed: Boolean) {
        val border = if (allowed) SLOT_BORDER else SLOT_BORDER_OFF
        Gui.drawRect(x, y, x + size, y + size, SLOT_FRAME_FILL)
        Gui.drawRect(x, y, x + size, y + 1, border)
        Gui.drawRect(x, y, x + 1, y + size, border)
        Gui.drawRect(x + size - 1, y, x + size, y + size, border)
        Gui.drawRect(x, y + size - 1, x + size, y + size, border)
    }

    private fun drawTypeIcon(mc: Minecraft, x: Int, y: Int, size: Int, type: AttachmentType, allowed: Boolean) {
        val u = slotIconU(type, allowed)
        val inner = size - 4
        mc.textureManager.bindTexture(SLOT_ICONS)
        GlStateManager.disableLighting()
        GlStateManager.enableBlend()
        GlStateManager.color(1f, 1f, 1f, if (allowed) 0.82f else 0.42f)
        Gui.drawModalRectWithCustomSizedTexture(
            x + 2,
            y + 2,
            u.toFloat(),
            0f,
            inner,
            inner,
            SLOT_ICON_TEX_WIDTH.toFloat(),
            SLOT_ICON_UV.toFloat(),
        )
        GlStateManager.color(1f, 1f, 1f, 1f)
    }

    private fun slotIconU(type: AttachmentType, allowed: Boolean): Int {
        if (!allowed) return SLOT_ICON_UV * 6
        return when (type) {
            AttachmentType.GRIP -> SLOT_ICON_UV * 0
            AttachmentType.LASER -> SLOT_ICON_UV * 1
            AttachmentType.MUZZLE -> SLOT_ICON_UV * 2
            AttachmentType.SCOPE -> SLOT_ICON_UV * 3
            AttachmentType.STOCK -> SLOT_ICON_UV * 4
            AttachmentType.EXTENDED_MAG -> SLOT_ICON_UV * 5
            AttachmentType.NONE -> SLOT_ICON_UV * 6
        }
    }

    private fun renderHeatBar(mc: Minecraft, width: Int, height: Int, rawPercent: Float, locked: Boolean) {
        val percent = rawPercent.coerceIn(0f, 1f)
        val scaleTarget = percent / 8f + 0.75f
        when {
            heatScale < scaleTarget -> heatScale += 0.05f
            heatScale > scaleTarget -> heatScale -= 0.025f
        }
        if (heatScale > scaleTarget - 0.03f && heatScale < scaleTarget + 0.055f) {
            heatScale = scaleTarget
        }

        val scaledWidth = (width / heatScale).toInt()
        val scaledHeight = (height / heatScale).toInt()
        val tick = mc.player?.ticksExisted ?: 0
        val color = heatColor(percent, locked, tick)

        GlStateManager.pushMatrix()
        GlStateManager.scale(heatScale, heatScale, 1f)
        Gui.drawRect(
            scaledWidth / 2 - 30,
            scaledHeight / 2 + 30,
            scaledWidth / 2 - 30 + (percent * 60f).toInt(),
            scaledHeight / 2 + 34,
            color,
        )
        mc.textureManager.bindTexture(HEAT_BASE)
        if (locked) {
            if (tick % 20 < 10) {
                GlStateManager.color(1f, 0.1f, 0.1f, 1f)
            } else {
                GlStateManager.color(1f, 1f, 0.1f, 1f)
            }
        }
        Gui.drawModalRectWithCustomSizedTexture(scaledWidth / 2 - 64, scaledHeight / 2 - 44, 0f, 0f, 128, 128, 128f, 128f)
        GlStateManager.color(1f, 1f, 1f, 1f)
        val percentText = if (locked) I18n.translateToLocal("hud.tacz.heat.overheat") else heatPercentFormat.format(percent.toDouble())
        val textColor = if (locked) {
            if (tick % 20 < 10) 0xFFFF0000.toInt() else 0xFFFFFF00.toInt()
        } else {
            0xFFFFFFFF.toInt()
        }
        TACZAsciiFontHelper.drawStringWithShadow(
            mc.fontRenderer,
            percentText,
            (scaledWidth / 2f - TACZAsciiFontHelper.getStringWidth(mc.fontRenderer, percentText) / 2f),
            (scaledHeight / 2f + 38f),
            textColor,
        )
        GlStateManager.popMatrix()
    }

    private fun heatColor(percent: Float, locked: Boolean, tickCount: Int): Int {
        if (locked) {
            return if (tickCount % 20 < 10) 0x9FFF0000.toInt() else 0x9FFFFF00.toInt()
        }
        if (percent < 0.4f) {
            return 0x9FFFFFFF.toInt()
        }
        return if (percent <= 0.65f) {
            lerpColor((percent * 4f - 1.6f).coerceIn(0f, 1f), 0x9FFFFFFF.toInt(), 0x9FFFFF00.toInt())
        } else {
            lerpColor(((percent - 0.65f) / 0.35f).coerceIn(0f, 1f), 0x9FFFFF00.toInt(), 0x9FFF0000.toInt())
        }
    }

    private fun lerpColor(progress: Float, start: Int, end: Int): Int {
        val clamped = MathHelper.clamp(progress, 0f, 1f)
        val a = ((start ushr 24 and 0xFF) + ((end ushr 24 and 0xFF) - (start ushr 24 and 0xFF)) * clamped).toInt()
        val r = ((start ushr 16 and 0xFF) + ((end ushr 16 and 0xFF) - (start ushr 16 and 0xFF)) * clamped).toInt()
        val g = ((start ushr 8 and 0xFF) + ((end ushr 8 and 0xFF) - (start ushr 8 and 0xFF)) * clamped).toInt()
        val b = ((start and 0xFF) + ((end and 0xFF) - (start and 0xFF)) * clamped).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private const val CARD_PANEL = 0xD6151B26.toInt()
    private const val CARD_HIGHLIGHT = 0x663A4658.toInt()
    private const val CARD_SHADOW = 0x400A0D12.toInt()
    private const val SLOT_FRAME_FILL = 0x332A3240.toInt()
    private const val SLOT_BORDER = 0x554A5666.toInt()
    private const val SLOT_BORDER_OFF = 0x3A3F48.toInt()
}
