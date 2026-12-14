package com.tacz.legacy.common.entity

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.common.resource.equipment.ExplodeThrowableData
import com.tacz.legacy.common.resource.equipment.ThrowableData
import io.netty.buffer.ByteBuf
import net.minecraftforge.fml.common.network.ByteBufUtils
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.projectile.EntityThrowable
import net.minecraft.nbt.NBTTagCompound
import net.minecraft.util.math.AxisAlignedBB
import net.minecraft.util.math.RayTraceResult
import net.minecraft.util.EnumParticleTypes
import net.minecraft.world.World
import net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.fml.relauncher.SideOnly
import kotlin.math.hypot

/**
 * 数据化投掷物实体（UGC 类型层）。
 *
 * 行为沿用原手写物理：低速抛物线、落地弹跳摩擦衰减、定时/寿命引信，到点 AOE 爆炸，
 * 复用 [LegacyProjectileExplosionHelper]，承伤（不豁免投掷者）、不摧毁地形。
 *
 * 物理与爆炸参数来自枪包 JSON 的 [ThrowableData] / [ExplodeThrowableData]；
 * 未绑定数据（内置默认手雷）时回落 [Baseline] 常量，保持旧版手感。
 *
 * 类型分支钩子（闪光 / 烟雾 / 粘性 / 区域云）本轮留空，后续按类型实现 [onLifeEnd]。
 */
internal class EntityGrenade : EntityThrowable, IEntityAdditionalSpawnData {

    private var throwerId: Int = -1
    private var fuseTicks: Int = FUSE_TICKS_BASELINE
    private var lifeTicks: Int = 0
    private var grounded: Boolean = false
    private var resting: Boolean = false

    // ---- 物理参数（数据驱动，缺数据回落基线） ----
    private var throwSpeed: Double = THROW_SPEED_BASELINE
    private var upwardBoost: Double = UPWARD_BOOST_BASELINE
    private var gravity: Float = GRAVITY_BASELINE
    private var airFriction: Double = AIR_FRICTION_BASELINE
    private var restitution: Double = RESTITUTION_BASELINE
    private var bounceFriction: Double = BOUNCE_FRICTION_BASELINE
    private var groundFriction: Double = GROUND_FRICTION_BASELINE
    private var restThreshold: Double = REST_THRESHOLD_BASELINE
    private var maxLife: Int = MAX_LIFE_BASELINE
    private var shouldBounce: Boolean = true
    private var hitDamage: Float = 1.0f
    private var brokeOnGround: Boolean = false
    private var tailParticleName: String? = null
    private val tailParticle: EnumParticleTypes?
        get() = resolveTailParticle(tailParticleName)

    // ---- 爆炸参数（explode 类型） ----
    private var explodeRadius: Float = RADIUS_BASELINE
    private var explodeDamage: Float = DAMAGE_BASELINE
    private var destroyBlocks: Boolean = false

    constructor(world: World) : super(world) {
        setSize(0.3f, 0.3f)
    }

    constructor(world: World, shooter: EntityLivingBase) : super(world, shooter) {
        throwerId = shooter.entityId
        setSize(0.3f, 0.3f)
        setPosition(
            shooter.lastTickPosX + (shooter.posX - shooter.lastTickPosX) / 2.0,
            shooter.lastTickPosY + (shooter.posY - shooter.lastTickPosY) / 2.0 + shooter.eyeHeight,
            shooter.lastTickPosZ + (shooter.posZ - shooter.lastTickPosZ) / 2.0,
        )
    }

    /**
     * 数据驱动构造器：从 UGC 投掷物定义烘焙物理与爆炸参数。
     * @param cookedTicks cookable 温雷已消耗的 tick 数，抛出时从引信寿命中扣除（下限 0）。
     */
    constructor(
        world: World,
        shooter: EntityLivingBase,
        data: ThrowableData,
        explode: ExplodeThrowableData?,
        cookedTicks: Int = 0,
    ) : this(world, shooter) {
        val entity = data.entity
        throwSpeed = data.initialSpeed.coerceAtLeast(0.1)
        gravity = entity.gravity.coerceAtLeast(0f)
        shouldBounce = entity.shouldBounce
        bounceFriction = entity.bounceFactor.coerceIn(0.0, 1.0)
        restitution = bounceFriction
        hitDamage = entity.hitDamage
        brokeOnGround = entity.brokeOnGround
        tailParticleName = entity.tailParticles
        maxLife = if (entity.lifeTime < 0) Int.MAX_VALUE else entity.lifeTime
        fuseTicks = (maxLife - cookedTicks).coerceAtLeast(0)
        explode?.let {
            explodeRadius = it.radius
            explodeDamage = it.damage.toFloat()
            destroyBlocks = it.destroyBlocks
        }
    }

