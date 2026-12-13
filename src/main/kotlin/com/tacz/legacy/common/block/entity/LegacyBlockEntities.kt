package com.tacz.legacy.common.block.entity

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.api.DefaultAssets
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.tileentity.TileEntity
import net.minecraft.util.ITickable
import net.minecraft.util.ResourceLocation
import net.minecraft.util.math.AxisAlignedBB
import net.minecraft.util.math.BlockPos
import net.minecraft.util.math.ChunkPos
import net.minecraftforge.common.ForgeChunkManager
import net.minecraftforge.fml.common.registry.GameRegistry
import java.util.UUID

internal object LegacyBlockEntities {
    private var registered: Boolean = false

    internal fun registerAll(): Unit {
        if (registered) {
            return
        }
        GameRegistry.registerTileEntity(GunSmithTableTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "gun_smith_table"))
        GameRegistry.registerTileEntity(TargetTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "target"))
        GameRegistry.registerTileEntity(StatueTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "statue"))
        GameRegistry.registerTileEntity(ChunkLoaderTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "chunk_loader"))
        GameRegistry.registerTileEntity(AmmoStorageTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "ammo_storage"))
        GameRegistry.registerTileEntity(GunPegboardTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "gun_pegboard"))
        GameRegistry.registerTileEntity(GunDisplayCaseTileEntity::class.java, ResourceLocation(TACZLegacy.MOD_ID, "gun_display_case"))
        registered = true
    }
}

internal class GunSmithTableTileEntity : TileEntity() {
    internal var blockId: ResourceLocation = DefaultAssets.DEFAULT_BLOCK_ID

    /**
     * 实际生效的工作台 ID。
     * 未在枪包中定义的 ID（例如已卸载/换包后的工作台、合成回退的注册名）
     * 会回退到同方块的可用工作台，再否则默认枪匠台，避免 GUI 为空、配方串台。
     */
    internal fun resolvedBlockId(): ResourceLocation = resolveWorkbenchBlockId(blockId)

    override fun readFromNBT(compound: NBTTagCompound): Unit {
        super.readFromNBT(compound)
        if (compound.hasKey("BlockId")) {
            blockId = ResourceLocation(compound.getString("BlockId"))
        }
    }

    override fun writeToNBT(compound: NBTTagCompound): NBTTagCompound {
        val tag = super.writeToNBT(compound)
        tag.setString("BlockId", blockId.toString())
        return tag
    }

    override fun getUpdateTag(): NBTTagCompound = writeToNBT(NBTTagCompound())

    override fun getUpdatePacket(): net.minecraft.network.play.server.SPacketUpdateTileEntity =
        net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, updateTag)

    override fun onDataPacket(net: net.minecraft.network.NetworkManager, pkt: net.minecraft.network.play.server.SPacketUpdateTileEntity) {
        readFromNBT(pkt.nbtCompound)
    }

    internal companion object {
        /**
         * ID 在当前快照找不到时，先回退到同一物品（注册名）下的首个可用工作台，
         * 再否则默认枪匠台。与上游 TACZ resolveWorkbenchBlockId 行为一致。
         */
        internal fun resolveWorkbenchBlockId(id: ResourceLocation): ResourceLocation {
            val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
            if (snapshot.blocks.containsKey(id)) {
                return id
            }
            return TACZGunPackPresentation.sortedBlocksForItem(snapshot, id).firstOrNull()?.id
                ?: DefaultAssets.DEFAULT_BLOCK_ID
        }
    }
}

internal class TargetTileEntity : TileEntity(), net.minecraft.util.ITickable {
    internal var triggered: Boolean = false

    /** 倒下动画角度（度）。0=站立，90=完全倒下。 */
    @JvmField internal var rot: Float = 0f
    @JvmField internal var oRot: Float = 0f

    /** 站姿；命中后为 false（倒下），100 tick 后复位。 */
    @JvmField internal var stand: Boolean = true
    @JvmField internal var power: Int = 0

    /** 命名靶子要显示的玩家头颅（只存名字，客户端异步解析皮肤）。 */
    @JvmField internal var ownerName: String? = null

    internal fun trigger(): Unit {
        triggered = true
        stand = false
        markDirty()
    }

    internal fun reset(): Unit {
        triggered = false
        stand = true
        power = 0
        markDirty()
    }

    override fun update(): Unit {
        if (world == null || !world.isRemote) {
            return
        }
        // stand 直接取方块状态：触发时服务端改的是 blockstate（meta 8），
        // 不依赖 TE 数据包到达顺序；rot 动画据此推进。
        val state = world.getBlockState(pos)
        if (state.block is com.tacz.legacy.common.block.LegacyTargetBlock) {
            stand = state.getValue(com.tacz.legacy.common.block.LegacyTargetBlock.STAND)
        }
        oRot = rot
        rot = com.tacz.legacy.common.block.TargetLogic.nextRot(rot, stand)
    }

