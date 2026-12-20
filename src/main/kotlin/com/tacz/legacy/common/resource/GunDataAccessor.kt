package com.tacz.legacy.common.resource

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.tacz.legacy.api.DefaultAssets
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.api.item.gun.FireMode
import com.tacz.legacy.api.modifier.Modifier
import com.tacz.legacy.common.config.LegacyConfigManager
import net.minecraft.item.ItemStack
import net.minecraft.util.ResourceLocation
import net.minecraft.util.math.MathHelper
import kotlin.comparisons.maxOf

private fun JsonObject.safeGetObject(key: String): JsonObject? =
    get(key)?.let { if (it.isJsonObject) it.asJsonObject else null }

private fun JsonElement.safeGetObject(key: String): JsonObject? =
    if (this is JsonObject) safeGetObject(key) else null

/**
 * 提供从枪包数据中提取战斗逻辑所需运行时数据的访问器。
 * 对应上游 TACZ 的 CommonGunIndex / GunData 等查询。
 */
public object GunDataAccessor {

    /**
     * 查找指定枪械的运行时战斗数据。
     */
    @JvmStatic
    public fun getGunData(gunId: ResourceLocation): GunCombatData? {
        val gun = TACZGunPackRuntimeRegistry.getSnapshot().guns[gunId] ?: return null
        return GunCombatData.fromRawJson(gun.data.raw, gun.data)
    }

    /**
     * 测距/弹道预测使用的有效初速（m/s，已含 fire_mode 差值、配件 ammo_speed 与全局倍率）。
     *
     * 与 `LivingEntityShoot` 的实际开火路径同源，不另造一套聚合公式；调用方自行除以 20 得到每 tick 速度。
     */
    @JvmStatic
    public fun getEffectiveAmmoSpeedPerSecond(gunItem: ItemStack, iGun: IGun, gunData: GunCombatData): Float {
        val bulletData = gunData.bulletData
        val fireMode = iGun.getFireMode(gunItem)
        val base = bulletData.speed + (gunData.fireModeAdjusts[fireMode]?.ammoSpeed ?: 0f)
        val modifiers = TACZGunPropertyResolver.collectAttachmentModifiers(gunItem, iGun)
        val modified = if (modifiers.ammoSpeed.isNotEmpty()) {
            TACZAttachmentModifierRegistry.evalNumeric(modifiers.ammoSpeed, base.toDouble()).toFloat()
        } else {
            base
        }
        return (modified * LegacyConfigManager.common.globalBulletSpeedModifier).toFloat()
    }

    @JvmStatic
    public fun getAttachmentMeleeData(gunStack: ItemStack, attachmentId: ResourceLocation): AttachmentMeleeCombatData? {
        if (attachmentId == DefaultAssets.EMPTY_ATTACHMENT_ID) {
            return null
        }
        val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
        val exclusiveMap = IGun.getIGunOrNull(gunStack)
            ?.let { snapshot.guns[it.getGunId(gunStack)]?.data?.exclusiveAttachments }
            ?: emptyMap()
        val data = TACZGunPropertyResolver.attachmentDataFor(snapshot, attachmentId, exclusiveMap) ?: return null
        // 近战数据在扫描期解析一次并挂在条目上缓存，避免冷却查询/动画驱动每 tick 重复 fromRawJson。
        return data.meleeData
    }

    @JvmStatic
    public fun getAttachmentExtendedMagLevel(attachmentId: ResourceLocation?): Int {
        if (attachmentId == null || attachmentId == DefaultAssets.EMPTY_ATTACHMENT_ID) {
            return 0
        }
        val attachment = TACZGunPackRuntimeRegistry.getSnapshot().attachments[attachmentId] ?: return 0
        return attachment.data.extendedMagLevel.coerceIn(0, 3)
    }
}

/**
 * 拉平的枪械战斗参数，从 gun data JSON 按需提取。
 */
