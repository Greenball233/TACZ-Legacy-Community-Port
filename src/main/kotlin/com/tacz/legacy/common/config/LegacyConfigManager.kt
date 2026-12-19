package com.tacz.legacy.common.config

import com.tacz.legacy.TACZLegacy
import net.minecraftforge.common.config.Configuration
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent
import net.minecraftforge.fml.relauncher.Side
import java.io.File

/**
 * 上游 data tag `tacz:interact_key/whitelist` 的 tacz 条目内建默认集。
 * 1.12 没有 block tag 引用语法；服务端可用 `tacz-server.cfg` 的
 * InteractKeyWhitelistBlocks 覆盖，或用黑名单关闭个别方块。
 */
internal val DEFAULT_INTERACT_KEY_WHITELIST_BLOCKS: List<String> = listOf(
    "tacz:gun_smith_table",
    "tacz:workbench_a",
    "tacz:workbench_b",
    "tacz:workbench_c",
    "tacz:statue",
    "tacz:ammo_storage",
    "tacz:ammo_storage_gold",
    "tacz:ammo_storage_diamond",
    "tacz:gun_display_case",
    "tacz:gun_pegboard",
    "tacz:glow_gun_pegboard",
)

/** 出厂/空配置回退到内建默认集（老版本配置文件里是空列表，也一并升级）。 */
internal fun resolveInteractKeyWhitelistBlocks(configured: List<String>): List<String> =
    configured.ifEmpty { DEFAULT_INTERACT_KEY_WHITELIST_BLOCKS }

internal data class PreloadConfigValues(
    var defaultPackDebug: Boolean = false,
)

internal data class CommonConfigValues(
    var defaultGunFireSoundDistance: Int = 64,
    var defaultGunSilenceSoundDistance: Int = 16,
    var defaultGunOtherSoundDistance: Int = 16,
    var creativePlayerConsumeAmmo: Boolean = true,
    var autoReloadWhenRespawn: Boolean = false,
    var explosiveAmmoDestroysBlock: Boolean = true,
    var explosiveAmmoFire: Boolean = false,
    var explosiveAmmoKnockBack: Boolean = false,
    var explosiveAmmoVisibleDistance: Int = 192,
    var waterFriction: Double = 0.4,
    var passThroughBlocks: List<String> = emptyList(),
    var destroyGlass: Boolean = true,
    var igniteBlock: Boolean = true,
    var igniteEntity: Boolean = true,
    var globalBulletSpeedModifier: Double = 2.0,
    var legacyDefaultPackDebug: Boolean = false,
    var targetSoundDistance: Int = 128,
    var serverHitboxOffset: Double = 3.0,
    var serverHitboxLatencyFix: Boolean = true,
    var serverHitboxLatencyMaxSaveMs: Double = 1000.0,
)

internal data class ClientConfigValues(
    var holdToAim: Boolean = true,
    var holdToCrawl: Boolean = true,
    var autoReload: Boolean = false,
    var enableLaserFadeOut: Boolean = true,
    var gunLodRenderDistance: Int = 0,
    var bulletHoleParticleLife: Int = 400,
    var bulletHoleParticleFadeThreshold: Double = 0.98,
    var crosshairType: String = "DOT_1",
    var hitMarkerStartPosition: Double = 4.0,
    var headShotDebugHitbox: Boolean = false,
    var gunHudEnable: Boolean = true,
    var killAmountEnable: Boolean = true,
    var killAmountDurationSecond: Double = 3.0,
    var targetRenderDistance: Int = 128,
    var firstPersonBulletTracerEnable: Boolean = true,
    var disableInteractHudText: Boolean = false,
    var autoSelectGunSmithTableFilter: Boolean = true,
    var damageCounterResetTime: Int = 2000,
    var killFeedEnable: Boolean = true,
    var killFeedDurationSecond: Double = 5.0,
    var killFeedMaxEntries: Int = 5,
    var killFeedPvpKill: Boolean = true,
    var killFeedPvpKilled: Boolean = true,
    var killFeedBossKill: Boolean = false,
    var killFeedMultiKill: Boolean = false,
    var killFeedKilledByMob: Boolean = false,
    var disableMovementAttributeFov: Boolean = true,
    var enableTaczIdInTooltip: Boolean = true,
    var blockEntityTranslucent: Boolean = false,
    var screenDistanceCoefficient: Double = 1.33,
    var zoomSensitivityBaseMultiplier: Double = 1.0,
    /** DATA-16：持枪第一人称原版受伤倾斜倍率（上游 GunHurtBobMultiplier，0 禁用、1 原版）。 */
    var gunHurtBobMultiplier: Float = 0.1f,
    /** 相机后坐开关，便于 A/B 对比后坐改动。 */
    var enableCameraRecoil: Boolean = true,
    var enableOcularInflate: Boolean = true,
    var ocularInflate: Double = 0.0005,
    var vboDebugOverlayEnable: Boolean = false,
    var renderMuzzleSmoke: Boolean = true,
    var hitParticleEnable: Boolean = true,
    var hitExtraParticleEnable: Boolean = true,
    var hitParticleMaxDistance: Int = 64,
    var experimentalScopeLens: Boolean = true,
    var scopeThermalEnable: Boolean = true,
    var scopeRenderMode: String = "auto",
    /** 创造栏 TaCZ 标签页左侧按枪包分组过滤的侧栏。 */
    var renderCreativePackSidebar: Boolean = true,
    /** 第三人称玩家动画总开关：关闭后回退原生静态姿势。 */
    var thirdPersonAnimationEnable: Boolean = true,
    /** 左手持械时动画是否做镜像处理。 */
    var leftHandMirrorAnimation: Boolean = true,
    /** 第三人称是否在副手/快捷栏位置渲染挂身枪。 */
    var thirdPersonOffhandHotbarGunRender: Boolean = true,
)

