package com.tacz.legacy.common.network.message.event

import io.netty.buffer.ByteBuf
import net.minecraft.client.Minecraft
import net.minecraft.entity.EntityLivingBase
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * S2C: 广播 UGC 消耗品使用事件，供其他客户端回放饮用/进食动作与音效。
 *
 * [playerId] 发起者实体 id；[indexId] 消耗品快照索引资源 id。
 */
public class ServerMessageConsumableUse() : IMessage {

    private var playerId: Int = 0
    private var indexId: String = ""

    public constructor(playerId: Int, indexId: String) : this() {
        this.playerId = playerId
        this.indexId = indexId
    }

    override fun fromBytes(buf: ByteBuf) {
        playerId = buf.readInt()
        indexId = ByteBufUtils.readUTF8String(buf)
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(playerId)
        ByteBufUtils.writeUTF8String(buf, indexId)
    }

    public class Handler : IMessageHandler<ServerMessageConsumableUse, IMessage?> {
        override fun onMessage(message: ServerMessageConsumableUse, ctx: MessageContext): IMessage? {
            val mc = Minecraft.getMinecraft()
            mc.addScheduledTask {
                val world = mc.world ?: return@addScheduledTask
                val entity = world.getEntityByID(message.playerId)
                if (entity is EntityLivingBase) {
                    // TODO(ugc-consumable): 回放饮用/进食动作与音效。
                }
            }
            return null
        }
    }
}
