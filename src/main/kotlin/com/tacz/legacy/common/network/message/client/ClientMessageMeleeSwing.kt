package com.tacz.legacy.common.network.message.client

import io.netty.buffer.ByteBuf
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * C2S: UGC 近战挥砍请求。
 *
 * 服务端权威判定命中与出伤；客户端仅负责发起挥砍。攻击侧由 [attackSide] 标记：
 * 0 = 左手挥砍（attack_left），1 = 右手挥砍（attack_right）。
 */
public class ClientMessageMeleeSwing() : IMessage, IMessageHandler<ClientMessageMeleeSwing, IMessage?> {

    public var attackSide: Byte = 0
        private set

    public constructor(attackSide: Byte) : this() {
        this.attackSide = attackSide
    }

    override fun fromBytes(buf: ByteBuf) {
        attackSide = buf.readByte()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeByte(attackSide.toInt())
    }

    override fun onMessage(message: ClientMessageMeleeSwing, ctx: MessageContext): IMessage? {
        val player: EntityPlayerMP = ctx.serverHandler.player
        player.serverWorld.addScheduledTask {
            // TODO(ugc-melee): 取主手 UGC 近战武器，按 attackSide 走索敌/出伤/击退/耐久损耗链路。
        }
        return null
    }
}
