package com.tacz.legacy.client.animation.third

import com.tacz.legacy.api.event.GunReloadEvent
import com.tacz.legacy.api.event.GunShootEvent
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent

/**
 * 第三人称局部姿势的时刻记录。
 *
 * 走 PlayerAnimator 骨骼层的玩家由动画驱动，不读这里；本追踪器服务两类兜底实体：
 * - 怪物（非玩家）：换弹状态机不随客户端同步，只能按事件时刻开固定窗口判断；
 * - PA 缺席的玩家：本地开火/换弹事件同样入表，供后坐脉冲在短窗口内衰减上摆。
 *
 * - [lastFireTick]：开火时刻，供后坐脉冲在短窗口内衰减上摆；
 * - [lastReloadTick]：换弹开始时刻，供怪物换弹静态摆角在一段固定窗口内保持
 *   （玩家换弹优先读 operator 的 ReloadState，窗口仅怪物使用）。
 *
 * 数据只存 entityId -> 世界刻；过期条目查出为 0 / 不在窗口，不主动清理也不会误触发；
 * 切换世界时由 [clear] 重置。
 */
internal object MobRecoilTracker {

    /** entityId -> 开火世界刻。 */
    private val lastFireTick = HashMap<Int, Long>()

    /** entityId -> 换弹开始世界刻。 */
    private val lastReloadTick = HashMap<Int, Long>()

    /** 后坐脉冲持续刻数（20 tick = 1 秒）。 */
    private const val RECOIL_TICKS: Long = 8

    /** 换弹摆角持续刻数（固定窗口，覆盖 feeding + finishing，实测可再调）。 */
    private const val RELOAD_WINDOW_TICKS: Long = 32

    @SubscribeEvent
    fun onGunShoot(event: GunShootEvent) {
        val world = Minecraft.getMinecraft().world ?: return
        lastFireTick[event.shooter.entityId] = world.totalWorldTime
    }

    @SubscribeEvent
    fun onGunReload(event: GunReloadEvent) {
        val world = Minecraft.getMinecraft().world ?: return
        lastReloadTick[event.entity.entityId] = world.totalWorldTime
    }

    /** 0..1 后坐进度：刚开火为 1，窗口内 easeOut 衰减到 0；过期或无记录为 0。 */
    fun recoilProgress(entityId: Int): Float {
        val world = Minecraft.getMinecraft().world ?: return 0f
        val last = lastFireTick[entityId] ?: return 0f
        val dt = world.totalWorldTime - last
        if (dt < 0 || dt > RECOIL_TICKS) return 0f
        val t = 1.0f - dt.toFloat() / RECOIL_TICKS.toFloat()
        return t * t
    }

    /** 是否处于换弹摆角窗口内。 */
    fun isReloading(entityId: Int): Boolean {
        val world = Minecraft.getMinecraft().world ?: return false
        val last = lastReloadTick[entityId] ?: return false
        val dt = world.totalWorldTime - last
        return dt in 0..RELOAD_WINDOW_TICKS
    }

    fun clear() {
        lastFireTick.clear()
        lastReloadTick.clear()
    }
}
