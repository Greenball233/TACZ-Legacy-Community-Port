package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageConsumableUse
import com.tacz.legacy.common.resource.equipment.ConsumableData
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.potion.Potion
import net.minecraft.potion.PotionEffect
import net.minecraft.util.NonNullList
import net.minecraft.util.ResourceLocation
import net.minecraft.util.text.TextFormatting
import net.minecraft.world.World
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

/**
 * UGC 消耗品物品（数据驱动）。
 *
 * 使用完成后施加治疗 / 移除指定或分类效果 / 追加药水效果 / 恢复饥饿与饱食度；
 * 按耐久或数量消耗。共享冷却与 toggle 二次右键取消留后续接入。
 */
internal class ConsumableItem : Item() {

    override fun getSubItems(tab: net.minecraft.creativetab.CreativeTabs, items: NonNullList<ItemStack>) {
        if (!isInCreativeTab(tab)) return
        val snapshot = com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry.getSnapshot()
        if (snapshot.consumables.isEmpty()) {
            items += ItemStack(this)
            return
        }
        snapshot.consumables.values.forEach { entry ->
            val stack = ItemStack(this)
            setConsumableId(stack, entry.id)
            items += stack
        }
    }

    fun getConsumableId(stack: ItemStack): ResourceLocation? {
        val value = stack.tagCompound?.getString(TAG).orEmpty()
        return value.takeIf(String::isNotBlank)?.let(::ResourceLocation)
    }

    fun setConsumableId(stack: ItemStack, id: ResourceLocation?) {
        if (id == null) {
            ensureTag(stack).removeTag(TAG)
            return
        }
        ensureTag(stack).setString(TAG, id.toString())
    }

    override fun getItemStackLimit(stack: ItemStack): Int {
        val entry = EquipmentItemSupport.consumable(getConsumableId(stack) ?: return 1) ?: return 1
        return entry.data.stackSize.coerceAtLeast(1)
    }

    override fun getMaxDamage(stack: ItemStack): Int {
        val entry = EquipmentItemSupport.consumable(getConsumableId(stack) ?: return 0) ?: return 0
        return entry.data.maxDurability.coerceAtLeast(0)
    }

    override fun isDamageable(): Boolean = true

    override fun getMaxItemUseDuration(stack: ItemStack): Int {
        val entry = EquipmentItemSupport.consumable(getConsumableId(stack) ?: return 0) ?: return 0
        return if (entry.data.useMode == "toggle") 72000 else entry.data.useDuration
    }

    override fun getItemStackDisplayName(stack: ItemStack): String {
        val id = getConsumableId(stack) ?: return super.getItemStackDisplayName(stack)
        val entry = EquipmentItemSupport.consumable(id) ?: return EquipmentItemSupport.prettyName(id)
        return EquipmentItemSupport.localizedName(entry.index.name, EquipmentItemSupport.prettyName(id))
    }

    @SideOnly(Side.CLIENT)
    override fun addInformation(stack: ItemStack, worldIn: World?, tooltip: MutableList<String>, flagIn: net.minecraft.client.util.ITooltipFlag) {
        val id = getConsumableId(stack) ?: return
        val entry = EquipmentItemSupport.consumable(id) ?: return
        EquipmentItemSupport.localizedTooltip(entry.index.tooltip)?.let {
            tooltip += "${TextFormatting.GRAY}$it"
        }
    }

    override fun onItemUseFinish(stack: ItemStack, worldIn: World, entity: EntityLivingBase): ItemStack {
        if (!worldIn.isRemote) {
            val entry = EquipmentItemSupport.consumable(getConsumableId(stack) ?: return stack) ?: return stack
            applyEffects(entity, entry.data)
            consumeAfterUse(stack, entity, entry.data)
            val id = getConsumableId(stack)?.toString()
            if (id != null) {
                TACZNetworkHandler.sendToTrackingEntity(
                    ServerMessageConsumableUse(entity.entityId, id),
                    entity,
                )
            }
        }
        return stack
    }

    private fun applyEffects(entity: EntityLivingBase, data: ConsumableData) {
        if (data.heal > 0f) {
            entity.heal(data.heal)
        }
        data.removeEffects.forEach { selector -> removeEffect(entity, selector) }
        data.effects.forEach { effectData ->
            if (entity.world.rand.nextFloat() > effectData.chance) return@forEach
            val potion = effectData.id?.let { Potion.getPotionFromResourceLocation(it.toString()) } ?: return@forEach
            entity.addPotionEffect(
                PotionEffect(potion, effectData.duration, effectData.amplifier, effectData.ambient, effectData.visible),
            )
        }
        if (entity is EntityPlayer && (data.food > 0 || data.saturation > 0f)) {
            entity.foodStats.addStats(data.food, data.saturation)
        }
        // TODO(ugc-consumable): 按 cooldownCategory + cooldown 写共享冷却（capability 后续接入）。
    }

    private fun removeEffect(entity: EntityLivingBase, selector: String) {
        when (selector) {
            "@beneficial" -> entity.activePotionEffects.filter { it.potion.isBeneficial }.forEach { entity.removePotionEffect(it.potion) }
            "@harmful" -> entity.activePotionEffects.filter { !it.potion.isBeneficial }.forEach { entity.removePotionEffect(it.potion) }
            // @neutral 在 1.12.2 无分类枚举，留后续。
            else -> {
                val potion = Potion.getPotionFromResourceLocation(selector) ?: return
                entity.removePotionEffect(potion)
            }
        }
    }

    private fun consumeAfterUse(stack: ItemStack, entity: EntityLivingBase, data: ConsumableData) {
        if (data.maxDurability > 0) {
            stack.damageItem(data.durabilityDamage, entity)
        } else {
            stack.shrink(1)
        }
    }

    private fun ensureTag(stack: ItemStack): NBTTagCompound {
        val existing = stack.tagCompound
        if (existing != null) return existing
        val created = NBTTagCompound()
        stack.tagCompound = created
        return created
    }

    private companion object {
        const val TAG: String = "ConsumableId"
    }
}
