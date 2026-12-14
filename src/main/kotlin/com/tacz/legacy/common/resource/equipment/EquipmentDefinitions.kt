package com.tacz.legacy.common.resource.equipment

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import com.tacz.legacy.common.resource.TACZJson
import net.minecraft.util.ResourceLocation

/**
 * UGC 自定义装备类型层（移植自 LesRaisins Tactical Equipements 的 UGC 契约，GPL-3.0-only）。
 *
 * 本层是 Legacy 内部的一层数据模型：近战 / 投掷物 / 消耗品三类物品由枪包 JSON 定义，
 * 不构成独立 mod。字段口径对齐 LRT 1.20.1 数据模型，API 层按 1.12.2 适配。
 *
 * 索引文件内嵌 `data` 段（与 LRT 样例一致）：扫描期一次性解析成数据定义，
 * 不做 index/data 分离引用校验。
 */

// ---------------------------------------------------------------------------
// 近战
// ---------------------------------------------------------------------------

internal data class MeleeHitboxData(
    @SerializedName("type") val type: String = "cone",
    @SerializedName("max_range") val maxRange: Double = 3.5,
    @SerializedName("max_angle") val maxAngle: Double = 60.0,
    @SerializedName("half_width") val halfWidth: Double = 0.5,
    @SerializedName("half_height") val halfHeight: Double = 0.5,
    @SerializedName("roll") val roll: Double = 0.0,
    @SerializedName("exclude_self") val excludeSelf: Boolean = true,
)

internal data class MeleeMovementData(
    @SerializedName("delay") val delay: Int = 0,
    @SerializedName("speed") val speed: Float = 0.5f,
)

internal data class MeleeAttackInfo(
    @SerializedName("factor") val factor: Float = 1.0f,
    @SerializedName("knockback") val knockback: Float = 0.02f,
    @SerializedName("cooldown") val cooldown: Int = 20,
    @SerializedName("delay") val delay: Int = 0,
    @SerializedName("hitbox") val hitbox: MeleeHitboxData = MeleeHitboxData(),
    @SerializedName("durability_damage") val durabilityDamage: Int = 1,
    @SerializedName("movement") val movement: MeleeMovementData? = null,
)

internal data class MeleeCombatData(
    @SerializedName("attack_left") val attackLeft: List<MeleeAttackInfo> = emptyList(),
    @SerializedName("attack_right") val attackRight: List<MeleeAttackInfo> = emptyList(),
)

/** 单个属性修正；operation: addition / percent / multiply。 */
internal data class MeleeAttributeInfo(
    @SerializedName("amount") val amount: Float = 0f,
    @SerializedName("operation") val operation: String = "addition",
)

internal data class MeleeWeaponData(
    @SerializedName("draw_time") val drawTime: Int = 0,
    @SerializedName("put_away_time") val putAwayTime: Int = 0,
    @SerializedName("attack") val attack: MeleeCombatData = MeleeCombatData(),
    /** key = 属性 id（如 generic.attack_damage）；LRT 允许裸数字（addition）或 {amount, operation}。 */
    @SerializedName("attributes") val attributes: Map<String, MeleeAttributeInfo> = emptyMap(),
    @SerializedName("max_durability") val maxDurability: Int = 0,
    @SerializedName("enchantment_value") val enchantmentValue: Int = 14,
)

internal data class MeleeIndexDefinition(
    @SerializedName("name") val name: String = "",
    @SerializedName("tooltip") val tooltip: String? = null,
    @SerializedName("type") val type: String = "",
    @SerializedName("base_item") val baseItem: String = "",
    @SerializedName("sort") val sort: Int = 0,
    @SerializedName("data") var data: MeleeWeaponData = MeleeWeaponData(),
)

// ---------------------------------------------------------------------------
// 投掷物
// ---------------------------------------------------------------------------

internal data class ThrowableEntityData(
    @SerializedName("life_time") val lifeTime: Int = 100,
    @SerializedName("gravity") val gravity: Float = 0.07f,
    @SerializedName("should_bounce") val shouldBounce: Boolean = true,
    @SerializedName("broke_on_ground") val brokeOnGround: Boolean = false,
    @SerializedName("bounce_factor") val bounceFactor: Double = 0.75,
    @SerializedName("hit_damage") val hitDamage: Float = 1.0f,
    @SerializedName("tail_particles") val tailParticles: String? = "minecraft:smoke",
)

internal data class ExplodeThrowableData(
    @SerializedName("radius") val radius: Float = 5.5f,
    @SerializedName("damage") val damage: Double = 22.0,
    @SerializedName("destroy_blocks") val destroyBlocks: Boolean = false,
    @SerializedName("destroy_multiplier") val destroyMultiplier: Float = 1.0f,
    @SerializedName("trigger_on_explode") val triggerOnExplode: Boolean = false,
    @SerializedName("remote_detonation") val remoteDetonation: Boolean = false,
    @SerializedName("screen_shake_time") val screenShakeTime: Double = 20.0,
    @SerializedName("screen_shake_amplitude") val screenShakeAmplitude: Double = 50.0,
)

