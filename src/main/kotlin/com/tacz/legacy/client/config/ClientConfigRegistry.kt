package com.tacz.legacy.client.config

import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.client.renderer.crosshair.CrosshairType

/**
 * 客户端配置项注册表。
 *
 * 只登记 [LegacyConfigManager.client] 下的客户端项；common / server 配置不进设置界面，
 * 仍由服主直接编辑对应 cfg。条目经访问器读写 data class，持久化由配置管理器回写 tacz-client.cfg。
 *
 * 分组：按键 / 渲染 / 缩放 / HUD 播报 / 粒子 / 瞄具。cfg 节点分组名见 [ConfigEntry.cfgGroup]。
 */
internal object ClientConfigRegistry {

    private val client get() = LegacyConfigManager.client

    val entries: List<ConfigEntry<*>> = listOf(
        // ---- 按键 ----
        bool(ConfigCategory.KEY, "key", "HoldToAim", "config.tacz.client.key.hold_to_aim",
            { client.holdToAim }, { client.holdToAim = it }),
        bool(ConfigCategory.KEY, "key", "HoldToCrawl", "config.tacz.client.key.hold_to_crawl",
            { client.holdToCrawl }, { client.holdToCrawl = it }),
        bool(ConfigCategory.KEY, "key", "AutoReload", "config.tacz.client.key.auto_reload",
            { client.autoReload }, { client.autoReload = it }),

        // ---- 渲染 ----
        bool(ConfigCategory.RENDER, "render", "EnableLaserFadeOut", "config.tacz.client.render.laser_fadeout",
            { client.enableLaserFadeOut }, { client.enableLaserFadeOut = it }),
        int(ConfigCategory.RENDER, "render", "GunLodRenderDistance", "config.tacz.client.render.gun_lod_render_distance",
            0, Int.MAX_VALUE, { client.gunLodRenderDistance }, { client.gunLodRenderDistance = it }),
        dropdown(ConfigCategory.RENDER, "render", "CrosshairType", "config.tacz.client.render.crosshair_type",
            CrosshairType.values().map { it.name }, { client.crosshairType }, { client.crosshairType = it }),
        double(ConfigCategory.RENDER, "render", "HitMarketStartPosition", "config.tacz.client.render.hit_market_start_position",
            -1024.0, 1024.0, { client.hitMarkerStartPosition }, { client.hitMarkerStartPosition = it }),
        bool(ConfigCategory.RENDER, "render", "HeadShotDebugHitbox", "config.tacz.client.render.head_shot_debug_hitbox",
            { client.headShotDebugHitbox }, { client.headShotDebugHitbox = it }),
        bool(ConfigCategory.RENDER, "render", "GunHUDEnable", "config.tacz.client.render.gun_hud_enable",
            { client.gunHudEnable }, { client.gunHudEnable = it }),
        bool(ConfigCategory.RENDER, "render", "KillAmountEnable", "config.tacz.client.render.kill_amount_enable",
            { client.killAmountEnable }, { client.killAmountEnable = it }),
        double(ConfigCategory.RENDER, "render", "KillAmountDurationSecond", "config.tacz.client.render.kill_amount_duration_second",
            0.0, 600.0, { client.killAmountDurationSecond }, { client.killAmountDurationSecond = it }),
        int(ConfigCategory.RENDER, "render", "TargetRenderDistance", "config.tacz.client.render.target_render_distance",
            0, Int.MAX_VALUE, { client.targetRenderDistance }, { client.targetRenderDistance = it }),
        bool(ConfigCategory.RENDER, "render", "FirstPersonBulletTracerEnable", "config.tacz.client.render.first_person_bullet_tracer_enable",
            { client.firstPersonBulletTracerEnable }, { client.firstPersonBulletTracerEnable = it }),
        bool(ConfigCategory.RENDER, "render", "DisableInteractHudText", "config.tacz.client.render.disable_interact_hud_text",
            { client.disableInteractHudText }, { client.disableInteractHudText = it }),
        bool(ConfigCategory.RENDER, "render", "AutoSelectGunSmithTableFilter", "config.tacz.client.render.auto_select_gun_smith_table_filter",
            { client.autoSelectGunSmithTableFilter }, { client.autoSelectGunSmithTableFilter = it }),
        int(ConfigCategory.RENDER, "render", "DamageCounterResetTime", "config.tacz.client.render.damage_counter_reset_time",
            1, Int.MAX_VALUE, { client.damageCounterResetTime }, { client.damageCounterResetTime = it }),
        bool(ConfigCategory.RENDER, "render", "DisableMovementAttributeFov", "config.tacz.client.render.disable_movement_fov",
            { client.disableMovementAttributeFov }, { client.disableMovementAttributeFov = it }),
        bool(ConfigCategory.RENDER, "render", "EnableTaczIdInTooltip", "config.tacz.client.render.enable_tooltip_id",
            { client.enableTaczIdInTooltip }, { client.enableTaczIdInTooltip = it }),
        bool(ConfigCategory.RENDER, "render", "EnableBlockEntityTranslucent", "config.tacz.client.render.enable_translucent",
            { client.blockEntityTranslucent }, { client.blockEntityTranslucent = it }),
        double(ConfigCategory.RENDER, "render", "GunHurtBobMultiplier", "config.tacz.client.render.gun_hurt_bob_multiplier",
            0.0, 1.0, { client.gunHurtBobMultiplier.toDouble() }, { client.gunHurtBobMultiplier = it.toFloat() }),
        bool(ConfigCategory.RENDER, "render", "EnableCameraRecoil", "config.tacz.client.render.enable_camera_recoil",
            { client.enableCameraRecoil }, { client.enableCameraRecoil = it }),
        bool(ConfigCategory.RENDER, "render", "VboDebugOverlayEnable", "config.tacz.client.render.vbo_debug_overlay",
            { client.vboDebugOverlayEnable }, { client.vboDebugOverlayEnable = it }),
        bool(ConfigCategory.RENDER, "render", "RenderCreativePackSidebar", "config.tacz.client.render.creative_pack_sidebar",
            { client.renderCreativePackSidebar }, { client.renderCreativePackSidebar = it }),
        bool(ConfigCategory.RENDER, "render", "ThirdPersonAnimationEnable", "config.tacz.client.render.third_person_animation",
            { client.thirdPersonAnimationEnable }, { client.thirdPersonAnimationEnable = it }),
        bool(ConfigCategory.RENDER, "render", "LeftHandMirrorAnimation", "config.tacz.client.render.left_hand_mirror_animation",
            { client.leftHandMirrorAnimation }, { client.leftHandMirrorAnimation = it }),
        bool(ConfigCategory.RENDER, "render", "ThirdPersonOffhandHotbarGunRender", "config.tacz.client.render.third_person_offhand_hotbar_gun",
            { client.thirdPersonOffhandHotbarGunRender }, { client.thirdPersonOffhandHotbarGunRender = it }),

        // ---- HUD 播报 ----
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedEnable", "config.tacz.client.render.kill_feed_enable",
            { client.killFeedEnable }, { client.killFeedEnable = it }),
        double(ConfigCategory.HUD_FEED, "render", "KillFeedDurationSecond", "config.tacz.client.render.kill_feed_duration_second",
            0.0, 600.0, { client.killFeedDurationSecond }, { client.killFeedDurationSecond = it }),
        int(ConfigCategory.HUD_FEED, "render", "KillFeedMaxEntries", "config.tacz.client.render.kill_feed_max_entries",
            1, 32, { client.killFeedMaxEntries }, { client.killFeedMaxEntries = it }),
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedPvpKill", "config.tacz.client.render.kill_feed_pvp_kill",
            { client.killFeedPvpKill }, { client.killFeedPvpKill = it }),
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedPvpKilled", "config.tacz.client.render.kill_feed_pvp_killed",
            { client.killFeedPvpKilled }, { client.killFeedPvpKilled = it }),
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedBossKill", "config.tacz.client.render.kill_feed_boss_kill",
            { client.killFeedBossKill }, { client.killFeedBossKill = it }),
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedMultiKill", "config.tacz.client.render.kill_feed_multi_kill",
            { client.killFeedMultiKill }, { client.killFeedMultiKill = it }),
        bool(ConfigCategory.HUD_FEED, "render", "KillFeedKilledByMob", "config.tacz.client.render.kill_feed_killed_by_mob",
            { client.killFeedKilledByMob }, { client.killFeedKilledByMob = it }),

        // ---- 粒子 ----
        int(ConfigCategory.PARTICLE, "render", "BulletHoleParticleLife", "config.tacz.client.render.bullet_hole_particle_life",
            0, Int.MAX_VALUE, { client.bulletHoleParticleLife }, { client.bulletHoleParticleLife = it }),
        double(ConfigCategory.PARTICLE, "render", "BulletHoleParticleFadeThreshold", "config.tacz.client.render.bullet_hole_particle_fade_threshold",
            0.0, 1.0, { client.bulletHoleParticleFadeThreshold }, { client.bulletHoleParticleFadeThreshold = it }),
        bool(ConfigCategory.PARTICLE, "render", "RenderMuzzleSmoke", "config.tacz.client.render.render_muzzle_smoke",
            { client.renderMuzzleSmoke }, { client.renderMuzzleSmoke = it }),
        bool(ConfigCategory.PARTICLE, "render", "HitParticleEnable", "config.tacz.client.render.hit_particle_enable",
            { client.hitParticleEnable }, { client.hitParticleEnable = it }),
        bool(ConfigCategory.PARTICLE, "render", "HitExtraParticleEnable", "config.tacz.client.render.hit_extra_particle_enable",
            { client.hitExtraParticleEnable }, { client.hitExtraParticleEnable = it }),
        int(ConfigCategory.PARTICLE, "render", "HitParticleMaxDistance", "config.tacz.client.render.hit_particle_max_distance",
            0, Int.MAX_VALUE, { client.hitParticleMaxDistance }, { client.hitParticleMaxDistance = it }),

        // ---- 瞄具 ----
        bool(ConfigCategory.SCOPE, "render", "EnableExperimentalScopeLens", "config.tacz.client.render.experimental_scope_lens",
            { client.experimentalScopeLens }, { client.experimentalScopeLens = it }),
        bool(ConfigCategory.SCOPE, "render", "EnableScopeThermal", "config.tacz.client.render.scope_thermal_enable",
            { client.scopeThermalEnable }, { client.scopeThermalEnable = it }),
        dropdown(ConfigCategory.SCOPE, "render", "ScopeRenderMode", "config.tacz.client.render.scope_render_mode",
            listOf("auto", "full", "compat", "off"), { client.scopeRenderMode }, { client.scopeRenderMode = it }),
        bool(ConfigCategory.SCOPE, "render", "EnableOcularInflate", "config.tacz.client.render.enable_ocular_inflate",
            { client.enableOcularInflate }, { client.enableOcularInflate = it }),
        double(ConfigCategory.SCOPE, "render", "OcularInflate", "config.tacz.client.render.ocular_inflate",
            0.0, Double.MAX_VALUE, { client.ocularInflate }, { client.ocularInflate = it }),

        // ---- 缩放 ----
        double(ConfigCategory.ZOOM, "Zoom", "ScreenDistanceCoefficient", "config.tacz.client.zoom.screen_distance_coefficient",
            0.0, 3.0, { client.screenDistanceCoefficient }, { client.screenDistanceCoefficient = it }),
        double(ConfigCategory.ZOOM, "Zoom", "ZoomSensitivityBaseMultiplier", "config.tacz.client.zoom.zoom_sensitivity_base_multiplier",
            0.0, 2.0, { client.zoomSensitivityBaseMultiplier }, { client.zoomSensitivityBaseMultiplier = it }),
    )

    fun byCategory(category: ConfigCategory): List<ConfigEntry<*>> =
        entries.filter { it.category == category }

    private fun bool(
        category: ConfigCategory,
        cfgGroup: String,
        key: String,
        translationKey: String,
        getter: () -> Boolean,
        setter: (Boolean) -> Unit,
    ) = ConfigEntry(category, cfgGroup, key, ConfigControl.BOOL, translationKey, getter = getter, setter = setter)

    private fun int(
        category: ConfigCategory,
        cfgGroup: String,
        key: String,
        translationKey: String,
        min: Int,
        max: Int,
        getter: () -> Int,
        setter: (Int) -> Unit,
    ) = ConfigEntry(category, cfgGroup, key, ConfigControl.INT, translationKey, min, max, getter = getter, setter = setter)

    private fun double(
        category: ConfigCategory,
        cfgGroup: String,
        key: String,
        translationKey: String,
        min: Double,
        max: Double,
        getter: () -> Double,
        setter: (Double) -> Unit,
    ) = ConfigEntry(category, cfgGroup, key, ConfigControl.FLOAT, translationKey, min, max, getter = getter, setter = setter)

    private fun dropdown(
        category: ConfigCategory,
        cfgGroup: String,
        key: String,
        translationKey: String,
        options: List<String>,
        getter: () -> String,
        setter: (String) -> Unit,
    ) = ConfigEntry(category, cfgGroup, key, ConfigControl.DROPDOWN, translationKey, options = options, getter = getter, setter = setter)
}
