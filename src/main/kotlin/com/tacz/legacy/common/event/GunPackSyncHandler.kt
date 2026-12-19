package com.tacz.legacy.common.event

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageProtocolVersion
import com.tacz.legacy.common.network.message.event.ServerMessageSyncConfig
import com.tacz.legacy.common.network.message.event.ServerMessageSyncGunPack
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraftforge.fml.common.FMLCommonHandler
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent
import net.minecraftforge.fml.common.gameevent.PlayerEvent

/**
 * 把服务端的枪包数据同步给客户端。数据源是服务端当前快照的 `rawFiles`（数值/脚本/lang/display），
 * 模型/贴图/音效仍由客户端本地包提供。
 *
 * - 登录后延迟 15s 再发同步包：客户端进门首建资产约 11s，同步包紧跟登录会把 keep-alive 饿死到超时踢人。
 * - 分片消息按服务端快照缓存，快照引用变化（reload）才重建；登录玩家与 reload 广播复用同一组分片。
 * - 仅专用服默认同步；单人/局域网本地就有包，加 `-Dtacz.syncGunPack=true` 才强制开启（联调用）。
 */
internal object GunPackSyncHandler {

    private const val JOIN_SYNC_DELAY_MS = 15_000L

    private val FORCE_SYNC: Boolean = java.lang.Boolean.getBoolean("tacz.syncGunPack")

    @Volatile
    private var cachedMessages: List<ServerMessageSyncGunPack> = emptyList()

    @Volatile
    private var cachedSnapshot: Any? = null

    @SubscribeEvent
    fun onPlayerLoggedIn(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.player as? EntityPlayerMP ?: return
        val server = FMLCommonHandler.instance().minecraftServerInstance ?: return
        if (!FORCE_SYNC && !server.isDedicatedServer) {
            return
        }
        // 版本协商先于一切数据同步：不匹配的客户端在这里就被断开。
        TACZNetworkHandler.sendToPlayer(ServerMessageProtocolVersion(), player)
        // 配置快照不等枪包 15s 延迟：客户端进门就要用权威值（crawl 开关/俯仰角）。
        TACZNetworkHandler.sendToPlayer(ServerMessageSyncConfig.fromCurrent(), player)

        // 不在登录事件里直接发：等客户端把加入世界的那次重建跑完。独立线程睡眠，避免 TPS 波动导致 tick 计数漂移。
        val thread = Thread({
            try {
                Thread.sleep(JOIN_SYNC_DELAY_MS)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                return@Thread
            }
            server.addScheduledTask {
                if (server.playerList.players.contains(player)) {
                    sendTo(player)
                }
            }
        }, "tacz-gunpack-join-sync")
        thread.isDaemon = true
        thread.start()
    }

    /** `/tacz reload` 后把新数据重新推给所有在线玩家。 */
    fun broadcast() {
        val server = FMLCommonHandler.instance().minecraftServerInstance ?: return
        server.addScheduledTask {
            server.playerList.players.forEach { sendTo(it) }
            // 配置快照与枪包同时机刷新：专用服下发；单人/局域网同 JVM 直接本地拷贝。
            if (FORCE_SYNC || server.isDedicatedServer) {
                server.playerList.players.forEach {
                    TACZNetworkHandler.sendToPlayer(ServerMessageSyncConfig.fromCurrent(), it)
                }
            } else {
                net.minecraft.client.Minecraft.getMinecraft().addScheduledTask {
                    com.tacz.legacy.common.config.SyncedConfigHolder.copyFromLocalServer()
                }
            }
        }
    }

    /** 分片消息按需生成并缓存：同一服务端快照期间所有玩家复用同一组压缩分片。 */
    private fun messagesForCurrentSnapshot(): List<ServerMessageSyncGunPack> {
        val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
        if (cachedSnapshot === snapshot && cachedMessages.isNotEmpty()) {
            return cachedMessages
        }
        val packs = LinkedHashMap<String, Map<String, String>>()
        snapshot.packs.forEach { (packName, pack) ->
            if (pack.rawFiles.isNotEmpty()) {
                packs[packName] = pack.rawFiles
            }
        }
        if (packs.isEmpty()) {
            TACZLegacy.logger.warn("[GunPackRuntime] No syncable gun pack in the current snapshot; nothing to sync.")
            return emptyList()
        }
        val messages = try {
            ServerMessageSyncGunPack.createMessages(packs)
        } catch (e: Exception) {
            TACZLegacy.logger.warn(
                "[GunPackRuntime] Gun pack snapshot failed to serialize for sync ({} pack(s)); this round is skipped. Cause: {}",
                packs.size, e.message,
            )
            return emptyList()
        }
        cachedMessages = messages
        cachedSnapshot = snapshot
        return messages
    }

    private fun sendTo(player: EntityPlayerMP) {
        val server = FMLCommonHandler.instance().minecraftServerInstance ?: return
        if (!FORCE_SYNC && !server.isDedicatedServer) {
            return
        }
        if (FORCE_SYNC && !server.isDedicatedServer) {
            TACZLegacy.logger.warn(
                "[GunPackRuntime] -Dtacz.syncGunPack=true 已在非专用服上强制开启同步：客户端会用服务端下发的同名枪包覆盖本地包。仅用于联调。",
            )
        }
        val messages = messagesForCurrentSnapshot()
        if (messages.isEmpty()) {
            TACZLegacy.logger.warn(
                "[GunPackRuntime] No gun pack message generated for {}; remote clients will not receive gun pack data.",
                player.name,
            )
            return
        }
        messages.forEach { TACZNetworkHandler.sendToPlayer(it, player) }
        TACZLegacy.logger.info("[GunPackRuntime] Synced gun pack snapshot in {} part(s) to {}.", messages.size, player.name)
    }
}
