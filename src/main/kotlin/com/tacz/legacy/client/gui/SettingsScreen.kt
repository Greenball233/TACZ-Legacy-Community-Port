package com.tacz.legacy.client.gui

import com.tacz.legacy.client.config.ClientConfigRegistry
import com.tacz.legacy.client.config.ConfigCategory
import com.tacz.legacy.client.config.ConfigControl
import com.tacz.legacy.client.config.ConfigEntry
import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.client.foundation.TACZAsciiFontHelper
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiButton
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.resources.I18n
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly
import org.lwjgl.input.Mouse
import kotlin.math.roundToInt

/**
 * 游戏内模组设置界面（冷蓝亚克力风格）。
 *
 * 只可视化 [LegacyConfigManager.client] 客户端项；common / server 配置不进本屏，仍由服主编 cfg。
 * 左侧分组切换，右侧条目按控件类型渲染开关 / 步进数值 / 下拉；改值经条目访问器更新 data class，
 * 并回写 tacz-client.cfg 落盘。
 *
 * 视觉：更深的半透蓝灰磨砂底 + 顶部内高光 + 低对比细边框 + 标题条分层；分组选中半透明高亮与冷蓝竖条；
 * 面板外一层轻暗化罩层聚焦面板。1.12.2 GUI 无高斯模糊 / 圆角 API，磨砂质感由半透分层与细边框模拟。
 */
@SideOnly(Side.CLIENT)
internal class SettingsScreen : GuiScreen() {

    private val panelW = 340
    private val panelH = 240
    private val sideW = 76
    private val rowH = 26
    /** 条目标签 / 说明文字可用宽度（控件区左侧）。 */
    private val labelAreaW = 138
    /** 内容右界（面板右内边距）。 */
    private val contentRight: Int get() = left + panelW - 10
    /** 内容区可见行数（面板高 − 标题条占 24）。 */
    private val visibleRows: Int get() = (panelH - 24) / rowH

    private val left: Int get() = (width - panelW) / 2
    private val top: Int get() = (height - panelH) / 2

    private var selectedCategory: ConfigCategory = ConfigCategory.RENDER
    private var scrollOffset = 0

    private val categories: List<ConfigCategory> = ConfigCategory.values().toList()

    override fun initGui() {
        buttonList.clear()
        rebuildButtons()
    }

    private fun rebuildButtons() {
        buttonList.clear()
        val entries = visibleList()
        val sideTop = top + 24

        categories.forEachIndexed { index, category ->
            // 分类按钮只留背景与高亮竖条；文字统一在 drawScreen 画一遍，避免叠字。
            buttonList.add(
                AcrylicButton(index, left + 8, sideTop + index * 22, sideW, 20,
                    "", highlighted = category == selectedCategory),
            )
        }

        entries.forEachIndexed { row, entry ->
            val y = top + 24 + row * rowH
            val right = contentRight
            when (entry.control) {
                ConfigControl.BOOL -> buttonList.add(AcrylicButton(100 + row, right - 96, y, 96, 16, ""))
                ConfigControl.DROPDOWN -> buttonList.add(AcrylicButton(100 + row, right - 132, y, 132, 16, ""))
                ConfigControl.INT, ConfigControl.FLOAT -> {
                    buttonList.add(AcrylicButton(200 + row, right - 40, y, 18, 16, "-"))
                    buttonList.add(AcrylicButton(300 + row, right - 18, y, 18, 16, "+"))
                }
            }
        }
    }

    private fun allEntries(): List<ConfigEntry<*>> =
        ClientConfigRegistry.byCategory(selectedCategory)

    /** 当前分类下经滚动偏移后可见的条目；按钮行号与本列表行号一一对应。 */
    private fun visibleList(): List<ConfigEntry<*>> =
        allEntries().drop(scrollOffset).take(visibleRows)

    override fun actionPerformed(button: GuiButton) {
        if (button.id in categories.indices) {
            selectedCategory = categories[button.id]
            scrollOffset = 0
            rebuildButtons()
            return
        }

        val row = when {
            button.id in 100..199 -> button.id - 100
            button.id in 200..299 -> button.id - 200
            button.id in 300..399 -> button.id - 300
            else -> return
        }
        if (row < 0) return
        val realIndex = scrollOffset + row
        val all = allEntries()
        if (realIndex !in all.indices) return
        val entry = all[realIndex]
        val dir = when {
            button.id in 200..299 -> -1
            button.id in 300..399 -> 1
            else -> 0
        }

        when (entry.control) {
            ConfigControl.BOOL -> toggleBool(entry)
            ConfigControl.DROPDOWN -> cycleDropdown(entry)
            ConfigControl.INT -> stepInt(entry, dir)
            ConfigControl.FLOAT -> stepFloat(entry, dir)
        }
    }

