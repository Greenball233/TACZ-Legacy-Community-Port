package com.tacz.legacy.common.network.message.event

import io.netty.buffer.ByteBuf
import net.minecraft.client.Minecraft
import net.minecraft.entity.EntityLivingBase
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * S2C: 广播 UGC 投掷物使用状态，供其他客户端回放捏雷/抛出动作。
 *
 * [state]：0 = 进入使用（捏雷），1 = 松手抛出，2 = 中断（切换/死亡）。
 * [indexId] 投掷物快照索引资源 id。
 */
public class ServerMessageThrowableState() : IMessage {

    private var playerId: Int = 0
    private var indexId: String = ""
    private var state: Byte = 0

    public constructor(playerId: Int, indexId: String, state: Byte) : this() {
        this.playerId = playerId
        this.indexId = indexId
        this.state = state
    }

    override fun fromBytes(buf: ByteBuf) {
        playerId = buf.readInt()
        indexId = ByteBufUtils.readUTF8String(buf)
        state = buf.readByte()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(playerId)
        ByteBufUtils.writeUTF8String(buf, indexId)
        buf.writeByte(state.toInt())
    }

    public class Handler : IMessageHandler<ServerMessageThrowableState, IMessage?> {
        override fun onMessage(message: ServerMessageThrowableState, ctx: MessageContext): IMessage? {
            val mc = Minecraft.getMinecraft()
            mc.addScheduledTask {
                val world = mc.world ?: return@addScheduledTask
                val entity = world.getEntityByID(message.playerId)
                if (entity is EntityLivingBase) {
                    // TODO(ugc-throw): 回放捏雷/抛出/中断动作；按 state 切换姿态。
                }
            }
            return null
        }
    }
}
