package com.tacz.legacy.common.network.message.client

import com.tacz.legacy.api.DefaultAssets
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.api.item.IAttachment
import com.tacz.legacy.api.item.attachment.AttachmentType
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import io.netty.buffer.ByteBuf
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraftforge.fml.common.network.simpleimpl.IMessage
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext

/**
 * C2S：切换多倍率瞄具的变焦档位（对齐 SetAttachmentVariant 的服务端权威校验链）。
 *
 * 服务端校验：槽位有效 → 枪存在且未锁定 → 瞄具配件存在 → 档位落在 zoom 档位范围内 →
 * 写配件 NBT "ZoomNumber" → 写回枪上并同步容器。无效请求拒绝，不产生变更。
 */
public class ClientMessageSetZoomNumber() : IMessage, IMessageHandler<ClientMessageSetZoomNumber, IMessage?> {
    internal var gunSlotIndex: Int = -1
    internal var attachmentType: AttachmentType = AttachmentType.SCOPE
    internal var zoomNumber: Int = 0

    public constructor(gunSlotIndex: Int, attachmentType: AttachmentType, zoomNumber: Int) : this() {
        this.gunSlotIndex = gunSlotIndex
        this.attachmentType = attachmentType
        this.zoomNumber = zoomNumber
    }

    override fun fromBytes(buf: ByteBuf) {
        gunSlotIndex = buf.readInt()
        attachmentType = AttachmentType.values().getOrElse(buf.readInt()) { AttachmentType.SCOPE }
        zoomNumber = buf.readInt()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(gunSlotIndex)
        buf.writeInt(attachmentType.ordinal)
        buf.writeInt(zoomNumber)
    }

    override fun onMessage(message: ClientMessageSetZoomNumber, ctx: MessageContext): IMessage? {
        val player: EntityPlayerMP = ctx.serverHandler.player
        player.serverWorld.addScheduledTask {
            if (message.gunSlotIndex !in 0 until player.inventory.sizeInventory) {
                return@addScheduledTask
            }
            val gunStack = player.inventory.getStackInSlot(message.gunSlotIndex)
            val gunItem = gunStack.item as? IGun ?: return@addScheduledTask
            if (gunStack.isEmpty || gunItem.hasAttachmentLock(gunStack)) {
                return@addScheduledTask
            }
            val attachmentStack = gunItem.getAttachment(gunStack, message.attachmentType)
                .takeIf { !it.isEmpty }
                ?: gunItem.getBuiltinAttachment(gunStack, message.attachmentType)
            if (attachmentStack.isEmpty) {
                return@addScheduledTask
            }
            val attachment = IAttachment.getIAttachmentOrNull(attachmentStack) ?: return@addScheduledTask

            val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
            var attachmentId = gunItem.getAttachmentId(gunStack, message.attachmentType)
            if (attachmentId == DefaultAssets.EMPTY_ATTACHMENT_ID) {
                attachmentId = gunItem.getBuiltInAttachmentId(gunStack, message.attachmentType)
            }
            val zoomLevels = TACZGunPackPresentation.resolveAttachmentZoomLevels(snapshot, attachmentId)
                ?: return@addScheduledTask
            val clamped = Math.floorMod(message.zoomNumber, zoomLevels.size)
            if (clamped != message.zoomNumber) {
                return@addScheduledTask
            }

            attachment.setZoomNumber(attachmentStack, clamped)
            gunItem.installAttachment(gunStack, attachmentStack)
            player.inventory.markDirty()
            player.inventoryContainer.detectAndSendChanges()
        }
        return null
    }
}