public class GunCombatData private constructor(
    public val ammoId: ResourceLocation?,
    public val ammoAmount: Int,
    public val roundsPerMinute: Int,
    public val fireSoundMultiplier: Float,
    public val silenceSoundMultiplier: Float,
    public val canSlide: Boolean,
    public val canCrawl: Boolean,
    public val boltType: BoltType,
    public val drawTimeS: Float,
    public val putAwayTimeS: Float,
    public val aimTimeS: Float,
    public val sprintTimeS: Float,
    public val reloadFeedingTimeS: Float,
    public val reloadFinishingTimeS: Float,
    public val emptyReloadFeedingTimeS: Float,
    public val emptyReloadFinishingTimeS: Float,
    public val boltTimeS: Float,
    public val boltFeedTimeS: Float,
    public val fireModesSet: List<String>,
    internal val fireModeAdjusts: Map<FireMode, TACZGunPropertyResolver.FireModeAdjust>,
    public val burstMinInterval: Float,
    public val burstCount: Int,
    public val burstShootIntervalMillis: Long,
    public val burstContinuousShoot: Boolean,
    public val hasHeatData: Boolean,
    public val heatMax: Float,
    public val heatPerShot: Float,
    public val heatCoolingMultiplier: Float,
    public val heatCoolingDelayMs: Long,
    public val heatOverHeatTimeMs: Long,
    public val heatMinInaccuracy: Float,
    public val heatMaxInaccuracy: Float,
    public val heatMinRpmModifier: Float,
    public val heatMaxRpmModifier: Float,
    public val crawlRecoilMultiplier: Float,
    public val isReloadInfinite: Boolean,
    public val reloadType: String,
    public val scriptId: ResourceLocation?,
    public val scriptParams: Map<String, Any>?,
    public val meleeData: GunMeleeCombatData?,
    public val moveSpeedBase: Float,
    public val moveSpeedAim: Float,
    public val moveSpeedReload: Float,
    public val hurtBobTweakMultiplier: Float,
    public val bulletData: BulletCombatData,
    /** 对齐上游 GunData.recoil_push：射击后的物理推进四态数据。 */
    public val recoilPush: GunRecoilPushData?,
) {
    /**
     * 获取基于 RPM 的射击间隔（毫秒）。
     */
    /** 无参版本保留（Java 动画状态机等不接 rpm modifier 的路径仍可用）。 */
    public fun getShootIntervalMs(): Long = getShootIntervalMs(FireMode.UNKNOWN)

    /** 仅配件 rpm modifier 的重载（不区分开火模式、不乘 heat 倍率）。 */
    public fun getShootIntervalMs(rpmModifiers: List<Modifier>): Long =
        getShootIntervalMs(FireMode.UNKNOWN, rpmModifiers)

    /**
     * 对齐上游 getRoundsPerMinute(fireMode)：先按 (base rpm + fire_mode_adjust.rpm) 取基准值，
     * eval 配件 modifier，Math.round + clamp(1, 1200)，再乘 heat 倍率且不再 clamp 上限。
     * heat 倍率在我方由 resolver 单独计算，缺省 1.0 不改变现网 heat 语义。
     */
    public fun getShootIntervalMs(
        fireMode: FireMode,
        rpmModifiers: List<Modifier> = emptyList(),
        heatRpmMultiplier: Float = 1.0f,
    ): Long {
        if (roundsPerMinute <= 0) return 0L
        var rpm = roundsPerMinute
        fireModeAdjusts[fireMode]?.let { rpm += it.rpm }
        if (rpm <= 0) rpm = 300
        val evaluated = if (rpmModifiers.isEmpty()) {
            rpm.toDouble()
        } else {
            TACZAttachmentModifierRegistry.evalNumeric(rpmModifiers, rpm.toDouble())
        }
        val clamped = MathHelper.clamp(Math.round(evaluated).toInt(), 1, 1200)
        val withHeat = (clamped * heatRpmMultiplier).toInt().coerceAtLeast(1)
        return 60_000L / withHeat
    }

    public fun getBurstMinIntervalMs(): Long {
        if (burstMinInterval <= 0f) return 0L
        return (burstMinInterval * 1000f).toLong()
    }

    public fun getBurstShootIntervalMs(): Long = burstShootIntervalMillis

    public fun isContinuousBurst(): Boolean = burstContinuousShoot

    public fun canSlide(): Boolean = canSlide

    public companion object {
        internal fun fromRawJson(raw: JsonObject, def: TACZGunDataDefinition): GunCombatData {
            val bolt = raw.getAsJsonPrimitive("bolt")?.asString?.let { name ->
                try { BoltType.valueOf(name.uppercase()) } catch (_: Exception) { BoltType.OPEN_BOLT }
            } ?: BoltType.OPEN_BOLT
            val canSlide = raw.getAsJsonPrimitive("can_slide")?.asBoolean
                ?: raw.getAsJsonPrimitive("canSlide")?.asBoolean
                ?: true
            val canCrawl = raw.getAsJsonPrimitive("can_crawl")?.asBoolean
                ?: raw.getAsJsonPrimitive("canCrawl")?.asBoolean
                ?: true
            val fireSound = raw.safeGetObject("fire_sound")
            val fireSoundMultiplier = fireSound?.getAsJsonPrimitive("fire_multiplier")?.asFloat ?: 1.0f
            val silenceSoundMultiplier = fireSound?.getAsJsonPrimitive("silence_multiplier")?.asFloat ?: 1.0f

            val drawTime = raw.getAsJsonPrimitive("draw_time")?.asFloat ?: 0.35f
            val putAwayTime = raw.getAsJsonPrimitive("put_away_time")?.asFloat ?: 0.35f
            val sprintTime = raw.getAsJsonPrimitive("sprint_time")?.asFloat ?: 0.15f

            val reloadObj = raw.safeGetObject("reload")
            val feedObj = reloadObj?.safeGetObject("feed")
            val cooldownObj = reloadObj?.safeGetObject("cooldown")
            val feedingTime = feedObj?.getAsJsonPrimitive("tactical")?.asFloat
                ?: feedObj?.getAsJsonPrimitive("time")?.asFloat
                ?: reloadObj?.getAsJsonPrimitive("feeding_time")?.asFloat
                ?: 1.0f
            val emptyFeedingTime = feedObj?.getAsJsonPrimitive("empty")?.asFloat
                ?: reloadObj?.getAsJsonPrimitive("empty_feeding_time")?.asFloat
                ?: feedingTime
            val finishingTime = cooldownObj?.getAsJsonPrimitive("tactical")?.asFloat
                ?: reloadObj?.getAsJsonPrimitive("finishing_time")?.asFloat
                ?: 0.5f
            val emptyFinishingTime = cooldownObj?.getAsJsonPrimitive("empty")?.asFloat
                ?: reloadObj?.getAsJsonPrimitive("empty_finishing_time")?.asFloat
                ?: finishingTime
            val isInfinite = reloadObj?.getAsJsonPrimitive("infinite")?.asBoolean ?: false
            val reloadType = reloadObj?.getAsJsonPrimitive("type")?.asString ?: "magazine"

            val boltTime = raw.getAsJsonPrimitive("bolt_action_time")?.asFloat
                ?: raw.getAsJsonPrimitive("bolt_time")?.asFloat ?: 0.5f
            val boltFeedTime = raw.getAsJsonPrimitive("bolt_feed_time")?.asFloat ?: -1f

            val burstObj = raw.safeGetObject("burst_data") ?: raw.safeGetObject("burst")
            val burstInterval = burstObj?.getAsJsonPrimitive("min_interval")?.asFloat ?: 1.0f
            val burstCount = burstObj?.getAsJsonPrimitive("count")?.asInt ?: 3
            val burstBpm = burstObj?.getAsJsonPrimitive("bpm")?.asInt ?: 200
            val burstShootIntervalMs = if (burstBpm > 0) 60_000L / burstBpm else 300L
            val burstContinuousShoot = burstObj?.getAsJsonPrimitive("continuous_shoot")?.asBoolean ?: false

            val fireModes = raw.getAsJsonArray("fire_mode")?.map { it.asString } ?: listOf("semi")
            // fire_mode_adjust：解析 auto/semi/burst 三模式的战斗微调（对齐上游 GunData.fireModeAdjust）
            val fireModeAdjusts: Map<FireMode, TACZGunPropertyResolver.FireModeAdjust> =
                listOf(FireMode.AUTO, FireMode.SEMI, FireMode.BURST).associateWith { fm ->
                    val modeKey = when (fm) {
                        FireMode.AUTO -> "auto"; FireMode.SEMI -> "semi"; FireMode.BURST -> "burst"
                        else -> null
                    }
                    val adjObj = modeKey?.let { raw.safeGetObject("fire_mode_adjust")?.safeGetObject(it) }
                    if (adjObj == null) TACZGunPropertyResolver.FireModeAdjust()
                    else TACZGunPropertyResolver.FireModeAdjust(
                        damage = adjObj.getAsJsonPrimitive("damage")?.asFloat ?: 0f,
                        rpm = adjObj.getAsJsonPrimitive("rpm")?.asInt ?: 0,
                        ammoSpeed = adjObj.getAsJsonPrimitive("speed")?.asFloat ?: 0f,
                        armorIgnore = adjObj.getAsJsonPrimitive("armor_ignore")?.asFloat ?: 0f,
                        headShot = adjObj.getAsJsonPrimitive("head_shot_multiplier")?.asFloat ?: 0f,
                        knockback = adjObj.getAsJsonPrimitive("knockback")?.asFloat ?: 0f,
                        aimInaccuracy = adjObj.getAsJsonPrimitive("aim_inaccuracy")?.asFloat ?: 0f,
                        otherInaccuracy = adjObj.getAsJsonPrimitive("other_inaccuracy")?.asFloat ?: 0f,
                    )
                }
            val crawlRecoilMultiplier = raw.getAsJsonPrimitive("crawl_recoil_multiplier")?.asFloat ?: 0.5f

            val heatObj = raw.safeGetObject("heat")
            val hasHeat = heatObj != null
            val heatMax = heatObj?.getAsJsonPrimitive("max")?.asFloat ?: 100.0f
            val heatPerShot = heatObj?.getAsJsonPrimitive("per_shot")?.asFloat ?: 3.0f
            val heatCoolingMultiplier = heatObj?.getAsJsonPrimitive("cooling_multiplier")?.asFloat ?: 1.0f
            val heatCoolingDelayMs = heatObj?.getAsJsonPrimitive("cooling_delay")?.asLong ?: 1000L
            val heatOverHeatTimeMs = heatObj?.getAsJsonPrimitive("over_heat_time")?.asLong ?: 3000L
            val heatMinInaccuracy = heatObj?.getAsJsonPrimitive("min_inaccuracy")?.asFloat ?: 1.0f
            val heatMaxInaccuracy = heatObj?.getAsJsonPrimitive("max_inaccuracy")?.asFloat ?: 1.0f
            val heatMinRpmModifier = heatObj?.getAsJsonPrimitive("min_rpm_mod")?.asFloat ?: 1.0f
            val heatMaxRpmModifier = heatObj?.getAsJsonPrimitive("max_rpm_mod")?.asFloat ?: 1.0f

            val scriptId = raw.getAsJsonPrimitive("script")?.asString?.takeIf { it.isNotBlank() }?.let(::ResourceLocation)

            val scriptParams: Map<String, Any>? = raw.safeGetObject("script_param")?.entrySet()?.associate { (k, v) ->
                k to when {
                    v.isJsonPrimitive && v.asJsonPrimitive.isNumber -> v.asDouble as Any
                    v.isJsonPrimitive && v.asJsonPrimitive.isBoolean -> v.asBoolean as Any
                    v.isJsonPrimitive && v.asJsonPrimitive.isString -> v.asString as Any
                    else -> v.toString() as Any
                }
            }

            val meleeObj = raw.safeGetObject("melee")
            val meleeData = if (meleeObj != null) {
                val cooldown = meleeObj.getAsJsonPrimitive("cooldown")?.asFloat ?: 0.5f
                val meleeDistance = meleeObj.getAsJsonPrimitive("distance")?.asFloat ?: 0.0f
                val defaultObj = meleeObj.safeGetObject("default")
                val defaultData = if (defaultObj != null) {
                    GunDefaultMeleeCombatData(
                        animationType = defaultObj.getAsJsonPrimitive("animation_type")?.asString ?: "melee_push",
                        prepTime = defaultObj.getAsJsonPrimitive("prep")?.asFloat
                            ?: defaultObj.getAsJsonPrimitive("prep_time")?.asFloat
                            ?: 0.0f,
                        cooldown = defaultObj.getAsJsonPrimitive("cooldown")?.asFloat ?: 0.3f,
                        damage = defaultObj.getAsJsonPrimitive("damage")?.asFloat ?: 1.0f,
                        distance = defaultObj.getAsJsonPrimitive("distance")?.asFloat ?: 2.0f,
                        rangeAngle = defaultObj.getAsJsonPrimitive("range_angle")?.asFloat ?: 30.0f,
                        knockback = defaultObj.getAsJsonPrimitive("knockback")?.asFloat ?: 0.0f,
                    )
                } else null
                GunMeleeCombatData(cooldown = cooldown, distance = meleeDistance, defaultMeleeData = defaultData)
            } else null

            // movement_speed：枪自身 base/aim/reload 三档移速修正（对齐上游 MoveSpeed，默认 0=无修正）
            val moveSpeedObj = raw.safeGetObject("movement_speed")
            val moveSpeedBase = moveSpeedObj?.getAsJsonPrimitive("base")?.asFloat ?: 0f
            val moveSpeedAim = moveSpeedObj?.getAsJsonPrimitive("aim")?.asFloat ?: 0f
            val moveSpeedReload = moveSpeedObj?.getAsJsonPrimitive("reload")?.asFloat ?: 0f
            // hurt_bob_tweak_multiplier：被子弹击中时的视角晃动倍率（默认 0.05）；本轮仅解析留存，渲染链路后补
            val hurtBobTweakMultiplier = raw.getAsJsonPrimitive("hurt_bob_tweak_multiplier")?.asFloat ?: 0.05f
            // recoil_push：射击后的物理推进四态数据（对齐上游 GunData.recoil_push）
            val recoilPush = raw.safeGetObject("recoil_push")?.let(GunRecoilPushData::fromJson)

            val bulletObj = raw.safeGetObject("bullet")
            val extraDamageObj = bulletObj?.safeGetObject("extra_damage")
            val explosionObj = bulletObj?.safeGetObject("explosion")
            val bulletCombatData = BulletCombatData(
                damage = bulletObj?.getAsJsonPrimitive("damage")?.asFloat ?: 5.0f,
                speed = bulletObj?.getAsJsonPrimitive("speed")?.asFloat ?: 5.0f,
                gravity = bulletObj?.getAsJsonPrimitive("gravity")?.asFloat ?: 0.0f,
                friction = bulletObj?.getAsJsonPrimitive("friction")?.asFloat ?: 0.01f,
                pierce = bulletObj?.getAsJsonPrimitive("pierce")?.asInt ?: 1,
                lifeSecond = bulletObj?.getAsJsonPrimitive("life")?.asFloat ?: 10.0f,
                bulletAmount = bulletObj?.getAsJsonPrimitive("bullet_amount")?.asInt ?: 1,
                knockback = bulletObj?.getAsJsonPrimitive("knockback")?.asFloat ?: 0.0f,
                tracerCountInterval = bulletObj?.getAsJsonPrimitive("tracer_count_interval")?.asInt ?: -1,
                igniteEntity = bulletObj?.safeGetObject("ignite")?.getAsJsonPrimitive("ignite_entity")?.asBoolean
                    ?: bulletObj?.getAsJsonPrimitive("ignite_entity")?.asBoolean ?: false,
                igniteEntityTime = bulletObj?.getAsJsonPrimitive("ignite_entity_time")?.asInt ?: 2,
                igniteBlock = bulletObj?.safeGetObject("ignite")?.getAsJsonPrimitive("ignite_block")?.asBoolean
                    ?: bulletObj?.getAsJsonPrimitive("ignite_block")?.asBoolean ?: false,
                extraDamageData = extraDamageObj?.let { extra ->
                    BulletExtraDamageData(
                        armorIgnore = extra.getAsJsonPrimitive("armor_ignore")?.asFloat ?: 0.0f,
                        headShotMultiplier = extra.getAsJsonPrimitive("head_shot_multiplier")?.asFloat ?: 1.0f,
                        damageAdjust = extra.getAsJsonArray("damage_adjust")
                            ?.mapNotNull { element ->
                                val obj = element.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return@mapNotNull null
                                val damage = obj.getAsJsonPrimitive("damage")?.asFloat ?: return@mapNotNull null
                                val distanceElement = obj.get("distance") ?: return@mapNotNull null
                                val distance = when {
                                    distanceElement.isJsonPrimitive && distanceElement.asJsonPrimitive.isString -> {
                                        if (distanceElement.asString.equals("infinite", ignoreCase = true)) {
                                            Float.POSITIVE_INFINITY
                                        } else {
                                            return@mapNotNull null
                                        }
                                    }
                                    distanceElement.isJsonPrimitive && distanceElement.asJsonPrimitive.isNumber -> distanceElement.asFloat
                                    else -> return@mapNotNull null
                                }
                                DistanceDamagePoint(distance = distance, damage = damage)
                            }
                            ?.sortedBy { it.distance }
                            ?: emptyList(),
                    )
                },
                explosionData = explosionObj?.let {
                    ExplosionData(
                        explode = it.getAsJsonPrimitive("explode")?.asBoolean ?: false,
                        radius = it.getAsJsonPrimitive("radius")?.asFloat ?: 0.0f,
                        damage = it.getAsJsonPrimitive("damage")?.asFloat ?: 0.0f,
                        knockback = it.getAsJsonPrimitive("knockback")?.asBoolean ?: false,
                        destroyBlock = it.getAsJsonPrimitive("destroy_block")?.asBoolean ?: false,
                        delay = it.getAsJsonPrimitive("delay")?.asFloat ?: 0.0f,
                    )
                },
            )

            return GunCombatData(
                ammoId = def.ammoId,
                ammoAmount = def.ammoAmount,
                roundsPerMinute = def.roundsPerMinute,
                fireSoundMultiplier = fireSoundMultiplier,
                silenceSoundMultiplier = silenceSoundMultiplier,
                canSlide = canSlide,
                canCrawl = canCrawl,
                boltType = bolt,
                drawTimeS = drawTime,
                putAwayTimeS = putAwayTime,
                aimTimeS = def.aimTime,
                sprintTimeS = sprintTime,
                reloadFeedingTimeS = feedingTime,
                reloadFinishingTimeS = finishingTime,
                emptyReloadFeedingTimeS = emptyFeedingTime,
                emptyReloadFinishingTimeS = emptyFinishingTime,
                boltTimeS = boltTime,
                boltFeedTimeS = boltFeedTime,
                fireModesSet = fireModes,
                fireModeAdjusts = fireModeAdjusts,
                burstMinInterval = burstInterval,
                burstCount = burstCount,
                burstShootIntervalMillis = burstShootIntervalMs,
                burstContinuousShoot = burstContinuousShoot,
                hasHeatData = hasHeat,
                heatMax = heatMax,
                heatPerShot = heatPerShot,
                heatCoolingMultiplier = heatCoolingMultiplier,
                heatCoolingDelayMs = heatCoolingDelayMs,
                heatOverHeatTimeMs = heatOverHeatTimeMs,
                heatMinInaccuracy = heatMinInaccuracy,
                heatMaxInaccuracy = heatMaxInaccuracy,
                heatMinRpmModifier = heatMinRpmModifier,
                heatMaxRpmModifier = heatMaxRpmModifier,
                crawlRecoilMultiplier = crawlRecoilMultiplier,
                isReloadInfinite = isInfinite,
                reloadType = reloadType,
                scriptId = scriptId,
                scriptParams = scriptParams,
                meleeData = meleeData,
                moveSpeedBase = moveSpeedBase,
                moveSpeedAim = moveSpeedAim,
                moveSpeedReload = moveSpeedReload,
                hurtBobTweakMultiplier = hurtBobTweakMultiplier,
                bulletData = bulletCombatData,
                recoilPush = recoilPush,
            )
        }
    }
}