    /** 按玩家视线赋抛射初速，带小幅上抛角，叠加投掷者自身速度。 */
    fun shootFromRotation(shooter: EntityLivingBase) {
        val look = shooter.lookVec
        motionX = look.x * throwSpeed + shooter.motionX
        motionY = look.y * throwSpeed + upwardBoost + shooter.motionY
        motionZ = look.z * throwSpeed + shooter.motionZ
        updateRotationFromMotion()
        prevRotationYaw = rotationYaw
        prevRotationPitch = rotationPitch
    }

    override fun getGravityVelocity(): Float = gravity

    /** 尾迹粒子注册名 → 1.12.2 粒子枚举；无法识别回落普通烟雾，空值不产生尾迹。 */
    private fun resolveTailParticle(name: String?): EnumParticleTypes? = when (name) {
        null, "" -> null
        "minecraft:large_smoke", "minecraft:campfire_signal_smoke" -> EnumParticleTypes.SMOKE_LARGE
        "minecraft:poof" -> EnumParticleTypes.EXPLOSION_NORMAL
        "minecraft:bubble" -> EnumParticleTypes.WATER_BUBBLE
        "minecraft:splash" -> EnumParticleTypes.WATER_SPLASH
        else -> EnumParticleTypes.SMOKE_NORMAL
    }

    /** 定时引信：命中不触发爆炸，留空实现。 */
    override fun onImpact(result: RayTraceResult) = Unit

    /** 服务端位置包只接受位置，不接受服务端下发的旋转——本地旋转由 motion 精确推算。 */
    @SideOnly(Side.CLIENT)
    override fun setPositionAndRotationDirect(
        x: Double, y: Double, z: Double,
        yaw: Float, pitch: Float, posRotationIncrements: Int, teleport: Boolean,
    ) {
        setPosition(x, y, z)
    }

    /** 阻止服务端速度包覆盖本地 motion；位置由 spawnData + 服务端位置包驱动。 */
    @SideOnly(Side.CLIENT)
    override fun setVelocity(x: Double, y: Double, z: Double) {
        // no-op: 客户端不自行积分，位置跟随服务端位置包
    }

