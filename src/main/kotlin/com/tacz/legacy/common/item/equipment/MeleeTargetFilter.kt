package com.tacz.legacy.common.item.equipment

import com.tacz.legacy.common.resource.equipment.MeleeHitboxData
import net.minecraft.entity.EntityLivingBase
import net.minecraft.util.math.AxisAlignedBB
import net.minecraft.util.math.Vec3d
import kotlin.math.sqrt

/**
 * UGC 近战索敌判定：cone（角度锥）与 obb（有向盒）两种命中盒。
 *
 * 几何口径对齐 LRT：cone 按最大射程 + 半角夹角；obb 以前向有向盒，半宽/半高/纵深判定。
 * 视线垂直分量交给距离限制；roll 翻滚角本轮忽略（留后续）。
 */
internal object MeleeTargetFilter {

    fun collectTargets(attacker: EntityLivingBase, hitbox: MeleeHitboxData): List<EntityLivingBase> {
        val eyePos = Vec3d(attacker.posX, attacker.posY + attacker.eyeHeight, attacker.posZ)
        val reach = hitbox.maxRange.coerceAtLeast(1.0)
        val searchBox = AxisAlignedBB(
            eyePos.x - reach, eyePos.y - reach, eyePos.z - reach,
            eyePos.x + reach, eyePos.y + reach, eyePos.z + reach,
        )
        val candidates = attacker.world.getEntitiesWithinAABBExcludingEntity(attacker, searchBox)
        val result = mutableListOf<EntityLivingBase>()

        for (entity in candidates) {
            if (entity !is EntityLivingBase) continue
            if (!entity.isEntityAlive) continue
            if (hitbox.excludeSelf && entity == attacker) continue
            if (matches(attacker, eyePos, entity, hitbox)) {
                result += entity
            }
        }
        return result
    }

    private fun matches(
        attacker: EntityLivingBase,
        eyePos: Vec3d,
        target: EntityLivingBase,
        hitbox: MeleeHitboxData,
    ): Boolean {
        val closest = closestPointOnBox(target.entityBoundingBox, eyePos)
        val dx = closest.x - eyePos.x
        val dy = closest.y - eyePos.y
        val dz = closest.z - eyePos.z
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist > hitbox.maxRange) return false

        return when (hitbox.type) {
            "obb" -> matchesObb(attacker, eyePos, target, hitbox, dx, dy, dz)
            // 默认 cone
            else -> matchesCone(attacker, hitbox, dx, dz)
        }
    }

    private fun matchesCone(attacker: EntityLivingBase, hitbox: MeleeHitboxData, dx: Double, dz: Double): Boolean {
        val look = attacker.lookVec
        val halfAngleRad = Math.toRadians(hitbox.maxAngle / 2.0)
        val lookHorizontal = sqrt(look.x * look.x + look.z * look.z)
        val horizontal = sqrt(dx * dx + dz * dz)
        if (horizontal > 1.0E-6 && lookHorizontal > 1.0E-6) {
            val cos = ((dx * look.x + dz * look.z) / (horizontal * lookHorizontal)).coerceIn(-1.0, 1.0)
            return Math.acos(cos) <= halfAngleRad
        }
        return true
    }

    private fun matchesObb(
        attacker: EntityLivingBase,
        eyePos: Vec3d,
        target: EntityLivingBase,
        hitbox: MeleeHitboxData,
        dx: Double,
        dy: Double,
        dz: Double,
    ): Boolean {
        val look = attacker.lookVec
        // 水平前向 / 右向 / 上向坐标系。
        val fLen = sqrt(look.x * look.x + look.z * look.z).coerceAtLeast(1.0E-6)
        val forward = Vec3d(look.x / fLen, 0.0, look.z / fLen)
        val right = Vec3d(forward.z, 0.0, -forward.x)
        val up = Vec3d(0.0, 1.0, 0.0)

        val targetCenter = target.entityBoundingBox.center
        val rel = targetCenter.subtract(eyePos)
        val localX = rel.dotProduct(right)
        val localY = rel.dotProduct(up)
        val localZ = rel.dotProduct(forward)

        val halfW = hitbox.halfWidth
        val halfH = hitbox.halfHeight
        val halfD = hitbox.maxRange / 2.0
        // 目标 AABB 半尺寸，作为容差并入各轴判定。
        val box = target.entityBoundingBox
        val padX = (box.maxX - box.minX) / 2.0
        val padY = (box.maxY - box.minY) / 2.0
        val padZ = (box.maxZ - box.minZ) / 2.0

        return kotlin.math.abs(localX) <= halfW + padX &&
            kotlin.math.abs(localY) <= halfH + padY &&
            kotlin.math.abs(localZ) <= halfD + padZ &&
            // 距离兜底，避免盒角溢出。
            sqrt(dx * dx + dy * dy + dz * dz) <= hitbox.maxRange
    }

    private fun closestPointOnBox(box: AxisAlignedBB, point: Vec3d): Vec3d = Vec3d(
        point.x.coerceIn(box.minX, box.maxX),
        point.y.coerceIn(box.minY, box.maxY),
        point.z.coerceIn(box.minZ, box.maxZ),
    )
}
