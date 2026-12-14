package com.tacz.legacy.common.item.equipment

import com.google.common.collect.HashMultimap
import com.google.common.collect.Multimap
import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageMeleeSwing
import com.tacz.legacy.common.resource.equipment.EquipmentAttributeResolver
import com.tacz.legacy.common.resource.equipment.MeleeAttackInfo
import com.tacz.legacy.common.resource.equipment.MeleeWeaponData
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.SharedMonsterAttributes
import net.minecraft.entity.ai.attributes.AttributeModifier
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.Item
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.DamageSource
import net.minecraft.util.EntityDamageSource
import net.minecraft.util.NonNullList
import net.minecraft.util.ResourceLocation
import net.minecraft.util.math.Vec3d
import net.minecraft.util.text.TextFormatting
import net.minecraft.world.World
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly

/**
 * UGC 近战武器物品（数据驱动）。
 *
 * 链路：索敌（cone 角度锥 / obb 有向盒）→ 出伤（攻击伤害属性 × factor，暴击 ×1.5）→ 击退 → 命中耐久损耗；
 * attributes 通过 [EquipmentAttributeResolver] 映射为手部装备属性修饰。冷却按攻击段 cooldown（tick）分组存储。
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

    override fun getItemEnchantability(): Int = 14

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

    override fun getAttributeModifiers(slot: net.minecraft.inventory.EntityEquipmentSlot, stack: ItemStack): Multimap<String, AttributeModifier> {
        if (slot != net.minecraft.inventory.EntityEquipmentSlot.MAINHAND) return HashMultimap.create()
        val data = dataOf(stack) ?: return HashMultimap.create()
        return EquipmentAttributeResolver.buildModifiers(data.attributes)
    }

    /**
     * 服务端挥砍入口（C2S 报文触发）：索敌 → 出伤 → 击退 → 耐久损耗 → 冷却。
     * @param attackSide 0 左手挥砍（attack_left），1 右手挥砍（attack_right）。
     */
    fun performSwing(attacker: EntityLivingBase, stack: ItemStack, attackSide: Byte) {
        if (attacker.world.isRemote) return
        val entry = EquipmentItemSupport.melee(getMeleeId(stack) ?: return) ?: return
        val data = entry.data
        val info = selectAttackInfo(data, attackSide) ?: return

        val player = attacker as? EntityPlayer
        val cooldownCategory = cooldownCategory(entry.id)
        if (player != null && EquipmentCooldown.isOnCooldown(player, cooldownCategory)) return

        val targets = MeleeTargetFilter.collectTargets(attacker, info.hitbox)
        var hitAny = false

        val attackAttr = attacker.getEntityAttribute(SharedMonsterAttributes.ATTACK_DAMAGE)
        val baseDamage = attackAttr?.attributeValue ?: 1.0

        for (target in targets) {
            if (target == attacker) continue
            var damage = baseDamage * info.factor
            val crit = isCrit(attacker, target)
            if (crit) damage *= CRIT_MULTIPLIER

            target.hurtResistantTime = 0
            val applied = target.attackEntityFrom(createDamageSource(attacker), damage.toFloat())
            if (applied) {
                hitAny = true
                applyKnockback(target, attacker, info.knockback)
            }
        }

        if (hitAny) {
            stack.damageItem(info.durabilityDamage, attacker)
            if (player != null) {
                EquipmentCooldown.addCooldown(player, cooldownCategory, info.cooldown)
            }
        }

        TACZNetworkHandler.sendToTrackingEntity(
            ServerMessageMeleeSwing(attacker.entityId, entry.id.toString(), attackSide),
            attacker,
        )
    }

    private fun selectAttackInfo(data: MeleeWeaponData, attackSide: Byte): MeleeAttackInfo? {
        val list = if (attackSide == 1.toByte()) data.attack.attackRight else data.attack.attackLeft
        return list.firstOrNull()
    }

    /** 原版暴击条件：下落中、未着地、不在水中、未骑乘。失明判定留后续。 */
    private fun isCrit(attacker: EntityLivingBase, target: EntityLivingBase): Boolean {
        return attacker is EntityPlayer &&
            attacker.fallDistance > 0.0F &&
            !attacker.onGround &&
            !attacker.isInWater &&
            !attacker.isRiding()
    }

    private fun applyKnockback(target: EntityLivingBase, attacker: EntityLivingBase, knockback: Float) {
        if (knockback <= 0.0f) return
        val look = attacker.lookVec
        val horizontal = Math.sqrt(look.x * look.x + look.z * look.z).coerceAtLeast(1.0E-6)
        val dir = Vec3d(look.x / horizontal, 0.0, look.z / horizontal)
        target.addVelocity(dir.x * knockback * 0.6, 0.1, dir.z * knockback * 0.6)
        target.velocityChanged = true
    }

    private fun createDamageSource(attacker: EntityLivingBase): DamageSource =
        if (attacker is EntityPlayer) DamageSource.causePlayerDamage(attacker)
        else EntityDamageSource("mob", attacker)

    private fun cooldownCategory(id: ResourceLocation): ResourceLocation =
        ResourceLocation(TACZLegacy.MOD_ID, "melee_${id.path}")

    private fun ensureTag(stack: ItemStack): NBTTagCompound {
        val existing = stack.tagCompound
        if (existing != null) return existing
        val created = NBTTagCompound()
        stack.tagCompound = created
        return created
    }

    private companion object {
        const val TAG: String = "MeleeId"
        const val CRIT_MULTIPLIER: Double = 1.5
    }
}
