package com.tacz.legacy.common.entity.shooter

import com.tacz.legacy.api.DefaultAssets
import com.tacz.legacy.api.entity.ShootResult
import com.tacz.legacy.api.event.GunFireEvent
import com.tacz.legacy.api.event.GunFirePostEvent
import com.tacz.legacy.api.event.GunShootEvent
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.api.item.gun.FireMode
import com.tacz.legacy.common.entity.EntityKineticBullet
import com.tacz.legacy.common.firecontrol.FireControlSystem
import com.tacz.legacy.common.item.ModernKineticGunItem
import com.tacz.legacy.common.config.LegacyConfigManager
import com.tacz.legacy.common.network.TACZNetworkHandler
import com.tacz.legacy.common.network.message.event.ServerMessageGunFire
import com.tacz.legacy.common.network.message.event.ServerMessageGunFirePost
import com.tacz.legacy.common.network.message.event.ServerMessageGunShoot
import com.tacz.legacy.common.network.message.event.ServerMessageSyncBaseTimestamp
import com.tacz.legacy.common.resource.BoltType
import com.tacz.legacy.common.resource.BulletCombatData
import com.tacz.legacy.common.resource.GunCombatData
import com.tacz.legacy.common.resource.GunDataAccessor
import com.tacz.legacy.common.resource.LuaSafeCoerce
import com.tacz.legacy.common.resource.TACZGunSoundRouting
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import com.tacz.legacy.common.resource.TACZGunPropertyResolver
import com.tacz.legacy.common.resource.TACZGunPropertyResolver.collectAttachmentIds
import com.tacz.legacy.common.resource.TACZIgniteValue
import com.tacz.legacy.common.resource.TACZAttachmentModifierRegistry
import com.tacz.legacy.sound.SoundManager
import net.minecraft.entity.EntityLivingBase
import net.minecraft.entity.player.EntityPlayerMP
import net.minecraft.item.ItemStack
import net.minecraftforge.common.MinecraftForge
import com.tacz.legacy.api.entity.IGunOperator
import net.minecraftforge.fml.relauncher.Side
import net.minecraftforge.items.CapabilityItemHandler
import java.util.function.BooleanSupplier
import java.util.function.Supplier

/**
 * 服务端射击逻辑。与上游 TACZ LivingEntityShoot 行为一致。
 */
