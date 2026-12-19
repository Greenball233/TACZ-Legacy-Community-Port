package com.tacz.legacy.common.network

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.network.message.client.*
import com.tacz.legacy.common.network.message.event.*
import net.minecraft.entity.Entity
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraftforge.fml.common.network.NetworkRegistry
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper
import net.minecraftforge.fml.relauncher.Side

/**
 * 基于 1.12.2 SimpleNetworkWrapper 的网络管理器。
 * 注册所有战斗/枪械相关的 C2S 和 S2C 消息。
 */
public object TACZNetworkHandler {

    /** 网络协议版本：仅在线格式或消息注册布局变化时 bump，与 mod 版本号无关。 */
    public const val PROTOCOL_VERSION: String = "1.0.1"

    @JvmField
    public val CHANNEL: SimpleNetworkWrapper = NetworkRegistry.INSTANCE.newSimpleChannel(TACZLegacy.MOD_ID)
    private var packetId: Int = 0

    public fun init() {
        // Client -> Server
        registerC2S<ClientMessageGunSmithCraft>()
        registerC2S<ClientMessageRefitGun>()
        registerC2S<ClientMessageRefitGunCreative>()
        registerC2S<ClientMessageUnloadAttachment>()
        registerC2S<ClientMessageInstallVirtualAttachment>()
        registerC2S<ClientMessageLaserColor>()
        registerC2S<ClientMessagePlayerShoot>()
        registerC2S<ClientMessagePlayerReload>()
        registerC2S<ClientMessagePlayerCancelReload>()
        registerC2S<ClientMessagePlayerAim>()
        registerC2S<ClientMessagePlayerBolt>()
        registerC2S<ClientMessagePlayerDraw>()
        registerC2S<ClientMessagePlayerMelee>()
        registerC2S<ClientMessagePlayerFireSelect>()
        registerC2S<ClientMessageSyncBaseTimestamp>()
        registerC2S<ClientMessageChunkLoaderSelect>()
        registerC2S<ClientMessageChunkLoaderMode>()
        registerC2S<ClientMessageFpvControl>()
        registerC2S<ClientMessageFpvExit>()
        registerC2S<ClientMessageFpvReturn>()
        registerC2S<ClientMessageSetAttachmentVariant>()
        registerC2S<ClientMessageSetZoomNumber>()
        registerC2S<ClientMessageSetSlotAdapter>()
        registerC2S<ClientMessageAmmoStorageClick>()
        registerC2S<ClientMessageChunkLoaderTicking>()
        registerC2S<ClientMessageMeleeSwing>()
        registerC2S<ClientMessageThrowableAction>()
        registerC2S<ClientMessagePlayerCrawl>()
        // 协议版本协商回执（只能追加到 C2S 末尾）。
        registerC2S<ClientMessageProtocolVersion>()

        // Server -> Client (events)
        registerS2C(ServerMessageGunShoot.Handler::class.java, ServerMessageGunShoot::class.java)
        registerS2C(ServerMessageReload.Handler::class.java, ServerMessageReload::class.java)
        registerS2C(ServerMessageMelee.Handler::class.java, ServerMessageMelee::class.java)
        registerS2C(ServerMessageSound.Handler::class.java, ServerMessageSound::class.java)
        registerS2C(ServerMessageGunFire.Handler::class.java, ServerMessageGunFire::class.java)
        registerS2C(ServerMessageGunDraw.Handler::class.java, ServerMessageGunDraw::class.java)
        registerS2C(ServerMessageGunFireSelect.Handler::class.java, ServerMessageGunFireSelect::class.java)
        registerS2C(ServerMessageGunFirePost.Handler::class.java, ServerMessageGunFirePost::class.java)
        registerS2C(ServerMessageGunFinishReload.Handler::class.java, ServerMessageGunFinishReload::class.java)
        registerS2C(ServerMessageGunHurt.Handler::class.java, ServerMessageGunHurt::class.java)
        registerS2C(ServerMessageGunKill.Handler::class.java, ServerMessageGunKill::class.java)
        registerS2C(ServerMessageRefreshRefitScreen.Handler::class.java, ServerMessageRefreshRefitScreen::class.java)
        registerS2C(ServerMessageSyncBaseTimestamp.Handler::class.java, ServerMessageSyncBaseTimestamp::class.java)
        registerS2C(ServerMessageShootState.Handler::class.java, ServerMessageShootState::class.java)
        registerS2C(ServerMessageFpvControlState.Handler::class.java, ServerMessageFpvControlState::class.java)
        registerS2C(ServerMessageFpvReturnState.Handler::class.java, ServerMessageFpvReturnState::class.java)
        registerS2C(ServerMessageBulletHitBlock.Handler::class.java, ServerMessageBulletHitBlock::class.java)
        registerS2C(ServerMessageAmmoStorageContents.Handler::class.java, ServerMessageAmmoStorageContents::class.java)
        registerS2C(ServerMessageMeleeSwing.Handler::class.java, ServerMessageMeleeSwing::class.java)
        registerS2C(ServerMessageThrowableState.Handler::class.java, ServerMessageThrowableState::class.java)
        registerS2C(ServerMessageConsumableUse.Handler::class.java, ServerMessageConsumableUse::class.java)
        registerS2C(ServerMessageUpdateEntityData.Handler::class.java, ServerMessageUpdateEntityData::class.java)
        registerS2C(ServerMessageSyncConfig.Handler::class.java, ServerMessageSyncConfig::class.java)
        // 枪包数据同步分片 + 协议版本协商（只能追加到 S2C 末尾）。
        registerS2C(ServerMessageSyncGunPack.Handler::class.java, ServerMessageSyncGunPack::class.java)
        registerS2C(ServerMessageProtocolVersion.Handler::class.java, ServerMessageProtocolVersion::class.java)
    }

    /**
     * 发送消息到指定玩家。
     */
    @JvmStatic
    public fun sendToPlayer(msg: IMessage, player: EntityPlayerMP) {
        CHANNEL.sendTo(msg, player)
    }

    /**
     * 发送消息到追踪指定实体的所有玩家（不含实体自身如果是玩家）。
     */
    @JvmStatic
    public fun sendToTrackingEntity(msg: IMessage, entity: Entity) {
        val point = NetworkRegistry.TargetPoint(
            entity.world.provider.dimension,
            entity.posX,
            entity.posY,
            entity.posZ,
            128.0,
        )
        CHANNEL.sendToAllAround(msg, point)
    }

    /**
     * 发送消息到指定维度内的所有客户端。
     */
    @JvmStatic
    public fun sendToDimension(msg: IMessage, dimension: Int) {
        CHANNEL.sendToDimension(msg, dimension)
    }

    /**
     * 发送消息到服务端。
     */
    @JvmStatic
    public fun sendToServer(msg: IMessage) {
        CHANNEL.sendToServer(msg)
    }

    private inline fun <reified T> registerC2S() where T : IMessage, T : IMessageHandler<T, IMessage?> {
        CHANNEL.registerMessage(T::class.java, T::class.java, packetId++, Side.SERVER)
    }

    private fun <REQ : IMessage> registerS2C(
        handlerClass: Class<out IMessageHandler<REQ, IMessage?>>,
        messageClass: Class<REQ>,
    ) {
        CHANNEL.registerMessage(handlerClass, messageClass, packetId++, Side.CLIENT)
    }
}
