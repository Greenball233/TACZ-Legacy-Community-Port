package com.tacz.legacy.client.gui

import com.tacz.legacy.client.config.ClientConfigRegistry
import com.tacz.legacy.client.config.ConfigCategory
import com.tacz.legacy.client.config.ConfigControl
import com.tacz.legacy.client.config.ConfigEntry
import com.tacz.legacy.common.config.LegacyConfigManager
import net.minecraft.client.gui.GuiButton
import net.minecraft.client.gui.GuiScreen
import net.minecraft.client.resources.I18n
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly
import kotlin.math.roundToInt

/**
 * 游戏内模组设置界面。
 *
 * 只可视化 [LegacyConfigManager.client] 客户端项；common / server 配置不进本屏，仍由服主编 cfg。
 * 左侧分组切换，右侧条目按控件类型渲染开关 / 步进数值 / 下拉；改值经条目访问器更新 data class，
 * 并回写 tacz-client.cfg 落盘。
 */
@SideOnly(Side.CLIENT)
internal class SettingsScreen : GuiScreen() {

    private val panelW = 340
    private val panelH = 240
    private val sideW = 76
    private val rowH = 24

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
        val entries = visibleEntries()
        val sideTop = top + 24

        categories.forEachIndexed { index, category ->
            buttonList.add(
                GuiButton(index, left + 8, sideTop + index * 22, sideW, 20, I18n.format(category.translationKey)),
            )
        }

        entries.forEachIndexed { row, entry ->
            val y = top + 24 + row * rowH
            when (entry.control) {
                ConfigControl.BOOL -> buttonList.add(GuiButton(100 + row, left + 236, y, 92, 16, ""))
                ConfigControl.DROPDOWN -> buttonList.add(GuiButton(100 + row, left + 196, y, 132, 16, ""))
                ConfigControl.INT, ConfigControl.FLOAT -> {
                    buttonList.add(GuiButton(200 + row, left + 236, y, 18, 16, "-"))
                    buttonList.add(GuiButton(300 + row, left + 310, y, 18, 16, "+"))
                }
            }
        }
    }

    private fun visibleEntries(): List<ConfigEntry<*>> =
        ClientConfigRegistry.byCategory(selectedCategory)

    override fun actionPerformed(button: GuiButton) {
        if (button.id in categories.indices) {
            selectedCategory = categories[button.id]
            scrollOffset = 0
            rebuildButtons()
            return
        }

        val entries = visibleEntries()
        val row = when {
            button.id in 100..199 -> button.id - 100
            button.id in 200..299 -> button.id - 200
            button.id in 300..399 -> button.id - 300
            else -> return
        }
        if (row < 0 || row >= entries.size) return
        val entry = entries[row]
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
        val l = left
        val t = top

        drawRect(l, t, l + panelW, t + panelH, TACZGuiStyle.PANEL)
        drawRect(l, t, l + panelW, t + 16, TACZGuiStyle.TITLE_BAR)
        drawRect(l, t + 16, l + panelW, t + 17, TACZGuiStyle.TITLE_DIVIDER)
        TACZGuiStyle.drawBorder(l, t, panelW, panelH)

        fontRenderer.drawString(I18n.format("gui.tacz.settings.title"), l + 8, t + 5, 0xFFFFFF)

        categories.forEachIndexed { index, category ->
            val y = t + 24 + index * 22
            val active = category == selectedCategory
            if (active) drawRect(l + 8, y, l + 8 + sideW, y + 20, TACZGuiStyle.CELL_FILL)
            val color = if (active) 0xFFFFFF else 0xFF9CA4B2.toInt()
            fontRenderer.drawString(I18n.format(category.translationKey), l + 12, y + 6, color)
        }

        visibleEntries().drop(scrollOffset).forEachIndexed { row, entry ->
            val y = t + 24 + row * rowH
            drawEntryLabel(entry, y)
            drawEntryControl(entry, row, y)
        }

        super.drawScreen(mouseX, mouseY, partialTicks)
    }

    private fun drawEntryLabel(entry: ConfigEntry<*>, y: Int) {
        fontRenderer.drawString(I18n.format(entry.translationKey), left + 92, y + 6, 0xFFDDDDDD.toInt())
        val descKey = "${entry.translationKey}.desc"
        if (I18n.hasKey(descKey)) {
            fontRenderer.drawString(I18n.format(descKey), left + 92, y + 16, 0xFF8A8F98.toInt())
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
                fontRenderer.drawString(controlText(entry), left + 258, y + 6, 0xFFFFFF)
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
}
