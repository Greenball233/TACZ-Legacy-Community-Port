package com.tacz.legacy.client.compat.playeranimator

import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.common.resource.TACZRuntimeSnapshot
import com.tacz.legacy.api.event.GunReloadEvent
import com.tacz.legacy.api.event.GunShootEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.entity.AbstractClientPlayer
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer

/**
 * 第三人称玩家动画入口（PlayerAnimator 已裁剪内嵌进本 mod 源码集）。
 *
 * 内嵌后 `dev.kosmx.playerAnim.*` 的类始终随本 mod 在 classpath 上，不再需要玩家单独
 * 安装独立 PA mod；[isAvailable] 恒为 true。真正的实现集中在 [PlayerAnimatorBridge]，
 * 这里仍用 `Any` 持有桥接实例并在初始化/调用处包 try-catch，作为异常兜底。
 *
 * 没有解析到动画的枪继续退回 [com.tacz.legacy.mixin.minecraft.client.ModelBipedGunPoseMixin]
 * 的写死手臂角度。
 */
internal object PlayerAnimatorCompat {

    /** PA 能力已内嵌随本 mod 发布，恒可用。 */
    @JvmStatic
    fun isAvailable(): Boolean = true

    /**
     * 桥接实例。这里用 Any 存放，避免字段签名引用桥接类。
     */
    private var bridgeRef: Any? = null

    /** 上一 tick 总开关是否开启，用于开→关边沿清掉残留 clip。 */
    private var animEnabled = true

    private fun bridge(): PlayerAnimatorBridge? {
        (bridgeRef as? PlayerAnimatorBridge)?.let { return it }
        val created = try {
            PlayerAnimatorBridge()
        } catch (_: Throwable) {
            return null
        }
        bridgeRef = created
        return created
    }

    /**
     * 原生手臂姿势是否要让路给 PlayerAnimator。
     *
     * **按枪判断**，不是全局判断：只有当前这把枪真的解析出动画、且层里确实有东西在播时
     * 才让路；枪包里没写 `player_animator_3rd` 的枪继续用 [ModelBipedGunPoseMixin]
     * 的写死姿势，不至于变成“手臂垂着、枪飘在腰上”。
     */
    @JvmStatic
    fun shouldSkipVanillaArmPose(entity: EntityLivingBase?): Boolean {
        if (!isAvailable()) return false
        if (!LegacyConfigManager.client.thirdPersonAnimationEnable) return false
        if (entity == null) return false
        val bridge = bridge() ?: return false
        return try {
            bridge.isAnimated(entity)
        } catch (_: Throwable) {
            false
        }
    }

    /** gun pack 客户端资源重载完成后调用，重新收集 player_animator 动画文件。 */
    fun reload(snapshot: TACZRuntimeSnapshot) {
        bridge()?.reload(snapshot)
    }

    /** 客户端每 tick 驱动一次姿态选择。 */
    fun onClientTick() {
        val enabled = LegacyConfigManager.client.thirdPersonAnimationEnable
        if (!enabled) {
            // 开→关边沿：清掉已挂的 clip 层与旋转修正，回退原生静态姿势。
            if (animEnabled) {
                stopAllAnimation(null)
            }
            animEnabled = false
            return
        }
        animEnabled = true
        bridge()?.onClientTick()
    }

    /** 成功打出一发子弹时调用（不是每 tick 调，只在真开火时调）。 */
    fun onShoot(player: EntityPlayer?) {
        bridge()?.onShoot(player)
    }

    /** 开火事件入口（本地 + 远程玩家统一走事件总线）。 */
    @JvmStatic
    fun onGunShoot(event: GunShootEvent) {
        bridge()?.onGunShoot(event)
    }

    /** 换弹事件入口（远程玩家 S2C 广播 + 本地预测回放）。 */
    @JvmStatic
    fun onGunReload(event: GunReloadEvent) {
        bridge()?.onGunReload(event)
    }

    /** 本地玩家换弹成功后直调（第三人称手势）。 */
    fun onReload(player: EntityPlayer?) {
        bridge()?.onReload(player)
    }

    /** 近战挥砍时调用。 */
    fun onMelee(player: EntityPlayer?) {
        bridge()?.onMelee(player)
    }

    /** 枪包列表清空时释放缓存的 clip 数据（不动已挂在玩家身上的 layer）。 */
    fun clear() {
        (bridgeRef as? PlayerAnimatorBridge)?.clear()
    }

    /** 切空 / 睡觉爬梯等受限状态：清 clip 层并关掉旋转修正。 */
    @JvmStatic
    fun stopAllAnimation(entity: EntityLivingBase?) {
        if (!isAvailable()) return
        val player = entity as? AbstractClientPlayer ?: return
        bridge()?.stopAllAnimation(player)
    }

    /**
     * FPV 进入：播内置遥控器循环姿势。
     * 返回 false 表示 PA 缺席或 clip 没加载，调用方应保留原生静态抬臂兜底。
     */
    @JvmStatic
    fun startFpvPose(): Boolean {
        if (!isAvailable()) return false
        val player = Minecraft.getMinecraft().player ?: return false
        val bridge = bridge() ?: return false
        return try {
            bridge.startFpvPose(player)
        } catch (_: Throwable) {
            false
        }
    }

    /** FPV 退出：淡出遥控器姿势。 */
    @JvmStatic
    fun stopFpvPose() {
        if (!isAvailable()) return
        val player = Minecraft.getMinecraft().player ?: return
        try {
            bridge()?.stopFpvPose(player)
        } catch (_: Throwable) {
        }
    }

    /** display 缺失：只关旋转修正，不动 clip 层。 */
    @JvmStatic
    fun stopRotationAdjustment(entity: EntityLivingBase?) {
        if (!isAvailable()) return
        val player = entity as? EntityPlayer ?: return
        bridge()?.stopRotationAdjustment(player)
    }

    /** 持枪即开模型根跟随视线修正；返回当前是否可用（静态姿势路径也要据此清头偏航）。 */
    @JvmStatic
    fun enableRotationAdjustment(entity: EntityLivingBase?): Boolean {
        if (!isAvailable()) return false
        val player = entity as? EntityPlayer ?: return false
        bridge()?.setRotationAdjustmentEnabled(player, true)
        return true
    }
}
