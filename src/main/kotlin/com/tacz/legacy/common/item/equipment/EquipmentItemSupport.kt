package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import com.tacz.legacy.common.resource.equipment.TACZLoadedConsumable
import com.tacz.legacy.common.resource.equipment.TACZLoadedMelee
import com.tacz.legacy.common.resource.equipment.TACZLoadedThrowable
import net.minecraft.util.ResourceLocation

/**
 * UGC 自定义装备物品的共享门面：快照查找与本地化名称/tooltip。
 * 三类物品（近战 / 投掷物 / 消耗品）共用，避免重复快照访问代码。
 */
internal object EquipmentItemSupport {

    fun melee(id: ResourceLocation): TACZLoadedMelee? =
        TACZGunPackRuntimeRegistry.getSnapshot().melee[id]

    fun throwable(id: ResourceLocation): TACZLoadedThrowable? =
        TACZGunPackRuntimeRegistry.getSnapshot().throwables[id]

    fun consumable(id: ResourceLocation): TACZLoadedConsumable? =
        TACZGunPackRuntimeRegistry.getSnapshot().consumables[id]

    fun localizedName(nameKey: String?, fallback: String): String =
        TACZGunPackPresentation.localizedText(
            TACZGunPackRuntimeRegistry.getSnapshot(),
            nameKey,
        ) ?: fallback

    fun localizedTooltip(tooltipKey: String?): String? =
        TACZGunPackPresentation.localizedText(
            TACZGunPackRuntimeRegistry.getSnapshot(),
            tooltipKey,
        )

    /** 资源 id 转可读兜底名（命名空间:path → Path）。 */
    fun prettyName(id: ResourceLocation): String =
        id.path.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