internal data class ServerConfigValues(
    var interactKeyWhitelistBlocks: List<String> = emptyList(),
    var interactKeyWhitelistEntities: List<String> = emptyList(),
    var interactKeyBlacklistBlocks: List<String> = emptyList(),
    var interactKeyBlacklistEntities: List<String> = emptyList(),
    var enableTableFilter: Boolean = true,
    var serverShootNetworkCheck: Boolean = true,
    var serverShootNetworkTimeout: Int = 600,
    var serverShootCooldownCheck: Boolean = true,
    var damageBaseMultiplier: Double = 1.0,
    var armorIgnoreBaseMultiplier: Double = 1.0,
    var headShotBaseMultiplier: Double = 1.0,
    var weightSpeedMultiplier: Double = 0.015,
    var headShotAabb: List<String> = emptyList(),
    var ammoBoxStackSize: Int = 3,
    var enableCrawl: Boolean = true,
    var enableCrawlWithoutGun: Boolean = true,
    var crawlMaxUpAngle: Double = 45.0,
    var crawlMaxDownAngle: Double = 30.0,
    var chunkLoaderLimitPerPlayer: Int = 3,
    var bossKillEntities: List<String> = emptyList(),
    var gunPegboardWhitelistItems: List<String> = emptyList(),
    var gunPegboardBlacklistItems: List<String> = emptyList(),
    var multiKillWindowSecond: Double = 5.0,
    var eliteMaxHealth: Int = 56,
    var eliteDamageReduction: Double = 0.65,
    var eliteArmor: Int = 12,
    var eliteArmorToughness: Int = 2,
    var eliteHeadShotCap: Double = 1.4,
    var eliteExplosionResistance: Double = 0.60,
    var mobKiteMinRange: Double = 3.0,
    var mobKiteMaxRange: Double = 12.0,
    var mobStrafeSpeed: Double = 0.8,
    var mobStrafeSwitchTicks: Int = 14,
    var mobRetreatSpeed: Double = 1.0,
    /** 全自动怪物射速倍率：0.75 = 射速压到 75%（间隔相应拉长）；1.0 = 按枪原生 RPM。 */
    var mobAutoFireRate: Double = 0.75,
)

internal enum class ServerToggleKey(
    internal val translationKey: String,
) {
    DEFAULT_TABLE_LIMIT("commands.tacz.config.default_table_limit"),
    SERVER_SHOOT_NETWORK_CHECK("commands.tacz.config.server_shoot_network_check"),
    SERVER_SHOOT_COOLDOWN_CHECK("commands.tacz.config.server_shoot_cooldown_check"),
}

internal object LegacyConfigManager {
    internal const val CONFIG_SUBDIR: String = "tacz"
    internal const val PRELOAD_FILE_NAME: String = "tacz-pre.cfg"
    internal const val COMMON_FILE_NAME: String = "tacz-common.cfg"
    internal const val CLIENT_FILE_NAME: String = "tacz-client.cfg"
    internal const val SERVER_FILE_NAME: String = "tacz-server.cfg"

    internal val preload: PreloadConfigValues = PreloadConfigValues()
    internal val common: CommonConfigValues = CommonConfigValues()
    internal val client: ClientConfigValues = ClientConfigValues()
    internal val server: ServerConfigValues = ServerConfigValues()

    private var baseConfigDirectory: File? = null
    private var modConfigDirectory: File? = null
    private var gameDirectory: File? = null
    private var lastLoadedSide: Side = Side.SERVER

    private var preloadConfig: Configuration? = null
    private var commonConfig: Configuration? = null
    private var clientConfig: Configuration? = null
    private var serverConfig: Configuration? = null

