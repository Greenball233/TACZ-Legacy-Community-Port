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
import net.minecraft.util.ResourceLocation
import net.minecraft.util.math.MathHelper
import net.minecraft.util.text.translation.I18n
import java.text.DecimalFormat

/**
 * HUD 弹药卡片渲染组件。
 *
 * 消费 [GunHudSnapshot] 与 [GunHudLayout]，只负责绘制；取数在快照层，坐标在布局层。
 * 阶段一与原渲染逐像素对齐，未引入新的视觉元素。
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

    // HUD 枪模 3D 预览参数：槽位较小，缩放/朝向先取默认值，真机目测后微调。
    private const val HUD_PREVIEW_SCALE: Float = 1.6f
    private const val HUD_PREVIEW_YAW: Float = 0.0f
    private const val HUD_PREVIEW_PITCH: Float = 12.0f

    fun render(snapshot: GunHudSnapshot, width: Int, height: Int) {
        val mc = Minecraft.getMinecraft()
        val font = mc.fontRenderer
        val layout = GunHudLayout.measure(width, height, snapshot.currentAmmoText, font)

        // 上游保留的 1px 竖线。
        Gui.drawRect(layout.lineX, layout.lineTop, layout.lineX + 1, layout.lineBottom, 0xFFFFFFFF.toInt())

        GlStateManager.pushMatrix()
        GlStateManager.scale(1.5f, 1.5f, 1f)
        TACZAsciiFontHelper.drawString(font, snapshot.currentAmmoText, layout.ammoTextX, layout.ammoTextY, snapshot.ammoCountColor)
        GlStateManager.popMatrix()

        GlStateManager.pushMatrix()
        GlStateManager.scale(0.8f, 0.8f, 1f)
        TACZAsciiFontHelper.drawString(
            font,
            snapshot.reserveText,
            layout.reserveTextX,
            layout.reserveTextY,
            snapshot.reserveColor,
        )
        GlStateManager.popMatrix()

        // 优先 3D 枪模预览；模型解析/渲染失败时回退枪包 2D HUD 贴图。
        val rendered3d = TACZGuiModelPreviewRenderer.renderStackPreview(
            snapshot.gunStack,
            layout.hudIconCenterX,
            layout.hudIconCenterY,
            HUD_PREVIEW_SCALE,
            HUD_PREVIEW_YAW,
            HUD_PREVIEW_PITCH,
            AttachmentType.NONE,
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
                Gui.drawModalRectWithCustomSizedTexture(layout.hudIconX, layout.hudIconY, 0f, 0f, 39, 13, 39f, 13f)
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

    private fun renderAttachmentSlots(mc: Minecraft, layout: GunHudLayout, slots: List<HudAttachmentSlot>) {
        val size = layout.slotSize
        val inner = (size - 2).coerceAtLeast(4)
        var x = layout.slotStartX
        val y = layout.slotStartY
        for (slot in slots) {
            mc.textureManager.bindTexture(SLOT_FRAME)
            GlStateManager.color(1f, 1f, 1f, 1f)
            Gui.drawModalRectWithCustomSizedTexture(x + 1, y + 1, 1f, 1f, size - 2, size - 2, size.toFloat(), size.toFloat())

            when {
                slot.slotTexture != null -> {
                    val texture = TACZClientAssetManager.getTextureLocation(slot.slotTexture) ?: continue
                    mc.textureManager.bindTexture(texture)
                    GlStateManager.disableLighting()
                    GlStateManager.enableBlend()
                    GlStateManager.enableAlpha()
                    Gui.drawModalRectWithCustomSizedTexture(x + 1, y + 1, 0f, 0f, inner, inner, 16f, 16f)
                }

                else -> {
                    // 已装但无槽位贴图的物品栈图标（16px 固定尺寸）暂不在 HUD 绘制，回本地真机按类型图标补齐。
                    val u = slotIconU(slot.type, slot.allowed)
                    mc.textureManager.bindTexture(SLOT_ICONS)
                    GlStateManager.disableLighting()
                    GlStateManager.color(1f, 1f, 1f, if (slot.allowed) 0.96f else 0.72f)
                    Gui.drawModalRectWithCustomSizedTexture(
                        x + 2,
                        y + 2,
                        u.toFloat(),
                        0f,
                        inner - 2,
                        inner - 2,
                        SLOT_ICON_TEX_WIDTH.toFloat(),
                        SLOT_ICON_UV.toFloat(),
                    )
                    GlStateManager.color(1f, 1f, 1f, 1f)
                }
            }
            x += size + layout.slotGap
        }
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
}
