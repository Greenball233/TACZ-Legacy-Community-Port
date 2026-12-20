package com.tacz.legacy.client.audio

import com.jcraft.jogg.Packet
import com.jcraft.jogg.Page
import com.jcraft.jogg.StreamState
import com.jcraft.jogg.SyncState
import com.jcraft.jorbis.Block
import com.jcraft.jorbis.Comment
import com.jcraft.jorbis.DspState
import com.jcraft.jorbis.Info
import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.client.sound.GunPackAssetLocator
import com.tacz.legacy.client.sound.TACZClientSoundHandle
import com.tacz.legacy.common.foundation.FocusedSmokeRuntime
import net.minecraft.entity.Entity
import net.minecraft.util.ResourceLocation
import org.apache.logging.log4j.Marker
import org.apache.logging.log4j.MarkerManager
import org.lwjgl.BufferUtils
import org.lwjgl.openal.AL10
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.max

internal object TACZOpenALSoundEngine {
    private const val MAX_CONCURRENT_SOURCES: Int = 24
    private const val OGG_READ_BUFFER_SIZE: Int = 8192
    private const val MAX_DECODE_BYTES: Int = 60 * 1024 * 1024

    private val MARKER: Marker = MarkerManager.getMarker("TACZOpenAL")

    private data class ReloadRequest(
        val packSources: List<File>,
        val descriptors: List<TACZAudioAssetDescriptor>,
    )

    internal data class PcmData(
        val data: ByteArray,
        val channels: Int,
        val sampleRate: Int,
        val bitsPerSample: Int,
    )

    /** 待按需解码的音源清单：soundId -> 定位信息。reload 阶段只登记，不解码。 */
    private data class PendingAsset(
        val packSources: List<File>,
        val assetLocation: ResourceLocation,
    )

    /** 已上传到 OpenAL 的 buffer 缓存：soundId -> bufferId。 */
    private val soundBuffers = ConcurrentHashMap<ResourceLocation, Int>()

    /** 已登记但尚未解码/上传的音源。 */
    private val pendingAssets = ConcurrentHashMap<ResourceLocation, PendingAsset>()

    /** 解码或上传失败的音源；本会话内跳过重试，避免重复解码刷日志/耗 CPU。 */
    private val failedAssets = ConcurrentHashMap.newKeySet<ResourceLocation>()

    private val activeSources = CopyOnWriteArrayList<Int>()

    @Volatile
    private var deferredReload: ReloadRequest? = null

    @Volatile
    private var openAlUnavailableLogged: Boolean = false

    /** 声源分配连续失败次数；成功播放一次即清零，达到阈值判定直连后端失效。 */
    @Volatile
    private var sourceFailStreak: Int = 0

    /** 已记录过 buffer 缺失的音效，避免同一声源在日志里刷屏。 */
    private val reportedMissingBuffers = ConcurrentHashMap.newKeySet<ResourceLocation>()

    /** 串行化单条解码 + 上传，避免同一音源被重复解码（播放主线程串行，这里仅作双保险）。 */
    private val ensureLock = Any()

    private const val SOURCE_FAIL_STREAK_THRESHOLD: Int = 3

    @JvmStatic
    fun reload(packSources: List<File>, manifest: TACZAudioManifest) {
        clear()
        val descriptors = manifest.entries.values
            .asSequence()
            .filter { descriptor ->
                descriptor.exists &&
                    descriptor.assetLocation != null &&
                    descriptor.probeStatus.dedicatedCompatible
            }
            .toList()

        if (descriptors.isEmpty()) {
            TACZLegacy.logger.info(MARKER, "OpenAL direct audio reload skipped: no pack-backed audio assets")
            return
        }

        val sources = ArrayList(packSources)
        descriptors.forEach { descriptor ->
            pendingAssets[descriptor.soundId] = PendingAsset(sources, descriptor.assetLocation!!)
        }

        if (!isOpenAlAvailable()) {
            deferredReload = ReloadRequest(sources, descriptors)
            TACZLegacy.logger.info(
                MARKER,
                "OpenAL not ready; gun-pack audio registered for on-demand decode (count={})",
                descriptors.size,
            )
            return
        }

        TACZLegacy.logger.info(
            MARKER,
            "OpenAL direct audio active on-demand: registered={} (buffers decode on first use)",
            descriptors.size,
        )
    }

    @JvmStatic
    fun clear() {
        deferredReload = null
        stopAllActiveSources()
        if (isOpenAlAvailable()) {
            soundBuffers.values.forEach { bufferId ->
                runCatching { AL10.alDeleteBuffers(bufferId) }
            }
        }
        soundBuffers.clear()
        pendingAssets.clear()
        failedAssets.clear()
        reportedMissingBuffers.clear()
    }