    override fun readFromNBT(compound: NBTTagCompound): Unit {
        super.readFromNBT(compound)
        triggered = compound.getBoolean("Triggered")
        stand = if (compound.hasKey("Stand")) compound.getBoolean("Stand") else !triggered
        power = compound.getInteger("Power")
        ownerName = if (compound.hasKey("Owner")) compound.getString("Owner") else null
        rot = compound.getFloat("Rot")
    }

    override fun writeToNBT(compound: NBTTagCompound): NBTTagCompound {
        val tag = super.writeToNBT(compound)
        tag.setBoolean("Triggered", triggered)
        tag.setBoolean("Stand", stand)
        tag.setInteger("Power", power)
        ownerName?.let { tag.setString("Owner", it) }
        tag.setFloat("Rot", rot)
        return tag
    }

    override fun getUpdateTag(): NBTTagCompound = writeToNBT(NBTTagCompound())

    override fun getUpdatePacket(): net.minecraft.network.play.server.SPacketUpdateTileEntity =
        net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, updateTag)

    override fun onDataPacket(net: net.minecraft.network.NetworkManager, pkt: net.minecraft.network.play.server.SPacketUpdateTileEntity) {
        readFromNBT(pkt.nbtCompound)
    }

    override fun getRenderBoundingBox(): net.minecraft.util.math.AxisAlignedBB =
        net.minecraft.util.math.AxisAlignedBB(pos.add(-2, 0, -2), pos.add(2, 2, 2))
}

internal class StatueTileEntity : TileEntity(), net.minecraft.util.ITickable {
    internal var storedItem: ItemStack = ItemStack.EMPTY

    /** 旧单格存档迁移只跑一次。 */
    private var migrationChecked: Boolean = false

    internal fun store(stack: ItemStack): Unit {
        storedItem = stack.copy()
        markDirty()
    }

    internal fun clear(): Unit {
        storedItem = ItemStack.EMPTY
        markDirty()
    }

    override fun update(): Unit {
        if (world == null || world.isRemote || migrationChecked) {
            return
        }
        migrationChecked = true
        // 旧存档（双格改造前）只有下半格：惰性补上半，避免方块悬空且不可见。
        val state = world.getBlockState(pos)
        val block = state.block as? com.tacz.legacy.common.block.LegacyStatueBlock ?: return
        if (state.getValue(com.tacz.legacy.common.block.LegacyStatueBlock.HALF) !=
            net.minecraft.block.BlockDoublePlant.EnumBlockHalf.LOWER
        ) {
            return
        }
        val above = pos.up()
        val aboveState = world.getBlockState(above)
        if (aboveState.block !== block && aboveState.block.isReplaceable(world, above)) {
            world.setBlockState(
                above,
                state.withProperty(
                    com.tacz.legacy.common.block.LegacyStatueBlock.HALF,
                    net.minecraft.block.BlockDoublePlant.EnumBlockHalf.UPPER,
                ),
                3,
            )
        }
    }

    override fun readFromNBT(compound: NBTTagCompound): Unit {
        super.readFromNBT(compound)
        storedItem = if (compound.hasKey("StoredItem")) {
            ItemStack(compound.getCompoundTag("StoredItem"))
        } else {
            ItemStack.EMPTY
        }
    }

    override fun writeToNBT(compound: NBTTagCompound): NBTTagCompound {
        val tag = super.writeToNBT(compound)
        if (!storedItem.isEmpty) {
            tag.setTag("StoredItem", storedItem.writeToNBT(NBTTagCompound()))
        }
        return tag
    }

    override fun getUpdateTag(): NBTTagCompound = writeToNBT(NBTTagCompound())

    override fun getUpdatePacket(): net.minecraft.network.play.server.SPacketUpdateTileEntity =
        net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, updateTag)

    override fun onDataPacket(net: net.minecraft.network.NetworkManager, pkt: net.minecraft.network.play.server.SPacketUpdateTileEntity) {
        readFromNBT(pkt.nbtCompound)
    }

    override fun getRenderBoundingBox(): net.minecraft.util.math.AxisAlignedBB =
        net.minecraft.util.math.AxisAlignedBB(pos.add(-2, 0, -2), pos.add(2, 2, 2))
}

