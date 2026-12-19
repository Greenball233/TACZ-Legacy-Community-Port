package com.tacz.legacy.common.entity.shooter

import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.common.config.SyncedConfigHolder
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.client.ClientMessagePlayerCrawl
import com.tacz.legacy.common.network.message.event.ServerMessageUpdateEntityData
import com.tacz.legacy.mixin.minecraft.EntityLivingBaseAccessor
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.nbt.NBTTagCompound

/**
 * 趴下（crawl）状态处理。对应上游 TACZ 的 LivingEntityCrawl。
 *
 * 1.12.2 没有 1.20 的 Pose 系统，这里只维护 [ShooterDataHolder.isCrawling]：
 * - 后坐力：TACZGunPropertyResolver 读取它应用 crawl_recoil_multiplier；
 * - 动画：GunAnimationStateContext / PlayerAnimatorBridge 读取它选 lie 系 clip。
 * 是否允许趴下由枪械数据 can_crawl 控制（GunCombatData.canCrawl）。
 */
public class LivingEntityCrawl(
    private val shooter: EntityLivingBase,
    private val data: ShooterDataHolder,
) {
    /**
     * 切换趴下状态。按住/切换的输入语义由客户端按键层处理。
     * 未持枪时**玩家**按 EnableCrawlWithoutGun（默认 true）允许趴下；持枪仍受 can_crawl 控制。
     */
    public fun crawl() {
        data.isCrawling = if (!canCrawl()) {
            false
        } else {
            !data.isCrawling
        }
        if (shooter.world.isRemote) {
            // 客户端只做本地预测，权威值由服务端维护：把期望状态发给服务端，
            // 服务端比对后翻转并 S2C 回同步（can_crawl=false 等情况会纠正本地预测）。
            if (shooter is EntityPlayer) {
                TACZNetworkHandler.sendToServer(ClientMessagePlayerCrawl(data.isCrawling))
            }
            return
        }
        syncToClients()
    }

    /** 每 tick 维护：趴下中一旦不再满足条件就站起并回同步，避免切枪/跳起/骑乘后状态粘滞。 */
    public fun tickCrawling() {
        if (data.isCrawling && !canCrawl()) {
            data.isCrawling = false
            if (shooter.world.isRemote) {
                if (shooter is EntityPlayer) {
                    TACZNetworkHandler.sendToServer(ClientMessagePlayerCrawl(false))
                }
            } else {
                syncToClients()
            }
        }
    }

    /** 上游 canCrawl() 的 1.12 等价：配置门 + 状态/移动/姿态三组排除 + 持枪分支。 */
    private fun canCrawl(): Boolean {
        val player = shooter as? EntityPlayer
        val jumping = (shooter as EntityLivingBaseAccessor).`tacz$isJumping`()
        return crawlDecision(
            enabled = crawlEnabled(),
            withoutGun = crawlWithoutGun(),
            isPlayer = shooter is EntityPlayer,
            invalidState = !shooter.isEntityAlive || player?.isSpectator == true || shooter.isRiding,
            invalidMovement = jumping || shooter.isInWater || !shooter.onGround,
            incompatiblePose = player?.isPlayerSleeping == true || shooter.isElytraFlying,
            heldCanCrawl = heldCanCrawl(),
        )
    }

    private fun heldCanCrawl(): Boolean? {
        val stack = shooter.heldItemMainhand
        val iGun = stack.item as? IGun ?: return null
        return iGun.isCanCrawl(stack)
    }

    private fun crawlEnabled(): Boolean =
        if (shooter.world.isRemote) SyncedConfigHolder.enableCrawl else LegacyConfigManager.server.enableCrawl

    private fun crawlWithoutGun(): Boolean =
        if (shooter.world.isRemote) SyncedConfigHolder.enableCrawlWithoutGun else LegacyConfigManager.server.enableCrawlWithoutGun

    /** 状态翻转发生在服务端 holder 上；镜头后座与动画读客户端 holder，必须由 S2C 回传，否则恒为 false。 */
    private fun syncToClients() {
        if (shooter.world.isRemote) {
            return
        }
        publish(shooter, data.isCrawling)
    }

    public companion object {
        /** 纯判定入口（单测直接驱动）。[heldCanCrawl] 为 null 表示未持枪：玩家 + EnableCrawlWithoutGun。 */
        @JvmStatic
        public fun crawlDecision(
            enabled: Boolean,
            withoutGun: Boolean,
            isPlayer: Boolean,
            invalidState: Boolean,
            invalidMovement: Boolean,
            incompatiblePose: Boolean,
            heldCanCrawl: Boolean?,
        ): Boolean {
            if (!enabled || invalidState || invalidMovement || incompatiblePose) {
                return false
            }
            if (heldCanCrawl != null) {
                return heldCanCrawl
            }
            return isPlayer && withoutGun
        }

        /**
         * 服务端在 holder 被整体复位（切枪/收枪触发 initialData()）清掉趴下状态后调用：
         * 复位只发生在服务端，不回同步的话客户端 holder 会一直停在 true，且后续 C2S 判重不再纠正。
         */
        @JvmStatic
        public fun syncReset(shooter: EntityLivingBase, data: ShooterDataHolder) {
            if (shooter.world.isRemote) {
                return
            }
            publish(shooter, data.isCrawling)
        }

        private fun publish(shooter: EntityLivingBase, crawling: Boolean) {
            val tag = NBTTagCompound()
            tag.setBoolean(ServerMessageUpdateEntityData.TAG_CRAWLING, crawling)
            val message = ServerMessageUpdateEntityData(shooter.entityId, tag)
            TACZNetworkHandler.sendToTrackingEntity(message, shooter)
            // sendToTrackingEntity 不发给实体自己（若它是玩家），单独补一份给发起者纠正本地预测。
            (shooter as? EntityPlayerMP)?.let { TACZNetworkHandler.sendToPlayer(message, it) }
        }
    }
}