    @JvmStatic
    fun tick() {
        tryExecuteDeferredReloadIfNeeded()
        if (!isOpenAlAvailable()) {
            return
        }
        cleanupFinishedSources()
    }

    @JvmStatic
    fun play(
        entity: Entity?,
        soundId: ResourceLocation,
        volume: Float,
        pitch: Float,
        distance: Int,
    ): TACZClientSoundHandle? {
        tryExecuteDeferredReloadIfNeeded()
        if (!isOpenAlAvailable()) {
            return null
        }
        val bufferId = soundBuffers[soundId] ?: ensureBuffer(soundId)
        if (bufferId == null) {
            return null
        }
        cleanupFinishedSources()
        trimOldestSourceIfNeeded()

        // 部分设备通道数紧张，alGenSources 偶发失败；清理/丢弃旧声源后再试一次，确保之前的声源被释放。
        val sourceId = allocateSourceGuaranteed()
        if (sourceId == 0) {
            TACZLegacy.logger.warn(MARKER, "OpenAL source allocation failed after cleanup for {}", soundId)
            registerSourceFailure()
            return null
        }

        val handle = runCatching {
            AL10.alSourcei(sourceId, AL10.AL_BUFFER, bufferId)
            AL10.alSourcef(sourceId, AL10.AL_GAIN, volume.coerceIn(0f, 1f))
            AL10.alSourcef(sourceId, AL10.AL_PITCH, pitch.coerceIn(0.5f, 2f))

            if (entity == null || distance <= 0) {
                AL10.alSourcei(sourceId, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE)
                AL10.alSource3f(sourceId, AL10.AL_POSITION, 0f, 0f, 0f)
            } else {
                AL10.alSourcei(sourceId, AL10.AL_SOURCE_RELATIVE, AL10.AL_FALSE)
                AL10.alSource3f(sourceId, AL10.AL_POSITION, entity.posX.toFloat(), entity.posY.toFloat(), entity.posZ.toFloat())
                AL10.alSourcef(sourceId, AL10.AL_ROLLOFF_FACTOR, 1f)
                AL10.alSourcef(sourceId, AL10.AL_REFERENCE_DISTANCE, max(1f, distance / 8f))
                AL10.alSourcef(sourceId, AL10.AL_MAX_DISTANCE, max(1f, distance.toFloat()))
            }

            AL10.alSourcePlay(sourceId)
            if (AL10.alGetError() != AL10.AL_NO_ERROR) {
                runCatching { AL10.alDeleteSources(sourceId) }
                registerSourceFailure()
                return null
            }

            activeSources.add(sourceId)
            if (FocusedSmokeRuntime.enabled) {
                FocusedSmokeRuntime.markAudioPlaybackObserved("location=$soundId class=TACZOpenALSoundHandle")
            }
            TACZOpenALSoundHandle(soundId, sourceId)
        }.getOrElse {
            runCatching { AL10.alDeleteSources(sourceId) }
            registerSourceFailure()
            null
        }

        if (handle != null) {
            sourceFailStreak = 0
        }
        return handle
    }

    /**
     * 按需解码并上传单条音源。解码/上传失败记入 [failedAssets]，本会话内不再重试。
     * 单条音源损坏不触发全局后端降级；全局降级仍由声源分配失败连续计数触发。
     */
    private fun ensureBuffer(soundId: ResourceLocation): Int? {
        if (failedAssets.contains(soundId)) {
            return null
        }
        val pending = pendingAssets[soundId] ?: run {
            if (reportedMissingBuffers.add(soundId)) {
                TACZLegacy.logger.warn(MARKER, "Direct OpenAL has no registered asset for {} (missing/blocked in manifest)", soundId)
            }
            return null
        }

        synchronized(ensureLock) {
            soundBuffers[soundId]?.let { return it }
            if (failedAssets.contains(soundId)) {
                return null
            }

            val pcm = runCatching {
                GunPackAssetLocator.openResource(pending.packSources, pending.assetLocation)?.use(::decodeOggToPcm)
            }.getOrNull()
            if (pcm == null) {
                failedAssets.add(soundId)
                TACZLegacy.logger.warn(MARKER, "Direct OpenAL decode failed for {}", soundId)
                return null
            }

            val bufferId = createOpenAlBuffer(pcm)
            if (bufferId == null) {
                failedAssets.add(soundId)
                TACZLegacy.logger.warn(MARKER, "Direct OpenAL buffer upload failed for {}", soundId)
                // 解码已成功、上传失败属 AL 环境问题，计入连续失败以触发后端降级；音源解码失败不升级。
                registerSourceFailure()
                return null
            }

            soundBuffers[soundId] = bufferId
            pendingAssets.remove(soundId)
            return bufferId
        }
    }

