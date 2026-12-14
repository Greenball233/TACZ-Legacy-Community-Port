package com.tacz.legacy.common.item.equipment

import net.minecraft.entity.player.EntityPlayer
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.ResourceLocation

/**
 * UGC 物品共享冷却（按 [cooldownCategory] 分组）。
 *
 * 服务端权威，冷却戳存在玩家实体 NBT 上，基于世界总 tick 计时；不引入 capability。
 * 同一分类下的消耗品/投掷物共享冷却，冷却到期前再次使用被拒绝。
 */
internal object EquipmentCooldown {

    private const val ROOT_KEY = "tacz:ugc_cooldowns"

    fun isOnCooldown(player: EntityPlayer, category: ResourceLocation): Boolean {
        if (player.world.isRemote) return false
        val root = player.entityData.getCompoundTag(ROOT_KEY)
        val endTick = root.getLong(category.toString())
        return endTick > player.world.totalWorldTime
    }

    fun addCooldown(player: EntityPlayer, category: ResourceLocation, cooldownTicks: Int) {
        if (player.world.isRemote || cooldownTicks <= 0) return
        val root = player.entityData.getCompoundTag(ROOT_KEY)
        root.setLong(category.toString(), player.world.totalWorldTime + cooldownTicks)
        player.entityData.setTag(ROOT_KEY, root)
    }

    /** 剩余冷却 tick（无冷却返回 0）。 */
    fun remainingTicks(player: EntityPlayer, category: ResourceLocation): Int {
        if (player.world.isRemote) return 0
        val root = player.entityData.getCompoundTag(ROOT_KEY)
        val endTick = root.getLong(category.toString())
        val remain = endTick - player.world.totalWorldTime
        return if (remain > 0) remain.toInt() else 0
    }
}