    internal fun loadPreloadConfig(configDirectory: File): Unit {
        baseConfigDirectory = configDirectory
        modConfigDirectory = File(configDirectory, CONFIG_SUBDIR).apply { mkdirs() }
        val cfg = Configuration(File(modConfigDirectory, PRELOAD_FILE_NAME))
        preloadConfig = cfg
        try {
            cfg.load()
            cfg.addCustomCategoryComment(
                "gunpack",
                "When enabled, the mod will not try to overwrite the default pack under .minecraft/tacz.\n" +
                    "Since 1.0.4, the overwriting only runs when the client or dedicated server starts."
            )
            preload.defaultPackDebug = cfg.getBoolean(
                "DefaultPackDebug",
                "gunpack",
                false,
                "When enabled, the default exported gun pack will not be overwritten.",
            )
        } finally {
            if (cfg.hasChanged()) {
                cfg.save()
            }
        }
    }

    internal fun loadMainConfigs(event: FMLPreInitializationEvent): Unit {
        val configDir = modConfigDirectory ?: File(event.modConfigurationDirectory, CONFIG_SUBDIR).apply { mkdirs() }
        modConfigDirectory = configDir
        baseConfigDirectory = event.modConfigurationDirectory
        gameDirectory = event.modConfigurationDirectory.parentFile
        lastLoadedSide = event.side

        loadCommonConfig(Configuration(File(configDir, COMMON_FILE_NAME)))
        loadClientConfig(Configuration(File(configDir, CLIENT_FILE_NAME)), event.side)
        loadServerConfig(Configuration(File(configDir, SERVER_FILE_NAME)))
        syncDerivedViews()
    }

    internal fun reloadAll(): Unit {
        val baseDir = baseConfigDirectory ?: return
        loadPreloadConfig(baseDir)
        loadCommonConfig(Configuration(File(requireNotNull(modConfigDirectory), COMMON_FILE_NAME)))
        loadClientConfig(Configuration(File(requireNotNull(modConfigDirectory), CLIENT_FILE_NAME)), lastLoadedSide)
        loadServerConfig(Configuration(File(requireNotNull(modConfigDirectory), SERVER_FILE_NAME)))
        syncDerivedViews()
    }

    internal fun shouldOverwriteDefaultPack(): Boolean = !preload.defaultPackDebug

    internal fun setOverwriteEnabled(enabled: Boolean): Unit {
        preload.defaultPackDebug = !enabled
        val cfg = preloadConfig ?: return
        cfg.get("gunpack", "DefaultPackDebug", false).set(!enabled)
        cfg.save()
    }

    internal fun applyServerToggle(key: ServerToggleKey, enabled: Boolean): Unit {
        when (key) {
            ServerToggleKey.DEFAULT_TABLE_LIMIT -> server.enableTableFilter = enabled
            ServerToggleKey.SERVER_SHOOT_NETWORK_CHECK -> server.serverShootNetworkCheck = enabled
            ServerToggleKey.SERVER_SHOOT_COOLDOWN_CHECK -> server.serverShootCooldownCheck = enabled
        }
        val cfg = serverConfig ?: return
        when (key) {
            ServerToggleKey.DEFAULT_TABLE_LIMIT -> cfg.get("misc", "EnableDefaultGunSmithTableFilter", true).set(enabled)
            ServerToggleKey.SERVER_SHOOT_NETWORK_CHECK -> cfg.get("misc", "ServerShootNetworkCheck", true).set(enabled)
            ServerToggleKey.SERVER_SHOOT_COOLDOWN_CHECK -> cfg.get("misc", "ServerShootCooldownCheck", true).set(enabled)
        }
        cfg.save()
    }

    internal fun getModConfigDirectory(): File? = modConfigDirectory

    /**
     * 把单个客户端配置项回写 tacz-client.cfg 并落盘。
     *
     * 供游戏内设置界面调用：界面先经条目访问器更新 data class（即时生效），再走这里持久化。
     * 仅处理客户端配置；common / server 项不进设置界面。
     */
    internal fun writeClientEntry(cfgGroup: String, key: String, value: Any): Unit {
        val cfg = clientConfig ?: return
        when (value) {
            is Boolean -> cfg.get(cfgGroup, key, false).set(value)
            is Int -> cfg.get(cfgGroup, key, 0).set(value)
            is Float -> cfg.get(cfgGroup, key, 0.0).set(value.toDouble())
            is Double -> cfg.get(cfgGroup, key, 0.0).set(value)
            is String -> cfg.get(cfgGroup, key, "").set(value)
            else -> return
        }
        cfg.save()
    }

    internal fun getGameDirectory(): File? = gameDirectory

