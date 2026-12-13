package com.tacz.legacy.client.gui

import com.tacz.legacy.client.foundation.TACZAsciiFontHelper
import com.tacz.legacy.common.block.entity.ChunkLoaderTileEntity
import com.tacz.legacy.common.inventory.ChunkLoaderContainer
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.client.ClientMessageChunkLoaderMode
import com.tacz.legacy.common.network.message.client.ClientMessageChunkLoaderSelect
import com.tacz.legacy.common.network.message.client.ClientMessageChunkLoaderTicking
import net.minecraft.client.gui.GuiButton
import net.minecraft.client.gui.inventory.GuiContainer
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.resources.I18n
import net.minecraft.entity.player.InventoryPlayer
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

@SideOnly(Side.CLIENT)
internal class ChunkLoaderScreen(
    private val menu: ChunkLoaderContainer,
    playerInventory: InventoryPlayer,
) : GuiContainer(menu) {

    init {
        xSize = 176
        ySize = 150
    }

    private val ranges: IntArray get() = ChunkLoaderTileEntity.RANGES

    private lateinit var modeButton: GuiButton
    private lateinit var tickingButton: GuiButton

    override fun initGui() {
        super.initGui()
        val btnWidth = 52
        val gap = 7
        val startX = guiLeft + 3
        ranges.forEachIndexed { index, range ->
            val button = GuiButton(
                10 + index,
                startX + index * (btnWidth + gap),
                guiTop + 86,
                btnWidth,
                20,
                "${range}×${range}",
            )
            buttonList.add(button)
        }
        modeButton = GuiButton(
            20,
            guiLeft + 8,
            guiTop + 110,
            80,
            20,
            "",
        )
        buttonList.add(modeButton)
        tickingButton = GuiButton(
            30,
            guiLeft + 90,
            guiTop + 110,
            78,
            20,
            "",
        )
        buttonList.add(tickingButton)
    }

    override fun actionPerformed(button: GuiButton) {
        if (button.id == 30) {
            val current = menu.tile?.ticking ?: false
            TACZNetworkHandler.sendToServer(ClientMessageChunkLoaderTicking(menu.windowId, !current))
            return
        }
        if (button.id == 20) {
            val current = menu.tile?.mode ?: ChunkLoaderTileEntity.MODE_REDSTONE
            val next = if (current == ChunkLoaderTileEntity.MODE_ALWAYS_ON) {
                ChunkLoaderTileEntity.MODE_REDSTONE
            } else {
                ChunkLoaderTileEntity.MODE_ALWAYS_ON
            }
            TACZNetworkHandler.sendToServer(ClientMessageChunkLoaderMode(menu.windowId, next))
            return
        }
        val index = button.id - 10
        if (index < 0 || index >= ranges.size) return
        TACZNetworkHandler.sendToServer(ClientMessageChunkLoaderSelect(menu.windowId, ranges[index]))
    }

    /** 客户端归属预判：无主 / 本人 / OP / 创造；硬校验在服务端报文里。 */
    private fun hasAccess(): Boolean {
        val te = menu.tile ?: return true
        val player = mc.player ?: return true
        val uuid = te.ownerUuid ?: return true
        return player.uniqueID == uuid || player.canUseCommand(1, "") || player.capabilities.isCreativeMode
    }

    override fun drawGuiContainerBackgroundLayer(partialTicks: Float, mouseX: Int, mouseY: Int) {
        GlStateManager.color(1f, 1f, 1f, 1f)
        // 整幅底色
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, TACZGuiStyle.PANEL)
        // 顶部标题条
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + 16, TACZGuiStyle.TITLE_BAR)
        drawRect(guiLeft, guiTop + 16, guiLeft + xSize, guiTop + 17, TACZGuiStyle.TITLE_DIVIDER)
        // 内边框：左上亮边，右下暗边
        TACZGuiStyle.drawBorder(guiLeft, guiTop, xSize, ySize)
    }

    override fun drawGuiContainerForegroundLayer(mouseX: Int, mouseY: Int) {
        val te = menu.tile

        // 标题
        TACZAsciiFontHelper.drawStringWithShadow(
            fontRenderer,
            I18n.format("block.tacz.chunk_loader"),
            10f,
            5f,
            0xFFFFFF,
        )

        // 加载范围（所选档位）
        val range = te?.range ?: ChunkLoaderTileEntity.DEFAULT_RANGE
        TACZAsciiFontHelper.drawStringWithShadow(
            fontRenderer,
            I18n.format("gui.tacz.chunk_loader.range", range, range),
            10f,
            22f,
            0xFFFFFF,
        )

        // 状态：前置色块 + 状态文字
        val active = te?.active == true
        val status = I18n.format(
            if (active) "gui.tacz.chunk_loader.active" else "gui.tacz.chunk_loader.inactive",
        )
        val statusColor = if (active) 0xFF55FF55.toInt() else 0xFF8A8F98.toInt()
        drawRect(10, 33, 16, 39, statusColor)
        TACZAsciiFontHelper.drawStringWithShadow(fontRenderer, status, 22f, 32f, statusColor)

        // 拥有者
        val owner = te?.ownerName ?: "—"
        TACZAsciiFontHelper.drawStringWithShadow(
            fontRenderer,
            I18n.format("gui.tacz.chunk_loader.owner", owner),
            10f,
            43f,
            0xCCCCCC,
        )

        // 方块坐标
        val posText = te?.getPos()?.let {
            I18n.format("gui.tacz.chunk_loader.pos", it.x, it.y, it.z)
        } ?: "—"
        TACZAsciiFontHelper.drawStringWithShadow(fontRenderer, posText, 10f, 54f, 0xFF9CA4B2.toInt())

        // 实际生效档位与覆盖区块数（受深度上限钳制后的值）
        val side = te?.effectiveSide() ?: ChunkLoaderTileEntity.DEFAULT_RANGE
        val count = te?.loadedChunkCount() ?: (ChunkLoaderTileEntity.DEFAULT_RANGE * ChunkLoaderTileEntity.DEFAULT_RANGE)
        TACZAsciiFontHelper.drawStringWithShadow(
            fontRenderer,
            I18n.format("gui.tacz.chunk_loader.actual_range", side, side, count),
            10f,
            65f,
            0xCCCCCC,
        )

        // 所选档位被深度上限截断时给出提示
        if (te?.isClamped() == true) {
            TACZAsciiFontHelper.drawStringWithShadow(
                fontRenderer,
                I18n.format("gui.tacz.chunk_loader.clamped"),
                10f,
                76f,
                0xFFFFAA00.toInt(),
            )
        }

        // 档位按钮：当前档禁用（高亮态），无权限全部禁用
        val access = hasAccess()
        buttonList.filter { it.id in 10..19 }.forEachIndexed { index, button ->
            val target = ranges[index]
            button.enabled = access && target != range
            button.displayString = "${target}×${target}"
        }

        // 模式按钮：显示当前模式，无权限禁用
        val mode = te?.mode ?: ChunkLoaderTileEntity.MODE_REDSTONE
        val modeKey = if (mode == ChunkLoaderTileEntity.MODE_ALWAYS_ON) {
            "gui.tacz.chunk_loader.mode_always_on"
        } else {
            "gui.tacz.chunk_loader.mode_redstone"
        }
        modeButton.displayString = I18n.format(
            "gui.tacz.chunk_loader.mode_label",
            I18n.format(modeKey),
        )
        modeButton.enabled = access

        // 实体激活按钮：开 = 覆盖区块实体按 tick 更新；关 = 仅加载区块
        val ticking = te?.ticking ?: false
        val tickingKey = if (ticking) {
            "gui.tacz.chunk_loader.ticking_on"
        } else {
            "gui.tacz.chunk_loader.ticking_off"
        }
        tickingButton.displayString = I18n.format(
            "gui.tacz.chunk_loader.ticking_label",
            I18n.format(tickingKey),
        )
        tickingButton.enabled = access

        // 底部版权署名（居中，暗灰）
        val copyright = I18n.format("gui.tacz.chunk_loader.copyright")
        TACZAsciiFontHelper.drawCenteredStringWithShadow(
            fontRenderer,
            copyright,
            xSize / 2,
            134,
            0xFF6A707C.toInt(),
        )
    }
}
