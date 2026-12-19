package com.tacz.legacy.client

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.client.animation.screen.RefitTransform
import com.tacz.legacy.client.compat.playeranimator.PlayerAnimatorClientHooks
import com.tacz.legacy.client.audio.TACZClientAudioHooks
import com.tacz.legacy.client.event.FirstPersonRenderGunEvent
import com.tacz.legacy.client.event.LegacyClientFireFxHandler
import com.tacz.legacy.client.event.LegacyClientHitMarkHandler
import com.tacz.legacy.client.event.LegacyClientInputEventHandler
import com.tacz.legacy.client.event.LegacyClientOverlayEventHandler
import com.tacz.legacy.client.event.TACZCameraRecoilHandler
import com.tacz.legacy.client.foundation.FocusedSmokeClientHooks
import com.tacz.legacy.client.foundation.LegacyGunClockHooks
import com.tacz.legacy.client.particle.RenewCameraSnapshot
import com.tacz.legacy.client.particle.RenewSmokeAnchor
import com.tacz.legacy.client.fpv.FpvClientHandler
import com.tacz.legacy.client.fpv.FpvSelfRenderHandler
import com.tacz.legacy.client.gui.AmmoBoxScreen
import com.tacz.legacy.client.gui.AmmoStorageGuiScreen
import com.tacz.legacy.client.gui.ChunkLoaderScreen
import com.tacz.legacy.client.gui.GunSmithTableScreen
import com.tacz.legacy.client.input.LegacyKeyBindings
import com.tacz.legacy.client.renderer.block.ChunkLoaderTileEntityRenderer
import com.tacz.legacy.client.renderer.block.GunSmithTableTileEntityRenderer
import com.tacz.legacy.client.renderer.block.StatueTileEntityRenderer
import com.tacz.legacy.client.renderer.block.TargetTileEntityRenderer
import com.tacz.legacy.client.renderer.bloom.TACZBloomBridge
import com.tacz.legacy.client.animation.third.MobRecoilTracker
import com.tacz.legacy.client.renderer.entity.RenderDrone
import com.tacz.legacy.client.renderer.entity.RenderFpvDrone
import com.tacz.legacy.client.renderer.entity.RenderGrenade
import com.tacz.legacy.client.renderer.entity.RenderGunMob
import com.tacz.legacy.client.renderer.entity.RenderKineticBullet
import com.tacz.legacy.client.renderer.entity.RenderQuartermaster
import com.tacz.legacy.client.renderer.item.GrenadeItemRenderer
import com.tacz.legacy.client.renderer.item.TACZAmmoItemRenderer
import com.tacz.legacy.client.renderer.item.TACZAttachmentItemRenderer
import com.tacz.legacy.client.renderer.item.TACZBlockItemRenderer
import com.tacz.legacy.client.renderer.item.TACZGunItemRenderer
import com.tacz.legacy.client.renderer.item.DroneItemRenderer
import com.tacz.legacy.client.resource.TACZClientAssetManager
import com.tacz.legacy.client.resource.pojo.display.gun.RangefinderManager
import com.tacz.legacy.common.CommonProxy
import com.tacz.legacy.common.block.entity.ChunkLoaderTileEntity
import com.tacz.legacy.common.block.entity.GunSmithTableTileEntity
import com.tacz.legacy.common.block.entity.StatueTileEntity
import com.tacz.legacy.common.block.entity.TargetTileEntity
import com.tacz.legacy.common.foundation.BootstrapDiagnostics
import com.tacz.legacy.common.foundation.BootstrapStep
import com.tacz.legacy.common.gui.LegacyGuiIds
import com.tacz.legacy.common.inventory.AmmoBoxContainer
import com.tacz.legacy.common.inventory.AmmoStorageContainer
import com.tacz.legacy.common.inventory.ChunkLoaderContainer
import com.tacz.legacy.common.inventory.GunSmithTableContainer
import com.tacz.legacy.common.entity.EntityDrone
import com.tacz.legacy.common.entity.EntityFpvDrone
import com.tacz.legacy.common.entity.EntityGunMob
import com.tacz.legacy.common.entity.EntityGrenade
import com.tacz.legacy.common.entity.EntityKineticBullet
import com.tacz.legacy.common.entity.EntityQuartermaster
import com.tacz.legacy.common.item.LegacyItems
import com.tacz.legacy.client.particle.LegacyParticleFactoryRegistry
import com.tacz.legacy.client.registry.ModelRegisterer
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import net.minecraft.client.Minecraft
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.util.math.BlockPos
import net.minecraft.world.World
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.client.registry.ClientRegistry
import net.minecraftforge.fml.client.registry.IRenderFactory
import net.minecraftforge.fml.client.registry.RenderingRegistry

internal class ClientProxy : CommonProxy() {
    override fun onGunPackReloaded() {
        RangefinderManager.resetTimestamps()
        TACZClientAssetManager.reload(TACZGunPackRuntimeRegistry.getSnapshot())
    }

