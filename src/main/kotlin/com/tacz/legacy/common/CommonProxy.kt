package com.tacz.legacy.common

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.block.entity.LegacyBlockEntities
import com.tacz.legacy.common.entity.shooter.RemoteEntityStateSync
import com.tacz.legacy.common.event.ChunkLoaderTicketCallback
import com.tacz.legacy.common.event.ChunkUnloadHandler
import com.tacz.legacy.common.event.FpvPilotGuardHandler
import com.tacz.legacy.common.event.GunPackSyncHandler
import com.tacz.legacy.common.event.LegacyAmmoStorageInteractionHandler
import com.tacz.legacy.common.event.LegacyCraftingAdvancementHandler
import com.tacz.legacy.common.event.LegacyMissingMappingHandler
import com.tacz.legacy.common.event.LootInjectionHandler
import com.tacz.legacy.common.event.PreventGunLeftClickHandler
import com.tacz.legacy.common.foundation.FocusedSmokeRuntime
import com.tacz.legacy.common.gui.LegacyGuiHandler
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.registry.BlockRegisterer
import com.tacz.legacy.common.registry.EntityRegisterer
import com.tacz.legacy.common.registry.ItemRegisterer
import com.tacz.legacy.common.registry.SoundRegisterer
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.math.BlockPos
import net.minecraft.world.World
import net.minecraftforge.common.ForgeChunkManager
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.network.NetworkRegistry

internal open class CommonProxy {
    init {
        MinecraftForge.EVENT_BUS.register(BlockRegisterer)
        MinecraftForge.EVENT_BUS.register(ItemRegisterer)
        MinecraftForge.EVENT_BUS.register(EntityRegisterer)
        MinecraftForge.EVENT_BUS.register(SoundRegisterer)
        MinecraftForge.EVENT_BUS.register(LegacyMissingMappingHandler)
        MinecraftForge.EVENT_BUS.register(PreventGunLeftClickHandler)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.common.event.LegacyGunDisplayInteractionHandler)
        MinecraftForge.EVENT_BUS.register(FpvPilotGuardHandler)
        MinecraftForge.EVENT_BUS.register(ShooterTickHandler)
        MinecraftForge.EVENT_BUS.register(RemoteEntityStateSync)
        MinecraftForge.EVENT_BUS.register(FocusedSmokeRuntime)
        MinecraftForge.EVENT_BUS.register(ChunkUnloadHandler)
        MinecraftForge.EVENT_BUS.register(LootInjectionHandler)
        MinecraftForge.EVENT_BUS.register(GunPackSyncHandler)
        MinecraftForge.EVENT_BUS.register(LegacyCraftingAdvancementHandler)
        MinecraftForge.EVENT_BUS.register(LegacyAmmoStorageInteractionHandler)
    }

    internal open fun preInit(): Unit {
        ForgeChunkManager.setForcedChunkLoadingCallback(TACZLegacy, ChunkLoaderTicketCallback)
        LegacyBlockEntities.registerAll()
        TACZNetworkHandler.init()
        NetworkRegistry.INSTANCE.registerGuiHandler(TACZLegacy, LegacyGuiHandler)
        // S7（§9.3 advancements 基线补齐）：注册五个自定义进度触发器。
        com.tacz.legacy.common.advancement.TargetHitTrigger.register()
        com.tacz.legacy.common.advancement.GunRefitTrigger.register()
        com.tacz.legacy.common.advancement.GunRecipeCraftedTrigger.register()
        com.tacz.legacy.common.advancement.DisplayGunPlacedTrigger.register()
        com.tacz.legacy.common.advancement.LegacyPlayerKilledEntityTrigger.register()
    }

    internal open fun init(): Unit {
        // 弹药库升级配方（保留 BlockEntityTag）：铁→金、金→钻。
        com.tacz.legacy.common.item.LegacyAmmoStorageUpgradeRecipe.registerAll()
        // 挂板染色配方（无形合成，挂板 + 染料）。
        com.tacz.legacy.common.item.LegacyGunPegboardDyeRecipe.registerAll()
    }

    internal open fun postInit(): Unit = Unit

    /** 枪包快照重建完成后回调；客户端覆写以重建模型/贴图/动画等资产。 */
    internal open fun onGunPackReloaded(): Unit = Unit

    internal open fun createClientGuiElement(id: Int, player: EntityPlayer, world: World, pos: BlockPos): Any? = null
}
