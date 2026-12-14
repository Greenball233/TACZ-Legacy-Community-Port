package com.tacz.legacy.common.network.message.event

import io.netty.buffer.ByteBuf
import net.minecraft.client.Minecraft
import net.minecraft.entity.EntityLivingBase
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * S2C: 广播 UGC 近战挥砍事件，供其他客户端回放第三人称挥砍动作/音效。
 *
 * [playerId] 发起者实体 id；[indexId] 近战武器快照索引资源 id；[attackSide] 0 左 / 1 右。
 */
public class ServerMessageMeleeSwing() : IMessage {

    private var playerId: Int = 0
    private var indexId: String = ""
    private var attackSide: Byte = 0

    public constructor(playerId: Int, indexId: String, attackSide: Byte) : this() {
        this.playerId = playerId
        this.indexId = indexId
        this.attackSide = attackSide
    }

    override fun fromBytes(buf: ByteBuf) {
        playerId = buf.readInt()
        indexId = ByteBufUtils.readUTF8String(buf)
        attackSide = buf.readByte()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(playerId)
        ByteBufUtils.writeUTF8String(buf, indexId)
        buf.writeByte(attackSide.toInt())
    }

    public class Handler : IMessageHandler<ServerMessageMeleeSwing, IMessage?> {
        override fun onMessage(message: ServerMessageMeleeSwing, ctx: MessageContext): IMessage? {
            val mc = Minecraft.getMinecraft()
            mc.addScheduledTask {
                val world = mc.world ?: return@addScheduledTask
                val entity = world.getEntityByID(message.playerId)
                if (entity is EntityLivingBase) {
                    // TODO(ugc-melee): 回放挥砍动作/音效；按 indexId 与 attackSide 选择挥动姿态。
                }
            }
            return null
        }
    }
}