    private fun registerSourceFailure() {
        sourceFailStreak += 1
        if (sourceFailStreak >= SOURCE_FAIL_STREAK_THRESHOLD) {
            TACZAudioRuntime.markDirectBackendFailed("openal-source-allocation-failing")
        }
    }

    internal fun decodeOggToPcm(inputStream: InputStream): PcmData? {
        val syncState = SyncState()
        val streamState = StreamState()
        val page = Page()
        val packet = Packet()
        val info = Info()
        val comment = Comment()
        val dspState = DspState()
        val block = Block(dspState)
        val pcmOutput = ByteArrayOutputStream()

        try {
            syncState.init()
            info.init()
            comment.init()

            var headersParsed = false
            var packetCount = 0
            var eos = false

            outer@ while (!eos) {
                val bufferIndex = syncState.buffer(OGG_READ_BUFFER_SIZE)
                val buffer = syncState.data
                val bytesRead = inputStream.read(buffer, bufferIndex, OGG_READ_BUFFER_SIZE)
                if (bytesRead <= 0) {
                    syncState.wrote(0)
                    break
                }
                syncState.wrote(bytesRead)

                while (true) {
                    val pageResult = syncState.pageout(page)
                    if (pageResult == 0) break
                    if (pageResult < 0) continue

                    if (!headersParsed && packetCount == 0) {
                        streamState.init(page.serialno())
                    }
                    streamState.pagein(page)

                    while (true) {
                        val packetResult = streamState.packetout(packet)
                        if (packetResult == 0) break
                        if (packetResult < 0) continue

                        if (packetCount < 3) {
                            if (info.synthesis_headerin(comment, packet) < 0) {
                                return null
                            }
                            packetCount += 1
                            if (packetCount == 3) {
                                headersParsed = true
                                dspState.synthesis_init(info)
                                block.init(dspState)
                            }
                            continue
                        }

                        if (block.synthesis(packet) == 0) {
                            dspState.synthesis_blockin(block)
                        }

                        val pcmArray = Array<Array<FloatArray>>(1) { emptyArray() }
                        val index = IntArray(info.channels)

                        while (true) {
                            val samples = dspState.synthesis_pcmout(pcmArray, index)
                            if (samples <= 0) {
                                break
                            }

                            val channelData = pcmArray[0]
                            for (i in 0 until samples) {
                                for (ch in 0 until info.channels) {
                                    var sample = (channelData[ch][index[ch] + i] * 32767f).toInt()
                                    sample = sample.coerceIn(-32768, 32767)
                                    pcmOutput.write(sample and 0xFF)
                                    pcmOutput.write((sample shr 8) and 0xFF)
                                }
                            }
                            dspState.synthesis_read(samples)

                            if (pcmOutput.size() > MAX_DECODE_BYTES) {
                                TACZLegacy.logger.warn(MARKER, "Decode size limit exceeded; truncating current sound")
                                break@outer
                            }
                        }
                    }

                    if (page.eos() != 0) {
                        eos = true
                    }
                }
            }

            if (!headersParsed) {
                return null
            }
            val pcmBytes = pcmOutput.toByteArray()
            if (pcmBytes.isEmpty()) {
                return null
            }

            return PcmData(
                data = pcmBytes,
                channels = info.channels,
                sampleRate = info.rate,
                bitsPerSample = 16,
            )
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { block.clear() }
            runCatching { dspState.clear() }
            runCatching { info.clear() }
            runCatching { streamState.clear() }
            runCatching { syncState.clear() }
        }
    }

    internal fun stopSource(sourceId: Int) {
        if (isOpenAlAvailable()) {
            runCatching { AL10.alSourceStop(sourceId) }
            runCatching { AL10.alDeleteSources(sourceId) }
        }
        activeSources.remove(sourceId)
    }

    private fun tryExecuteDeferredReloadIfNeeded() {
        val request = deferredReload ?: return
        if (!isOpenAlAvailable()) {
            return
        }
        deferredReload = null
        TACZLegacy.logger.info(
            MARKER,
            "OpenAL context now ready; on-demand gun-pack audio active (count={})",
            request.descriptors.size,
        )
    }

