package com.tacz.legacy.common.firecontrol

import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.common.entity.EntityKineticBullet
import com.tacz.legacy.common.resource.FireControlCombatData
import com.tacz.legacy.common.resource.GunCombatData
import com.tacz.legacy.common.resource.TACZAttachmentModifierRegistry
import com.tacz.legacy.common.resource.TACZGunPropertyResolver
import net.minecraft.entity.Entity
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.item.EntityArmorStand
import net.minecraft.entity.player.EntityPlayer
import net.minecraft.item.ItemStack
import net.minecraft.util.math.Vec3d
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 一次射击解析出的火控锁定结果。
 * [aimOffsetY] 是选定命中点相对目标脚底（posY）的高度偏移，子弹飞行中按目标实时位置追踪。
 */
internal data class FireControlAim(
    val target: EntityLivingBase,
    val data: FireControlCombatData,
    val aimOffsetY: Double,
)

/**
 * 火控（自瞄/制导）系统：目标搜索、锁定距离计算与转向数学。
 *
 * 行为对齐 GunsmithLib：
 * - 在射手视线方向的一个圆锥内寻找最接近准星的可攻击目标，优先度取目标点到视线直线的垂直距离平方；
 * - 锁定距离默认取武器有效射程（含配件 effective_range 修正），新格式可用 range_override 覆盖；
 * - 新格式 `torque` 为空时子弹在发射时直接指向目标并在飞行中持续追踪；
 * - `torque` 非空时每 tick 最多转向 `torque + 角度差 * torque_lerp_rate`。
 */
internal object FireControlSystem {
    const val MAX_LOCK_DISTANCE: Double = 64.0 * 16.0
    private const val EFFECTIVE_RANGE_UNSET: Double = 1.0e9
    private const val EPSILON: Double = 1.0e-8

    fun resolveAim(
        shooter: EntityLivingBase,
        gunItem: ItemStack,
        iGun: IGun,
        gunData: GunCombatData,
        attachmentModifiers: TACZGunPropertyResolver.AttachmentModifierLists,
        pitch: Float,
        yaw: Float,
    ): FireControlAim? {
        val fireControl = gunData.fireControl ?: return null
        if (!fireControl.isEnabled()) return null

        val range = resolveLockRange(gunData, fireControl, attachmentModifiers)
            .coerceAtMost(MAX_LOCK_DISTANCE)
        if (!range.isFinite() || range <= 0.0) return null

        val halfAngle = Math.toRadians(fireControl.angularRange.coerceIn(0.5, 360.0) / 2.0)
        val cosHalfAngle = cos(halfAngle)
        val look = EntityKineticBullet.computeShotDirection(pitch.toDouble(), yaw.toDouble(), 0.0, 0.0)
        if (look.lengthSquared() <= EPSILON) return null

        val world = shooter.world
        val muzzle = shooter.getPositionEyes(1.0f)
        val rangeSqr = range * range
        val searchBox = shooter.entityBoundingBox.grow(range + 2.0)

        var bestTarget: EntityLivingBase? = null
        var bestPos: Vec3d? = null
        var bestPriority = Double.POSITIVE_INFINITY

        // 直接遍历已加载实体列表：最大锁定距离可达 1024 格，按区块范围搜索会遍历数万个区块。
        val entities = world.loadedEntityList
        for (index in 0 until entities.size) {
            val candidate = entities[index]
            if (candidate !is EntityLivingBase) continue
            if (candidate === shooter) continue
            if (!candidate.isEntityAlive) continue
            if (candidate is EntityArmorStand) continue
            if (candidate is EntityPlayer && (candidate.isSpectator || candidate.isCreative)) continue
            if (shooter.isOnSameTeam(candidate)) continue
            if (!candidate.entityBoundingBox.intersects(searchBox)) continue

            // 先用眼睛位置粗筛距离与锥角，再做视线检测，避免对大量无关实体做射线检测。
            val roughPos = candidate.getPositionEyes(1.0f)
            val roughOffset = roughPos.subtract(muzzle)
            val roughDistSqr = roughOffset.lengthSquared()
            if (roughDistSqr > rangeSqr) continue
            if (roughDistSqr > EPSILON) {
                val roughCos = roughOffset.dotProduct(look) / sqrt(roughDistSqr)
                if (roughCos < cosHalfAngle) continue
            }

            val aimPos = estimateHitPosition(shooter, candidate) ?: continue
            val offset = aimPos.subtract(muzzle)
            val distSqr = offset.lengthSquared()
            if (distSqr > rangeSqr) continue
            if (distSqr > EPSILON) {
                val cosAngle = (offset.dotProduct(look) / sqrt(distSqr)).coerceIn(-1.0, 1.0)
                if (cosAngle < cosHalfAngle) continue
            }

            // 与 GunsmithLib 一致：取目标到视线直线距离的平方作为优先度，越小越优先。
            val projection = offset.dotProduct(look)
            val priority = distSqr - projection * projection
            if (priority < bestPriority) {
                bestPriority = priority
                bestTarget = candidate
                bestPos = aimPos
            }
        }

        val target = bestTarget ?: return null
        val hitPos = bestPos ?: return null
        return FireControlAim(
            target = target,
            data = fireControl,
            aimOffsetY = hitPos.y - target.posY,
        )
    }

    private fun resolveLockRange(
        gunData: GunCombatData,
        fireControl: FireControlCombatData,
        attachmentModifiers: TACZGunPropertyResolver.AttachmentModifierLists,
    ): Double {
        if (fireControl.rangeOverride >= 0.0) {
            return fireControl.rangeOverride
        }
        var range = gunData.bulletData.extraDamageData?.damageAdjust?.firstOrNull()?.distance?.toDouble()
            ?: EFFECTIVE_RANGE_UNSET
        if (!range.isFinite()) {
            range = EFFECTIVE_RANGE_UNSET
        }
        if (attachmentModifiers.effectiveRange.isNotEmpty()) {
            range = TACZAttachmentModifierRegistry.evalNumeric(attachmentModifiers.effectiveRange, range)
        }
        return range
    }