    @JvmStatic
    fun isLaserFadeOutEnabledForJava(): Boolean = client.enableLaserFadeOut

    @JvmStatic
    fun isLeftHandMirrorEnabledForJava(): Boolean = client.leftHandMirrorAnimation

    @JvmStatic
    fun isOcularInflateEnabledForJava(): Boolean = client.enableOcularInflate
    @JvmStatic
    fun getOcularInflateForJava(): Float = client.ocularInflate.toFloat()

    @JvmStatic
    fun isExperimentalScopeLensEnabledForJava(): Boolean = client.experimentalScopeLens

    @JvmStatic
    fun isScopeThermalEnabledForJava(): Boolean = client.scopeThermalEnable

    @JvmStatic
    fun getScopeRenderModeForJava(): String = client.scopeRenderMode

    private fun loadCommonConfig(cfg: Configuration): Unit {
        commonConfig = cfg
        try {
            cfg.load()
            common.defaultGunFireSoundDistance = cfg.getInt(
                "DefaultGunFireSoundDistance", "gun", 64, 0, Int.MAX_VALUE,
                "The default fire sound range (block)."
            )
            common.defaultGunSilenceSoundDistance = cfg.getInt(
                "DefaultGunSilenceSoundDistance", "gun", 16, 0, Int.MAX_VALUE,
                "The silencer default fire sound range (block)."
            )
            common.defaultGunOtherSoundDistance = cfg.getInt(
                "DefaultGunOtherSoundDistance", "gun", 16, 0, Int.MAX_VALUE,
                "The range (block) of other gun sounds, reloading sounds, etc."
            )
            common.creativePlayerConsumeAmmo = cfg.getBoolean(
                "CreativePlayerConsumeAmmo", "gun", true,
                "Whether or not the player will consume ammo in creative mode."
            )
            common.autoReloadWhenRespawn = cfg.getBoolean(
                "AutoReloadWhenRespawn", "gun", false,
                "Auto reload all guns in the player inventory after respawn."
            )

            common.explosiveAmmoDestroysBlock = cfg.getBoolean(
                "ExplosiveAmmoDestroysBlock", "ammo", true,
                "Warning: Ammo with explosive properties can break blocks."
            )
            common.explosiveAmmoFire = cfg.getBoolean(
                "ExplosiveAmmoFire", "ammo", false,
                "Warning: Ammo with explosive properties can set surroundings on fire."
            )
            common.explosiveAmmoKnockBack = cfg.getBoolean(
                "ExplosiveAmmoKnockBack", "ammo", false,
                "Ammo with explosive properties can add knockback effect."
            )
            common.explosiveAmmoVisibleDistance = cfg.getInt(
                "ExplosiveAmmoVisibleDistance", "ammo", 192, 0, Int.MAX_VALUE,
                "The distance at which the explosion effect can be seen."
            )
            common.waterFriction = cfg.getFloat(
                "WaterFriction", "ammo", 0.4f, 0.0f, 0.9f,
                "Friction applied to bullets travelling through water. 0.4 matches upstream TACZ; " +
                    "lower values make bullets fly further under water (0.15 is roughly realistic)."
            ).toDouble()
            common.passThroughBlocks = cfg.getStringList(
                "PassThroughBlocks", "ammo", emptyArray(),
                "Those blocks that the ammo can pass through."
            ).toList()
            common.destroyGlass = cfg.getBoolean(
                "DestroyGlass", "ammo", true,
                "Whether a ammo can break glass."
            )
            common.igniteBlock = cfg.getBoolean(
                "IgniteBlock", "ammo", true,
                "Whether ammo can ignite blocks."
            )
            common.igniteEntity = cfg.getBoolean(
                "IgniteEntity", "ammo", true,
                "Whether ammo can ignite entities."
            )
            common.globalBulletSpeedModifier = cfg.getFloat(
                "GlobalBulletSpeedModifier", "ammo", 2.0f, 0.01f, 20.0f,
                "Global bullet speed modifier."
            ).toDouble()

            common.legacyDefaultPackDebug = cfg.getBoolean(
                "DefaultPackDebug", "other", false,
                "Deprecated: now move to .minecraft/tacz/tacz-pre.cfg or config/tacz/tacz-pre.cfg."
            )
            common.targetSoundDistance = cfg.getInt(
                "TargetSoundDistance", "other", 128, 0, Int.MAX_VALUE,
                "The farthest sound distance of the target, including minecarts type."
            )
            common.serverHitboxOffset = cfg.getFloat(
                "ServerHitboxOffset", "other", 3.0f, -1024.0f, 1024.0f,
                "DEV: Server hitbox offset."
            ).toDouble()
            common.serverHitboxLatencyFix = cfg.getBoolean(
                "ServerHitboxLatencyFix", "other", true,
                "Server hitbox latency fix."
            )
            common.serverHitboxLatencyMaxSaveMs = cfg.getFloat(
                "ServerHitboxLatencyMaxSaveMs", "other", 1000.0f, 250.0f, 60000.0f,
                "The maximum latency (in milliseconds) for the server hitbox latency fix saved."
            ).toDouble()
        } finally {
            if (cfg.hasChanged()) {
                cfg.save()
            }
        }
    }

