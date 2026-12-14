package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.entity.EntityGrenade
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageThrowableState
import com.tacz.legacy.common.resource.equipment.ThrowableData
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.ActionResult
import net.minecraft.util.EnumActionResult
import net.minecraft.util.EnumHand
import net.minecraft.util.NonNullList
import net.minecraft.util.ResourceLocation
import net.minecraft.world.World
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

/**
 * UGC 投掷物物品（数据驱动）。
 *
 * 右键进入使用状态；松手且达到准备时间后抛出，实体由 [EntityGrenade] 按 [ThrowableData] 跑物理与爆炸。
 * 温雷（cookable）耗尽寿命在脚下起爆的链路留钩子，本轮骨架不接遥控起爆器。
 */
internal class ThrowableItem : Item() {

    override fun getSubItems(tab: net.minecraft.creativetab.CreativeTabs, items: NonNullList<ItemStack>) {
        if (!isInCreativeTab(tab)) return
        val snapshot = com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry.getSnapshot()
        if (snapshot.throwables.isEmpty()) {
            items += ItemStack(this)
            return
        }
        snapshot.throwables.values.forEach { entry ->
            val stack = ItemStack(this)
            setThrowableId(stack, entry.id)
            items += stack
        }
    }

    fun getThrowableId(stack: ItemStack): ResourceLocation? {
        val value = stack.tagCompound?.getString(TAG).orEmpty()
        return value.takeIf(String::isNotBlank)?.let(::ResourceLocation)
    }

    fun setThrowableId(stack: ItemStack, id: ResourceLocation?) {
        if (id == null) {
            ensureTag(stack).removeTag(TAG)
            return
        }
        ensureTag(stack).setString(TAG, id.toString())
    }

    override fun getItemStackLimit(stack: ItemStack): Int {
        val entry = EquipmentItemSupport.throwable(getThrowableId(stack) ?: return 1) ?: return 1
        return entry.data.stackSize.coerceAtLeast(1)
    }

    override fun getItemStackDisplayName(stack: ItemStack): String {
        val id = getThrowableId(stack) ?: return super.getItemStackDisplayName(stack)
        val entry = EquipmentItemSupport.throwable(id) ?: return EquipmentItemSupport.prettyName(id)
        return EquipmentItemSupport.localizedName(entry.index.name, EquipmentItemSupport.prettyName(id))
    }

    @SideOnly(Side.CLIENT)
    override fun addInformation(stack: ItemStack, worldIn: World?, tooltip: MutableList<String>, flagIn: net.minecraft.client.util.ITooltipFlag) {
        val id = getThrowableId(stack) ?: return
        val entry = EquipmentItemSupport.throwable(id) ?: return
        EquipmentItemSupport.localizedTooltip(entry.index.tooltip)?.let {
            tooltip += "${net.minecraft.util.text.TextFormatting.GRAY}$it"
        }
    }

    override fun onItemRightClick(worldIn: World, playerIn: EntityPlayer, handIn: EnumHand): ActionResult<ItemStack> {
        val stack = playerIn.getHeldItem(handIn)
        if (worldIn.isRemote) {
            return ActionResult.newResult(EnumActionResult.PASS, stack)
        }
        // 冷却骨架：共享冷却 capability 后续接入，此处先允许进入使用状态。
        playerIn.setActiveHand(handIn)
        broadcastState(playerIn, stack, STATE_START)
        return ActionResult.newResult(EnumActionResult.SUCCESS, stack)
    }

    override fun onPlayerStoppedUsing(stack: ItemStack, worldIn: World, entityLiving: net.minecraft.entity.EntityLivingBase, timeLeft: Int) {
        if (worldIn.isRemote) return
        val entry = EquipmentItemSupport.throwable(getThrowableId(stack) ?: return) ?: return
        // 准备时间（prepareTime）门槛与温雷耗尽起爆留后续接入；骨架阶段松手即抛出。
        throwThrowable(worldIn, entityLiving as EntityPlayer, stack, entry.data)
    }

    /** 温雷 tick 钩子：cookable 且寿命耗尽时脚下起爆（本轮留空，后续实现）。 */
    override fun onUsingTick(stack: ItemStack, player: net.minecraft.entity.EntityLivingBase, count: Int) {
        // TODO(ugc-throw): cookable 温雷耗尽 → 原地起爆；遥控起爆器 DetonatorItem 后续接入。
    }

    private fun throwThrowable(world: World, player: EntityPlayer, stack: ItemStack, data: ThrowableData) {
        val entity = EntityGrenade(world, player, data, data.explode)
        entity.shootFromRotation(player)
        world.spawnEntity(entity)
        stack.shrink(1)
        broadcastState(player, stack, STATE_THROW)
    }

    private fun broadcastState(player: EntityPlayer, stack: ItemStack, state: Byte) {
        val id = getThrowableId(stack) ?: return
        TACZNetworkHandler.sendToTrackingEntity(
            ServerMessageThrowableState(player.entityId, id.toString(), state),
            player,
        )
    }

    private fun ensureTag(stack: ItemStack): NBTTagCompound {
        val existing = stack.tagCompound
        if (existing != null) return existing
        val created = NBTTagCompound()
        stack.tagCompound = created
        return created
    }

    private companion object {
        const val TAG: String = "ThrowableId"
        const val STATE_START: Byte = 0
        const val STATE_THROW: Byte = 1
        const val STATE_ABORT: Byte = 2
    }
}