public enum class BoltType {
    OPEN_BOLT,
    CLOSED_BOLT,
    MANUAL_ACTION,
}

public class GunMeleeCombatData(
    public val cooldown: Float,
    /** 枪械自身的近战延伸距离，与 default/配件 的距离做加和。 */
    public val distance: Float,
    public val defaultMeleeData: GunDefaultMeleeCombatData?,
)

public class GunDefaultMeleeCombatData(
    public val animationType: String,
    public val prepTime: Float,
    public val cooldown: Float,
    public val damage: Float,
    public val distance: Float,
    public val rangeAngle: Float,
    public val knockback: Float,
)

public class AttachmentMeleeCombatData(
    public val prepTime: Float,
    public val cooldown: Float,
    public val damage: Float,
    public val distance: Float,
    public val rangeAngle: Float,
    public val knockback: Float,
    public val effects: List<MeleeEffectCombatData> = emptyList(),
) {
    public companion object {
        internal fun fromRawJson(raw: JsonObject): AttachmentMeleeCombatData? {
            val melee = raw.safeGetObject("melee") ?: return null
            return AttachmentMeleeCombatData(
                // 默认值对齐上游 attachment/MeleeData：prep=0.1、distance=1、range_angle=30、
                // cooldown=0、damage=0、knockback=0
                prepTime = melee.getAsJsonPrimitive("prep")?.asFloat ?: 0.1f,
                cooldown = melee.getAsJsonPrimitive("cooldown")?.asFloat ?: 0.0f,
                damage = melee.getAsJsonPrimitive("damage")?.asFloat ?: 0.0f,
                distance = melee.getAsJsonPrimitive("distance")?.asFloat ?: 1.0f,
                rangeAngle = melee.getAsJsonPrimitive("range_angle")?.asFloat ?: 30.0f,
                knockback = melee.getAsJsonPrimitive("knockback")?.asFloat ?: 0.0f,
                effects = melee.get("effects")
                    ?.takeIf { it.isJsonArray }
                    ?.asJsonArray
                    ?.mapNotNull { element ->
                        val obj = element.takeIf(JsonElement::isJsonObject)?.asJsonObject
                            ?: return@mapNotNull null
                        MeleeEffectCombatData.fromRawJson(obj)
                    }
                    ?: emptyList(),
            )
        }
    }
}

