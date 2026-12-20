package com.tacz.legacy.common.resource

import com.google.gson.JsonParser
import net.minecraft.util.ResourceLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FireControlCombatDataTest {

    @Test
    fun `parses legacy fire control extension aim cone angle`() {
        val json = JsonParser().parse(
            """
            {
                "tacz_fire_control_extension:fire_control_system": {
                    "aim_cone_angle": 60
                }
            }
            """.trimIndent()
        ).asJsonObject

        val data = FireControlCombatData.parse(json)
        assertNotNull(data)
        data!!
        assertTrue(data.legacy)
        assertTrue(data.isEnabled())
        assertTrue(data.isInstantLock())
        assertEquals(60.0, data.angularRange, 0.0001)
        assertEquals(-1.0, data.rangeOverride, 0.0001)
        assertNull(data.torque)
        assertEquals(0.0, data.torqueLerpRate, 0.0001)
    }

    @Test
    fun `parses gunsmithlib fire control with all fields`() {
        val json = JsonParser().parse(
            """
            {
                "gunsmithlib_extension": {
                    "fire_control": {
                        "angular_range": 120,
                        "range_override": 500,
                        "torque": 6,
                        "torque_lerp_rate": 0.05
                    }
                }
            }
            """.trimIndent()
        ).asJsonObject

        val data = FireControlCombatData.parse(json)
        assertNotNull(data)
        data!!
        assertFalse(data.legacy)
        assertTrue(data.isEnabled())
        assertFalse(data.isInstantLock())
        assertEquals(120.0, data.angularRange, 0.0001)
        assertEquals(500.0, data.rangeOverride, 0.0001)
        assertEquals(6.0, data.torque!!, 0.0001)
        assertEquals(0.05, data.torqueLerpRate, 0.0001)
    }

    @Test
    fun `gunsmithlib format without torque uses instant lock and default range`() {
        val json = JsonParser().parse(
            """
            {
                "gunsmithlib_extension": {
                    "fire_control": {
                        "angular_range": 45
                    }
                }
            }
            """.trimIndent()
        ).asJsonObject

        val data = FireControlCombatData.parse(json)!!
        assertTrue(data.isInstantLock())
        assertNull(data.torque)
        assertEquals(-1.0, data.rangeOverride, 0.0001)
        assertEquals(0.0, data.torqueLerpRate, 0.0001)
    }

    @Test
    fun `new format takes precedence over legacy even when angular range is zero`() {
        val json = JsonParser().parse(
            """
            {
                "tacz_fire_control_extension:fire_control_system": {
                    "aim_cone_angle": 60
                },
                "gunsmithlib_extension": {
                    "fire_control": {
                        "angular_range": 0
                    }
                }
            }
            """.trimIndent()
        ).asJsonObject

        val data = FireControlCombatData.parse(json)!!
        assertFalse(data.legacy)
        assertFalse(data.isEnabled())
        assertEquals(0.0, data.angularRange, 0.0001)
    }

    @Test
    fun `gun combat data exposes parsed fire control`() {
        val json = JsonParser().parse(
            """
            {
                "bolt": "open_bolt",
                "rpm": 1200,
                "tacz_fire_control_extension:fire_control_system": {
                    "aim_cone_angle": 60
                },
                "bullet": {
                    "damage": 280,
                    "speed": 1000,
                    "extra_damage": {
                        "damage_adjust": [
                            { "distance": 4000, "damage": 280 },
                            { "distance": "infinite", "damage": 280 }
                        ]
                    }
                }
            }
            """.trimIndent()
        ).asJsonObject
        val def = TACZGunDataDefinition(
            raw = json,
            ammoId = ResourceLocation("ocle", "ec_ammo"),
            ammoAmount = 1200,
            extendedMagAmmoAmount = null,
            roundsPerMinute = 1200,
            weight = 10.0f,
            aimTime = 0.5f,
            allowAttachmentTypes = emptyList(),
        )

        val gunData = GunCombatData.fromRawJson(json, def)
        val fireControl = gunData.fireControl
        assertNotNull(fireControl)
        fireControl!!
        assertTrue(fireControl.legacy)
        assertEquals(60.0, fireControl.angularRange, 0.0001)
        assertEquals(4000.0f, gunData.bulletData.extraDamageData!!.damageAdjust.first().distance, 0.0001f)
    }

    @Test
    fun `gun without fire control returns null`() {
        val json = JsonParser().parse("""{ "bolt": "open_bolt", "rpm": 300 }""").asJsonObject
        assertNull(FireControlCombatData.parse(json))
    }
}
