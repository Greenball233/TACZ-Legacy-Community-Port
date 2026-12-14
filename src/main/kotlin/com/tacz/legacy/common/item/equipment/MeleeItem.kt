package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageMeleeSwing
import com.tacz.legacy.common.resource.equipment.MeleeWeaponData
import net.minecraft.entity.EntityLivingBase
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.NonNullList
import net.minecraft.util.ResourceLocation
import net.minecraft.util.text.TextFormatting
import net.minecraft.world.World
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

/**
 * UGC 近战武器物品（数据驱动，骨架）。
 *
 * 本轮落地：id 绑定、子项生成、显示名/tooltip、堆叠上限、耐久与附魔值读取。
 * 攻击链路（左右挥动索敌 cone/obb 判定、出伤、暴击、击退、耐久损耗、动作音效）、
 * attributes → [net.minecraft.entity.SharedMonsterAttributes] 的 AttributeModifier 映射留后续接线钩子。
 */
internal class MeleeItem : Item() {

    override fun getSubItems(tab: net.minecraft.creativetab.CreativeTabs, items: NonNullList<ItemStack>) {
        if (!isInCreativeTab(tab)) return
        val snapshot = com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry.getSnapshot()
        if (snapshot.melee.isEmpty()) {
            items += ItemStack(this)
            return
        }
        snapshot.melee.values.forEach { entry ->
            val stack = ItemStack(this)
            setMeleeId(stack, entry.id)
            items += stack
        }
    }

    fun getMeleeId(stack: ItemStack): ResourceLocation? {
        val value = stack.tagCompound?.getString(TAG).orEmpty()
        return value.takeIf(String::isNotBlank)?.let(::ResourceLocation)
    }

    fun setMeleeId(stack: ItemStack, id: ResourceLocation?) {
        if (id == null) {
            ensureTag(stack).removeTag(TAG)
            return
        }
        ensureTag(stack).setString(TAG, id.toString())
    }

    private fun dataOf(stack: ItemStack): MeleeWeaponData? =
        EquipmentItemSupport.melee(getMeleeId(stack) ?: return null)?.data

    override fun getMaxDamage(stack: ItemStack): Int = dataOf(stack)?.maxDurability ?: 0

    override fun isDamageable(): Boolean = true

    override fun getItemEnchantability(): Int {
        // 附魔值挂在数据上，按默认物品静态读取；骨架阶段返回默认。
        return 14
    }

    override fun getItemStackDisplayName(stack: ItemStack): String {
        val id = getMeleeId(stack) ?: return super.getItemStackDisplayName(stack)
        val entry = EquipmentItemSupport.melee(id) ?: return EquipmentItemSupport.prettyName(id)
        return EquipmentItemSupport.localizedName(entry.index.name, EquipmentItemSupport.prettyName(id))
    }

    @SideOnly(Side.CLIENT)
    override fun addInformation(stack: ItemStack, worldIn: World?, tooltip: MutableList<String>, flagIn: net.minecraft.client.util.ITooltipFlag) {
        val id = getMeleeId(stack) ?: return
        val entry = EquipmentItemSupport.melee(id) ?: return
        EquipmentItemSupport.localizedTooltip(entry.index.tooltip)?.let {
            tooltip += "${TextFormatting.GRAY}$it"
        }
    }

    /**
     * 命中实体钩子（骨架）。
     * TODO(ugc-melee): 按 attack_left / attack_right 的 MeleeAttackInfo 出伤：
     * 索敌（cone 角度 / obb 命中盒）→ 伤害 factor × 基础攻击、暴击、击退 knockback、
     * 耐久损耗 durabilityDamage、移动加成 movement、冷却 cooldown/delay。
     */
    override fun hitEntity(stack: ItemStack, target: EntityLivingBase, attacker: EntityLivingBase): Boolean {
        // TODO(ugc-melee): 接入近战伤害与耐久损耗；attackSide 后续按连击左右轮换。
        val id = getMeleeId(stack)?.toString()
        if (id != null) {
            TACZNetworkHandler.sendToTrackingEntity(
                ServerMessageMeleeSwing(attacker.entityId, id, ATTACK_SIDE_LEFT),
                attacker,
            )
        }
        return super.hitEntity(stack, target, attacker)
    }

    private fun ensureTag(stack: ItemStack): NBTTagCompound {
        val existing = stack.tagCompound
        if (existing != null) return existing
        val created = NBTTagCompound()
        stack.tagCompound = created
        return created
    }

    private companion object {
        const val TAG: String = "MeleeId"
        const val ATTACK_SIDE_LEFT: Byte = 0
    }
}