/**
 * 近战命中后施加的单条效果（对齐上游 attachment/MeleeData.effects 的 EffectData）。
 * 默认包字段为 id/time/amplifier/hide_particles；兼容第三方包的 effect/duration 别名。
 */
public class MeleeEffectCombatData(
    /** 药水效果注册名，解析失败时为 null（消费端跳过） */
    public val effectId: ResourceLocation?,
    /** 效果时长，单位：秒（施加时乘以 20 转为 tick） */
    public val durationSeconds: Float,
    /** 效果等级 */
    public val amplifier: Int,
    /** 对齐上游 EffectData.hide_particles，原样作为粒子显示参数 */
    public val hideParticles: Boolean,
) {
    public companion object {
        internal fun fromRawJson(raw: JsonObject): MeleeEffectCombatData? {
            // 默认包字段是 id；effect 为兼容别名
            val idText = raw.getAsJsonPrimitive("id")?.asString
                ?: raw.getAsJsonPrimitive("effect")?.asString
            val effectId = idText?.let { runCatching { ResourceLocation(it) }.getOrNull() }
                ?: return null
            return MeleeEffectCombatData(
                effectId = effectId,
                // 默认包字段是 time（秒）；duration 是第三方包兼容别名
                durationSeconds = raw.getAsJsonPrimitive("time")?.asInt?.toFloat()
                    ?: raw.getAsJsonPrimitive("duration")?.asFloat
                    ?: 0f,
                amplifier = raw.getAsJsonPrimitive("amplifier")?.asInt ?: 0,
                hideParticles = raw.getAsJsonPrimitive("hide_particles")?.asBoolean ?: false,
            )
        }
    }
}