    override fun onUpdate() {
        lastTickPosX = posX
        lastTickPosY = posY
        lastTickPosZ = posZ
        // 只跑计时器和骑乘逻辑，绕过 Throwable 自带的碰撞/摩擦/旋转插值。
        super.onEntityUpdate()

        if (world.isRemote) {
            if (!resting) {
                updateRotationFromMotion()
            }
            tailParticle?.let {
                world.spawnParticle(it, posX, posY + 0.35, posZ, 0.0, 0.01, 0.0)
            }
            return
        }

        lifeTicks++
        fuseTicks--
        if (fuseTicks <= 0 || lifeTicks >= maxLife) {
            onLifeEnd()
            setDead()
            return
        }

        if (resting) {
            return
        }

        // 竖直碰撞：向下找支撑面顶面，向上找天花板底面。
        val supportTop = if (motionY <= 0.0) supportTopY() else null
        val ceilingBottom = if (motionY > 0.0) ceilingBottomY() else null

        if (supportTop != null) {
            // 落地即破：接触支撑面直接起爆，不再弹跳。
            if (brokeOnGround) {
                onLifeEnd()
                setDead()
                return
            }
            posY = supportTop
            setPosition(posX, posY, posZ)
            if (motionY < -REST_THRESHOLD_BASELINE) {
                motionY = -motionY * restitution
                grounded = false
            } else {
                motionY = 0.0
                grounded = true
            }
        } else {
            grounded = false
        }

        if (ceilingBottom != null) {
            posY = ceilingBottom - this.height
            setPosition(posX, posY, posZ)
            motionY = -motionY * restitution
        }

        // 水平分轴碰撞：撞哪轴翻哪轴，带墙面摩擦衰减。
        val bb = entityBoundingBox
        val hitX = collidesBox(bb.offset(motionX, 0.0, 0.0))
        if (hitX) {
            motionX = -motionX * restitution * bounceFriction
            if (!shouldBounce) {
                onLifeEnd()
                setDead()
                return
            }
        }
        val hitZ = collidesBox(bb.offset(0.0, 0.0, motionZ))
        if (hitZ) {
            motionZ = -motionZ * restitution * bounceFriction
            if (!shouldBounce) {
                onLifeEnd()
                setDead()
                return
            }
        }

        // 重力（对齐原版抛射物，每 tick 直接减）。
        motionY -= gravity.toDouble()
        // 空气摩擦。
        motionX *= (1.0 - airFriction)
        motionY *= (1.0 - airFriction)
        motionZ *= (1.0 - airFriction)

        // 贴地强摩擦刹车。
        if (grounded) {
            motionY = 0.0
            motionX *= (1.0 - groundFriction)
            motionZ *= (1.0 - groundFriction)
            val horizontal = hypot(motionX, motionZ)
            if (horizontal < restThreshold) {
                motionX = 0.0
                motionY = 0.0
                motionZ = 0.0
                resting = true
            }
        }

        posX += motionX
        posY += motionY
        posZ += motionZ
        setPosition(posX, posY, posZ)

        freeFromSolid()
        updateRotationFromMotion()
    }

    /** 遥控起爆入口：触发生命周期结束并移除实体，防重复调用。 */
    fun detonate() {
        if (isDead) return
        onLifeEnd()
        setDead()
    }

    /** 生命周期结束钩子：explode 类型在此爆炸；其余类型（闪/烟/粘/云）后续实现。 */
    private fun onLifeEnd() {
        if (world.isRemote) return
        var guard = 0
        while (collidesBox(entityBoundingBox) && guard < 4) {
            posY += 1.0
            setPosition(posX, posY, posZ)
            guard++
        }
        val owner = thrower ?: (world.getEntityByID(throwerId) as? EntityLivingBase)
        LegacyProjectileExplosionHelper.createExplosion(
            owner = owner,
            exploder = this,
            x = posX,
            y = posY,
            z = posZ,
            damage = explodeDamage,
            radius = explodeRadius,
            knockback = true,
            destroyBlock = destroyBlocks,
        )
    }

    /** 探测指定包围盒是否与世界方块碰撞盒相交（不含实体碰撞）。 */
    private fun collidesBox(bb: AxisAlignedBB): Boolean =
        world.getCollisionBoxes(null, bb).isNotEmpty()

    /** 向下探测支撑面：返回命中方块中最高的顶面 Y；无命中返回 null。 */
    private fun supportTopY(): Double? {
        val probe = entityBoundingBox.offset(0.0, motionY - GROUND_PROBE_PAD, 0.0)
        val hits = world.getCollisionBoxes(null, probe)
        if (hits.isEmpty()) return null
        return hits.maxByOrNull { it.maxY }?.maxY
    }

    /** 向上探测天花板：返回命中方块中最低的底面 Y；无命中返回 null。 */
    private fun ceilingBottomY(): Double? {
        val probe = entityBoundingBox.offset(0.0, motionY, 0.0)
        val hits = world.getCollisionBoxes(null, probe)
        if (hits.isEmpty()) return null
        return hits.minByOrNull { it.minY }?.minY
    }

    /** 陷入碰撞方块时脱困：先水平推离，推不动向上托举；脱困后清零速度防压回。 */
    private fun freeFromSolid() {
        if (!collidesBox(entityBoundingBox)) return

        val horizontal = listOf(
            0.35 to 0.0, -0.35 to 0.0, 0.0 to 0.35, 0.0 to -0.35,
        )
        for ((dx, dz) in horizontal) {
            val probe = entityBoundingBox.offset(dx, 0.0, dz)
            if (!collidesBox(probe)) {
                posX += dx
                posZ += dz
                setPosition(posX, posY, posZ)
                clearMotion()
                return
            }
        }

        var guard = 0
        while (collidesBox(entityBoundingBox) && guard < 4) {
            posY += 1.0
            setPosition(posX, posY, posZ)
            guard++
        }
        clearMotion()
    }

