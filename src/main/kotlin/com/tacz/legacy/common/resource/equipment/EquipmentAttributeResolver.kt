package com.tacz.legacy.common.resource.equipment

import com.google.common.collect.HashMultimap
import com.google.common.collect.Multimap
import net.minecraft.entity.SharedMonsterAttributes
import net.minecraft.entity.ai.attributes.AttributeModifier
import net.minecraft.entity.ai.attributes.IAttribute
import java.util.UUID

/**
 * UGC 近战 attributes → 1.12.2 [IAttribute] / [AttributeModifier] 映射。
 *
 * 兼容两种属性 id 写法：
 * - 上游 1.20.1 命名空间：`minecraft:attack_damage`、`minecraft:max_health` …
 * - 1.12.2 内部注册名：`generic.attackDamage`、`generic.maxHealth` …
 *
 * operation 口径：addition = 0 (ADDITION)，percent = 1 (MULTIPLY_BASE)，multiply = 2 (MULTIPLY_TOTAL)。
 */
internal object EquipmentAttributeResolver {

    private val BY_SNAKE: Map<String, IAttribute> = mapOf(
        "attack_damage" to SharedMonsterAttributes.ATTACK_DAMAGE,
        "max_health" to SharedMonsterAttributes.MAX_HEALTH,
        "movement_speed" to SharedMonsterAttributes.MOVEMENT_SPEED,
        "follow_range" to SharedMonsterAttributes.FOLLOW_RANGE,
        "knockback_resistance" to SharedMonsterAttributes.KNOCKBACK_RESISTANCE,
        "armor" to SharedMonsterAttributes.ARMOR,
        "armor_toughness" to SharedMonsterAttributes.ARMOR_TOUGHNESS,
    )

    private val BY_GENERIC: Map<String, IAttribute> = mapOf(
        "generic.attackDamage" to SharedMonsterAttributes.ATTACK_DAMAGE,
        "generic.maxHealth" to SharedMonsterAttributes.MAX_HEALTH,
        "generic.movementSpeed" to SharedMonsterAttributes.MOVEMENT_SPEED,
        "generic.followRange" to SharedMonsterAttributes.FOLLOW_RANGE,
        "generic.knockbackResistance" to SharedMonsterAttributes.KNOCKBACK_RESISTANCE,
        "generic.armor" to SharedMonsterAttributes.ARMOR,
        "generic.armorToughness" to SharedMonsterAttributes.ARMOR_TOUGHNESS,
    )

    /** 解析属性 id；无法识别返回 null。 */
    fun resolve(key: String): IAttribute? {
        val trimmed = key.trim()
        BY_GENERIC[trimmed]?.let { return it }
        // 去掉命名空间前缀（minecraft: 或任意 ns:），取 snake 段。
        val snake = trimmed.substringAfter(':')
        return BY_SNAKE[snake]
    }

    /** operation 字符串 → 1.12.2 操作序号。 */
    fun operationId(name: String?): Int = when (name?.lowercase()) {
        "percent" -> 1
        "multiply" -> 2
        // addition / 未知 → 0
        else -> 0
    }

    /**
     * 构建物品属性修饰 Multimap，key 为属性注册名（1.12.2 解析 Attribute 用）。
     * 无法识别的属性条目被跳过。
     */
    fun buildModifiers(attributes: Map<String, MeleeAttributeInfo>): Multimap<String, AttributeModifier> {
        val result = HashMultimap.create<String, AttributeModifier>()
        for ((key, info) in attributes) {
            val attr = resolve(key) ?: continue
            val uuid = UUID.nameUUIDFromBytes("tacz-ugc-${attr.name}".toByteArray())
            val modifier = AttributeModifier(
                uuid,
                "tacz:ugc_${attr.name}",
                info.amount.toDouble(),
                operationId(info.operation),
            )
            result.put(attr.name, modifier)
        }
        return result
    }
}