public data class ExplosionData(
    val explode: Boolean,
    val radius: Float,
    val damage: Float,
    val knockback: Boolean,
    val destroyBlock: Boolean,
    val delay: Float
)

public data class DistanceDamagePoint(
    val distance: Float,
    val damage: Float,
)

public data class BulletDamageSplit(
    val normalDamage: Float,
    val armorPiercingDamage: Float,
)

public class BulletExtraDamageData(
    public val armorIgnore: Float,
    public val headShotMultiplier: Float,
    public val damageAdjust: List<DistanceDamagePoint>,
) {
    public fun resolveDamage(distance: Double, fallbackDamage: Float): Float {
        if (damageAdjust.isEmpty()) {
            return fallbackDamage
        }
        for (pair in damageAdjust) {
            if (distance < pair.distance || pair.distance.isInfinite()) {
                return pair.damage
            }
        }
        return damageAdjust.last().damage
    }

    public fun splitDamage(totalDamage: Float, armorIgnoreRatio: Float = armorIgnore): BulletDamageSplit {
        val clampedRatio = armorIgnoreRatio.coerceIn(0.0f, 1.0f)
        val armorPiercingDamage = (totalDamage * clampedRatio).coerceAtLeast(0.0f)
        val normalDamage = (totalDamage - armorPiercingDamage).coerceAtLeast(0.0f)
        return BulletDamageSplit(normalDamage = normalDamage, armorPiercingDamage = armorPiercingDamage)
    }
}