    private fun clearMotion() {
        motionX = 0.0
        motionY = 0.0
        motionZ = 0.0
    }

    private fun updateRotationFromMotion() {
        val horizontal = hypot(motionX, motionZ)
        rotationYaw = Math.toDegrees(Math.atan2(motionX, motionZ)).toFloat()
        rotationPitch = Math.toDegrees(Math.atan2(motionY, horizontal)).toFloat()
    }

    override fun writeEntityToNBT(compound: NBTTagCompound) {
        super.writeEntityToNBT(compound)
        compound.setInteger("ThrowerId", throwerId)
        compound.setInteger("FuseTicks", fuseTicks)
        compound.setInteger("LifeTicks", lifeTicks)
        compound.setFloat("Gravity", gravity)
        compound.setInteger("MaxLife", maxLife)
        compound.setFloat("Radius", explodeRadius)
        compound.setFloat("Damage", explodeDamage)
        compound.setBoolean("DestroyBlocks", destroyBlocks)
        compound.setBoolean("BrokeOnGround", brokeOnGround)
        compound.setString("TailParticle", tailParticleName ?: "")
    }

    override fun readEntityFromNBT(compound: NBTTagCompound) {
        super.readEntityFromNBT(compound)
        throwerId = compound.getInteger("ThrowerId")
        fuseTicks = compound.getInteger("FuseTicks")
        lifeTicks = compound.getInteger("LifeTicks")
        gravity = compound.getFloat("Gravity")
        maxLife = compound.getInteger("MaxLife")
        explodeRadius = compound.getFloat("Radius")
        explodeDamage = compound.getFloat("Damage")
        destroyBlocks = compound.getBoolean("DestroyBlocks")
        brokeOnGround = compound.getBoolean("BrokeOnGround")
        tailParticleName = compound.getString("TailParticle").ifEmpty { null }
    }

    override fun writeSpawnData(buffer: ByteBuf) {
        buffer.writeInt(throwerId)
        buffer.writeInt(fuseTicks)
        buffer.writeDouble(motionX)
        buffer.writeDouble(motionY)
        buffer.writeDouble(motionZ)
        buffer.writeBoolean(brokeOnGround)
        ByteBufUtils.writeUTF8String(buffer, tailParticleName ?: "")
    }

    override fun readSpawnData(buffer: ByteBuf) {
        throwerId = buffer.readInt()
        fuseTicks = buffer.readInt()
        motionX = buffer.readDouble()
        motionY = buffer.readDouble()
        motionZ = buffer.readDouble()
        brokeOnGround = buffer.readBoolean()
        tailParticleName = ByteBufUtils.readUTF8String(buffer).ifEmpty { null }
        updateRotationFromMotion()
    }

    private companion object {
        /** 物理诊断开关：JVM 属性 -Dtacz.grenade.debug=true 打开，默认关。 */
        val DEBUG_PHYSICS: Boolean =
            System.getProperty("tacz.grenade.debug", "false").toBoolean()

        const val THROW_SPEED_BASELINE = 0.95
        const val UPWARD_BOOST_BASELINE = 0.12
        const val GRAVITY_BASELINE = 0.035f
        const val AIR_FRICTION_BASELINE = 0.02
        const val RESTITUTION_BASELINE = 0.42
        const val BOUNCE_FRICTION_BASELINE = 0.7
        const val GROUND_FRICTION_BASELINE = 0.22
        const val REST_THRESHOLD_BASELINE = 0.05
        const val GROUND_PROBE_PAD = 0.08
        const val FUSE_TICKS_BASELINE = 50
        const val MAX_LIFE_BASELINE = 100
        const val RADIUS_BASELINE = 2.5f
        const val DAMAGE_BASELINE = 10.0f
    }
}
