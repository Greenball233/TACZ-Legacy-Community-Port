package com.tacz.legacy.common.firecontrol

import net.minecraft.util.math.Vec3d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FireControlSteeringTest {

    @Test
    fun `instant lock points motion directly at target and preserves speed`() {
        val motion = Vec3d(0.0, 0.0, 10.0)
        val result = FireControlSystem.steerDirection(
            currentMotion = motion,
            bulletPos = Vec3d.ZERO,
            targetPos = Vec3d(10.0, 0.0, 0.0),
            torque = null,
            torqueLerpRate = 0.0,
        )
        assertEquals(10.0, result.length(), 0.0001)
        assertEquals(10.0, result.x, 0.0001)
        assertEquals(0.0, result.y, 0.0001)
        assertEquals(0.0, result.z, 0.0001)
    }

    @Test
    fun `zero torque does not steer bullet`() {
        val motion = Vec3d(0.0, 0.0, 10.0)
        val result = FireControlSystem.steerDirection(
            currentMotion = motion,
            bulletPos = Vec3d.ZERO,
            targetPos = Vec3d(10.0, 0.0, 0.0),
            torque = 0.0,
            torqueLerpRate = 0.0,
        )
        assertEquals(motion.x, result.x, 0.0001)
        assertEquals(motion.y, result.y, 0.0001)
        assertEquals(motion.z, result.z, 0.0001)
    }

    @Test
    fun `torque turns at configured degrees per tick`() {
        val motion = Vec3d(0.0, 0.0, 10.0)
        val result = FireControlSystem.steerDirection(
            currentMotion = motion,
            bulletPos = Vec3d.ZERO,
            targetPos = Vec3d(10.0, 0.0, 0.0), // 90 degrees to the right
            torque = 6.0,
            torqueLerpRate = 0.0,
        )
        assertEquals(10.0, result.length(), 0.0001)
        val oldDir = motion.normalize()
        val newDir = result.normalize()
        val turnedDegrees = Math.toDegrees(FireControlSystem.angleBetween(oldDir, newDir))
        assertEquals(6.0, turnedDegrees, 0.001)
    }

    @Test
    fun `torque lerp rate adds extra turn proportional to angle difference`() {
        val motion = Vec3d(0.0, 0.0, 10.0)
        val result = FireControlSystem.steerDirection(
            currentMotion = motion,
            bulletPos = Vec3d.ZERO,
            targetPos = Vec3d(10.0, 0.0, 0.0), // 90 degrees
            torque = 6.0,
            torqueLerpRate = 0.05, // +4.5 degrees
        )
        val turnedDegrees = Math.toDegrees(
            FireControlSystem.angleBetween(motion.normalize(), result.normalize())
        )
        assertEquals(10.5, turnedDegrees, 0.001)
    }

    @Test
    fun `large torque clamps directly onto target direction`() {
        val motion = Vec3d(0.0, 0.0, 10.0)
        val result = FireControlSystem.steerDirection(
            currentMotion = motion,
            bulletPos = Vec3d.ZERO,
            targetPos = Vec3d(10.0, 0.0, 0.0),
            torque = 180.0,
            torqueLerpRate = 0.0,
        )
        assertEquals(10.0, result.length(), 0.0001)
        assertTrue(FireControlSystem.angleBetween(result.normalize(), Vec3d(1.0, 0.0, 0.0)) < 1.0e-4)
    }

    @Test
    fun `slerp halfway between perpendicular vectors is 45 degrees`() {
        val start = Vec3d(0.0, 0.0, 1.0)
        val end = Vec3d(1.0, 0.0, 0.0)
        val mid = FireControlSystem.slerpDirection(start, end, 0.5)
        val expected = Vec3d(1.0, 0.0, 1.0).normalize()
        assertEquals(expected.x, mid.x, 0.0001)
        assertEquals(expected.y, mid.y, 0.0001)
        assertEquals(expected.z, mid.z, 0.0001)
    }
}