public class BulletCombatData(
    /** 基础伤害 */
    public val damage: Float,
    /** 速度（m/s 概念值，启动时除以 20 成 tick 速度） */
    public val speed: Float,
    /** 每 tick 重力加速度 */
    public val gravity: Float,
    /** 空气阻力系数 */
    public val friction: Float,
    /** 穿透次数 */
    public val pierce: Int,
    /** 子弹存活时间（秒），会乘以 20 变 tick */
    public val lifeSecond: Float,
    /** 每次射击产生的弹丸数（霰弹>1） */
    public val bulletAmount: Int,
    /** 击退值 */
    public val knockback: Float,
    /** 曳光弹间隔，-1 表示无曳光弹 */
    public val tracerCountInterval: Int,
    /** 是否点燃目标实体 */
    public val igniteEntity: Boolean,
    /** 点燃实体持续时间（tick-概念，上游是秒） */
    public val igniteEntityTime: Int,
    /** 是否点燃方块 */
    public val igniteBlock: Boolean,
    /** 额外伤害数据：距离伤害曲线 / 爆头倍率 / 穿甲比例 */
    public val extraDamageData: BulletExtraDamageData? = null,
    /** 爆炸属性 */
    public val explosionData: ExplosionData? = null,
) {
    /** 是否有曳光弹 */
    public fun hasTracerAmmo(): Boolean = tracerCountInterval >= 0

    /** 计算每 tick 飞行速度：speed / 20，与上游 processedSpeed 一致 */
    public fun getProcessedSpeed(): Float = (speed / 20.0f).coerceAtLeast(0.0f)

    /** 计算子弹生存 tick 数 */
    public fun getLifeTicks(): Int = (lifeSecond * 20).toInt().coerceAtLeast(1)

    public companion object {
        /**
         * m/s 概念值 → 每 tick 飞行速度：先乘全局弹速倍率，再 /20，下限 0.1。
         * 对齐上游 `shootOnce`：speed（已叠加 fire_mode 差值并 eval 配件 modifier，m/s）
         * 先乘 `GLOBAL_BULLET_SPEED_MODIFIER`，再除以 20。
         */
        @JvmStatic
        public fun toProcessedSpeed(speedPerSecond: Float, globalSpeedMultiplier: Float): Float =
            (speedPerSecond * globalSpeedMultiplier / 20.0f).coerceAtLeast(0.1f)
    }
}