    private fun loadClientConfig(cfg: Configuration, side: Side): Unit {
        clientConfig = cfg
        try {
            cfg.load()
            client.holdToAim = cfg.getBoolean("HoldToAim", "key", true, "Hold right mouse button to aim.")
            client.holdToCrawl = cfg.getBoolean("HoldToCrawl", "key", true, "Hold the crawl button to crawl.")
            client.autoReload = cfg.getBoolean("AutoReload", "key", false, "Try to reload automatically when the gun is empty.")

            client.enableLaserFadeOut = cfg.getBoolean("EnableLaserFadeOut", "render", true, "Apply fade-out effect on the laser beam.")
            client.gunLodRenderDistance = cfg.getInt("GunLodRenderDistance", "render", 0, 0, Int.MAX_VALUE, "How far to display the LOD model, 0 means always display.")
            client.bulletHoleParticleLife = cfg.getInt("BulletHoleParticleLife", "render", 400, 0, Int.MAX_VALUE, "The existence time of bullet hole particles, in tick.")
            client.bulletHoleParticleFadeThreshold = cfg.getFloat("BulletHoleParticleFadeThreshold", "render", 0.98f, 0.0f, 1.0f, "The threshold for fading out when rendering bullet hole particles.").toDouble()
            client.crosshairType = cfg.getString("CrosshairType", "render", "DOT_1", "The crosshair when holding a gun.")
            client.hitMarkerStartPosition = cfg.getFloat("HitMarketStartPosition", "render", 4.0f, -1024.0f, 1024.0f, "The starting position of the hit marker.").toDouble()
            client.headShotDebugHitbox = cfg.getBoolean("HeadShotDebugHitbox", "render", false, "Whether or not to display the head shot hitbox.")
            client.gunHudEnable = cfg.getBoolean("GunHUDEnable", "render", true, "Whether or not to display the gun HUD.")
            client.killAmountEnable = cfg.getBoolean("KillAmountEnable", "render", true, "Whether or not to display the kill amount.")
            client.killAmountDurationSecond = cfg.getFloat("KillAmountDurationSecond", "render", 3.0f, 0.0f, 600.0f, "The duration of the kill amount, in second.").toDouble()
            client.targetRenderDistance = cfg.getInt("TargetRenderDistance", "render", 128, 0, Int.MAX_VALUE, "The farthest render distance of the target, including minecarts type.")
            client.firstPersonBulletTracerEnable = cfg.getBoolean("FirstPersonBulletTracerEnable", "render", true, "Whether or not to render first person bullet trail.")
            client.disableInteractHudText = cfg.getBoolean("DisableInteractHudText", "render", false, "Disable the interact HUD text in the center of the screen.")
            client.autoSelectGunSmithTableFilter = cfg.getBoolean("AutoSelectGunSmithTableFilter", "render", true, "Whether or not to automatically select the gun smith table's held item filter when opening it with a gun, attachment or ammo in main hand.")
            client.damageCounterResetTime = cfg.getInt("DamageCounterResetTime", "render", 2000, 10, Int.MAX_VALUE, "Max time the damage counter will reset.")
            client.killFeedEnable = cfg.getBoolean("KillFeedEnable", "render", true, "Whether or not to display the kill feed.")
            client.killFeedDurationSecond = cfg.getFloat("KillFeedDurationSecond", "render", 5.0f, 0.0f, 600.0f, "The duration a kill feed entry stays on screen, in second.").toDouble()
            client.killFeedMaxEntries = cfg.getInt("KillFeedMaxEntries", "render", 5, 1, 32, "The maximum number of kill feed entries shown at once.")
            client.killFeedPvpKill = cfg.getBoolean("KillFeedPvpKill", "render", true, "Show kill feed entries where you kill another player (PvP).")
            client.killFeedPvpKilled = cfg.getBoolean("KillFeedPvpKilled", "render", true, "Show kill feed entries where you are killed by another player (PvP).")
            client.killFeedBossKill = cfg.getBoolean("KillFeedBossKill", "render", false, "Show kill feed entries for killing bosses / elite mobs. Off by default.")
            client.killFeedMultiKill = cfg.getBoolean("KillFeedMultiKill", "render", false, "Show multi-kill / streak notifications. Off by default.")
            client.killFeedKilledByMob = cfg.getBoolean("KillFeedKilledByMob", "render", false, "Show kill feed entries where you are killed by a mob. Off by default.")
            client.disableMovementAttributeFov = cfg.getBoolean("DisableMovementAttributeFov", "render", true, "Disable the FOV effect from the movement speed attribute while holding a gun.")
            client.enableTaczIdInTooltip = cfg.getBoolean("EnableTaczIdInTooltip", "render", true, "Enable the display of the TACZ ID in the tooltip when advanced tooltip is enabled.")
            client.blockEntityTranslucent = cfg.getBoolean("EnableBlockEntityTranslucent", "render", false, "Enable translucent block-entity rendering.")

            client.screenDistanceCoefficient = cfg.getFloat("ScreenDistanceCoefficient", "Zoom", 1.33f, 0.0f, 3.0f, "Screen distance coefficient for zoom.").toDouble()
            client.zoomSensitivityBaseMultiplier = cfg.getFloat("ZoomSensitivityBaseMultiplier", "Zoom", 1.0f, 0.0f, 2.0f, "Zoom sensitivity base multiplier.").toDouble()
            client.gunHurtBobMultiplier = cfg.getFloat("GunHurtBobMultiplier", "render", 0.1f, 0.0f, 1.0f, "First-person vanilla hurt tilt multiplier while holding a gun in the main hand. 0 disables it, 1 preserves vanilla strength.")
            client.enableCameraRecoil = cfg.getBoolean("EnableCameraRecoil", "render", true, "Apply recoil to the player camera. Disable to A/B test recoil changes.")

            client.enableOcularInflate = cfg.getBoolean(
                "EnableOcularInflate", "render", true,
                "Try enabling this if you see flickering black spots when aiming through a scope. Expands ocular cubes during model baking to close small gaps. Reload client resources after changing this setting."
            )
            client.ocularInflate = cfg.getFloat(
                "OcularInflate", "render", 0.0005f, 0.0f, Float.MAX_VALUE,
                "Extra inflate added to ocular cubes in Bedrock model units. Requires EnableOcularInflate. Reload client resources after changing this setting."
            ).toDouble()
            client.vboDebugOverlayEnable = cfg.getBoolean(
                "VboDebugOverlayEnable", "render", false,
                "Show the VBO cache stats (hit/fallback/rebuild/VRAM) in the debug overlay. Only visible while the F3 debug screen is open. Off by default; for developers only."
            )
            client.renderMuzzleSmoke = cfg.getBoolean(
                "RenderMuzzleSmoke", "render", true,
                "Whether to render the muzzle smoke particles for RENEW-type guns."
            )
            client.hitParticleEnable = cfg.getBoolean(
                "HitParticleEnable", "render", true,
                "Whether to render bullet hole and block debris particles when a bullet hits a block."
            )
            client.hitExtraParticleEnable = cfg.getBoolean(
                "HitExtraParticleEnable", "render", true,
                "Whether to render the display-configured hit surface particles (hit_surface_particles)."
            )
            client.hitParticleMaxDistance = cfg.getInt(
                "HitParticleMaxDistance", "render", 64, 0, Int.MAX_VALUE,
                "Max distance (blocks) at which hit particles are rendered; 0 means always render."
            )
            client.experimentalScopeLens = cfg.getBoolean(
                "EnableExperimentalScopeLens", "render", true,
                "Enable the experimental scope lens screen-space post-processing (distortion, chromatic aberration, vignette, tint, night vision)."
            )
            client.scopeThermalEnable = cfg.getBoolean(
                "EnableScopeThermal", "render", true,
                "Allow the thermal-vision scope lens mode when the attachment lens config enables it."
            )
            client.scopeRenderMode = cfg.getString(
                "ScopeRenderMode", "render", "auto",
                "Scope lens render mode: auto (adaptive by GPU capability), full (full resolution), compat (half-resolution), off (disable the lens pass)."
            )
            client.renderCreativePackSidebar = cfg.getBoolean(
                "RenderCreativePackSidebar", "render", true,
                "Show the per-content-pack filter sidebar on TaCZ creative tabs. Disabling it also clears the pack filter and shows all items in the current tab."
            )
            client.thirdPersonAnimationEnable = cfg.getBoolean(
                "ThirdPersonAnimationEnable", "render", true,
                "Play the TaCZ player animations (aim, reload, crawl) in third person. Disable to fall back to the vanilla static pose."
            )
            client.leftHandMirrorAnimation = cfg.getBoolean(
                "LeftHandMirrorAnimation", "render", true,
                "Mirror the TaCZ animation when the gun is held in the left hand."
            )
            client.thirdPersonOffhandHotbarGunRender = cfg.getBoolean(
                "ThirdPersonOffhandHotbarGunRender", "render", true,
                "Render the held gun on the player's off-hand / hotbar position in third person."
            )
        } catch (t: Throwable) {
            TACZLegacy.logger.warn("Failed to load ${side.name.lowercase()} config, using defaults.", t)
        } finally {
            if (cfg.hasChanged()) {
                cfg.save()
            }
        }
    }

