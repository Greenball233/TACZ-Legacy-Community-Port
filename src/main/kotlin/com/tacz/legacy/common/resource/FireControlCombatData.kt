package com.tacz.legacy.common.resource

import com.google.gson.JsonObject

/**
 * 火控（自瞄/制导）数据，同时兼容两种枪包写法：
 *
 * 1. 旧格式（TaCZ Fire Control Extension）：
 *    ```json5
 *    "tacz_fire_control_extension:fire_control_system": {
 *      "aim_cone_angle": 60
 *    }
 *    ```
 * 2. 新格式（GunsmithLib）：
 *    ```json5
 *    "gunsmithlib_extension": {
 *      "fire_control": {
 *        "angular_range": 120,
 *        "range_override": 500,
 *        "torque": 6,
 *        "torque_lerp_rate": 0.05
 *      }
 *    }
 *    ```
 *
 * 与 GunsmithLib 一致：只要存在新格式的 `fire_control` 对象，就优先使用新格式，
 * 即使其中 `angular_range` 为 0 也不会再回落到旧格式字段。
 */
public class FireControlCombatData(
    /** 锁定角范围（度），搜索时使用其一半作为半锥角。 */
    public val angularRange: Double,
    /** 覆盖默认锁定距离；小于 0 表示使用武器有效射程。 */
    public val rangeOverride: Double,
    /** 制导扭矩（度/tick）；为 null 时表示发射即指向目标并持续追踪。 */
    public val torque: Double?,
    /** 强扭矩系数，按角度差额外增加转向速度。 */
    public val torqueLerpRate: Double,
    /** 是否来自旧版 TaCZ Fire Control Extension 字段。 */
    public val legacy: Boolean,
) {
    public fun isEnabled(): Boolean = angularRange >= MIN_ANGULAR_RANGE

    public fun isInstantLock(): Boolean = torque == null

    public companion object {
        public const val MIN_ANGULAR_RANGE: Double = 0.5

        @JvmStatic
        public fun parse(raw: JsonObject): FireControlCombatData? {
            val gunsmith = raw.obj("gunsmithlib_extension")?.obj("fire_control")
            if (gunsmith != null) {
                return FireControlCombatData(
                    angularRange = gunsmith.number("angular_range") ?: 0.0,
                    rangeOverride = gunsmith.number("range_override") ?: -1.0,
                    torque = gunsmith.number("torque"),
                    torqueLerpRate = gunsmith.number("torque_lerp_rate") ?: 0.0,
                    legacy = false,
                )
            }
            val legacy = raw.obj("tacz_fire_control_extension:fire_control_system") ?: return null
            return FireControlCombatData(
                angularRange = legacy.number("aim_cone_angle") ?: 0.0,
                rangeOverride = -1.0,
                torque = null,
                torqueLerpRate = 0.0,
                legacy = true,
            )
        }

        private fun JsonObject.obj(key: String): JsonObject? {
            val element = get(key) ?: return null
            return if (element.isJsonObject) element.asJsonObject else null
        }

        private fun JsonObject.number(key: String): Double? {
            val element = get(key) ?: return null
            if (!element.isJsonPrimitive) return null
            val primitive = element.asJsonPrimitive
            if (!primitive.isNumber) return null
            val value = primitive.asDouble
            return if (value.isFinite()) value else null
        }
    }
}
