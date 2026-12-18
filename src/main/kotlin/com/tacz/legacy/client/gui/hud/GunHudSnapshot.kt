package com.tacz.legacy.client.gui.hud

import com.tacz.legacy.api.item.IAttachment
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.api.item.attachment.AttachmentType
import com.tacz.legacy.api.item.gun.FireMode
import com.tacz.legacy.client.resource.TACZClientAssetManager
import com.tacz.legacy.client.resource.pojo.display.gun.AmmoCountStyle
import com.tacz.legacy.common.item.LegacyRuntimeTooltipSupport
import com.tacz.legacy.common.resource.GunCombatData
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.util.ResourceLocation

/**
 * HUD 弹药卡片渲染所需的一次性解析结果。
 *
 * 只承载数据，不含任何 GL 绘制；事件处理器（或工厂）负责从 stack / gunData 解析填充，
 * 渲染层直接消费，避免取数、布局、绘制混在同一方法里。
 */
internal data class GunHudSnapshot(
    val gunStack: ItemStack,
    val heatInfo: LegacyRuntimeTooltipSupport.HeatInfo?,
    val overheatLocked: Boolean,
    val useInventoryAmmo: Boolean,
    val useDummyAmmo: Boolean,
    val currentAmmo: Int,
    val maxAmmo: Int,
    val reserveAmmo: Int,
    val currentAmmoText: String,
    val reserveText: String,
    val ammoCountColor: Int,
    val reserveColor: Int,
    val ammoCountStyle: AmmoCountStyle,
    val hudPrimary: ResourceLocation?,
    val hudEmpty: ResourceLocation?,
    val fireMode: FireMode,
    val slots: List<HudAttachmentSlot>,
) {
    companion object {
        fun create(player: EntityPlayer, stack: ItemStack, iGun: IGun, gunData: GunCombatData): GunHudSnapshot {
            val heatInfo = LegacyRuntimeTooltipSupport.resolveHeatInfo(stack, iGun.getGunId(stack), iGun)
            val overheatLocked = heatInfo?.locked == true
            val useInventoryAmmo = iGun.useInventoryAmmo(stack)
            val useDummyAmmo = iGun.useDummyAmmo(stack)

            val currentAmmo = if (useInventoryAmmo) {
                val reserve = LegacyRuntimeTooltipSupport.countInventoryAmmo(player, stack)
                reserve + if (iGun.hasBulletInBarrel(stack) && gunData.boltType != com.tacz.legacy.common.resource.BoltType.OPEN_BOLT) 1 else 0
            } else {
                LegacyRuntimeTooltipSupport.getCurrentAmmoWithBarrel(stack, iGun, gunData)
            }.coerceIn(0, 9999)
            val maxAmmo = LegacyRuntimeTooltipSupport.getMaxAmmoWithBarrel(stack, gunData).coerceAtLeast(1)
            val reserveAmmo = when {
                useInventoryAmmo -> 0
                gunData.isReloadInfinite -> Int.MAX_VALUE
                useDummyAmmo -> iGun.getDummyAmmoAmount(stack)
                else -> LegacyRuntimeTooltipSupport.countInventoryAmmo(player, stack)
            }.coerceIn(0, 9999)

            val ammoCountColor = when {
                overheatLocked || (currentAmmo < maxAmmo * 0.25f && currentAmmo < 10) -> 0xFF5555
                useInventoryAmmo && useDummyAmmo -> 0x55FFFF
                useInventoryAmmo -> 0xFFFF55
                else -> 0xFFFFFF
            }
            val reserveColor = if (!useInventoryAmmo && useDummyAmmo) 0x55FFFF else 0xAAAAAA

            val displayId = LegacyRuntimeTooltipSupport.resolveGunDisplayId(stack, iGun)
            val gunDisplay = displayId?.let(TACZClientAssetManager::getGunDisplay)
            val ammoCountStyle = gunDisplay?.ammoCountStyle ?: AmmoCountStyle.NORMAL

            val currentAmmoText = if (ammoCountStyle == AmmoCountStyle.PERCENT) {
                val percent = currentAmmo.toFloat() / if (maxAmmo == 0) 1f else maxAmmo.toFloat()
                PERCENT_FORMAT.format(percent)
            } else {
                AMMO_FORMAT.format(currentAmmo)
            }
            val reserveText = when {
                useInventoryAmmo -> ""
                gunData.isReloadInfinite -> "∞"
                else -> RESERVE_FORMAT.format(reserveAmmo)
            }

            val hudPrimary = gunDisplay?.hudTextureLocation?.let(TACZClientAssetManager::getTextureLocation)
            val hudEmpty = gunDisplay?.hudEmptyTextureLocation?.let(TACZClientAssetManager::getTextureLocation)

            val slots = SLOT_DISPLAY_ORDER.map { type ->
                val allowed = iGun.allowAttachmentType(stack, type)
                val installed = iGun.getAttachment(stack, type)
                val attachmentId = (installed.item as? IAttachment)?.getAttachmentId(installed)
                val slotTexture = attachmentId?.let { TACZClientAssetManager.getAttachmentIndex(it)?.slotTexture }
                HudAttachmentSlot(type, allowed, installed, slotTexture)
            }

            return GunHudSnapshot(
                gunStack = stack,
                heatInfo = heatInfo,
                overheatLocked = overheatLocked,
                useInventoryAmmo = useInventoryAmmo,
                useDummyAmmo = useDummyAmmo,
                currentAmmo = currentAmmo,
                maxAmmo = maxAmmo,
                reserveAmmo = reserveAmmo,
                currentAmmoText = currentAmmoText,
                reserveText = reserveText,
                ammoCountColor = ammoCountColor,
                reserveColor = reserveColor,
                ammoCountStyle = ammoCountStyle,
                hudPrimary = hudPrimary,
                hudEmpty = hudEmpty,
                fireMode = iGun.getFireMode(stack),
                slots = slots,
            )
        }

        private val SLOT_DISPLAY_ORDER: List<AttachmentType> = listOf(
            AttachmentType.SCOPE,
            AttachmentType.MUZZLE,
            AttachmentType.STOCK,
            AttachmentType.GRIP,
            AttachmentType.LASER,
            AttachmentType.EXTENDED_MAG,
        )

        private val AMMO_FORMAT = java.text.DecimalFormat("000")
        private val PERCENT_FORMAT = java.text.DecimalFormat("000%")
        private val RESERVE_FORMAT = java.text.DecimalFormat("0000")
    }
}

/** HUD 单个配件槽位的状态快照。 */
internal data class HudAttachmentSlot(
    val type: AttachmentType,
    val allowed: Boolean,
    val installed: ItemStack,
    val slotTexture: ResourceLocation?,
)