    private fun loadServerConfig(cfg: Configuration): Unit {
        serverConfig = cfg
        try {
            cfg.load()
            server.interactKeyWhitelistBlocks = resolveInteractKeyWhitelistBlocks(
                cfg.getStringList(
                    "InteractKeyWhitelistBlocks", "interact_key", emptyArray(),
                    "These whitelist blocks can be interacted with when the interact key is pressed."
                ).toList(),
            )
            server.interactKeyWhitelistEntities = cfg.getStringList(
                "InteractKeyWhitelistEntities", "interact_key", emptyArray(),
                "These whitelist entities can be interacted with when the interact key is pressed."
            ).toList()
            server.interactKeyBlacklistBlocks = cfg.getStringList(
                "InteractKeyBlacklistBlocks", "interact_key", emptyArray(),
                "These blacklist blocks cannot be interacted with when the interact key is pressed."
            ).toList()
            server.interactKeyBlacklistEntities = cfg.getStringList(
                "InteractKeyBlacklistEntities", "interact_key", emptyArray(),
                "These blacklist entities cannot be interacted with when the interact key is pressed."
            ).toList()

            server.damageBaseMultiplier = cfg.getFloat(
                "DamageBaseMultiplier", "base_multiplier", 1.0f, 0.0f, Float.MAX_VALUE,
                "All base damage numbers are multiplied by this factor."
            ).toDouble()
            server.armorIgnoreBaseMultiplier = cfg.getFloat(
                "ArmorIgnoreBaseMultiplier", "base_multiplier", 1.0f, 0.0f, Float.MAX_VALUE,
                "All armor ignore damage numbers are multiplied by this factor."
            ).toDouble()
            server.headShotBaseMultiplier = cfg.getFloat(
                "HeadShotBaseMultiplier", "base_multiplier", 1.0f, 0.0f, Float.MAX_VALUE,
                "All head shot damage numbers are multiplied by this factor."
            ).toDouble()
            server.weightSpeedMultiplier = cfg.getFloat(
                "WeightSpeedMultiplier", "base_multiplier", 0.015f, -1.0f, Float.MAX_VALUE,
                "Movement speed decrease per kg of weight."
            ).toDouble()

            server.headShotAabb = cfg.getStringList(
                "HeadShotAABB", "misc", emptyArray(),
                "The entity head hitbox during headshots. Format: modid:entity [x1, y1, z1, x2, y2, z2]"
            ).toList()
            server.ammoBoxStackSize = cfg.getInt(
                "AmmoBoxStackSize", "misc", 3, 1, Int.MAX_VALUE,
                "The maximum stack size of ammo that the ammo box can hold."
            )
            server.enableCrawl = cfg.getBoolean(
                "EnableCrawl", "misc", true,
                "Whether or not players are allowed to use the crawl feature."
            )
            server.enableCrawlWithoutGun = cfg.getBoolean(
                "EnableCrawlWithoutGun", "misc", true,
                "Allow crawling without holding a gun (upstream default true)."
            )
            server.crawlMaxUpAngle = cfg.getFloat(
                "CrawlMaxUpAngle", "misc", 45.0f, 0.0f, 90.0f,
                "Maximum upward look angle in degrees while crawling."
            ).toDouble()
            server.crawlMaxDownAngle = cfg.getFloat(
                "CrawlMaxDownAngle", "misc", 30.0f, 0.0f, 90.0f,
                "Maximum downward look angle in degrees while crawling."
            ).toDouble()
            server.chunkLoaderLimitPerPlayer = cfg.getInt(
                "ChunkLoaderLimitPerPlayer", "misc", 3, 0, Int.MAX_VALUE,
                "Maximum chunk loaders each player can place. 0 means unlimited."
            )
            server.bossKillEntities = cfg.getStringList(
                "BossKillEntities", "misc", emptyArray(),
                "Entities treated as bosses / elites for the kill feed boss category. Format: modid:entity"
            ).toList()
            server.gunPegboardWhitelistItems = cfg.getStringList(
                "GunPegboardWhitelistItems", "misc", emptyArray(),
                "Items allowed on pegboards; empty means allow all."
            ).toList()
            server.gunPegboardBlacklistItems = cfg.getStringList(
                "GunPegboardBlacklistItems", "misc", emptyArray(),
                "Items never allowed on pegboards."
            ).toList()
            server.multiKillWindowSecond = cfg.getFloat(
                "MultiKillWindowSecond", "misc", 5.0f, 1.0f, 60.0f,
                "Time window (seconds) in which consecutive kills by the same attacker count as a multi-kill."
            ).toDouble()

            server.eliteMaxHealth = cfg.getInt(
                "EliteMaxHealth", "mob", 56, 1, Int.MAX_VALUE,
                "Max health of the elite gun mob (head unit, 2 per heart)."
            )
            server.eliteDamageReduction = cfg.getFloat(
                "EliteDamageReduction", "mob", 0.65f, 0.05f, 1.0f,
                "Damage multiplier applied to every hit taken by the elite gun mob. 1.0 = no reduction, 0.65 = takes 65% damage."
            ).toDouble()
            server.eliteArmor = cfg.getInt(
                "EliteArmor", "mob", 12, 0, 30,
                "Base armor value of the elite gun mob (reduces non-piercing bullet damage)."
            )
            server.eliteArmorToughness = cfg.getInt(
                "EliteArmorToughness", "mob", 2, 0, 20,
                "Armor toughness of the elite gun mob, reducing armor wear from high-damage hits."
            )
            server.eliteHeadShotCap = cfg.getFloat(
                "EliteHeadShotCap", "mob", 1.4f, 1.0f, 5.0f,
                "Headshot multiplier cap for the elite gun mob; the gun pack multiplier is clamped to this value."
            ).toDouble()
            server.eliteExplosionResistance = cfg.getFloat(
                "EliteExplosionResistance", "mob", 0.60f, 0.0f, 1.0f,
                "Explosion damage multiplier for the elite gun mob. 1.0 = full explosion damage, 0.60 = takes 60%."
            ).toDouble()
            server.mobKiteMinRange = cfg.getFloat(
                "MobKiteMinRange", "mob", 3.0f, 0.5f, 15.0f,
                "Close-range retreat line (blocks): closer than this the gun mob backs off to keep distance."
            ).toDouble()
            server.mobKiteMaxRange = cfg.getFloat(
                "MobKiteMaxRange", "mob", 12.0f, 1.0f, 30.0f,
                "Engagement range ceiling (blocks): farther than this the gun mob advances to close in."
            ).toDouble()
            server.mobStrafeSpeed = cfg.getFloat(
                "MobStrafeSpeed", "mob", 0.8f, 0.1f, 2.0f,
                "Strafe sidestep speed factor while kiting."
            ).toDouble()
            server.mobStrafeSwitchTicks = cfg.getInt(
                "MobStrafeSwitchTicks", "mob", 14, 2, 100,
                "Ticks between strafe direction switches (20 ticks = 1 second)."
            )
            server.mobRetreatSpeed = cfg.getFloat(
                "MobRetreatSpeed", "mob", 1.0f, 0.1f, 2.0f,
                "Back-off speed factor when retreating from point-blank range."
            ).toDouble()
            server.mobAutoFireRate = cfg.getFloat(
                "MobAutoFireRate", "mob", 0.75f, 0.1f, 1.5f,
                "Full-auto gun mob fire-rate factor (0.75 = 75% of native RPM, longer interval). Semi-auto ignores this."
            ).toDouble()
            server.enableTableFilter = cfg.getBoolean(
                "EnableDefaultGunSmithTableFilter", "misc", true,
                "Enable the recipe limit of the default gunsmith table or not."
            )
            server.serverShootNetworkCheck = cfg.getBoolean(
                "ServerShootNetworkCheck", "misc", true,
                "Do server-side network checks while shooting or not."
            )
            server.serverShootNetworkTimeout = cfg.getInt(
                "ServerShootNetworkTimeout", "misc", 600, 100, 5000,
                "Server-side shoot timestamp tolerance in ms. Singleplayer/LAN auto-widens to >=2000ms; dedicated servers use this value (default 600)."
            )
            server.serverShootCooldownCheck = cfg.getBoolean(
                "ServerShootCooldownCheck", "misc", true,
                "Do server-side shoot cooldown checks or not."
            )
        } finally {
            if (cfg.hasChanged()) {
                cfg.save()
            }
        }
    }

    private fun syncDerivedViews(): Unit {
        HeadShotAabbConfigRead.reload(server.headShotAabb)
        BossKillConfigRead.reload(server.bossKillEntities)
        InteractKeyConfigRead.reload(
            blockWhitelist = server.interactKeyWhitelistBlocks,
            entityWhitelist = server.interactKeyWhitelistEntities,
            blockBlacklist = server.interactKeyBlacklistBlocks,
            entityBlacklist = server.interactKeyBlacklistEntities,
        )
        com.tacz.legacy.common.item.LegacyGunPegboardItemConfigRead.init()
    }
}