internal data class ThrowableData(
    @SerializedName("prepare_time") val prepareTime: Int = 10,
    @SerializedName("cookable") val cookable: Boolean = false,
    @SerializedName("initial_speed") val initialSpeed: Double = 1.5,
    @SerializedName("cooldown") val cooldown: Int = 40,
    @SerializedName("cooldown_category") val cooldownCategory: ResourceLocation? = null,
    @SerializedName("stack_size") val stackSize: Int = 1,
    @SerializedName("put_away_time") val putAwayTime: Long = 0,
    @SerializedName("entity") val entity: ThrowableEntityData = ThrowableEntityData(),
    @SerializedName("explode") val explode: ExplodeThrowableData? = null,
)

internal data class ThrowableIndexDefinition(
    @SerializedName("name") val name: String = "",
    @SerializedName("tooltip") val tooltip: String? = null,
    @SerializedName("type") val type: String = "",
    @SerializedName("sort") val sort: Int = 0,
    @SerializedName("data") val data: ThrowableData = ThrowableData(),
)

// ---------------------------------------------------------------------------
// 消耗品
// ---------------------------------------------------------------------------

internal data class ConsumableEffectData(
    @SerializedName("id") val id: ResourceLocation? = null,
    @SerializedName("duration") val duration: Int = 0,
    @SerializedName("amplifier") val amplifier: Int = 0,
    @SerializedName("chance") val chance: Float = 1f,
    @SerializedName("ambient") val ambient: Boolean = false,
    @SerializedName("visible") val visible: Boolean = true,
)

internal data class ConsumableData(
    @SerializedName("use_duration") val useDuration: Int = 32,
    @SerializedName("cooldown") val cooldown: Int = 0,
    @SerializedName("cooldown_category") val cooldownCategory: ResourceLocation? = null,
    @SerializedName("stack_size") val stackSize: Int = 1,
    @SerializedName("max_durability") val maxDurability: Int = 0,
    @SerializedName("durability_damage") val durabilityDamage: Int = 1,
    @SerializedName("draw_time") val drawTime: Int = 0,
    @SerializedName("put_away_time") val putAwayTime: Int = 0,
    @SerializedName("heal") val heal: Float = 0f,
    @SerializedName("food") val food: Int = 0,
    @SerializedName("saturation") val saturation: Float = 0f,
    /** hold：一直按住；toggle：右键后保持使用直到读条结束或再次右键。 */
    @SerializedName("use_mode") val useMode: String = "hold",
    @SerializedName("effects") val effects: List<ConsumableEffectData> = emptyList(),
    /** 具体效果 id 或分类选择器 @beneficial / @harmful / @neutral。 */
    @SerializedName("remove_effects") val removeEffects: List<String> = emptyList(),
)

internal data class ConsumableIndexDefinition(
    @SerializedName("name") val name: String = "",
    @SerializedName("tooltip") val tooltip: String? = null,
    @SerializedName("sort") val sort: Int = 0,
    @SerializedName("data") val data: ConsumableData = ConsumableData(),
)

// ---------------------------------------------------------------------------
// 快照装载条目
// ---------------------------------------------------------------------------

internal data class TACZLoadedMelee(
    val id: ResourceLocation,
    val index: MeleeIndexDefinition,
    val data: MeleeWeaponData,
)

internal data class TACZLoadedThrowable(
    val id: ResourceLocation,
    val index: ThrowableIndexDefinition,
    val data: ThrowableData,
)

internal data class TACZLoadedConsumable(
    val id: ResourceLocation,
    val index: ConsumableIndexDefinition,
    val data: ConsumableData,
)

// ---------------------------------------------------------------------------
// 解析入口（Gson 主体 + attributes 裸数字兜底）
// ---------------------------------------------------------------------------

internal object EquipmentDefinitions {

    fun parseMeleeIndex(element: JsonElement): MeleeIndexDefinition {
        val index = TACZJson.GSON.fromJson(element, MeleeIndexDefinition::class.java)
        // attributes 允许裸数字：Gson 先按对象解析，失败的条目在 data 重建时兜底。
        val rawData = element.asJsonObject.getAsJsonObject("data")
        if (rawData != null) {
            index.data = parseMeleeWeapon(rawData)
        }
        return index
    }

    fun parseThrowableIndex(element: JsonElement): ThrowableIndexDefinition =
        TACZJson.GSON.fromJson(element, ThrowableIndexDefinition::class.java)

    fun parseConsumableIndex(element: JsonElement): ConsumableIndexDefinition =
        TACZJson.GSON.fromJson(element, ConsumableIndexDefinition::class.java)

    private fun parseMeleeWeapon(obj: JsonObject): MeleeWeaponData {
        val base = TACZJson.GSON.fromJson(obj, MeleeWeaponData::class.java)
        val attrs = obj.getAsJsonObject("attributes") ?: return base
        val parsed = LinkedHashMap<String, MeleeAttributeInfo>()
        for ((key, value) in attrs.entrySet()) {
            when {
                value.isJsonPrimitive && value.asJsonPrimitive.isNumber ->
                    parsed[key] = MeleeAttributeInfo(amount = value.asFloat, operation = "addition")
                value.isJsonObject -> {
                    val amount = value.asJsonObject.get("amount")?.takeIf { !it.isJsonNull }?.asFloat ?: 0f
                    val operation = value.asJsonObject.get("operation")?.takeIf { !it.isJsonNull }?.asString ?: "addition"
                    parsed[key] = MeleeAttributeInfo(amount = amount, operation = operation)
                }
            }
        }
        return base.copy(attributes = parsed)
    }
}