    init {
        MinecraftForge.EVENT_BUS.register(ModelRegisterer)
        MinecraftForge.EVENT_BUS.register(ClientConfigEventHandler)
        MinecraftForge.EVENT_BUS.register(TACZClientAudioHooks)
        MinecraftForge.EVENT_BUS.register(LegacyClientHitMarkHandler)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.client.event.LegacyGunPegboardHighlightHandler)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.client.event.LegacyGunDisplayCaseHighlightHandler)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.client.event.LegacyDisplayCaseLockHint)
        MinecraftForge.EVENT_BUS.register(LegacyClientInputEventHandler)
        MinecraftForge.EVENT_BUS.register(LegacyClientOverlayEventHandler)
        MinecraftForge.EVENT_BUS.register(FocusedSmokeClientHooks)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.client.gui.LegacyCreativePackSidebar)
        com.tacz.legacy.client.renderer.scope.LegacyScopeLensRenderer.register()
        // RefitTransform also uses @JvmStatic handlers on a Kotlin object.
        MinecraftForge.EVENT_BUS.register(RefitTransform::class.java)
        // FirstPersonRenderGunEvent uses @JvmStatic handlers on a Kotlin object.
        // Forge 1.12 only scans static subscribers when registering the class itself.
        MinecraftForge.EVENT_BUS.register(FirstPersonRenderGunEvent::class.java)
        MinecraftForge.EVENT_BUS.register(TACZCameraRecoilHandler::class.java)
        // 第三人称玩家动画驱动（PlayerAnimator 软依赖，没装库时整个钩子是空转）
        MinecraftForge.EVENT_BUS.register(PlayerAnimatorClientHooks::class.java)
        MinecraftForge.EVENT_BUS.register(MobRecoilTracker)
        MinecraftForge.EVENT_BUS.register(FpvClientHandler)
        MinecraftForge.EVENT_BUS.register(FpvSelfRenderHandler)
        // 档1 枪口焰 RENEW 链路：暂停感知时钟钩子 + 相机快照/第三人称锚点 + 开火特效事件
        MinecraftForge.EVENT_BUS.register(LegacyGunClockHooks)
        MinecraftForge.EVENT_BUS.register(RenewCameraSnapshot::class.java)
        MinecraftForge.EVENT_BUS.register(RenewSmokeAnchor::class.java)
        MinecraftForge.EVENT_BUS.register(LegacyClientFireFxHandler::class.java)
        MinecraftForge.EVENT_BUS.register(com.tacz.legacy.client.renderer.other.LegacyHumanoidOffhandRender)
    }

    override fun preInit(): Unit {
        super.preInit()
        RenderingRegistry.registerEntityRenderingHandler(
            EntityKineticBullet::class.java,
            IRenderFactory { manager -> RenderKineticBullet(manager) },
        )
        RenderingRegistry.registerEntityRenderingHandler(
            com.tacz.legacy.common.entity.TargetMinecartEntity::class.java,
            IRenderFactory { manager -> com.tacz.legacy.client.renderer.entity.TargetMinecartRenderer(manager) },
        )
        RenderingRegistry.registerEntityRenderingHandler(
            EntityDrone::class.java,
            IRenderFactory { manager -> RenderDrone(manager) },
        )
        RenderingRegistry.registerEntityRenderingHandler(
            EntityFpvDrone::class.java,
            IRenderFactory { manager -> RenderFpvDrone(manager) },
        )
        RenderingRegistry.registerEntityRenderingHandler(
            EntityGrenade::class.java,
            IRenderFactory { manager -> RenderGrenade(manager) },
        )
        RenderingRegistry.registerEntityRenderingHandler(
            EntityGunMob::class.java,
            IRenderFactory { manager -> RenderGunMob(manager) },
        )
        // 军需官：专属人形渲染器 + 军官制服贴图，不再套原版村民模型。
        RenderingRegistry.registerEntityRenderingHandler(
            EntityQuartermaster::class.java,
            IRenderFactory { manager -> RenderQuartermaster(manager) },
        )
        // S6 F17：挂板染色模型（正常/dyed 双模型按 unlisted COLOR 切换）。
        net.minecraftforge.client.model.ModelLoaderRegistry.registerLoader(
            com.tacz.legacy.client.renderer.model.LegacyPegboardDyeModel.Loader(),
        )
        // 展示柜拼接连接组合模型（16 组合边框/玻璃矩阵按 unlisted 连接属性动态烘焙）。
        net.minecraftforge.client.model.ModelLoaderRegistry.registerLoader(
            com.tacz.legacy.client.renderer.model.LegacyDisplayCaseConnection.Loader(),
        )
    }

    override fun init(): Unit {
        super.init()
        // 语言码走客户端字节码直连（经 SRG 映射），不按名字反射 MC 字段；common 侧反射段仅作服务端兜底
        TACZGunPackPresentation.bindCurrentLanguageCodeResolver {
            Minecraft.getMinecraft().gameSettings.language
        }
        LegacyKeyBindings.registerAll()
        LegacyParticleFactoryRegistry.register()

        // Wire TEISR for gun items (requires "parent": "builtin/entity" in item model JSON)
        LegacyItems.MODERN_KINETIC_GUN.setTileEntityItemStackRenderer(TACZGunItemRenderer)
        LegacyItems.AMMO.setTileEntityItemStackRenderer(TACZAmmoItemRenderer)
        LegacyItems.AMMO_BOX.setTileEntityItemStackRenderer(TACZAmmoItemRenderer)
        LegacyItems.ATTACHMENT.setTileEntityItemStackRenderer(TACZAttachmentItemRenderer)
        LegacyItems.GUN_SMITH_TABLE.setTileEntityItemStackRenderer(TACZBlockItemRenderer)
        LegacyItems.WORKBENCH_A.setTileEntityItemStackRenderer(TACZBlockItemRenderer)
        LegacyItems.WORKBENCH_B.setTileEntityItemStackRenderer(TACZBlockItemRenderer)
        LegacyItems.WORKBENCH_C.setTileEntityItemStackRenderer(TACZBlockItemRenderer)
        LegacyItems.DRONE_CIVILIAN.setTileEntityItemStackRenderer(DroneItemRenderer)
        LegacyItems.DRONE_MILITARY.setTileEntityItemStackRenderer(DroneItemRenderer)
        LegacyItems.FPV_DRONE.setTileEntityItemStackRenderer(DroneItemRenderer)
        LegacyItems.GRENADE.setTileEntityItemStackRenderer(GrenadeItemRenderer)

        // World-space TESR for gun smith table / workbench blocks
        ClientRegistry.bindTileEntitySpecialRenderer(GunSmithTableTileEntity::class.java, GunSmithTableTileEntityRenderer())
        // World-space TESR for chunk loader glowing core
        ClientRegistry.bindTileEntitySpecialRenderer(ChunkLoaderTileEntity::class.java, ChunkLoaderTileEntityRenderer())
        // World-space TESR for statue / target bedrock models
        ClientRegistry.bindTileEntitySpecialRenderer(StatueTileEntity::class.java, StatueTileEntityRenderer())
        ClientRegistry.bindTileEntitySpecialRenderer(TargetTileEntity::class.java, TargetTileEntityRenderer())
        // S5.3：挂板 TESR（逐槽摆枪 + 手持放置预览）。
        ClientRegistry.bindTileEntitySpecialRenderer(
            com.tacz.legacy.common.block.entity.GunPegboardTileEntity::class.java,
            com.tacz.legacy.client.renderer.block.GunPegboardTileEntityRenderer(),
        )
        // 展示柜 TESR（逐槽摆枪，恒满亮度渲染）。
        ClientRegistry.bindTileEntitySpecialRenderer(
            com.tacz.legacy.common.block.entity.GunDisplayCaseTileEntity::class.java,
            com.tacz.legacy.client.renderer.block.GunDisplayCaseTileEntityRenderer(),
        )
        // S6 F17：挂板染色 tint（dyed 模型 faces tintindex:0 按 unlisted COLOR 上色；未染色返回白色恒等乘）。
        Minecraft.getMinecraft().blockColors.registerBlockColorHandler(
            { state, _, _, tintIndex ->
                if (tintIndex != 0) {
                    return@registerBlockColorHandler -1
                }
                val extended = state as? net.minecraftforge.common.property.IExtendedBlockState
                val color = extended?.getValue(com.tacz.legacy.common.block.LegacyGunPegboardBlock.PEGBOARD_COLOR) ?: -1
                if (color >= 0) color else 0xFFFFFF
            },
            com.tacz.legacy.common.block.LegacyBlocks.GUN_PEGBOARD,
            com.tacz.legacy.common.block.LegacyBlocks.GLOW_GUN_PEGBOARD,
        )

        // Load client-side assets (models, textures) from the already-loaded gun pack snapshot
        val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
        TACZClientAssetManager.reload(snapshot)
        TACZBloomBridge.initIfPresent()
        // 瞄具镜片遮罩需要模板缓冲，必须在渲染开始前启用（渲染中途启用会重建帧缓冲导致画面错乱）
        com.tacz.legacy.client.util.RenderHelper.ensureMainFramebufferStencil()

        BootstrapDiagnostics.record(BootstrapStep.CLIENT_RUNTIME_READY)
        TACZLegacy.logger.info("[FoundationSmoke] CLIENT runtime hooks ready.")
    }

    override fun createClientGuiElement(id: Int, player: EntityPlayer, world: World, pos: BlockPos): Any? {
        return when (id) {
            LegacyGuiIds.GUN_SMITH_TABLE -> GunSmithTableScreen(GunSmithTableContainer(player.inventory, world, pos), player.inventory)
            LegacyGuiIds.AMMO_BOX -> AmmoBoxScreen(AmmoBoxContainer(player.inventory, player), player.inventory)
            LegacyGuiIds.CHUNK_LOADER -> ChunkLoaderScreen(ChunkLoaderContainer(player.inventory, world, pos), player.inventory)
            LegacyGuiIds.AMMO_STORAGE -> AmmoStorageGuiScreen(AmmoStorageContainer(player.inventory, null), player.inventory)
            else -> null
        }
    }
}
