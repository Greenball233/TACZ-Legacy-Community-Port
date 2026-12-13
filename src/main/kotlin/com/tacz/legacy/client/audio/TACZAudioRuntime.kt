package com.tacz.legacy.client.audio

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.client.sound.TACZClientSoundHandle
import com.tacz.legacy.client.sound.GunSoundPlayManager
import net.minecraft.client.Minecraft
import net.minecraft.entity.Entity
import net.minecraft.util.ResourceLocation
import org.apache.logging.log4j.Marker
import org.apache.logging.log4j.MarkerManager
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap

internal object TACZAudioRuntime {
    private const val BACKEND_PROPERTY: String = "tacz.audio.backend"
    private const val PREFLIGHT_PROPERTY: String = "tacz.audio.preflight"
    private const val PREFLIGHT_STRICT_PROPERTY: String = "tacz.audio.preflight.strict"
    private const val FOCUSED_SMOKE_PROPERTY: String = "tacz.focusedSmoke"
    private const val MAX_RECENT_SUBMISSIONS: Int = 64
    private const val MAX_PREFLIGHT_LOGGED_ISSUES: Int = 24

    private val MARKER: Marker = MarkerManager.getMarker("TACZAudio")
    private val focusedSmokeRequestKeys = ConcurrentHashMap.newKeySet<String>()
    private val loggedSubmissionKeys = ConcurrentHashMap.newKeySet<String>()
    private val recentSubmissions = ArrayDeque<TACZAudioSubmissionRecord>()

    @Volatile
    private var manifest: TACZAudioManifest = TACZAudioManifest(emptyMap())

    /**
     * 直连 OpenAL 后端在本会话内被判定不可用后粘性降级到 vanilla 音效系统。
     * 仅当后端未被系统属性显式指定为 direct-openal 时才允许自动降级；
     * 显式强制直连（排障用）保持原样，不回退。
     */
    @Volatile
    private var directBackendDegraded: Boolean = false

    @Volatile
    private var legacyResourceResolverForTesting: ((ResourceLocation) -> Boolean)? = null

    @JvmStatic
    fun setLegacyResourceResolverForTesting(resolver: ((ResourceLocation) -> Boolean)?) {
        legacyResourceResolverForTesting = resolver
    }

    @JvmStatic
    fun reload(
        packSources: List<File>,
        audioReferences: Map<ResourceLocation, Set<TACZAudioReference>>,
    ) {
        manifest = TACZAudioProbe.buildManifest(packSources, audioReferences)
        synchronized(recentSubmissions) {
            recentSubmissions.clear()
        }
        focusedSmokeRequestKeys.clear()
        when (resolveEffectiveBackendMode()) {
            TACZAudioBackendMode.DIRECT_OPENAL -> TACZOpenALSoundEngine.reload(packSources, manifest)
            else -> TACZOpenALSoundEngine.clear()
        }
        logManifestSummary(manifest)
    }

    @JvmStatic
    fun clear() {
        TACZOpenALSoundEngine.clear()
        manifest = TACZAudioManifest(emptyMap())
        directBackendDegraded = false
        synchronized(recentSubmissions) {
            recentSubmissions.clear()
        }
        focusedSmokeRequestKeys.clear()
        loggedSubmissionKeys.clear()
    }

    @JvmStatic
    fun getManifest(): TACZAudioManifest = manifest

    @JvmStatic
    fun getRecentSubmissions(): List<TACZAudioSubmissionRecord> = synchronized(recentSubmissions) {
        ArrayList(recentSubmissions)
    }

    @JvmStatic
    fun shouldUseLegacyMinecraftBridge(): Boolean =
        resolveEffectiveBackendMode() == TACZAudioBackendMode.VANILLA_MINECRAFT