public class LivingEntityShoot(
    private val shooter: EntityLivingBase,
    private val data: ShooterDataHolder,
    private val draw: LivingEntityDrawGun,
) {
    public fun shoot(pitch: Supplier<Float>, yaw: Supplier<Float>, timestamp: Long): ShootResult {
        val supplier = data.currentGunItem ?: return ShootResult.NOT_DRAW
        val currentGunItem = supplier.get()
        val iGun = currentGunItem.item as? IGun ?: return ShootResult.NOT_GUN
        val gunId = iGun.getGunId(currentGunItem)
        val gunData = GunDataAccessor.getGunData(gunId) ?: return ShootResult.ID_NOT_EXIST

        // 射击冷却检查
        if (LegacyConfigManager.server.serverShootCooldownCheck) {
            val coolDown = getShootCoolDown(timestamp)
            if (coolDown == -1L) return ShootResult.UNKNOWN_FAIL
            if (coolDown > 0) return ShootResult.COOL_DOWN
        }

        // 网络时间戳校验
        if (LegacyConfigManager.server.serverShootNetworkCheck && shooter is EntityPlayerMP) {
            // 容忍窗口：单机/局域网主机（非专用服务器）放宽到至少 2000ms，
            // 避免重型整合包 TPS 低/卡顿/暂停时把正常玩家误判为时间戳异常（导致弹药"扣了又回"）。
            // 不能 instanceof IntegratedServer：该类在 dedicated 服务端 jar 被剥离，会抛 NoClassDefFoundError。
            val isLocalServer = !shooter.server.isDedicatedServer()
            val timeout = if (isLocalServer) {
                LegacyConfigManager.server.serverShootNetworkTimeout.coerceAtLeast(2000).toLong()
            } else {
                LegacyConfigManager.server.serverShootNetworkTimeout.toLong()
            }
            val now = System.currentTimeMillis()
            var alpha = now - data.baseTimestamp - timestamp
            val isFirstTimedShoot = data.shootTimestamp < 0L && data.lastShootTimestamp < 0L
            if (isFirstTimedShoot && (alpha < -timeout || alpha > timeout)) {
                data.baseTimestamp = now - timestamp
                alpha = now - data.baseTimestamp - timestamp
            }
            if (alpha < -timeout || alpha > timeout) {
                val nowMs = System.currentTimeMillis()
                // 抑制窗口：1.5 秒内最多发一次同步握手，防时间戳抖动期疯狂发包
                if (nowMs - data.lastSyncTimestamp >= 1500L) {
                    data.lastSyncTimestamp = nowMs
                    TACZNetworkHandler.sendToPlayer(ServerMessageSyncBaseTimestamp(), shooter)
                }
                // 无论是否发包，都返回 NETWORK_FAIL，让客户端回滚本地弹药
                return ShootResult.NETWORK_FAIL
            }
        }

        // 检查是否正在换弹
        if (data.reloadStateType.isReloading()) return ShootResult.IS_RELOADING
        // 检查是否在切枪
        if (draw.getDrawCoolDown() != 0L) return ShootResult.IS_DRAWING
        // 检查是否在拉栓
        if (data.isBolting) return ShootResult.IS_BOLTING
        // 疾跑中开火不再拦截，也不再修改疾跑状态。
        // 最早这里直接返回 IS_SPRINTING，与客户端"本地强清疾跑"的状态错位：客户端已经
        // 播了开火音效、扣了弹并发出 C2S，服务端又拒绝，玩家看到的就是"有反馈没有子弹"。
        // 之后改成"开枪即停跑"，副作用是按住左键会每 tick 抹一次疾跑标志，松手后必须
        // 重按 Ctrl 才能恢复冲刺。现在回归原生行为：疾跑与射击互不干扰。

        // 弹药检查
        val gunOperator = IGunOperator.fromLivingEntity(shooter)
        val needCheckAmmo = gunOperator.needCheckAmmo()
        val boltType = gunData.boltType
        val hasAmmoInBarrel = iGun.hasBulletInBarrel(currentGunItem) && boltType != BoltType.OPEN_BOLT
        val ammoCount = iGun.getCurrentAmmoCount(currentGunItem) + (if (hasAmmoInBarrel) 1 else 0)
        val useInventoryAmmo = iGun.useInventoryAmmo(currentGunItem)
        val hasInventoryAmmo = iGun.hasInventoryAmmo(shooter, currentGunItem, needCheckAmmo) || hasAmmoInBarrel

        val noAmmo = (useInventoryAmmo && !hasInventoryAmmo) || (!useInventoryAmmo && ammoCount < 1)
        if (noAmmo) return ShootResult.NO_AMMO

        // 过热检查
        if (gunData.hasHeatData && iGun.isOverheatLocked(currentGunItem)) return ShootResult.OVERHEATED

        // 膛内子弹检查（手动拉栓枪）
        if (boltType == BoltType.MANUAL_ACTION && !hasAmmoInBarrel) return ShootResult.NEED_BOLT

        // 闭膛上膛逻辑
        if (boltType == BoltType.CLOSED_BOLT && !hasAmmoInBarrel) {
            if (useInventoryAmmo) {
                consumeAmmoFromPlayer(currentGunItem, 1, needCheckAmmo)
            } else {
                iGun.reduceCurrentAmmoCount(currentGunItem)
            }
            iGun.setBulletInBarrel(currentGunItem, true)
        }

        val logicalSide = if (shooter.world.isRemote) Side.CLIENT else Side.SERVER
        val shootEvent = GunShootEvent(shooter, iGun.getGunId(currentGunItem), logicalSide)
        if (MinecraftForge.EVENT_BUS.post(shootEvent)) return ShootResult.FORGE_EVENT_CANCEL

        if (!shooter.world.isRemote) {
            TACZNetworkHandler.sendToTrackingEntity(ServerMessageGunShoot(shooter.entityId, iGun.getGunId(currentGunItem)), shooter)
        }

        data.lastShootTimestamp = data.shootTimestamp
        data.heatTimestamp = System.currentTimeMillis()
        data.shootTimestamp = timestamp

        // 检查是否有数据脚本
        val script = TACZGunScriptAPI.resolveScript(gunData)
        val shootFunc = script?.let { TACZGunScriptAPI.checkFunction(it, "shoot") }
        if (shootFunc != null) {
            // 脚本接管射击逻辑
            val api = TACZGunScriptAPI.create(shooter, data, currentGunItem, pitch, yaw)
            shootFunc.call(LuaSafeCoerce.coerce(api))
        } else {
            // 默认射击路径
            executeShoot(currentGunItem, iGun, gunData, pitch, yaw)
            handleShootHeat(currentGunItem, iGun, gunData)
        }

        return ShootResult.SUCCESS
    }

    /**
     * 每次射击后累积热量。与上游 TACZ ModernKineticGunScriptAPI.handleShootHeat 行为一致。
     */
    private fun handleShootHeat(gunItem: ItemStack, iGun: IGun, gunData: GunCombatData) {
        if (!gunData.hasHeatData) return
        val current = iGun.getHeatAmount(gunItem)
        val newHeat = (current + gunData.heatPerShot).coerceAtMost(gunData.heatMax)
        iGun.setHeatAmount(gunItem, newHeat)
        if (newHeat >= gunData.heatMax) {
            iGun.setOverheatLocked(gunItem, true)
        }
    }

    private fun executeShoot(
        gunItem: ItemStack,
        iGun: IGun,
        gunData: GunCombatData,
        pitch: Supplier<Float>,
        yaw: Supplier<Float>,
    ) {
        val fireMode = iGun.getFireMode(gunItem)
        if (fireMode == FireMode.BURST) {
            BurstFireTaskScheduler.addCycleTask(
                BooleanSupplier { performSingleFire(gunItem, iGun, gunData, pitch, yaw) },
                gunData.getBurstShootIntervalMs(),
                gunData.burstCount.coerceAtLeast(1),
            )
            return
        }

        performSingleFire(gunItem, iGun, gunData, pitch, yaw)
    }

    private fun performSingleFire(
        gunItem: ItemStack,
        iGun: IGun,
        gunData: GunCombatData,
        pitch: Supplier<Float>,
        yaw: Supplier<Float>,
    ): Boolean {
        if (shooter.isDead || shooter.heldItemMainhand !== gunItem || shooter.heldItemMainhand.isEmpty) {
            return false
        }

        val logicalSide = if (shooter.world.isRemote) Side.CLIENT else Side.SERVER
        val fireEvent = GunFireEvent(shooter, iGun.getGunId(gunItem), logicalSide)
        if (MinecraftForge.EVENT_BUS.post(fireEvent)) {
            return true
        }

        if (!shooter.world.isRemote) {
            TACZNetworkHandler.sendToTrackingEntity(ServerMessageGunFire(shooter.entityId, iGun.getGunId(gunItem)), shooter)
        }

        // 弹药消耗（bolt-type-aware）
        if (!reduceAmmoOnce(gunItem, iGun, gunData)) {
            return false
        }

        // 生成子弹实体
        if (!shooter.world.isRemote) {
            val bulletData = gunData.bulletData
            val fireMode = iGun.getFireMode(gunItem)
            val fireModeAdjust = gunData.fireModeAdjusts[fireMode]
            val gunId = iGun.getGunId(gunItem)
            val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
            val attachmentModifiers = TACZGunPropertyResolver.collectAttachmentModifiers(gunItem, iGun)
            val gunDisplayId = TACZGunPackPresentation.resolveGunDisplayId(snapshot, gunId) ?: DefaultAssets.DEFAULT_GUN_DISPLAY_ID
            val nearbySoundProfile = TACZGunSoundRouting.resolveNearbyFireSoundProfile(gunItem)
            val ammoId = gunData.ammoId ?: DefaultAssets.EMPTY_AMMO_ID

            if (nearbySoundProfile.soundDistance > 0) {
                val soundKey = if (nearbySoundProfile.useSilenceSound) {
                    SoundManager.SILENCE_3P_SOUND
                } else {
                    SoundManager.SHOOT_3P_SOUND
                }
                SoundManager.sendSoundToNearby(
                    shooter,
                    nearbySoundProfile.soundDistance,
                    gunId,
                    gunDisplayId,
                    soundKey,
                    0.8f,
                    0.9f + shooter.world.rand.nextFloat() * 0.125f,
                )
            }

            // 弹速在 m/s 量纲聚合：基础 speed + fire_mode 差值同口径相加，配件 ammo_speed 在 m/s 层 eval，
            // 最后才乘全局倍率并 /20 转 tick 速度（对齐上游 shootOnce；先 /20 再 eval 会让 addend 类配件差 20 倍）。
            val ammoSpeedBase = bulletData.speed + (fireModeAdjust?.ammoSpeed ?: 0f)
            val modifiedSpeedPerSecond = if (attachmentModifiers.ammoSpeed.isNotEmpty()) {
                TACZAttachmentModifierRegistry.evalNumeric(
                    attachmentModifiers.ammoSpeed,
                    ammoSpeedBase.toDouble(),
                ).toFloat()
            } else {
                ammoSpeedBase
            }
            val processedSpeed = BulletCombatData.toProcessedSpeed(
                modifiedSpeedPerSecond,
                LegacyConfigManager.common.globalBulletSpeedModifier.toFloat(),
            )
            // 配件 ignite：用装配的点燃配件 modifier 覆盖枪械基础点燃属性
            val ignition = TACZAttachmentModifierRegistry.evalIgnite(
                collectAttachmentIds(gunItem, iGun).mapNotNull { attachmentId ->
                    snapshot.attachments[attachmentId]?.data?.modifiers?.get("ignite")?.getValue() as? TACZIgniteValue
                },
                TACZIgniteValue(igniteEntity = bulletData.igniteEntity, igniteBlock = bulletData.igniteBlock),
            )
            val bulletAmount = TACZBulletSpreadResolver.resolveBulletAmount(gunItem, iGun, gunData)
            val pitchVal = pitch.get()
            val yawVal = yaw.get()
            // 火控（自瞄/制导）：每次击发搜索一次目标，本发产生的全部弹丸共享同一锁定目标
            val fireControlAim = FireControlSystem.resolveAim(
                shooter, gunItem, iGun, gunData, attachmentModifiers, pitchVal, yawVal,
            )

            // 射击后坐力推进（仅服务端、仅玩家、四态强度按弹丸数叠加）
            TACZRecoilPush.apply(shooter, gunItem, iGun, gunData, bulletAmount, pitchVal, yawVal)

            for (i in 0 until bulletAmount) {
                val isTracer = bulletData.hasTracerAmmo() && nextBulletIsTracer(bulletData.tracerCountInterval)
                val bullet = EntityKineticBullet(
                    shooter.world, shooter, bulletData,
                    gunId, gunDisplayId, ammoId, isTracer,
                )
                bullet.applyShotgunDamageSpread(bulletAmount)
                bullet.applyAttachmentIgnite(ignition)
                // fire_mode_adjust：伤害/穿甲/爆头/击退加算，先于配件 modifier 叠加在基础值上
                fireModeAdjust?.let {
                    bullet.applyFireModeDamageAdjust(it.damage)
                    bullet.applyFireModeExtraAdjust(it.armorIgnore, it.headShot, it.knockback)
                }
                // 配件子弹属性：armor_ignore/head_shot/pierce + damage + effective_range
                bullet.applyAttachmentModifiers(attachmentModifiers)
                bullet.applyAttachmentDamageModifier(attachmentModifiers.damage)
                bullet.applyAttachmentEffectiveRange(attachmentModifiers.effectiveRange)
                // C2-exp：配件 explosion 聚合（typed，热路径不碰 Gson）
                bullet.applyAttachmentExplosion(attachmentModifiers.explosion)
                TACZBulletSpreadResolver.applySpread(
                    shooter = shooter,
                    dataHolder = data,
                    gunItem = gunItem,
                    iGun = iGun,
                    gunData = gunData,
                    bullet = bullet,
                    bulletIndex = i,
                    processedSpeed = processedSpeed,
                    pitch = pitchVal,
                    yaw = yawVal,
                )
                fireControlAim?.let { bullet.applyFireControl(it) }
                shooter.world.spawnEntity(bullet)
            }

            // 成功击发后才发布后置事件，并让追踪客户端补发 CLIENT 侧事件。
            MinecraftForge.EVENT_BUS.post(GunFirePostEvent(shooter, gunItem, Side.SERVER))
            TACZNetworkHandler.sendToTrackingEntity(ServerMessageGunFirePost(shooter.entityId, gunItem), shooter)
        }

        return true
    }

    /**
     * 消耗一发弹药。根据 bolt 类型决定消耗膛内还是弹匣内弹药。
     * 与上游 TACZ ModernKineticGunScriptAPI.reduceAmmoOnce 行为一致。
     * @return 是否成功消耗弹药
     */
    private fun reduceAmmoOnce(gunItem: ItemStack, iGun: IGun, gunData: GunCombatData): Boolean {
        val needCheckAmmo = IGunOperator.fromLivingEntity(shooter).needCheckAmmo()
        val boltType = gunData.boltType
        val hasAmmoInBarrel = iGun.hasBulletInBarrel(gunItem) && boltType != BoltType.OPEN_BOLT
        val useInventoryAmmo = iGun.useInventoryAmmo(gunItem)
        val hasInventoryAmmo = if (useInventoryAmmo) iGun.hasInventoryAmmo(shooter, gunItem, needCheckAmmo) else false
        val noAmmo = if (useInventoryAmmo) !hasInventoryAmmo else iGun.getCurrentAmmoCount(gunItem) < 1

        when (boltType) {
            BoltType.MANUAL_ACTION -> {
                if (!hasAmmoInBarrel) return false
                iGun.setBulletInBarrel(gunItem, false)
                return true
            }
            BoltType.CLOSED_BOLT -> {
                if (!noAmmo) {
                    if (useInventoryAmmo) {
                        return consumeAmmoFromPlayer(gunItem, 1, needCheckAmmo) == 1
                    }
                    iGun.reduceCurrentAmmoCount(gunItem)
                    return true
                }
                if (!hasAmmoInBarrel) return false
                iGun.setBulletInBarrel(gunItem, false)
                return true
            }
            BoltType.OPEN_BOLT -> {
                if (noAmmo) return false
                if (useInventoryAmmo) {
                    return consumeAmmoFromPlayer(gunItem, 1, needCheckAmmo) == 1
                }
                iGun.reduceCurrentAmmoCount(gunItem)
                return true
            }
        }
    }

    /**
     * 从射击者背包消耗弹药。
     * @return 实际消耗的弹药数量
     */
    private fun consumeAmmoFromPlayer(gunItem: ItemStack, neededAmount: Int, needCheckAmmo: Boolean = true): Int {
        val gunItemObj = gunItem.item
        if (gunItemObj !is ModernKineticGunItem) return 0
        // 创造模式不消耗弹药（与上游 TACZ 一致）
        if (!needCheckAmmo) return neededAmount
        if (gunItemObj.useDummyAmmo(gunItem)) {
            val dummy = gunItemObj.getDummyAmmoAmount(gunItem)
            val consume = minOf(dummy, neededAmount)
            gunItemObj.setDummyAmmoAmount(gunItem, dummy - consume)
            return consume
        }
        val handler = shooter.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null) ?: return 0
        return gunItemObj.findAndExtractInventoryAmmo(handler, gunItem, neededAmount)
    }

    /**
     * 曳光弹判定。与上游 nextBulletIsTracer 行为一致。
     */
    private fun nextBulletIsTracer(tracerCountInterval: Int): Boolean {
        data.shootCount++
        if (tracerCountInterval == -1) return false
        return data.shootCount % (tracerCountInterval + 1) == 0
    }

    /**
     * 以当前时间戳查询射击冷却。
     */
    public fun getShootCoolDown(): Long {
        return getShootCoolDown(System.currentTimeMillis() - data.baseTimestamp)
    }

    /**
     * 根据指定 timestamp 查询射击冷却。
     */
    public fun getShootCoolDown(timestamp: Long): Long {
        val supplier = data.currentGunItem ?: return 0L
        val currentGunItem = supplier.get()
        val iGun = currentGunItem.item as? IGun ?: return 0L
        val gunId = iGun.getGunId(currentGunItem)
        val gunData = GunDataAccessor.getGunData(gunId) ?: return -1L
        val fireMode = iGun.getFireMode(currentGunItem)
        val interval = timestamp - data.shootTimestamp

        val shootInterval = if (fireMode == FireMode.BURST) {
            gunData.getBurstMinIntervalMs()
        } else {
            // C1-3：接入配件 rpm modifier；射速基准叠加 fire_mode_adjust.rpm
            gunData.getShootIntervalMs(fireMode, TACZGunPropertyResolver.collectGunNumericModifiers(currentGunItem, iGun, "rpm"))
        }

        var coolDown = shootInterval - interval
        coolDown -= 5 // 5ms window
        return if (coolDown < 0) 0L else coolDown
    }
}
