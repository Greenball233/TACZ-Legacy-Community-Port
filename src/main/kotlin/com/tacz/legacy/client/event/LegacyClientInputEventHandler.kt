package com.tacz.legacy.client.event

import com.tacz.legacy.api.entity.IGunOperator
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.client.gameplay.LegacyClientPlayerGunBridge
import com.tacz.legacy.client.input.LegacyKeyBindings
import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.common.config.SyncedConfigHolder
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.TickEvent

/** 趴下输入动作：NONE=本 tick 不动（也不发包），TOGGLE=翻转一次，STAND=站起一次。 */
internal enum class CrawlInputAction { NONE, TOGGLE, STAND }

/**
 * 纯输入判定（单测可直接驱动），镜像上游 CrawlKey.onCrawlInput：
 * 先算 crawlAllowed；不允许时只在"按住模式且正趴着"站起一次，其余情况 NONE——
 * 避免旧写法在"不允许但按住键"时每 tick 调一次 crawl() 造成发包 spam。
 * 允许时按住模式只在期望状态与当前状态不同才翻转；切换模式按按键边沿翻转。
 */
internal fun crawlInputAction(
    holdToCrawl: Boolean,
    keyDown: Boolean,
    pressedCount: Int,
    crawling: Boolean,
    crawlAllowed: Boolean,
): CrawlInputAction {
    if (!crawlAllowed) {
        return if (holdToCrawl && crawling) CrawlInputAction.STAND else CrawlInputAction.NONE
    }
    if (!holdToCrawl) {
        return if (pressedCount > 0) CrawlInputAction.TOGGLE else CrawlInputAction.NONE
    }
    return if (keyDown != crawling) CrawlInputAction.TOGGLE else CrawlInputAction.NONE
}

internal object LegacyClientInputEventHandler {
    @SubscribeEvent
    fun onClientTick(event: TickEvent.ClientTickEvent): Unit {
        if (event.phase != TickEvent.Phase.END) {
            return
        }
        LegacyClientPlayerGunBridge.onClientTick()
        handleCrawlInput()
    }

    /**
     * C 键接入，语义镜像上游 CrawlKey（复核 §11 修正过发包 spam）。
     * 状态翻转统一走 [IGunOperator.crawl]（客户端预测 + C2S 权威同步），这里只决定"何时调用"。
     */
    private fun handleCrawlInput() {
        val mc = Minecraft.getMinecraft()
        val player = mc.player ?: return
        val operator = IGunOperator.fromLivingEntity(player)
        val crawling = operator.getDataHolder().isCrawling
        val hold = LegacyConfigManager.client.holdToCrawl
        val stack = player.heldItemMainhand
        val iGun = stack.item as? IGun
        val inputEnabled = mc.currentScreen == null && SyncedConfigHolder.enableCrawl
        val playerAllowed = inputEnabled && !player.isSpectator && !player.isRiding
        val crawlAllowed = playerAllowed &&
            (if (iGun == null) SyncedConfigHolder.enableCrawlWithoutGun else iGun.isCanCrawl(stack))
        val presses = if (hold) 0 else countPresses()
        val action = crawlInputAction(
            holdToCrawl = hold,
            keyDown = LegacyKeyBindings.CRAWL.isKeyDown,
            pressedCount = presses,
            crawling = crawling,
            crawlAllowed = crawlAllowed,
        )
        when (action) {
            CrawlInputAction.NONE -> Unit
            // 切换模式一 tick 内多次按键逐次翻转（上游按按键事件逐次调用）
            CrawlInputAction.TOGGLE -> repeat(if (hold) 1 else presses) { operator.crawl() }
            CrawlInputAction.STAND -> operator.crawl()
        }
        // 俯仰限制（上游 MouseHandlerMixin.getCrawlPitch 的 1.12 等价：tick 末 clamp rotationPitch）。
        // vanilla pitch 正=低头，故上限=+CrawlMaxDownAngle、下限=-CrawlMaxUpAngle。
        if (operator.getDataHolder().isCrawling) {
            val up = SyncedConfigHolder.crawlMaxUpAngle.toFloat()
            val down = SyncedConfigHolder.crawlMaxDownAngle.toFloat()
            player.rotationPitch = player.rotationPitch.coerceIn(-up, down)
        }
    }

    private fun countPresses(): Int {
        var n = 0
        while (LegacyKeyBindings.CRAWL.isPressed) {
            n++
        }
        return n
    }
}