    @JvmStatic
    fun play(
        entity: Entity?,
        soundId: ResourceLocation,
        volume: Float,
        pitch: Float,
        distance: Int,
        origin: TACZAudioRequestOrigin,
        legacyBackend: GunSoundPlayManager.SoundPlaybackBackend,
    ): TACZClientSoundHandle? {
        val backendMode = resolveEffectiveBackendMode()
        val descriptor = manifest.entries[soundId]
        return when (backendMode) {
            TACZAudioBackendMode.DIRECT_OPENAL -> {
                val notes = buildString {
                    if (descriptor == null) {
                        append("direct-openal-untracked")
                    } else if (!descriptor.probeStatus.dedicatedCompatible || descriptor.assetLocation == null || !descriptor.exists) {
                        append("direct-openal-blocked")
                    } else {
                        append("direct-openal-submission")
                    }
                    descriptor?.notes?.let {
                        append("; ")
                        append(it)
                    }
                }
                val instance = if (descriptor != null && descriptor.probeStatus.dedicatedCompatible && descriptor.assetLocation != null && descriptor.exists) {
                    TACZOpenALSoundEngine.play(entity, soundId, volume, pitch, distance)
                } else {
                    null
                }
                recordSubmission(
                    TACZAudioSubmissionRecord(
                        origin = origin,
                        soundId = soundId,
                        backendMode = backendMode,
                        probeStatus = descriptor?.probeStatus ?: TACZAudioProbeStatus.UNTRACKED,
                        disposition = if (instance != null) {
                            TACZAudioSubmissionDisposition.SUBMITTED_TO_BACKEND
                        } else {
                            TACZAudioSubmissionDisposition.DROPPED
                        },
                        notes = notes,
                    )
                )
                instance
            }

            TACZAudioBackendMode.VANILLA_MINECRAFT -> {
                val legacyGate = evaluateVanillaBackendGate(soundId, descriptor)
                val instance = if (legacyGate.allowed) {
                    legacyBackend.play(entity, soundId, volume, pitch, distance, origin)
                } else {
                    null
                }
                recordSubmission(
                    TACZAudioSubmissionRecord(
                        origin = origin,
                        soundId = soundId,
                        backendMode = backendMode,
                        probeStatus = descriptor?.probeStatus ?: TACZAudioProbeStatus.UNTRACKED,
                        disposition = if (instance != null) {
                            TACZAudioSubmissionDisposition.SUBMITTED_TO_BACKEND
                        } else {
                            TACZAudioSubmissionDisposition.DROPPED
                        },
                        notes = legacyGate.notes,
                    )
                )
                instance
            }

            TACZAudioBackendMode.NULL -> {
                recordSubmission(
                    TACZAudioSubmissionRecord(
                        origin = origin,
                        soundId = soundId,
                        backendMode = backendMode,
                        probeStatus = descriptor?.probeStatus ?: TACZAudioProbeStatus.UNTRACKED,
                        disposition = TACZAudioSubmissionDisposition.RECORDED_ONLY,
                        notes = "null-backend",
                    )
                )
                null
            }

            TACZAudioBackendMode.DIAGNOSTIC -> {
                recordSubmission(
                    TACZAudioSubmissionRecord(
                        origin = origin,
                        soundId = soundId,
                        backendMode = backendMode,
                        probeStatus = descriptor?.probeStatus ?: TACZAudioProbeStatus.UNTRACKED,
                        disposition = TACZAudioSubmissionDisposition.RECORDED_ONLY,
                        notes = buildString {
                            append("diagnostic-backend")
                            descriptor?.notes?.let {
                                append("; ")
                                append(it)
                            }
                        },
                    )
                )
                null
            }
        }
    }

    private fun resolveBackendMode(): TACZAudioBackendMode =
        TACZAudioBackendMode.fromProperty(System.getProperty(BACKEND_PROPERTY))

    /** 后端是否由系统属性显式指定（含无法识别的取值）；未设置/空白视为默认。 */
    private fun directBackendExplicitlyConfigured(): Boolean =
        !System.getProperty(BACKEND_PROPERTY).isNullOrBlank()

    private fun resolveEffectiveBackendMode(): TACZAudioBackendMode {
        val configured = resolveBackendMode()
        if (configured == TACZAudioBackendMode.DIRECT_OPENAL &&
            !directBackendExplicitlyConfigured() &&
            directBackendDegraded
        ) {
            return TACZAudioBackendMode.VANILLA_MINECRAFT
        }
        return configured
    }

