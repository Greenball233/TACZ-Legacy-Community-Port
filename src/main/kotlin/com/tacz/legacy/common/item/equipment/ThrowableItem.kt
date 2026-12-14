package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.entity.EntityGrenade
import com.tacz.legacy.common.item.LegacyItems
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageThrowableState
import com.tacz.legacy.common.resource.equipment.ThrowableData
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.ActionResult
import net.minecraft.util.EnumActionResult
import net.minecraft.util.EnumHand
import net.minecraft.util.NonNullList
import net.minecraft.util.ResourceLocation
import net.minecraft.util.text.TextFormatting
import net.minecraft.world.World
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

/**
 * UGC 投掷物物品（数据驱动）。
 *
 * 交互流程对齐 LRT：
 * - 右键进入使用状态（副手拒绝；共享冷却拦截）；
 * - 松手时已握持时长达到 [ThrowableData.prepareTime] 才抛出，不足则不抛、不消耗；
 * - [ThrowableData.cookable] 温雷：握持达到 prepareTime + 实体寿命后原地起爆并结束使用；
 * - 抛出时把温掉的 tick 从引信寿命中扣除，按 [ThrowableData.cooldownCategory] 写共享冷却。
 *
 * 遥控起爆器（remoteDetonation）与第三人称动作回放动画保留后续接入。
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

    /** 使用时长挂起：等待松手或温雷超时，不按固定读条结束。 */
    override fun getMaxItemUseDuration(stack: ItemStack): Int = 72000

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
            tooltip += "${TextFormatting.GRAY}$it"
        }
    }

    override fun onItemRightClick(worldIn: World, playerIn: EntityPlayer, handIn: EnumHand): ActionResult<ItemStack> {
        val held = playerIn.getHeldItem(handIn)
        if (handIn == EnumHand.OFF_HAND) {
            return fail(held)
        }
        val entry = EquipmentItemSupport.throwable(getThrowableId(held) ?: return fail(held)) ?: return fail(held)
        val data = entry.data

        if (EquipmentCooldown.isOnCooldown(playerIn, cooldownCategory(entry.id, data.cooldownCategory))) {
            return fail(held)
        }

        playerIn.setActiveHand(handIn)
        broadcastState(playerIn, held, STATE_START)
        return ActionResult.newResult(EnumActionResult.SUCCESS, held)
    }

    override fun onPlayerStoppedUsing(stack: ItemStack, worldIn: World, entityLiving: EntityLivingBase, timeLeft: Int) {
        if (worldIn.isRemote) return
        if (entityLiving !is EntityPlayer) return
        val entry = EquipmentItemSupport.throwable(getThrowableId(stack) ?: return) ?: return
        val data = entry.data

        val used = entityLiving.itemInUseMaxCount
        // 准备时间门槛：握持不足不抛、不消耗。
        if (used < data.prepareTime) return

        // 仅温雷（cookable）把已握时间从引信寿命中扣除；普通投掷物寿命不变。
        val cooked = if (data.cookable) (used - data.prepareTime).coerceAtLeast(0) else 0
        throwThrowable(worldIn, entityLiving, stack, data, entry.id, cooked)
    }

    override fun onUsingTick(stack: ItemStack, player: EntityLivingBase, count: Int) {
        if (player.world.isRemote) return
        if (player !is EntityPlayer) return
        val entry = EquipmentItemSupport.throwable(getThrowableId(stack) ?: return) ?: return
        val data = entry.data
        if (!data.cookable) return

        val used = player.itemInUseMaxCount
        // 温雷耗尽：达到 prepareTime + 实体寿命 → 原地起爆并结束使用。
        if (used >= data.prepareTime + data.entity.lifeTime) {
            throwThrowable(player.world, player, stack, data, entry.id, data.entity.lifeTime)
            player.stopActiveHand()
        }
    }

    /**
     * C2S 报文收口入口（备用通道）：START 进入使用并校验冷却，THROW 按准备时长校验后抛出。
     * 主交互路径仍走原版 Item 钩子；本方法供后续动作/动画同步报文复用，避免重复出伤逻辑。
     */
    fun handleServerAction(player: EntityPlayer, stack: ItemStack, state: Byte) {
        if (player.world.isRemote) return
        val entry = EquipmentItemSupport.throwable(getThrowableId(stack) ?: return) ?: return
        val data = entry.data

        when (state) {
            STATE_START -> {
                if (EquipmentCooldown.isOnCooldown(player, cooldownCategory(entry.id, data.cooldownCategory))) return
                player.setActiveHand(EnumHand.MAIN_HAND)
                broadcastState(player, stack, STATE_START)
            }
            STATE_THROW -> {
                val used = player.itemInUseMaxCount
                if (used < data.prepareTime) return
                val cooked = if (data.cookable) (used - data.prepareTime).coerceAtLeast(0) else 0
                throwThrowable(player.world, player, stack, data, entry.id, cooked)
            }
            else -> Unit
        }
    }

    private fun throwThrowable(
        world: World,
        player: EntityPlayer,
        stack: ItemStack,
        data: ThrowableData,
        id: ResourceLocation,
        cookedTicks: Int,
    ) {
        val entity = EntityGrenade(world, player, data, data.explode, cookedTicks)
        entity.shootFromRotation(player)
        world.spawnEntity(entity)
        stack.shrink(1)
        EquipmentCooldown.addCooldown(player, cooldownCategory(id, data.cooldownCategory), data.cooldown)

        // 遥控起爆：出手后交接雷管，记录被引爆实体；右键雷管远程起爆。
        if (data.explode?.remoteDetonation == true) {
            val detonator = ItemStack(LegacyItems.UGC_DETONATOR)
            LegacyItems.UGC_DETONATOR.recordEntity(detonator, entity.entityId)
            player.setHeldItem(EnumHand.MAIN_HAND, detonator)
        }

        broadcastState(player, stack, STATE_THROW)
    }

    private fun cooldownCategory(id: ResourceLocation, explicit: ResourceLocation?): ResourceLocation =
        explicit ?: ResourceLocation(TACZLegacy.MOD_ID, "throwable_${id.path}")

    private fun broadcastState(player: EntityPlayer, stack: ItemStack, state: Byte) {
        val id = getThrowableId(stack) ?: return
        TACZNetworkHandler.sendToTrackingEntity(
            ServerMessageThrowableState(player.entityId, id.toString(), state),
            player,
        )
    }

    private fun fail(stack: ItemStack): ActionResult<ItemStack> =
        ActionResult.newResult(EnumActionResult.FAIL, stack)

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
