package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.entity.EntityGrenade
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.ActionResult
import net.minecraft.util.EnumActionResult
import net.minecraft.util.EnumHand
import net.minecraft.world.World

/**
 * UGC 遥控起爆器（雷管）物品。
 *
 * 由 remoteDetonation 类型的投掷物在出手后交接给玩家：雷管 stack 记录被引爆实体的实体 id，
 * 再次右键按记录定位实体并触发起爆；起爆后雷管消耗。
 *
 * 实体 id 为世界内临时编号，重载/跨维度后记录失效，与上游 UUID 方案一致地不做持久化绑定。
 */
internal class DetonatorItem : Item() {

    fun recordEntity(stack: ItemStack, entityId: Int) {
        ensureTag(stack).setInteger(TAG_LINKED, entityId)
    }

    fun getLinkedEntityId(stack: ItemStack): Int {
        val tag = stack.tagCompound ?: return -1
        return tag.getInteger(TAG_LINKED)
    }

    /** 按记录定位实体并起爆；成功返回 true。仅服务端调用。 */
    fun detonate(stack: ItemStack, world: World, detonator: EntityPlayer): Boolean {
        val id = getLinkedEntityId(stack)
        if (id < 0) return false
        val entity = world.getEntityByID(id) ?: return false
        if (entity is EntityGrenade) {
            entity.detonate()
            return true
        }
        return false
    }

    override fun onItemRightClick(worldIn: World, playerIn: EntityPlayer, handIn: EnumHand): ActionResult<ItemStack> {
        val stack = playerIn.getHeldItem(handIn)
        if (worldIn.isRemote) {
            return ActionResult.newResult(EnumActionResult.PASS, stack)
        }
        if (detonate(stack, worldIn, playerIn)) {
            playerIn.setHeldItem(handIn, ItemStack.EMPTY)
            return ActionResult.newResult(EnumActionResult.SUCCESS, stack)
        }
        return ActionResult.newResult(EnumActionResult.PASS, stack)
    }

    private fun ensureTag(stack: ItemStack): NBTTagCompound {
        val existing = stack.tagCompound
        if (existing != null) return existing
        val created = NBTTagCompound()
        stack.tagCompound = created
        return created
    }

    private companion object {
        const val TAG_LINKED: String = "linked_entity"
    }
}