    @JvmStatic
    fun isDirectBackendDegraded(): Boolean = directBackendDegraded

    /**
     * 直连 OpenAL 后端上报一次确定性失败。未被显式强制时，本会话粘性降级到 vanilla 音效系统；
     * 显式指定直连（排障用途）则保留直连，仅记录日志不回退。
     */
    @JvmStatic
    fun markDirectBackendFailed(reason: String) {
        if (directBackendExplicitlyConfigured()) {
            TACZLegacy.logger.warn(
                MARKER,
                "Direct OpenAL backend reported failure (reason={}); staying on direct backend as configured",
                reason,
            )
            return
        }
        if (directBackendDegraded) {
            return
        }
        directBackendDegraded = true
        TACZLegacy.logger.warn(
            MARKER,
            "Direct OpenAL backend failed (reason={}); falling back to the vanilla Minecraft sound system for this session",
            reason,
        )
    }

    private fun evaluateVanillaBackendGate(
        soundId: ResourceLocation,
        descriptor: TACZAudioAssetDescriptor?,
    ): VanillaBackendGate {
        val baseNotes = mutableListOf<String>()
        descriptor?.notes?.let(baseNotes::add)

        val probeStatus = descriptor?.probeStatus ?: TACZAudioProbeStatus.UNTRACKED
        return when (probeStatus) {
            TACZAudioProbeStatus.SUPPORTED_OGG_VORBIS -> VanillaBackendGate(
                allowed = true,
                notes = (listOf("legacy-backend-submission") + baseNotes).joinToString("; "),
            )

            TACZAudioProbeStatus.MISSING,
            TACZAudioProbeStatus.UNTRACKED,
            -> {
                val fallbackAsset = resolveVanillaAssetLocation(soundId)
                if (legacyResourceExists(fallbackAsset)) {
                    VanillaBackendGate(
                        allowed = true,
                        notes = (listOf("legacy-backend-submission", "classpath-fallback=$fallbackAsset") + baseNotes).joinToString("; "),
                    )
                } else {
                    VanillaBackendGate(
                        allowed = false,
                        notes = (listOf("legacy-backend-blocked", fallbackAsset.toString()) + baseNotes).joinToString("; "),
                    )
                }
            }

            else -> VanillaBackendGate(
                allowed = false,
                notes = (listOf("legacy-backend-blocked", "status=$probeStatus") + baseNotes).joinToString("; "),
            )
        }
    }

    private fun resolveVanillaAssetLocation(soundId: ResourceLocation): ResourceLocation =
        ResourceLocation(soundId.namespace, "sounds/${soundId.path}.ogg")

