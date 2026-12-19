package com.tacz.legacy.common.network.message.event

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.common.config.SyncedConfigHolder
import io.netty.buffer.ByteBuf
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * S2C: 服务端权威配置快照（1.12 Forge 不自动同步 config）。
 *
 * 登录与 `/tacz reload` 时下发；客户端在主线程写入 [SyncedConfigHolder]。
 * 首字节是格式版本：读侧不匹配就丢弃并记日志（真正的协议版本协商在 ProtocolVersion 做）。
 * 字段顺序即协议，追加字段必须 bump [FORMAT_VERSION]。
 */
public class ServerMessageSyncConfig() : IMessage {
    internal var formatVersion: Int = FORMAT_VERSION
    internal var bools: BooleanArray = BooleanArray(2)
    internal var doubles: DoubleArray = DoubleArray(2)

    override fun fromBytes(buf: ByteBuf) {
        formatVersion = buf.readByte().toInt()
        if (formatVersion != FORMAT_VERSION) {
            return
        }
        bools = BooleanArray(2) { buf.readBoolean() }
        doubles = DoubleArray(2) { buf.readDouble() }
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeByte(FORMAT_VERSION)
        bools.forEach(buf::writeBoolean)
        doubles.forEach(buf::writeDouble)
    }

    private fun applyToHolder() {
        val h = SyncedConfigHolder
        h.enableCrawl = bools[0]
        h.enableCrawlWithoutGun = bools[1]
        h.crawlMaxUpAngle = doubles[0]
        h.crawlMaxDownAngle = doubles[1]
        h.populated = true
    }

    public class Handler : IMessageHandler<ServerMessageSyncConfig, IMessage?> {
        override fun onMessage(message: ServerMessageSyncConfig, ctx: MessageContext): IMessage? {
            if (message.formatVersion != FORMAT_VERSION) {
                TACZLegacy.logger.warn(
                    "Ignored gun config sync with format version {} (expected {})",
                    message.formatVersion, FORMAT_VERSION,
                )
                return null
            }
            Minecraft.getMinecraft().addScheduledTask { message.applyToHolder() }
            return null
        }
    }

    public companion object {
        private const val FORMAT_VERSION: Int = 1

        @JvmStatic
        public fun fromCurrent(): ServerMessageSyncConfig {
            val s = LegacyConfigManager.server
            val msg = ServerMessageSyncConfig()
            msg.bools = booleanArrayOf(s.enableCrawl, s.enableCrawlWithoutGun)
            msg.doubles = doubleArrayOf(s.crawlMaxUpAngle, s.crawlMaxDownAngle)
            return msg
        }
    }
}