/**
 * 区块加载器方块实体。
 *
 * 走 ForgeChunkManager NORMAL 票：红石有信号时强制加载以自身为中心的一片区块，
 * 信号断开释放。票引用不序列化，重启后由 ChunkLoaderTicketCallback 从票的
 * modData 里记录的坐标挂回本 TE。
 */
internal class ChunkLoaderTileEntity : TileEntity(), ITickable {
    /** 归属 UUID，守门依据；null 表示无主（旧存档/创造放置），不锁定操作。 */
    internal var ownerUuid: UUID? = null
    /** 归属显示名，仅用于面板展示；改名不影响守门。 */
    internal var ownerName: String? = null
    internal var range: Int = DEFAULT_RANGE
    internal var mode: Int = MODE_REDSTONE
    internal var active: Boolean = false

    /** 是否申请 ENTITY_TICKING 票：覆盖区块内实体按 tick 更新；false 用 NORMAL 票，仅加载区块。 */
    internal var ticking: Boolean = false

    /** 运行时票引用，不写 NBT。 */
    private var ticket: ForgeChunkManager.Ticket? = null

    /** 是否允许该玩家操作本加载器：无主 / 本人 / OP / 创造。 */
    internal fun hasAccess(player: EntityPlayer): Boolean {
        val uuid = ownerUuid ?: return true
        if (player.uniqueID == uuid) return true
        return player.canUseCommand(1, "") || player.capabilities.isCreativeMode
    }

    /**
     * 视锥剔除用的渲染包围盒：默认只有 1 格，会把延伸到几十格的范围线框误剔掉。
     * 激活时返回覆盖整个线框范围的大盒；未激活退回默认小盒。
     */
    override fun getRenderBoundingBox(): AxisAlignedBB {
        if (!active) return super.getRenderBoundingBox()
        val hw = effectiveRange() * 8
        return AxisAlignedBB(
            (pos.x - hw).toDouble(), (pos.y - 2).toDouble(), (pos.z - hw).toDouble(),
            (pos.x + 1 + hw).toDouble(), (pos.y + 4).toDouble(), (pos.z + 1 + hw).toDouble(),
        )
    }

    /** 直接选定档位，目标档在档位表内才生效，返回当前档位。 */
    internal fun setRange(target: Int): Int {
        if (target in RANGES && target != range) {
            range = target
            markDirty()
            val w = world
            if (ticket != null) {
                syncChunks()
            }
            if (w != null) {
                val state = w.getBlockState(pos)
                w.notifyBlockUpdate(pos, state, state, 3)
            }
        }
        return range
    }

    /** 切换工作模式：红石控制 / 常开；目标模式合法才生效，返回当前模式。 */
    internal fun setMode(target: Int): Int {
        if ((target == MODE_REDSTONE || target == MODE_ALWAYS_ON) && target != mode) {
            mode = target
            markDirty()
            refresh()
        }
        return mode
    }

    /**
     * 切换票类型：实体激活（ENTITY_TICKING）/ 仅加载（NORMAL）。
     * 票已存在时释放旧票、按新类型重新申请；未激活则只改标记，等激活时按新类型申请。
     */
    internal fun applyTicking(target: Boolean) {
        if (target == ticking) return
        ticking = target
        markDirty()
        if (ticket != null) {
            releaseTicket()
            if (active) ensureTicket()
        }
        val w = world
        if (w != null) {
            val state = w.getBlockState(pos)
            w.notifyBlockUpdate(pos, state, state, 3)
        }
    }

    /** 每 tick 核对激活条件；常开模式忽略红石信号。 */
    override fun update() {
        if (world == null || world.isRemote) return
        if (mode == MODE_ALWAYS_ON) {
            if (!active) refresh()
            return
        }
        val powered = world.isBlockPowered(pos)
        if (powered != active) {
            refresh()
        }
    }

    /** 按当前模式与红石信号刷新票：满足条件申请票并 force 区块，否则释放。 */
    internal fun refresh() {
        if (world == null || world.isRemote) return
        val shouldActive = mode == MODE_ALWAYS_ON || world.isBlockPowered(pos)
        if (shouldActive == active && ticket != null) return
        active = shouldActive
        if (active) {
            ensureTicket()
        } else {
            releaseTicket()
        }
        markDirty()
        val state = world.getBlockState(pos)
        world.notifyBlockUpdate(pos, state, state, 3)
    }

    /** 方块被破坏时调用，释放持有票。 */
    internal fun onBroken() {
        releaseTicket()
    }

    /** 世界加载回调里把持久化票挂回本 TE。 */
    internal fun attachTicket(t: ForgeChunkManager.Ticket) {
        ticket = t
        if (active) {
            syncChunks()
        }
    }

