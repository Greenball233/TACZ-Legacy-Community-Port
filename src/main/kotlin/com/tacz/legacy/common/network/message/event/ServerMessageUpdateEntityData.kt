package com.tacz.legacy.common.network.message.event

import com.tacz.legacy.api.entity.IGunOperator
import com.tacz.legacy.api.entity.ReloadState
import io.netty.buffer.ByteBuf
import net.minecraft.client.Minecraft
import net.minecraft.entity.EntityLivingBase
import net.minecraft.nbt.NBTTagCompound
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * S2C: 同步某个实体的通用附加数据（NBT）。
 *
 * 线格式用 NBT 作载体，避免以后每加一种状态就再改一次协议（注册顺序即 packetId，只能追加不可插队）。
 *
 * 承载两类状态：
 * - `isCrawling`：趴下状态，镜头后座/动画读的是客户端实体 holder，必须由本包回传；本地玩家也接收，用于服务端权威纠正本地预测。
 * - 远端表现状态：`aimProgress / isAiming / isBolting / sprintTimeS / reloadType`，
 *   由 [com.tacz.legacy.common.entity.shooter.RemoteEntityStateSync] 每 tick 快照 diff 广播；
 *   只写入**远端实体**，本地玩家的对应值由本地预测驱动，不被远端包覆盖。
 */
public class ServerMessageUpdateEntityData() : IMessage {
    private var entityId: Int = 0
    private var data: NBTTagCompound = NBTTagCompound()

    public constructor(entityId: Int, data: NBTTagCompound) : this() {
        this.entityId = entityId
        this.data = data
    }

    override fun fromBytes(buf: ByteBuf) {
        entityId = buf.readInt()
        data = ByteBufUtils.readTag(buf) ?: NBTTagCompound()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(entityId)
        ByteBufUtils.writeTag(buf, data)
    }

    public class Handler : IMessageHandler<ServerMessageUpdateEntityData, IMessage?> {
        override fun onMessage(message: ServerMessageUpdateEntityData, ctx: MessageContext): IMessage? {
            val mc = Minecraft.getMinecraft()
            mc.addScheduledTask {
                // 实体状态只能在客户端主线程读写；实体不存在或已换成非生物都安全返回。
                val world = mc.world ?: return@addScheduledTask
                val entity = world.getEntityByID(message.entityId) as? EntityLivingBase ?: return@addScheduledTask
                val data = message.data
                val holder = IGunOperator.fromLivingEntity(entity).getDataHolder()

                // 趴下：服务端权威值，本地玩家也据此纠正本地预测（can_crawl=false 时服务端强制站起）。
                if (data.hasKey(TAG_CRAWLING, NBT_TYPE_BYTE)) {
                    holder.isCrawling = data.getBoolean(TAG_CRAWLING)
                }

                // 其余表现状态只同步观察者；本地玩家不回写，避免与本地预测打架。
                if (entity === mc.player) return@addScheduledTask

                if (data.hasKey(TAG_AIM_PROGRESS, NBT_TYPE_FLOAT)) {
                    holder.aimingProgress = data.getFloat(TAG_AIM_PROGRESS)
                }
                if (data.hasKey(TAG_IS_AIMING, NBT_TYPE_BYTE)) {
                    holder.isAiming = data.getBoolean(TAG_IS_AIMING)
                }
                if (data.hasKey(TAG_IS_BOLTING, NBT_TYPE_BYTE)) {
                    holder.isBolting = data.getBoolean(TAG_IS_BOLTING)
                }
                if (data.hasKey(TAG_SPRINT_TIME, NBT_TYPE_FLOAT)) {
                    holder.sprintTimeS = data.getFloat(TAG_SPRINT_TIME)
                }
                if (data.hasKey(TAG_RELOAD_TYPE, NBT_TYPE_INT)) {
                    val state = ReloadState.StateType.values().getOrNull(data.getInteger(TAG_RELOAD_TYPE))
                    if (state != null) {
                        holder.reloadStateType = state
                    }
                }
            }
            return null
        }
    }

    public companion object {
        /** NBT 键：趴下状态。 */
        public const val TAG_CRAWLING: String = "IsCrawling"
        /** NBT 键：瞄准进度（0..1）。 */
        public const val TAG_AIM_PROGRESS: String = "AimProgress"
        /** NBT 键：是否瞄准中。 */
        public const val TAG_IS_AIMING: String = "IsAiming"
        /** NBT 键：是否拉栓中。 */
        public const val TAG_IS_BOLTING: String = "IsBolting"
        /** NBT 键：持枪冲刺时长（秒）。 */
        public const val TAG_SPRINT_TIME: String = "SprintTime"
        /** NBT 键：换弹状态 ordinal（[ReloadState.StateType]）。 */
        public const val TAG_RELOAD_TYPE: String = "ReloadType"

        private const val NBT_TYPE_BYTE: Int = 1
        private const val NBT_TYPE_INT: Int = 3
        private const val NBT_TYPE_FLOAT: Int = 5
    }
}