    /**
     * 估算目标命中点并确认射手到该点之间没有方块遮挡。
     * 类人目标依次尝试眼睛、眼睛与脚底中点、脚底；非类人目标使用眼睛位置。
     */
    private fun estimateHitPosition(shooter: EntityLivingBase, target: EntityLivingBase): Vec3d? {
        val world = target.world
        val shooterEye = shooter.getPositionEyes(1.0f)
        val targetEye = target.getPositionEyes(1.0f)

        val box = target.entityBoundingBox
        val height = box.maxY - box.minY
        val width = max(box.maxX - box.minX, box.maxZ - box.minZ)
        if (height > width) {
            val targetFoot = target.getPositionVector()
            val foot = Vec3d(targetFoot.x, targetFoot.y + 0.05, targetFoot.z)
            val middle = Vec3d(
                (targetEye.x + foot.x) * 0.5,
                (targetEye.y + foot.y) * 0.5,
                (targetEye.z + foot.z) * 0.5,
            )
            for (candidate in arrayOf(targetEye, middle, foot)) {
                if (hasLineOfSight(shooterEye, candidate, world)) {
                    return candidate
                }
            }
            return null
        }
        return if (hasLineOfSight(shooterEye, targetEye, world)) targetEye else null
    }

    private fun hasLineOfSight(start: Vec3d, end: Vec3d, world: net.minecraft.world.World): Boolean {
        return world.rayTraceBlocks(start, end, false, true, false) == null
    }

    /**
     * 根据火控参数计算子弹本 tick 的新速度矢量（保持当前速率不变）。
     *
     * @param currentMotion 当前速度矢量
     * @param bulletPos 子弹当前位置
     * @param targetPos 目标命中点位置
     * @param torque 制导扭矩（度/tick）；null 表示即刻指向目标并持续追踪
     * @param torqueLerpRate 强扭矩系数
     */
    fun steerDirection(
        currentMotion: Vec3d,
        bulletPos: Vec3d,
        targetPos: Vec3d,
        torque: Double?,
        torqueLerpRate: Double,
    ): Vec3d {
        val speedSqr = currentMotion.lengthSquared()
        if (speedSqr <= 1.0e-6) return currentMotion
        val speed = sqrt(speedSqr)
        val oldDir = currentMotion.scale(1.0 / speed)

        val toTarget = targetPos.subtract(bulletPos)
        if (toTarget.lengthSquared() <= EPSILON) return currentMotion
        val targetDir = toTarget.normalize()

        // 无扭矩：每 tick 直接指向目标（GunsmithLib AIM_RESULTS / beforeTrace 语义）。
        if (torque == null) {
            return targetDir.scale(speed)
        }
        // 与 HomingProjectileBehavior 一致：扭矩 <= 1e-4 时不转向。
        if (torque <= 1.0e-4) {
            return currentMotion
        }

        val angle = angleBetween(oldDir, targetDir)
        if (angle <= EPSILON) return currentMotion
        val totalTurn = Math.toRadians(torque) + angle * torqueLerpRate
        if (totalTurn <= 0.0) return currentMotion
        val percent = min(1.0, totalTurn / angle)
        return slerpDirection(oldDir, targetDir, percent).scale(speed)
    }

    fun angleBetween(a: Vec3d, b: Vec3d): Double {
        val lenSqrA = a.lengthSquared()
        val lenSqrB = b.lengthSquared()
        if (lenSqrA <= EPSILON || lenSqrB <= EPSILON) return 0.0
        val dot = (a.dotProduct(b) / sqrt(lenSqrA * lenSqrB)).coerceIn(-1.0, 1.0)
        return acos(dot)
    }

    fun slerpDirection(start: Vec3d, end: Vec3d, percent: Double): Vec3d {
        val t = percent.coerceIn(0.0, 1.0)
        if (t <= 0.0) return start
        if (t >= 1.0) return end
        val lenStart = sqrt(start.lengthSquared())
        val lenEnd = sqrt(end.lengthSquared())
        if (lenStart <= EPSILON || lenEnd <= EPSILON) {
            return start.scale(1.0 - t).add(end.scale(t)).normalize()
        }
        val a = start.scale(1.0 / lenStart)
        val b = end.scale(1.0 / lenEnd)

        var axis = a.crossProduct(b)
        val axisLenSqr = axis.lengthSquared()
        val angle = angleBetween(a, b)
        if (angle <= EPSILON) return b
        if (axisLenSqr <= 1.0e-12) {
            // 两向量接近反向平行，任选一个与 a 垂直的轴完成 180° 旋转。
            val reference = if (abs(a.x) < 0.9) Vec3d(1.0, 0.0, 0.0) else Vec3d(0.0, 1.0, 0.0)
            axis = a.crossProduct(reference)
            val fallbackLen = sqrt(axis.lengthSquared())
            if (fallbackLen <= EPSILON) return b
            axis = axis.scale(1.0 / fallbackLen)
        } else {
            axis = axis.scale(1.0 / sqrt(axisLenSqr))
        }

        val theta = angle * t
        val cosT = cos(theta)
        val sinT = sin(theta)
        // Rodrigues 旋转公式：v·cosθ + (k×v)·sinθ + k·(k·v)·(1-cosθ)
        return a.scale(cosT)
            .add(axis.crossProduct(a).scale(sinT))
            .add(axis.scale(axis.dotProduct(a) * (1.0 - cosT)))
            .normalize()
    }
}