/**
 * 射击后的物理推进数据。对齐上游 GunRecoilPushData：
 * 四态强度（地面/空中/潜行/趴下）、是否按弹丸数叠加、弹丸倍率，最终 clamp 到 0..4。
 */
public class GunRecoilPushData(
    private val groundStrength: Double = 0.0,
    private val airStrength: Double = 0.0,
    private val sneakStrength: Double? = null,
    private val crawlStrength: Double? = null,
    public val perProjectile: Boolean = false,
    private val projectileMultiplier: Double = 1.0,
) {
    public fun getGroundStrength(): Double = clampStrength(groundStrength)

    public fun getAirStrength(): Double = clampStrength(airStrength)

    public fun getSneakStrength(): Double = clampStrength(sneakStrength ?: groundStrength)

    public fun getCrawlStrength(): Double = clampStrength(crawlStrength ?: groundStrength)

    public fun getProjectileMultiplier(): Double = projectileMultiplier.coerceAtLeast(0.0)

    /**
     * 对齐上游 getFinalStrength(onGround, sneaking, crawling, bulletAmount)。
     * 顺序：空中 → 趴下 → 潜行 → 地面；per_projectile 时乘 max(bulletAmount, 1) * projectile_multiplier。
     */
    public fun getFinalStrength(onGround: Boolean, sneaking: Boolean, crawling: Boolean, bulletAmount: Int): Double {
        var strength = when {
            !onGround -> getAirStrength()
            crawling -> getCrawlStrength()
            sneaking -> getSneakStrength()
            else -> getGroundStrength()
        }
        if (perProjectile) {
            strength *= maxOf(bulletAmount, 1) * getProjectileMultiplier()
        }
        return clampStrength(strength)
    }

    public companion object {
        public const val MAX_RECOIL_PUSH_STRENGTH: Double = 4.0

        @JvmStatic
        public fun fromJson(json: JsonObject): GunRecoilPushData = GunRecoilPushData(
            groundStrength = json.doubleOr("ground_strength", 0.0),
            airStrength = json.doubleOr("air_strength", 0.0),
            sneakStrength = json.nullableDoubleOr("sneak_strength"),
            crawlStrength = json.nullableDoubleOr("crawl_strength"),
            perProjectile = json.get("per_projectile")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
            projectileMultiplier = json.doubleOr("projectile_multiplier", 1.0),
        )

        private fun clampStrength(strength: Double): Double =
            strength.coerceIn(0.0, MAX_RECOIL_PUSH_STRENGTH)

        private fun JsonObject.doubleOr(key: String, fallback: Double): Double =
            get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble ?: fallback

        private fun JsonObject.nullableDoubleOr(key: String): Double? =
            get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
    }
}