    private fun ensureTicket() {
        if (world == null || world.isRemote || ticket != null) return
        val type = if (ticking) ForgeChunkManager.Type.ENTITY else ForgeChunkManager.Type.NORMAL
        val t = ForgeChunkManager.requestTicket(TACZLegacy, world, type) ?: return
        val data = t.modData
        data.setLong("X", pos.x.toLong())
        data.setLong("Y", pos.y.toLong())
        data.setLong("Z", pos.z.toLong())
        ticket = t
        syncChunks()
    }

    private fun releaseTicket() {
        val t = ticket ?: return
        ForgeChunkManager.releaseTicket(t)
        ticket = null
    }

    /** 按当前档位重新对齐票持有区块：先解绑旧区块，再 force 新区块。 */
    private fun syncChunks() {
        val t = ticket ?: return
        for (chunk in t.chunkList) {
            ForgeChunkManager.unforceChunk(t, chunk)
        }
        for (chunk in chunkList()) {
            ForgeChunkManager.forceChunk(t, chunk)
        }
    }

    /** 实际生效档位：受 Forge 每票区块深度上限约束，取不超上限的最大档。 */
    private fun effectiveRange(): Int {
        val depth = ForgeChunkManager.getMaxChunkDepthFor(TACZLegacy.MOD_ID)
        return RANGES.lastOrNull { it * it <= depth } ?: MIN_RANGE
    }

    /** 供客户端渲染读取实际生效档位（区块边长）。 */
    internal fun renderSide(): Int = effectiveRange()

    /** 实际生效边长（受深度上限钳制），供面板展示。 */
    internal fun effectiveSide(): Int = effectiveRange()

    /** 覆盖区块总数。 */
    internal fun loadedChunkCount(): Int = effectiveRange() * effectiveRange()

    /** 所选档位是否被深度上限截断。 */
    internal fun isClamped(): Boolean = range != effectiveRange()

    private fun chunkList(): List<ChunkPos> {
        val side = effectiveRange()
        val center = ChunkPos(pos)
        val off = side / 2
        val out = ArrayList<ChunkPos>(side * side)
        for (dx in 0 until side) {
            for (dz in 0 until side) {
                out.add(ChunkPos(center.x - off + dx, center.z - off + dz))
            }
        }
        return out
    }

    override fun readFromNBT(compound: NBTTagCompound): Unit {
        super.readFromNBT(compound)
        ownerName = compound.getString("OwnerName").ifEmpty {
            compound.getString("Owner").ifEmpty { "" }
        }.ifEmpty { null }
        ownerUuid = if (compound.hasKey("OwnerUuid")) {
            runCatching { UUID.fromString(compound.getString("OwnerUuid")) }.getOrNull()
        } else null
        range = compound.getInteger("Range").let { if (it in MIN_RANGE..MAX_RANGE) it else DEFAULT_RANGE }
        mode = compound.getInteger("Mode").let { if (it == MODE_ALWAYS_ON) MODE_ALWAYS_ON else MODE_REDSTONE }
        active = compound.getBoolean("Active")
        ticking = compound.getBoolean("Ticking")
    }

    override fun writeToNBT(compound: NBTTagCompound): NBTTagCompound {
        val tag = super.writeToNBT(compound)
        ownerUuid?.let { tag.setString("OwnerUuid", it.toString()) }
        ownerName?.let { tag.setString("OwnerName", it) }
        tag.setInteger("Range", range)
        tag.setInteger("Mode", mode)
        tag.setBoolean("Active", active)
        tag.setBoolean("Ticking", ticking)
        return tag
    }

    override fun getUpdateTag(): NBTTagCompound = writeToNBT(NBTTagCompound())

    override fun getUpdatePacket(): net.minecraft.network.play.server.SPacketUpdateTileEntity =
        net.minecraft.network.play.server.SPacketUpdateTileEntity(pos, 0, updateTag)

    override fun onDataPacket(net: net.minecraft.network.NetworkManager, pkt: net.minecraft.network.play.server.SPacketUpdateTileEntity) {
        readFromNBT(pkt.nbtCompound)
    }

    private val ForgeChunkManager.Ticket.modData: NBTTagCompound
        get() = getModData()

    internal companion object {
        const val MIN_RANGE = 1
        const val DEFAULT_RANGE = 5
        const val MAX_RANGE = 8
        val RANGES: IntArray = intArrayOf(MIN_RANGE, DEFAULT_RANGE, MAX_RANGE)

        /** 模式：红石信号控制通断。 */
        const val MODE_REDSTONE = 0
        /** 模式：放下即常开，忽略红石信号。 */
        const val MODE_ALWAYS_ON = 1
    }
}