    private fun legacyResourceExists(assetLocation: ResourceLocation): Boolean {
        legacyResourceResolverForTesting?.let { resolver ->
            return resolver(assetLocation)
        }
        return try {
            Minecraft.getMinecraft()?.resourceManager?.getResource(assetLocation) != null
        } catch (_: NoClassDefFoundError) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun isPreflightEnabled(): Boolean =
        System.getProperty(PREFLIGHT_PROPERTY, if (isFocusedSmokeEnabled()) "true" else "false").toBoolean()

    private fun isStrictPreflightEnabled(): Boolean =
        System.getProperty(PREFLIGHT_STRICT_PROPERTY, "false").toBoolean()

    private fun isFocusedSmokeEnabled(): Boolean =
        System.getProperty(FOCUSED_SMOKE_PROPERTY, "false").toBoolean()

    private fun logManifestSummary(snapshot: TACZAudioManifest) {
        val backendMode = resolveEffectiveBackendMode()
        TACZLegacy.logger.info(
            MARKER,
            "Audio manifest ready: {} sounds (supported={}, incompatible={}, missing={}), backend={}",
            snapshot.totalCount,
            snapshot.supportedCount,
            snapshot.incompatibleCount,
            snapshot.missingCount,
            backendMode.name.lowercase(),
        )

        val shouldLogPreflight = isPreflightEnabled() || isFocusedSmokeEnabled()
        if (!shouldLogPreflight) {
            return
        }

        val incompatibleEntries = snapshot.entries.values.filter { !it.probeStatus.dedicatedCompatible }
        if (isFocusedSmokeEnabled()) {
            TACZLegacy.logger.info(
                "[FocusedSmoke][Audio] backend={} manifest={} supported={} incompatible={} missing={}",
                backendMode.name.lowercase(),
                snapshot.totalCount,
                snapshot.supportedCount,
                snapshot.incompatibleCount,
                snapshot.missingCount,
            )
        }

        for (descriptor in incompatibleEntries.take(MAX_PREFLIGHT_LOGGED_ISSUES)) {
            val referenceSummary = descriptor.references.joinToString(limit = 3, truncated = "…") { reference ->
                buildString {
                    append(reference.sourceType)
                    reference.ownerId?.let {
                        append('@')
                        append(it)
                    }
                    reference.key?.let {
                        append('#')
                        append(it)
                    }
                }
            }
            TACZLegacy.logger.warn(
                MARKER,
                "Audio preflight incompatible: sound={} asset={} status={} refs={} note={}",
                descriptor.soundId,
                descriptor.assetLocation ?: "<missing>",
                descriptor.probeStatus,
                referenceSummary.ifBlank { "<none>" },
                descriptor.notes ?: "n/a",
            )
            if (isFocusedSmokeEnabled()) {
                TACZLegacy.logger.info(
                    "[FocusedSmoke][Audio] incompatible sound={} asset={} status={} refs={} note={}",
                    descriptor.soundId,
                    descriptor.assetLocation ?: "<missing>",
                    descriptor.probeStatus,
                    referenceSummary.ifBlank { "<none>" },
                    descriptor.notes ?: "n/a",
                )
            }
        }

        if (incompatibleEntries.size > MAX_PREFLIGHT_LOGGED_ISSUES) {
            TACZLegacy.logger.warn(
                MARKER,
                "Audio preflight omitted {} additional incompatible sounds",
                incompatibleEntries.size - MAX_PREFLIGHT_LOGGED_ISSUES,
            )
        }

        if (isFocusedSmokeEnabled() && isStrictPreflightEnabled() && incompatibleEntries.isNotEmpty()) {
            TACZLegacy.logger.info(
                "[FocusedSmoke] FAIL reason=audio_preflight_incompatible count={}",
                incompatibleEntries.size,
            )
        }
    }

    private fun recordSubmission(record: TACZAudioSubmissionRecord) {
        synchronized(recentSubmissions) {
            if (recentSubmissions.size >= MAX_RECENT_SUBMISSIONS) {
                recentSubmissions.removeFirst()
            }
            recentSubmissions.addLast(record)
        }

        val key = "${record.origin}|${record.soundId}|${record.backendMode}|${record.disposition}"

        if (isFocusedSmokeEnabled()) {
            if (focusedSmokeRequestKeys.add(key)) {
                TACZLegacy.logger.info(
                    MARKER,
                    "[FocusedSmoke][Audio] request origin={} sound={} backend={} status={} result={} note={}",
                    record.origin,
                    record.soundId,
                    record.backendMode.name.lowercase(),
                    record.probeStatus,
                    record.disposition,
                    record.notes ?: "n/a",
                )
            }
            return
        }

        // 非 FocusedSmoke：失败/被拦截，或走了 vanilla 降级后端的播放，按 key 去重记录；直连成功不刷屏。
        val noteWorthy = record.disposition != TACZAudioSubmissionDisposition.SUBMITTED_TO_BACKEND ||
            record.backendMode == TACZAudioBackendMode.VANILLA_MINECRAFT
        if (noteWorthy && loggedSubmissionKeys.add(key)) {
            TACZLegacy.logger.warn(
                MARKER,
                "Audio play: origin={} sound={} backend={} status={} result={} note={}",
                record.origin,
                record.soundId,
                record.backendMode.name.lowercase(),
                record.probeStatus,
                record.disposition,
                record.notes ?: "n/a",
            )
        }
    }

    private data class VanillaBackendGate(
        val allowed: Boolean,
        val notes: String,
    )
}