    override fun handleMouseInput() {
        super.handleMouseInput()
        val wheel = Mouse.getEventDWheel()
        if (wheel == 0) return

        val mouseX = Mouse.getEventX() * width / mc.displayWidth
        val mouseY = height - Mouse.getEventY() * height / mc.displayHeight - 1
        // 仅在右侧条目区滚动；左侧分组区不参与列表滚动。
        if (mouseX < left + 88 || mouseX > left + panelW - 8 || mouseY < top + 24 || mouseY > top + panelH - 8) return

        val maxOffset = (allEntries().size - visibleRows).coerceAtLeast(0)
        val delta = if (wheel > 0) -1 else 1
        scrollOffset = (scrollOffset + delta).coerceIn(0, maxOffset)
        rebuildButtons()
    }

    private fun toggleBool(entry: ConfigEntry<*>) {
        val next = !(entry.getRaw() as Boolean)
        entry.setRaw(next)
        LegacyConfigManager.writeClientEntry(entry.cfgGroup, entry.key, next)
    }

    private fun cycleDropdown(entry: ConfigEntry<*>) {
        val opts = entry.options
        if (opts.isEmpty()) return
        val current = entry.getRaw() as String
        val index = opts.indexOf(current).let { if (it < 0) 0 else it }
        val next = opts[(index + 1) % opts.size]
        entry.setRaw(next)
        LegacyConfigManager.writeClientEntry(entry.cfgGroup, entry.key, next)
    }

    private fun stepInt(entry: ConfigEntry<*>, dir: Int) {
        val min = entry.min as Int? ?: 0
        val max = entry.max as Int? ?: Int.MAX_VALUE
        val next = (entry.getRaw() as Int + dir).coerceIn(min, max)
        entry.setRaw(next)
        LegacyConfigManager.writeClientEntry(entry.cfgGroup, entry.key, next)
    }

    private fun stepFloat(entry: ConfigEntry<*>, dir: Int) {
        val min = entry.min as Double? ?: 0.0
        val max = entry.max as Double? ?: Double.MAX_VALUE
        val step = 0.1
        val next = (entry.getRaw() as Double + dir * step).coerceIn(min, max)
        entry.setRaw(next)
        LegacyConfigManager.writeClientEntry(entry.cfgGroup, entry.key, next)
    }

    override fun drawScreen(mouseX: Int, mouseY: Int, partialTicks: Float) {
        drawDefaultBackground()
        // 面板外轻暗化罩层，聚焦面板又不透死背后场景。
        drawRect(0, 0, width, height, OVERLAY)

        val l = left
        val t = top

        // 面板磨砂底 + 顶部内高光 + 低对比细边框。
        drawRect(l, t, l + panelW, t + panelH, PANEL)
        drawRect(l, t, l + panelW, t + 1, PANEL_HIGHLIGHT)
        drawRect(l, t, l + 1, t + panelH, PANEL_HIGHLIGHT)
        drawRect(l, t + panelH - 1, l + panelW, t + panelH, PANEL_SHADOW)
        drawRect(l + panelW - 1, t, l + panelW, t + panelH, PANEL_SHADOW)

        // 标题条分层。
        drawRect(l, t, l + panelW, t + 16, TITLE_BAR)
        drawRect(l, t + 16, l + panelW, t + 17, TITLE_DIVIDER)
        fontRenderer.drawString(I18n.format("gui.tacz.settings.title"), l + 8, t + 5, 0xFFFFFF)

        categories.forEachIndexed { index, category ->
            val y = t + 24 + index * 22
            val active = category == selectedCategory
            if (active) {
                drawRect(l + 8, y, l + 8 + sideW, y + 20, CELL_FILL)
                drawRect(l + 8, y, l + 10, y + 20, ACCENT_BAR)
            }
            val color = if (active) 0xFFFFFF else GROUP_IDLE
            fontRenderer.drawString(I18n.format(category.translationKey), l + 12, y + 6, color)
        }

        visibleList().forEachIndexed { row, entry ->
            val y = t + 24 + row * rowH
            drawEntryLabel(entry, y)
            drawEntryControl(entry, row, y)
        }

        super.drawScreen(mouseX, mouseY, partialTicks)
    }

