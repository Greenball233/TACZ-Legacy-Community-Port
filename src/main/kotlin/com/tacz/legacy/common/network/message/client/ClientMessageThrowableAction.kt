package com.tacz.legacy.common.network.message.client

import com.tacz.legacy.common.item.equipment.ThrowableItem
import io.netty.buffer.ByteBuf
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * C2S: UGC 投掷物动作请求。
 *
 * [state]：0 = 进入使用（捏雷），1 = 松手抛出。[indexId] 为投掷物快照索引资源 id。
 * 标准交互包已能驱动 Item 使用钩子；本报文用于收口自定义动作状态与后续温雷/遥控起爆链路。
 */
public class ClientMessageThrowableAction() : IMessage, IMessageHandler<ClientMessageThrowableAction, IMessage?> {

    public var state: Byte = 0
        private set
    public var indexId: String = ""
        private set

    public constructor(state: Byte, indexId: String) : this() {
        this.state = state
        this.indexId = indexId
    }

    override fun fromBytes(buf: ByteBuf) {
        state = buf.readByte()
        indexId = ByteBufUtils.readUTF8String(buf)
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeByte(state.toInt())
        ByteBufUtils.writeUTF8String(buf, indexId)
    }

    override fun onMessage(message: ClientMessageThrowableAction, ctx: MessageContext): IMessage? {
        val player: EntityPlayerMP = ctx.serverHandler.player
        player.serverWorld.addScheduledTask {
            val stack = player.heldItemMainhand
            val item = stack.item
            if (item is ThrowableItem) {
                item.handleServerAction(player, stack, message.state)
            }
        }
        return null
    }
}