    private fun createOpenAlBuffer(pcm: PcmData): Int? {
        if (!isOpenAlAvailable()) {
            return null
        }
        val format = when (pcm.channels) {
            1 -> if (pcm.bitsPerSample == 8) AL10.AL_FORMAT_MONO8 else AL10.AL_FORMAT_MONO16
            2 -> if (pcm.bitsPerSample == 8) AL10.AL_FORMAT_STEREO8 else AL10.AL_FORMAT_STEREO16
            else -> return null
        }
        val byteBuffer: ByteBuffer = BufferUtils.createByteBuffer(pcm.data.size)
        byteBuffer.put(pcm.data)
        byteBuffer.flip()

        AL10.alGetError()
        val bufferId = AL10.alGenBuffers()
        AL10.alBufferData(bufferId, format, byteBuffer, pcm.sampleRate)
        if (AL10.alGetError() != AL10.AL_NO_ERROR) {
            runCatching { AL10.alDeleteBuffers(bufferId) }
            return null
        }
        return bufferId
    }

    private fun trimOldestSourceIfNeeded() {
        if (activeSources.size < MAX_CONCURRENT_SOURCES) {
            return
        }
        val oldest = activeSources.firstOrNull() ?: return
        stopSource(oldest)
    }

    /**
     * 部分设备通道数紧张，alGenSources 偶发失败；强制丢弃最旧的在用声源后重试一次，
     * 直到成功为止。若没有在用声源被释放，则再给一次最后的尝试机会。
     */
    private fun allocateSourceGuaranteed(): Int {
        while (true) {
            AL10.alGetError()
            val sourceId = AL10.alGenSources()
            if (AL10.alGetError() == AL10.AL_NO_ERROR) {
                return sourceId
            }
            if (sourceId != 0) {
                // 分配失败时可能返回了 0 同时占用了残留声源，清理掉。
                runCatching { AL10.alDeleteSources(sourceId) }
            }
            // 没有在用声源可丢弃，先清理已结束通道再试一次。
            cleanupFinishedSources()
            val oldest = activeSources.firstOrNull()
            if (oldest == null) {
                // 没有在用声源可丢弃，再给一次最后的尝试机会。
                AL10.alGetError()
                val lastChance = AL10.alGenSources()
                return if (AL10.alGetError() == AL10.AL_NO_ERROR) lastChance else 0
            }
            stopSource(oldest)
        }
    }

    private fun cleanupFinishedSources() {
        if (!isOpenAlAvailable()) {
            return
        }
        val finished = activeSources.filter { sourceId ->
            val state = runCatching { AL10.alGetSourcei(sourceId, AL10.AL_SOURCE_STATE) }.getOrDefault(AL10.AL_STOPPED)
            state != AL10.AL_PLAYING && state != AL10.AL_PAUSED
        }
        finished.forEach(::stopSource)
    }

    private fun stopAllActiveSources() {
        activeSources.toList().forEach(::stopSource)
        activeSources.clear()
    }

    private fun isOpenAlAvailable(): Boolean {
        return try {
            val error = AL10.alGetError()
            when (error) {
                AL10.AL_NO_ERROR -> {
                    openAlUnavailableLogged = false
                    true
                }
                // 无当前 context（多为启动时序/线程未绑/Cleanroom 上下文未就绪）：保持可重试，不当作永久失败。
                AL10.AL_INVALID_OPERATION, AL10.AL_INVALID_NAME -> {
                    logOpenAlUnavailableOnce()
                    false
                }
                else -> {
                    TACZLegacy.logger.debug(MARKER, "OpenAL reported error code {} while probing availability", error)
                    openAlUnavailableLogged = false
                    true
                }
            }
        } catch (_: UnsatisfiedLinkError) {
            logOpenAlUnavailableOnce()
            TACZAudioRuntime.markDirectBackendFailed("openal-native-library-missing")
            false
        } catch (_: NoClassDefFoundError) {
            logOpenAlUnavailableOnce()
            TACZAudioRuntime.markDirectBackendFailed("openal-native-binding-missing")
            false
        } catch (_: IllegalStateException) {
            // 多为 OpenAL context 尚未绑定到当前线程，启动时序问题；保持可重试，不当作永久失败。
            logOpenAlUnavailableOnce()
            false
        }
    }

    private fun logOpenAlUnavailableOnce() {
        if (openAlUnavailableLogged) {
            return
        }
        openAlUnavailableLogged = true
        TACZLegacy.logger.debug(MARKER, "OpenAL context not ready yet; direct gun-pack audio will retry later")
    }

    private class TACZOpenALSoundHandle(
        private val soundId: ResourceLocation,
        private val sourceId: Int,
    ) : TACZClientSoundHandle {
        override fun getSoundId(): ResourceLocation = soundId

        override fun stop() {
            stopSource(sourceId)
        }
    }
}