    private fun drawEntryLabel(entry: ConfigEntry<*>, y: Int) {
        val label = TACZAsciiFontHelper.trimStringToWidth(
            fontRenderer, I18n.format(entry.translationKey), labelAreaW,
        )
        fontRenderer.drawString(label, left + 92, y + 5, LABEL)
        val descKey = "${entry.translationKey}.desc"
        if (I18n.hasKey(descKey)) {
            val desc = TACZAsciiFontHelper.trimStringToWidth(
                fontRenderer, I18n.format(descKey), labelAreaW,
            )
            fontRenderer.drawString(desc, left + 92, y + 15, DESC)
        }
    }

    private fun drawEntryControl(entry: ConfigEntry<*>, row: Int, y: Int) {
        when (entry.control) {
            ConfigControl.BOOL, ConfigControl.DROPDOWN -> {
                buttonList.firstOrNull { it.id == 100 + row }?.let {
                    it.displayString = controlText(entry)
                }
            }
            ConfigControl.INT, ConfigControl.FLOAT -> {
                fontRenderer.drawString(controlText(entry), contentRight - 64, y + 6, 0xFFFFFF)
            }
        }
    }

    private fun controlText(entry: ConfigEntry<*>): String = when (entry.control) {
        ConfigControl.BOOL -> if (entry.getRaw() as Boolean)
            I18n.format("gui.tacz.settings.on") else I18n.format("gui.tacz.settings.off")
        ConfigControl.DROPDOWN -> entry.getRaw() as String
        ConfigControl.INT -> (entry.getRaw() as Int).toString()
        ConfigControl.FLOAT -> formatDouble(entry.getRaw() as Double)
    }

    private fun formatDouble(value: Double): String {
        if (value.isInfinite()) return "∞"
        val rounded = (value * 100).roundToInt() / 100.0
        return rounded.toString()
    }

    override fun doesGuiPauseGame(): Boolean = false

    /** 冷蓝亚克力配色（ARGB）。 */
    private companion object {
        /** 面板外轻暗化罩层。 */
        const val OVERLAY = 0x38000000.toInt()
        /** 面板磨砂底（深蓝灰）。 */
        const val PANEL = 0xD6151B26.toInt()
        /** 面板顶部 / 左侧内高光。 */
        const val PANEL_HIGHLIGHT = 0x663A4658.toInt()
        /** 面板底部 / 右侧阴影边。 */
        const val PANEL_SHADOW = 0x400A0D12.toInt()
        /** 标题条底色。 */
        const val TITLE_BAR = 0xE0242C39.toInt()
        /** 标题条下沿分隔线。 */
        const val TITLE_DIVIDER = 0x663A4658.toInt()
        /** 分组选中底。 */
        const val CELL_FILL = 0x5535415A.toInt()
        /** 分组选中竖条（冷蓝）。 */
        const val ACCENT_BAR = 0xFF7FB2E8.toInt()
        /** 分组未选文字。 */
        const val GROUP_IDLE = 0xFF9AA5B5.toInt()
        /** 条目标签文字。 */
        const val LABEL = 0xFFE3E8F0.toInt()
        /** 条目说明文字。 */
        const val DESC = 0xFF8A93A3.toInt()
        /** 按钮描边。 */
        const val BUTTON_BORDER = 0x554A5666.toInt()
    }

    /** 亚克力按钮：半透明深蓝底 + 低亮描边，悬停提亮。 */
    private inner class AcrylicButton(
        id: Int,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        text: String,
        private val highlighted: Boolean = false,
    ) : GuiButton(id, x, y, width, height, text) {

        override fun drawButton(mc: Minecraft, mouseX: Int, mouseY: Int, partialTicks: Float) {
            if (!visible) return
            val hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height
            val fill = when {
                highlighted -> 0x5535415A
                hovered -> 0x4D3A4658
                else -> 0x332A3240
            }
            drawRect(x, y, x + width, y + height, fill)
            drawRect(x, y, x + width, y + 1, BUTTON_BORDER)
            drawRect(x, y, x + 1, y + height, BUTTON_BORDER)
            drawRect(x + width - 1, y, x + width, y + height, BUTTON_BORDER)
            drawRect(x, y + height - 1, x + width, y + height, BUTTON_BORDER)
            val color = if (hovered || highlighted) 0xFFDCE4EF.toInt() else 0xFFC2CBD8.toInt()
            drawString(mc, displayString, color)
        }

        private fun drawString(mc: Minecraft, text: String, color: Int) {
            if (text.isEmpty()) return
            val tx = x + (width - mc.fontRenderer.getStringWidth(text)) / 2
            val ty = y + (height - mc.fontRenderer.FONT_HEIGHT) / 2
            mc.fontRenderer.drawStringWithShadow(text, tx.toFloat(), ty.toFloat(), color)
        }
    }
}
