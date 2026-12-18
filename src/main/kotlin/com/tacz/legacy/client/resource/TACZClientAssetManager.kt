package com.tacz.legacy.client.resource

import com.google.gson.GsonBuilder
import com.google.gson.stream.JsonReader
import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.api.vmlib.LuaAnimationConstant
import com.tacz.legacy.api.vmlib.LuaGunAnimationConstant
import com.tacz.legacy.api.vmlib.LuaLibrary
import com.tacz.legacy.client.audio.TACZAudioReference
import com.tacz.legacy.client.audio.TACZAudioRuntime
import com.tacz.legacy.client.compat.playeranimator.PlayerAnimatorCompat
import com.tacz.legacy.client.model.BedrockAmmoModel
import com.tacz.legacy.client.sound.GunPackAssetLocator
import com.tacz.legacy.client.sound.GunPackSoundResourcePack
import com.tacz.legacy.client.resource.index.ClientAttachmentIndex
import com.tacz.legacy.client.resource.index.ClientAttachmentVariantIndex
import com.tacz.legacy.client.resource.index.ClientSlotAdapterIndex
import com.tacz.legacy.client.resource.gltf.GltfAnimationData
import com.tacz.legacy.client.renderer.gltf.GltfMeshRenderer
import com.tacz.legacy.client.renderer.item.TACZGunItemRenderer
import com.tacz.legacy.client.renderer.item.TACZAttachmentItemRenderer
import com.tacz.legacy.client.resource.gltf.GltfAnimationParser
import com.tacz.legacy.client.resource.gltf.GltfMeshParser
import com.tacz.legacy.client.resource.mesh.MeshBounds
import com.tacz.legacy.client.resource.mesh.StaticMeshData
import com.tacz.legacy.client.resource.obj.ObjMeshParser
import com.tacz.legacy.client.resource.pojo.animation.bedrock.AnimationKeyframes
import com.tacz.legacy.client.resource.pojo.animation.bedrock.BedrockAnimationFile
import com.tacz.legacy.client.resource.pojo.animation.bedrock.SoundEffectKeyframes
import com.tacz.legacy.client.resource.pojo.display.ammo.AmmoDisplay
import com.tacz.legacy.client.resource.pojo.display.attachment.AttachmentDisplay
import com.tacz.legacy.client.resource.pojo.display.block.BlockDisplay
import com.tacz.legacy.client.resource.pojo.display.gun.AdsFov
import com.tacz.legacy.client.resource.pojo.display.gun.AdsPath
import com.tacz.legacy.client.resource.pojo.display.gun.DefaultAnimationType
import com.tacz.legacy.client.resource.pojo.display.gun.GunDisplay
import com.tacz.legacy.client.model.bedrock.BedrockModel
import com.tacz.legacy.client.resource.pojo.model.BedrockModelPOJO
import com.tacz.legacy.client.resource.pojo.model.BedrockVersion
import com.tacz.legacy.client.resource.pojo.model.CubesItem
import com.tacz.legacy.client.resource.serialize.AnimationKeyframesSerializer
import com.tacz.legacy.client.resource.serialize.SoundEffectKeyframesSerializer
import com.tacz.legacy.client.resource.serialize.Vector3fSerializer
import com.tacz.legacy.common.resource.TACZDisplayDefinition
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import com.tacz.legacy.common.resource.TACZLoadedPack
import com.tacz.legacy.common.resource.TACZRuntimeSnapshot
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.client.renderer.texture.TextureManager
import net.minecraft.util.ResourceLocation
import org.apache.logging.log4j.MarkerManager
import org.luaj.vm2.*
import org.luaj.vm2.compiler.LuaC
import org.luaj.vm2.lib.Bit32Lib
import org.luaj.vm2.lib.PackageLib
import org.luaj.vm2.lib.TableLib
import org.luaj.vm2.lib.jse.*
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.ArrayDeque
import java.util.zip.ZipFile
import javax.imageio.ImageIO

/**
 * Client-side asset manager for TACZ gun packs.
 *
 * Loads bedrock models (geometry JSON), textures (PNG), and parses
 * display definitions from [TACZRuntimeSnapshot] on the client.
 *
 * The manager re-opens pack files (via [TACZLoadedPack.sourceFile])
 * to load binary/model assets that the common-side runtime skips.
 */
internal object TACZClientAssetManager {
    private val MARKER = MarkerManager.getMarker("TACZClientAssets")
    private val DEFAULT_RIFLE_ANIMATION_ID = ResourceLocation(TACZLegacy.MOD_ID, "rifle_default")
    private val DEFAULT_PISTOL_ANIMATION_ID = ResourceLocation(TACZLegacy.MOD_ID, "pistol_default")

    private val MODEL_GSON = GsonBuilder()
        .registerTypeAdapter(CubesItem::class.java, CubesItem.Deserializer())
        .create()

    private val DISPLAY_GSON = GsonBuilder()
        .registerTypeAdapter(ResourceLocation::class.java,
            com.google.gson.JsonDeserializer<ResourceLocation> { json, _, _ -> ResourceLocation(json.asString) })
        .registerTypeAdapter(org.joml.Vector3f::class.java, Vector3fSerializer())
        .create()

    private val ANIMATION_GSON = GsonBuilder()
        .registerTypeAdapter(AnimationKeyframes::class.java, AnimationKeyframesSerializer())
        .registerTypeAdapter(SoundEffectKeyframes::class.java, SoundEffectKeyframesSerializer())
        .create()

    /** Parsed gun display data keyed by display ResourceLocation. */
    private val gunDisplays = LinkedHashMap<ResourceLocation, GunDisplay>()

    /** Parsed ammo display data keyed by display ResourceLocation. */
    private val ammoDisplays = LinkedHashMap<ResourceLocation, AmmoDisplay>()

    /** Parsed attachment display data keyed by display ResourceLocation. */
    private val attachmentDisplays = LinkedHashMap<ResourceLocation, AttachmentDisplay>()

    /** Parsed block display data keyed by display ResourceLocation. */
    private val blockDisplays = LinkedHashMap<ResourceLocation, BlockDisplay>()

    /** Loaded bedrock model data keyed by model ResourceLocation; null means "tried and missing/invalid", so a bad model is not reparsed every frame. */
    data class ModelData(val pojo: BedrockModelPOJO, val version: BedrockVersion)
    private val models = LinkedHashMap<ResourceLocation, ModelData?>()

    /** Cached static bedrock model built from [models]; reused by GUI previews so a model is not reconstructed every frame. Null result is cached too. */
    private val staticBlockModels = LinkedHashMap<ResourceLocation, BedrockModel?>()

    data class ShellRenderAsset(val model: BedrockAmmoModel, val textureLocation: ResourceLocation)

    /** Texture ResourceLocations registered with the TextureManager, keyed by pack texture path. */
    private val textures = LinkedHashMap<ResourceLocation, ResourceLocation>()

    /** GUI-safe 16×16 attachment slot thumbnails keyed by original slot texture path. */
    private val guiSlotTextures = LinkedHashMap<ResourceLocation, ResourceLocation>()

    /** Parsed bedrock animation files keyed by animation ResourceLocation. */
    private val animations = LinkedHashMap<ResourceLocation, BedrockAnimationFile>()

    /** Parsed glTF animation files keyed by animation ResourceLocation. */
    private val gltfAnimations = LinkedHashMap<ResourceLocation, GltfAnimationData>()

    /** Parsed static meshes keyed by model ResourceLocation (glTF or OBJ); null means "tried and missing/invalid", so a bad model is not reparsed every frame. */
    private val gltfMeshes = LinkedHashMap<ResourceLocation, StaticMeshData?>()

    /** Parsed static OBJ meshes keyed by model ResourceLocation; null means missing/invalid. */
    private val objMeshes = LinkedHashMap<ResourceLocation, StaticMeshData?>()

    /** Resolved gun pack sound resource ids referenced by displays / animation keyframes. */
    private val soundResources = LinkedHashSet<ResourceLocation>()

    /** Detailed sound reference origins for manifest / preflight. */
    private val audioReferences = LinkedHashMap<ResourceLocation, LinkedHashSet<TACZAudioReference>>()

    /** Source pack files backing the currently loaded runtime snapshot. */
    private val packSources = ArrayList<File>()

    /** Compiled Lua scripts keyed by script ResourceLocation. */
    private val scripts = LinkedHashMap<ResourceLocation, LuaTable>()

    /** Pending script sources collected during pack loading, resolved after all packs are scanned. */
    private val pendingScriptSources = LinkedHashMap<ResourceLocation, String>()

    /** Lua VM libraries injected into script globals. */
    private val luaLibraries: List<LuaLibrary> = listOf(LuaAnimationConstant(), LuaGunAnimationConstant())

    /** Cached GunDisplayInstance objects, keyed by display ResourceLocation. */
    private val gunDisplayInstances = LinkedHashMap<ResourceLocation, GunDisplayInstance?>()

    /** Cached ClientAttachmentIndex objects, keyed by attachment ResourceLocation. */
    private val attachmentIndices = LinkedHashMap<ResourceLocation, ClientAttachmentIndex>()

    /** 已解析的变体/适配器 display（AttachmentDisplay 同型），keyed by display id。 */
    private val attachmentVariantDisplays = LinkedHashMap<ResourceLocation, AttachmentDisplay>()
    private val slotAdapterDisplays = LinkedHashMap<ResourceLocation, AttachmentDisplay>()

    /** 变体客户端索引，keyed by variant id。 */
    private val attachmentVariantIndices = LinkedHashMap<ResourceLocation, ClientAttachmentVariantIndex>()

    /** 槽位适配器客户端索引，keyed by adapter id。 */
    private val slotAdapterClientIndices = LinkedHashMap<ResourceLocation, ClientSlotAdapterIndex>()

    /** Cached shell render assets keyed by ammo ResourceLocation. */
    private val ammoShellRenderAssets = LinkedHashMap<ResourceLocation, ShellRenderAsset?>()

    fun getGunDisplay(id: ResourceLocation): GunDisplay? = gunDisplays[id]
    fun getAmmoDisplay(id: ResourceLocation): AmmoDisplay? = ammoDisplays[id]
    fun getAttachmentDisplay(id: ResourceLocation): AttachmentDisplay? = attachmentDisplays[id]
    fun getBlockDisplay(id: ResourceLocation): BlockDisplay? = blockDisplays[id]
    /**
     * Lazily resolve and cache a bedrock model. Falls back to classpath, then
     * to opened gun packs (directory / zip). Returns null when no `.json` exists
     * or the model parses empty; the null result is cached so a bad model is not
     * reparsed every frame.
     */
    fun getModel(id: ResourceLocation): ModelData? {
        models[id]?.let { return it }
        if (models.containsKey(id)) return null
        val model = obtainBedrockModel(id)
        models[id] = model
        return model
    }
    fun getTextureLocation(id: ResourceLocation): ResourceLocation? = textures[id]
    fun getGuiSlotTextureLocation(id: ResourceLocation): ResourceLocation? = guiSlotTextures[id]

    /**
     * Lazily build and cache a static [BedrockModel] for GUI previews. Reuses the parsed
     * [ModelData] from [getModel]; a missing/invalid model returns null and that null is
     * cached so the model is not reconstructed or reparsed every frame.
     */
    fun getStaticBlockModel(id: ResourceLocation): BedrockModel? {
        staticBlockModels[id]?.let { return it }
        if (staticBlockModels.containsKey(id)) return null
        val modelData = getModel(id)
        val model = if (modelData != null) BedrockModel(modelData.pojo, modelData.version) else null
        staticBlockModels[id] = model
        return model
    }
    fun getAnimationFile(id: ResourceLocation): BedrockAnimationFile? = animations[id]
    fun getGltfAnimation(id: ResourceLocation): GltfAnimationData? = gltfAnimations[id]

    /**
     * Lazily resolve and cache a static glTF mesh. Falls back to classpath, then
     * to opened gun packs (directory / zip). Returns null when no `.gltf` exists
     * or the mesh parses empty.
     */
    fun getGltfMesh(id: ResourceLocation): StaticMeshData? {
        gltfMeshes[id]?.let { return it }
        if (gltfMeshes.containsKey(id)) return null
        val mesh = obtainGltfMesh(id)
        gltfMeshes[id] = mesh?.takeUnless { it.isEmpty() }
        return mesh
    }

    /**
     * Lazily resolve and cache a static OBJ mesh. Falls back to classpath, then
     * to opened gun packs (directory / zip). Returns null when no `.obj` exists
     * or the mesh parses empty.
     */
    fun getObjMesh(id: ResourceLocation): StaticMeshData? {
        objMeshes[id]?.let { return it }
        if (objMeshes.containsKey(id)) return null
        val mesh = obtainObjMesh(id)
        objMeshes[id] = mesh?.takeUnless { it.isEmpty() }
        return mesh
    }
    fun getScript(id: ResourceLocation): LuaTable? = scripts[id]
    /**
     * Lazily build and cache the [GunDisplayInstance] for a display on first access.
     * The instance (and its model/animation/script binding) is constructed the
     * first time a renderer asks for it, so guns never shown/held this session are
     * not built or parsed during init. A null result is cached to avoid rebuilding
     * every frame.
     */
    fun getGunDisplayInstance(displayId: ResourceLocation): GunDisplayInstance? {
        gunDisplayInstances[displayId]?.let { return it }
        if (gunDisplayInstances.containsKey(displayId)) return null
        val display = gunDisplays[displayId]
        val instance = display?.let { GunDisplayInstance.create(it, this) }
        gunDisplayInstances[displayId] = instance
        return instance
    }
    fun getAttachmentIndex(attachmentId: ResourceLocation): ClientAttachmentIndex? = attachmentIndices[attachmentId]
    fun getAttachmentVariantDisplay(id: ResourceLocation): AttachmentDisplay? = attachmentVariantDisplays[id]
    fun getSlotAdapterDisplay(id: ResourceLocation): AttachmentDisplay? = slotAdapterDisplays[id]
    fun getAttachmentVariantIndex(variantId: ResourceLocation): ClientAttachmentVariantIndex? = attachmentVariantIndices[variantId]
    fun getSlotAdapterIndex(adapterId: ResourceLocation): ClientSlotAdapterIndex? = slotAdapterClientIndices[adapterId]
    fun getAmmoShellRenderAsset(ammoId: ResourceLocation): ShellRenderAsset? {
        if (ammoShellRenderAssets.containsKey(ammoId)) {
            return ammoShellRenderAssets[ammoId]
        }
        val built = buildAmmoShellRenderAsset(ammoId)
        ammoShellRenderAssets[ammoId] = built
        return built
    }
    fun hasPackAsset(id: ResourceLocation): Boolean = GunPackAssetLocator.resourceExists(packSources, id)
    fun openPackAsset(id: ResourceLocation): InputStream? = try {
        GunPackAssetLocator.openResource(packSources, id)
    } catch (_: Exception) {
        null
    }

    internal data class ClientAssetLoadPlan(
        val models: Set<ResourceLocation>,
        val textures: Set<ResourceLocation>,
        val animations: Set<ResourceLocation>,
        val scripts: Set<ResourceLocation>,
    )

    internal fun buildAssetLoadPlan(
        gunDisplays: Collection<GunDisplay>,
        ammoDisplays: Collection<AmmoDisplay>,
        attachmentDisplays: Collection<AttachmentDisplay>,
        blockDisplays: Collection<BlockDisplay>,
        variantDisplays: Collection<AttachmentDisplay> = emptyList(),
        slotAdapterDisplays: Collection<AttachmentDisplay> = emptyList(),
    ): ClientAssetLoadPlan {
        val neededModels = LinkedHashSet<ResourceLocation>()
        val neededTextures = LinkedHashSet<ResourceLocation>()
        val neededAnimations = LinkedHashSet<ResourceLocation>()
        val neededScripts = LinkedHashSet<ResourceLocation>()

        for (display in gunDisplays) {
            display.modelLocation?.let(neededModels::add)
            display.modelTexture?.let(neededTextures::add)
            display.gunLod?.modelLocation?.let(neededModels::add)
            display.gunLod?.modelTexture?.let(neededTextures::add)
            display.animationLocation?.let(neededAnimations::add)
            display.defaultAnimation?.let(neededAnimations::add)
            when (display.defaultAnimationType) {
                DefaultAnimationType.RIFLE -> neededAnimations.add(DEFAULT_RIFLE_ANIMATION_ID)
                DefaultAnimationType.PISTOL -> neededAnimations.add(DEFAULT_PISTOL_ANIMATION_ID)
                null -> Unit
            }
            display.slotTextureLocation?.let(neededTextures::add)
            display.hudTextureLocation?.let(neededTextures::add)
            display.hudEmptyTextureLocation?.let(neededTextures::add)
            display.muzzleFlash?.texture?.let(neededTextures::add)
            val scriptLoc = display.stateMachineLocation ?: ResourceLocation("tacz", "default_state_machine")
            neededScripts.add(scriptLoc)
        }

        for (display in ammoDisplays) {
            display.modelLocation?.let(neededModels::add)
            display.modelTexture?.let(neededTextures::add)
            display.slotTextureLocation?.let(neededTextures::add)
            display.ammoEntity?.modelLocation?.let(neededModels::add)
            display.ammoEntity?.modelTexture?.let(neededTextures::add)
            display.shellDisplay?.modelLocation?.let(neededModels::add)
            display.shellDisplay?.modelTexture?.let(neededTextures::add)
        }

        for (display in attachmentDisplays) {
            display.model?.let(neededModels::add)
            display.texture?.let(neededTextures::add)
            display.slotTextureLocation?.let(neededTextures::add)
            display.attachmentLod?.modelLocation?.let(neededModels::add)
            display.attachmentLod?.modelTexture?.let(neededTextures::add)
        }

        for (display in blockDisplays) {
            display.modelLocation?.let(neededModels::add)
            display.modelTexture?.let(neededTextures::add)
        }

        for (display in variantDisplays + slotAdapterDisplays) {
            display.model?.let(neededModels::add)
            display.texture?.let(neededTextures::add)
        }

        return ClientAssetLoadPlan(
            models = neededModels,
            textures = neededTextures,
            animations = neededAnimations,
            scripts = neededScripts,
        )
    }

    /**
     * Reload all client assets from the [snapshot].
     * Called after common-side pack loading completes, on the client thread.
     */
    fun reload(snapshot: TACZRuntimeSnapshot) {
        clear()
        packSources.addAll(snapshot.packs.values.map { it.sourceFile })
        parseGunDisplayDefinitions(snapshot.gunDisplays, snapshot.adsPresets)
        parseAmmoDisplayDefinitions(snapshot.ammoDisplays)
        parseAttachmentDisplayDefinitions(snapshot.attachmentDisplays)
        parseBlockDisplayDefinitions(snapshot.blockDisplays)
        parseAttachmentLikeDisplays(snapshot.attachmentVariantDisplays, attachmentVariantDisplays, "attachment-variant-display")
        parseAttachmentLikeDisplays(snapshot.slotAdapterDisplays, slotAdapterDisplays, "slot-adapter-display")
        val loadPlan = buildAssetLoadPlan(
            gunDisplays = gunDisplays.values,
            ammoDisplays = ammoDisplays.values,
            attachmentDisplays = attachmentDisplays.values,
            blockDisplays = blockDisplays.values,
            variantDisplays = attachmentVariantDisplays.values,
            slotAdapterDisplays = slotAdapterDisplays.values,
        )

        // 全量加载：除 display 引用的脚本外，把每个 gun_pack 的 assets/<ns>/scripts/ 下
        // 所有 .lua 都纳入加载池——display 未引用但被 require() 的辅助脚本也能进池，
        // 从而让依赖 require() 的 1.20.1 枪包状态机跑起来。
        val allScripts = LinkedHashSet(loadPlan.scripts)
        for (pack in snapshot.packs.values) {
            allScripts.addAll(enumeratePackScriptIds(pack.sourceFile))
        }

        // 模型改为首次访问懒解析（getter 内按需定位 classpath/枪包），init 期不再全量预热；
        // 贴图需在主线程注册 GL 纹理、动画绑定音频引用登记、脚本需 require 依赖重试，仍在本期全量加载。
        val preloadModels = emptySet<ResourceLocation>()
        for (pack in snapshot.packs.values) {
            loadAssetsFromPack(pack.sourceFile, preloadModels, loadPlan.textures, loadPlan.animations, allScripts)
        }
        loadAssetsFromClasspath(preloadModels, loadPlan.textures, loadPlan.animations, allScripts)

        // Resolve scripts with dependency-aware retry (scripts use require() to reference each other)
        resolveAllScripts()

        val audioReferenceSnapshot = LinkedHashMap<ResourceLocation, Set<TACZAudioReference>>()
        for ((soundId, references) in audioReferences) {
            audioReferenceSnapshot[soundId] = LinkedHashSet(references)
        }
        TACZAudioRuntime.reload(ArrayList(packSources), audioReferenceSnapshot)

        // Only keep the vanilla resource-pack bridge alive when explicitly running legacy fallback.
        GunPackSoundResourcePack.synchronize(soundResources, TACZAudioRuntime.shouldUseLegacyMinecraftBridge())

        buildAttachmentIndices(snapshot)
        buildAttachmentVariantIndices(snapshot)
        buildSlotAdapterIndices(snapshot)

        val totalDisplays = gunDisplays.size + ammoDisplays.size + attachmentDisplays.size + blockDisplays.size
        TACZLegacy.logger.info(MARKER,
            "Client assets reloaded: {} displays (gun={}, ammo={}, attach={}, block={}), {} textures, {} animations (bedrock={}, gltf={}), {} scripts (bedrock models lazy on first render)",
            totalDisplays, gunDisplays.size, ammoDisplays.size, attachmentDisplays.size, blockDisplays.size,
            textures.size, animations.size + gltfAnimations.size, animations.size, gltfAnimations.size, scripts.size)

        // GunDisplayInstance 改为首次渲染访问时懒建，init 期不再遍历构造。

        // 第三人称玩家动画：把 display 引用的 player_animator 文件喂给 PlayerAnimator（装了才生效）
        PlayerAnimatorCompat.reload(snapshot)
    }

    private fun buildAttachmentIndices(snapshot: TACZRuntimeSnapshot) {
        attachmentIndices.clear()
        for ((attachmentId, attachment) in snapshot.attachments) {
            val displayId = attachment.index.display ?: continue
            val display = attachmentDisplays[displayId] ?: continue
            runCatching {
                ClientAttachmentIndex.create(display, this)
            }.onSuccess { index ->
                attachmentIndices[attachmentId] = index
            }.onFailure { error ->
                TACZLegacy.logger.warn(MARKER, "Failed to build ClientAttachmentIndex for {}: {}", attachmentId, error.message)
            }
        }
        TACZLegacy.logger.info(MARKER, "Built {} client attachment indices", attachmentIndices.size)
    }

    /** 按 snapshot 的变体索引构建客户端变体索引；display/模型缺失则该变体缺失，渲染端回退附件自身。 */
    private fun buildAttachmentVariantIndices(snapshot: TACZRuntimeSnapshot) {
        attachmentVariantIndices.clear()
        for ((variantId, definition) in snapshot.attachmentVariantIndices) {
            val displayId = definition.display ?: continue
            val display = attachmentVariantDisplays[displayId] ?: continue
            runCatching {
                ClientAttachmentVariantIndex.create(variantId, display, this)
            }.onSuccess { index ->
                if (index != null) {
                    attachmentVariantIndices[variantId] = index
                }
            }.onFailure { failure ->
                TACZLegacy.logger.warn(MARKER, "Failed to build attachment variant index {}: {}", variantId, failure.message)
            }
        }
        if (attachmentVariantIndices.isNotEmpty()) {
            TACZLegacy.logger.info(MARKER, "Attachment variant indices built: {}", attachmentVariantIndices.size)
        }
    }

    /** 按 snapshot 的适配器索引构建客户端适配器索引；模型/贴图缺失则该条缺失。 */
    private fun buildSlotAdapterIndices(snapshot: TACZRuntimeSnapshot) {
        slotAdapterClientIndices.clear()
        for ((adapterId, definition) in snapshot.slotAdapterIndices) {
            val displayId = definition.display ?: continue
            val display = slotAdapterDisplays[displayId] ?: continue
            runCatching {
                ClientSlotAdapterIndex.create(adapterId, display, this)
            }.onSuccess { index ->
                if (index != null) {
                    slotAdapterClientIndices[adapterId] = index
                }
            }.onFailure { failure ->
                TACZLegacy.logger.warn(MARKER, "Failed to build slot adapter index {}: {}", adapterId, failure.message)
            }
        }
        if (slotAdapterClientIndices.isNotEmpty()) {
            TACZLegacy.logger.info(MARKER, "Slot adapter indices built: {}", slotAdapterClientIndices.size)
        }
    }

    fun clear() {
        // Unregister dynamic textures
        val textureManager = Minecraft.getMinecraft().textureManager
        for (texLoc in textures.values) {
            textureManager.deleteTexture(texLoc)
        }
        for (texLoc in guiSlotTextures.values) {
            textureManager.deleteTexture(texLoc)
        }
        gunDisplays.clear()
        ammoDisplays.clear()
        attachmentDisplays.clear()
        blockDisplays.clear()
        models.clear()
        staticBlockModels.clear()
        textures.clear()
        guiSlotTextures.clear()
        animations.clear()
        gltfAnimations.clear()
        gltfMeshes.clear()
        objMeshes.clear()
        soundResources.clear()
        audioReferences.clear()
        packSources.clear()
        scripts.clear()
        pendingScriptSources.clear()
        attachmentIndices.values.forEach { index ->
            index.getAttachmentModel()?.releaseBakedMesh()
        }
        attachmentIndices.clear()
        attachmentVariantIndices.values.forEach { index ->
            index.getAttachmentModel()?.releaseBakedMesh()
        }
        attachmentVariantIndices.clear()
        slotAdapterClientIndices.values.forEach { index ->
            index.getAdapterModel()?.releaseBakedMesh()
        }
        slotAdapterClientIndices.clear()
        attachmentVariantDisplays.clear()
        slotAdapterDisplays.clear()
        gunDisplayInstances.clear()
        ammoShellRenderAssets.clear()
        TACZAudioRuntime.clear()
        PlayerAnimatorCompat.clear()
        // Drop GPU-side mesh caches (VBO/IBO) together with the parsed snapshot.
        GltfMeshRenderer.releaseAll()
        TACZGunItemRenderer.releaseBakedMeshes()
        TACZAttachmentItemRenderer.releaseBakedMeshes()
    }

    private fun buildAmmoShellRenderAsset(ammoId: ResourceLocation): ShellRenderAsset? {
        val snapshot = TACZGunPackRuntimeRegistry.getSnapshot()
        val displayId = TACZGunPackPresentation.resolveAmmoDisplayId(snapshot, ammoId) ?: return null
        val display = ammoDisplays[displayId] ?: return null
        val shellDisplay = display.shellDisplay ?: return null
        val modelLocation = shellDisplay.modelLocation ?: return null
        val textureLocation = shellDisplay.modelTexture?.let(::getTextureLocation) ?: return null
        val modelData = getModel(modelLocation) ?: return null
        return ShellRenderAsset(
            model = BedrockAmmoModel(modelData.pojo, modelData.version),
            textureLocation = textureLocation,
        )
    }

    private fun registerSoundReference(
        soundId: ResourceLocation?,
        sourceType: String,
        ownerId: ResourceLocation? = null,
        key: String? = null,
    ) {
        if (soundId == null) {
            return
        }
        soundResources.add(soundId)
        audioReferences.getOrPut(soundId) { LinkedHashSet() }
            .add(TACZAudioReference(sourceType = sourceType, ownerId = ownerId, key = key))
    }

    private fun parseGunDisplayDefinitions(
        rawDisplays: Map<ResourceLocation, TACZDisplayDefinition>,
        rawAdsPresets: Map<ResourceLocation, TACZDisplayDefinition>,
    ) {
        for ((id, def) in rawDisplays) {
            try {
                val display = DISPLAY_GSON.fromJson(def.raw, GunDisplay::class.java)
                // ads_preset 引用合并：内联 ads_path/ads_fov 优先，preset 只补缺。
                applyAdsPreset(display, id, rawAdsPresets)
                display.init()
                gunDisplays[id] = display
                display.sounds?.forEach { (soundKey, soundData) ->
                    registerSoundReference(soundData.sound, sourceType = "gun-display", ownerId = id, key = soundKey)
                    registerSoundReference(soundData.sound, sourceType = "server-sound", ownerId = id, key = soundKey)
                }
                // preload_sounds：上游在进入世界时预加载的音效键（sounds 映射的 key）。
                // 1.12.2 的 OpenAL 后端在资产重载时会预解码 manifest 里的全部音效，
                // 这里把列表项补登记进 manifest，保证未被其它路径引用时也不会漏预加载；
                // 同时容忍直接写完整音效 ID（含命名空间）的写法。
                display.preloadSounds?.forEach { preloadKey ->
                    val directSoundId = if (preloadKey.contains(':')) {
                        runCatching { ResourceLocation(preloadKey) }.getOrNull()
                    } else {
                        null
                    }
                    val soundId = display.sounds?.get(preloadKey)?.sound ?: directSoundId
                    if (soundId != null) {
                        registerSoundReference(soundId, sourceType = "gun-display-preload", ownerId = id, key = preloadKey)
                    }
                }
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to parse gun display: {}", id, e)
            }
        }
    }

    /**
     * 合并 display 引用的 ADS 预设：preset JSON 结构 { "ads_path": {...}, "ads_fov": {...} }。
     * 内联配置优先（applyPreset 只补 null 字段）；preset 缺失/坏 JSON 只记 warn 不失败。
     */
    private fun applyAdsPreset(
        display: GunDisplay,
        displayId: ResourceLocation,
        rawAdsPresets: Map<ResourceLocation, TACZDisplayDefinition>,
    ) {
        val presetId = display.getAdsPreset() ?: return
        val presetDef = rawAdsPresets[presetId]
        if (presetDef == null) {
            TACZLegacy.logger.warn(MARKER, "Gun display {} references ads preset {} but no such preset was scanned.", displayId, presetId)
            return
        }
        try {
            val presetPath = presetDef.raw.getAsJsonObject("ads_path")?.let { DISPLAY_GSON.fromJson(it, AdsPath::class.java) }
            val presetFov = presetDef.raw.getAsJsonObject("ads_fov")?.let { DISPLAY_GSON.fromJson(it, AdsFov::class.java) }
            display.applyPreset(presetPath, presetFov)
        } catch (e: Exception) {
            TACZLegacy.logger.warn(MARKER, "Gun display {} ads preset {} is malformed ({}); preset ignored.", displayId, presetId, e.message)
        }
    }

    private fun parseAmmoDisplayDefinitions(rawDisplays: Map<ResourceLocation, TACZDisplayDefinition>) {
        for ((id, def) in rawDisplays) {
            try {
                val display = DISPLAY_GSON.fromJson(def.raw, AmmoDisplay::class.java)
                display.init()
                ammoDisplays[id] = display
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to parse ammo display: {}", id, e)
            }
        }
    }

    private fun parseAttachmentDisplayDefinitions(rawDisplays: Map<ResourceLocation, TACZDisplayDefinition>) {
        for ((id, def) in rawDisplays) {
            try {
                val display = DISPLAY_GSON.fromJson(def.raw, AttachmentDisplay::class.java)
                display.init()
                attachmentDisplays[id] = display
                display.sounds?.forEach { (soundKey, soundData) ->
                    registerSoundReference(soundData.sound, sourceType = "attachment-display", ownerId = id, key = soundKey)
                }
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to parse attachment display: {}", id, e)
            }
        }
    }

    /** 变体/适配器 display 复用 AttachmentDisplay POJO；不注册音效引用。 */
    private fun parseAttachmentLikeDisplays(
        rawDisplays: Map<ResourceLocation, TACZDisplayDefinition>,
        target: MutableMap<ResourceLocation, AttachmentDisplay>,
        kind: String,
    ) {
        for ((id, def) in rawDisplays) {
            try {
                val display = DISPLAY_GSON.fromJson(def.raw, AttachmentDisplay::class.java)
                display.init()
                target[id] = display
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to parse {}: {}", kind, id, e)
            }
        }
    }

    private fun parseBlockDisplayDefinitions(rawDisplays: Map<ResourceLocation, TACZDisplayDefinition>) {        for ((id, def) in rawDisplays) {
            try {
                val display = DISPLAY_GSON.fromJson(def.raw, BlockDisplay::class.java)
                display.init()
                blockDisplays[id] = display
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to parse block display: {}", id, e)
            }
        }
    }

    private fun loadAssetsFromPack(
        packFile: File,
        neededModels: Set<ResourceLocation>,
        neededTextures: Set<ResourceLocation>,
        neededAnimations: Set<ResourceLocation>,
        neededScripts: Set<ResourceLocation>,
    ) {
        if (!packFile.exists()) return

        if (packFile.isDirectory) {
            loadFromDirectory(packFile, neededModels, neededTextures, neededAnimations, neededScripts)
        } else if (packFile.name.endsWith(".zip", ignoreCase = true)) {
            loadFromZip(packFile, neededModels, neededTextures, neededAnimations, neededScripts)
        }
    }

    /**
     * 全量枚举一个 gun_pack 的 assets/<ns>/scripts/ 下所有 .lua 脚本 id。
     * 支持目录与 zip 直读；配合全量加载，让 display 未引用但被 require() 的脚本也能进池。
     */
    private fun enumeratePackScriptIds(packFile: File): Set<ResourceLocation> {
        if (!packFile.exists()) return emptySet()
        val ids = LinkedHashSet<ResourceLocation>()
        if (packFile.isDirectory) {
            val root = packFile.toPath()
            val assetsDir = root.resolve("assets")
            if (Files.isDirectory(assetsDir)) {
                Files.list(assetsDir).use { nsDirs ->
                    for (nsDir in nsDirs) {
                        if (!Files.isDirectory(nsDir)) continue
                        val scriptsDir = nsDir.resolve("scripts")
                        if (!Files.isDirectory(scriptsDir)) continue
                        val ns = nsDir.fileName.toString()
                        Files.walk(scriptsDir).use { stream ->
                            stream.filter { file -> Files.isRegularFile(file) && file.toString().endsWith(".lua", ignoreCase = true) }
                                .forEach { file ->
                                    val rel = scriptsDir.relativize(file).toString().replace('\\', '/').removeSuffix(".lua")
                                    if (rel.isNotBlank()) {
                                        ids.add(ResourceLocation(ns, rel))
                                    }
                                }
                        }
                    }
                }
            }
        } else if (packFile.name.endsWith(".zip", ignoreCase = true)) {
            try {
                ZipFile(packFile).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (!name.startsWith("assets/") || !name.endsWith(".lua", ignoreCase = true)) continue
                        val rel = name.removePrefix("assets/")
                        val slash = rel.indexOf('/')
                        if (slash <= 0) continue
                        val ns = rel.substring(0, slash)
                        val rest = rel.substring(slash + 1)
                        if (!rest.startsWith("scripts/")) continue
                        val scriptPath = rest.removePrefix("scripts/").removeSuffix(".lua")
                        if (scriptPath.isNotBlank()) {
                            ids.add(ResourceLocation(ns, scriptPath))
                        }
                    }
                }
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to enumerate scripts from zip: {}", packFile.name, e)
            }
        }
        return ids
    }

    private fun loadAssetsFromClasspath(
        neededModels: Set<ResourceLocation>,
        neededTextures: Set<ResourceLocation>,
        neededAnimations: Set<ResourceLocation>,
        neededScripts: Set<ResourceLocation>,
    ) {
        for (modelLoc in neededModels) {
            if (models.containsKey(modelLoc)) continue
            val resourcePath = "assets/${modelLoc.namespace}/geo_models/${modelLoc.path}.json"
            openClasspathResource(resourcePath)?.bufferedReader(StandardCharsets.UTF_8)?.use { reader ->
                loadModelFromJson(modelLoc, reader.readText())
            }
        }
        for (texLoc in neededTextures) {
            if (textures.containsKey(texLoc)) continue
            val resourcePath = "assets/${texLoc.namespace}/${texLoc.path}"
            openClasspathResource(resourcePath)?.use { stream ->
                loadTextureFromStream(texLoc, stream)
            }
        }
        for (animLoc in neededAnimations) {
            if (animations.containsKey(animLoc) || gltfAnimations.containsKey(animLoc)) continue
            val bedrockPath = "assets/${animLoc.namespace}/animations/${animLoc.path}.animation.json"
            val gltfPath = "assets/${animLoc.namespace}/animations/${animLoc.path}.gltf"
            openClasspathResource(bedrockPath)?.bufferedReader(StandardCharsets.UTF_8)?.use { reader ->
                loadAnimationFromJson(animLoc, reader.readText())
            } ?: openClasspathResource(gltfPath)?.bufferedReader(StandardCharsets.UTF_8)?.use { reader ->
                loadGltfAnimationFromJson(animLoc, reader.readText()) { uri ->
                    openClasspathResource(resolveAnimationBufferPath(animLoc, uri))?.use { it.readBytes() }
                }
            }
        }
        for (scriptLoc in neededScripts) {
            if (pendingScriptSources.containsKey(scriptLoc) || scripts.containsKey(scriptLoc)) continue
            val resourcePath = "assets/${scriptLoc.namespace}/scripts/${scriptLoc.path}.lua"
            openClasspathResource(resourcePath)?.bufferedReader(StandardCharsets.UTF_8)?.use { reader ->
                pendingScriptSources[scriptLoc] = reader.readText()
            }
        }
    }

    private fun openClasspathResource(path: String): InputStream? =
        TACZClientAssetManager::class.java.classLoader.getResourceAsStream(path)

    // ------ ZIP loading ------

    private fun loadFromZip(
        file: File,
        neededModels: Set<ResourceLocation>,
        neededTextures: Set<ResourceLocation>,
        neededAnimations: Set<ResourceLocation>,
        neededScripts: Set<ResourceLocation>,
    ) {
        try {
            ZipFile(file).use { zip ->
                for (modelLoc in neededModels) {
                    if (models.containsKey(modelLoc)) continue
                    val entryPath = "assets/${modelLoc.namespace}/geo_models/${modelLoc.path}.json"
                    val entry = zip.getEntry(entryPath) ?: continue
                    try {
                        val json = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                        loadModelFromJson(modelLoc, json)
                    } catch (e: Exception) {
                        TACZLegacy.logger.warn(MARKER, "Failed to load model {} from {}", modelLoc, file.name, e)
                    }
                }
                for (texLoc in neededTextures) {
                    if (textures.containsKey(texLoc)) continue
                    // texLoc is already expanded: tacz:textures/gun/uv/ak47.png
                    val entryPath = "assets/${texLoc.namespace}/${texLoc.path}"
                    val entry = zip.getEntry(entryPath) ?: continue
                    try {
                        zip.getInputStream(entry).use { stream ->
                            loadTextureFromStream(texLoc, stream)
                        }
                    } catch (e: Exception) {
                        TACZLegacy.logger.warn(MARKER, "Failed to load texture {} from {}", texLoc, file.name, e)
                    }
                }
                for (animLoc in neededAnimations) {
                    if (animations.containsKey(animLoc) || gltfAnimations.containsKey(animLoc)) continue
                    val bedrockPath = "assets/${animLoc.namespace}/animations/${animLoc.path}.animation.json"
                    val gltfPath = "assets/${animLoc.namespace}/animations/${animLoc.path}.gltf"
                    val bedrockEntry = zip.getEntry(bedrockPath)
                    val gltfEntry = zip.getEntry(gltfPath)
                    try {
                        when {
                            bedrockEntry != null -> {
                                val json = zip.getInputStream(bedrockEntry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                                loadAnimationFromJson(animLoc, json)
                            }
                            gltfEntry != null -> {
                                val json = zip.getInputStream(gltfEntry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                                loadGltfAnimationFromJson(animLoc, json) { uri ->
                                    val resolvedEntry = zip.getEntry(resolveAnimationBufferPath(animLoc, uri)) ?: return@loadGltfAnimationFromJson null
                                    zip.getInputStream(resolvedEntry).use { it.readBytes() }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        TACZLegacy.logger.warn(MARKER, "Failed to load animation {} from {}", animLoc, file.name, e)
                    }
                }
                for (scriptLoc in neededScripts) {
                    if (pendingScriptSources.containsKey(scriptLoc) || scripts.containsKey(scriptLoc)) continue
                    val entryPath = "assets/${scriptLoc.namespace}/scripts/${scriptLoc.path}.lua"
                    val entry = zip.getEntry(entryPath) ?: continue
                    try {
                        val source = zip.getInputStream(entry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                        pendingScriptSources[scriptLoc] = source
                    } catch (e: Exception) {
                        TACZLegacy.logger.warn(MARKER, "Failed to read script {} from {}", scriptLoc, file.name, e)
                    }
                }
            }
        } catch (e: Exception) {
            TACZLegacy.logger.warn(MARKER, "Failed to open pack zip: {}", file.name, e)
        }
    }

    // ------ Directory loading ------

    private fun loadFromDirectory(
        root: File,
        neededModels: Set<ResourceLocation>,
        neededTextures: Set<ResourceLocation>,
        neededAnimations: Set<ResourceLocation>,
        neededScripts: Set<ResourceLocation>,
    ) {
        for (modelLoc in neededModels) {
            if (models.containsKey(modelLoc)) continue
            val filePath = root.toPath().resolve("assets/${modelLoc.namespace}/geo_models/${modelLoc.path}.json")
            if (!Files.isRegularFile(filePath)) continue
            try {
                val json = Files.newBufferedReader(filePath, StandardCharsets.UTF_8).use { it.readText() }
                loadModelFromJson(modelLoc, json)
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to load model {} from dir {}", modelLoc, root.name, e)
            }
        }
        for (texLoc in neededTextures) {
            if (textures.containsKey(texLoc)) continue
            val filePath = root.toPath().resolve("assets/${texLoc.namespace}/${texLoc.path}")
            if (!Files.isRegularFile(filePath)) continue
            try {
                Files.newInputStream(filePath).use { stream ->
                    loadTextureFromStream(texLoc, stream)
                }
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to load texture {} from dir {}", texLoc, root.name, e)
            }
        }
        for (animLoc in neededAnimations) {
            if (animations.containsKey(animLoc) || gltfAnimations.containsKey(animLoc)) continue
            val bedrockPath = root.toPath().resolve("assets/${animLoc.namespace}/animations/${animLoc.path}.animation.json")
            val gltfPath = root.toPath().resolve("assets/${animLoc.namespace}/animations/${animLoc.path}.gltf")
            try {
                when {
                    Files.isRegularFile(bedrockPath) -> {
                        val json = Files.newBufferedReader(bedrockPath, StandardCharsets.UTF_8).use { it.readText() }
                        loadAnimationFromJson(animLoc, json)
                    }
                    Files.isRegularFile(gltfPath) -> {
                        val json = Files.newBufferedReader(gltfPath, StandardCharsets.UTF_8).use { it.readText() }
                        loadGltfAnimationFromJson(animLoc, json) { uri ->
                            val resolved = root.toPath().resolve(resolveAnimationBufferPath(animLoc, uri))
                            if (Files.isRegularFile(resolved)) Files.readAllBytes(resolved) else null
                        }
                    }
                }
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to load animation {} from dir {}", animLoc, root.name, e)
            }
        }
        for (scriptLoc in neededScripts) {
            if (pendingScriptSources.containsKey(scriptLoc) || scripts.containsKey(scriptLoc)) continue
            val filePath = root.toPath().resolve("assets/${scriptLoc.namespace}/scripts/${scriptLoc.path}.lua")
            if (!Files.isRegularFile(filePath)) continue
            try {
                val source = Files.newBufferedReader(filePath, StandardCharsets.UTF_8).use { it.readText() }
                pendingScriptSources[scriptLoc] = source
            } catch (e: Exception) {
                TACZLegacy.logger.warn(MARKER, "Failed to read script source {} from dir {}", scriptLoc, root.name, e)
            }
        }
    }

    // ------ Model parsing ------

    private fun parseBedrockModelJson(id: ResourceLocation, json: String): ModelData? {
        val reader = JsonReader(StringReader(json))
        reader.isLenient = true
        val pojo = MODEL_GSON.fromJson<BedrockModelPOJO>(reader, BedrockModelPOJO::class.java)
        val version = BedrockVersion.fromPojo(pojo) ?: run {
            TACZLegacy.logger.warn(MARKER, "Unknown bedrock format version in model {}: {}", id, pojo.formatVersion)
            return null
        }
        return ModelData(pojo, version)
    }

    /**
     * Lazily resolve a bedrock model from classpath, then opened gun packs (directory / zip).
     * Returns null when no `.json` exists or the model parses empty.
     */
    private fun obtainBedrockModel(id: ResourceLocation): ModelData? {
        val modelPath = "geo_models/${id.path}.json"
        val stream = openClasspathResource("assets/${id.namespace}/$modelPath")
            ?: openPackAsset(ResourceLocation(id.namespace, modelPath))
        stream ?: return null
        return try {
            val json = stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            parseBedrockModelJson(id, json)
        } catch (e: Exception) {
            TACZLegacy.logger.warn(MARKER, "Failed to parse bedrock model {}: {}", id, e.message)
            null
        }
    }

    /** 预热路径遗留入口：解析并写入模型缓存；懒加载路径走 [obtainBedrockModel]。 */
    private fun loadModelFromJson(id: ResourceLocation, json: String) {
        parseBedrockModelJson(id, json)?.let { models[id] = it }
    }

    // ------ Texture loading ------

    private fun loadTextureFromStream(id: ResourceLocation, stream: InputStream) {
        val image: BufferedImage = ImageIO.read(stream) ?: run {
            TACZLegacy.logger.warn(MARKER, "Failed to decode image: {}", id)
            return
        }
        val dynamicTexture = DynamicTexture(image)
        val textureManager: TextureManager = Minecraft.getMinecraft().textureManager
        // Register with a unique location under tacz_dynamic namespace to avoid collision
        val registeredLoc = textureManager.getDynamicTextureLocation("tacz_pack", dynamicTexture)
        textures[id] = registeredLoc
        if (isAttachmentSlotTexture(id)) {
            val guiTexture = DynamicTexture(buildGuiSlotThumbnail(image))
            guiSlotTextures[id] = textureManager.getDynamicTextureLocation("tacz_pack_gui_slot", guiTexture)
        }
    }

    private fun isAttachmentSlotTexture(id: ResourceLocation): Boolean = id.path.startsWith("attachment/slot/")

    private fun buildGuiSlotThumbnail(source: BufferedImage): BufferedImage {
        val bled = bleedTransparentPixelRgb(source)
        val thumbnail = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
        val graphics = thumbnail.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED)
        graphics.drawImage(bled, 0, 0, 16, 16, null)
        graphics.dispose()
        return bleedTransparentPixelRgb(thumbnail)
    }

    private fun bleedTransparentPixelRgb(source: BufferedImage): BufferedImage {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        val visited = BooleanArray(width * height)
        val queue = ArrayDeque<Int>()

        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val argb = source.getRGB(x, y)
                pixels[index] = argb
                if (((argb ushr 24) and 0xFF) > 0) {
                    visited[index] = true
                    queue.addLast(index)
                }
            }
        }

        while (!queue.isEmpty()) {
            val index = queue.removeFirst()
            val x = index % width
            val y = index / width
            val rgb = pixels[index] and 0x00FFFFFF

            if (x > 0) {
                val left = index - 1
                if (!visited[left]) {
                    visited[left] = true
                    pixels[left] = rgb
                    queue.addLast(left)
                }
            }
            if (x + 1 < width) {
                val right = index + 1
                if (!visited[right]) {
                    visited[right] = true
                    pixels[right] = rgb
                    queue.addLast(right)
                }
            }
            if (y > 0) {
                val up = index - width
                if (!visited[up]) {
                    visited[up] = true
                    pixels[up] = rgb
                    queue.addLast(up)
                }
            }
            if (y + 1 < height) {
                val down = index + width
                if (!visited[down]) {
                    visited[down] = true
                    pixels[down] = rgb
                    queue.addLast(down)
                }
            }
        }

        val result = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        result.setRGB(0, 0, width, height, pixels, 0, width)
        return result
    }

    // ------ Animation parsing ------

    private fun loadAnimationFromJson(id: ResourceLocation, json: String) {
        val reader = JsonReader(StringReader(json))
        reader.isLenient = true
        val animFile = ANIMATION_GSON.fromJson<BedrockAnimationFile>(reader, BedrockAnimationFile::class.java)
        if (animFile?.animations == null || animFile.animations.isEmpty()) {
            TACZLegacy.logger.warn(MARKER, "Animation file has no animations: {}", id)
            return
        }
        animations[id] = animFile
        for ((animationName, animation) in animFile.animations) {
            val soundEffects = animation.soundEffects ?: continue
            for (entry in soundEffects.keyframes.double2ObjectEntrySet()) {
                registerSoundReference(
                    soundId = entry.value,
                    sourceType = "animation-keyframe",
                    ownerId = id,
                    key = "$animationName@${entry.doubleKey}",
                )
            }
        }
    }

    private fun loadGltfAnimationFromJson(
        id: ResourceLocation,
        json: String,
        resolver: (String) -> ByteArray?,
    ) {
        val gltfAnimation = GltfAnimationParser.parse(json) { uri -> resolver(uri) }
        if (gltfAnimation.animations.isEmpty()) {
            TACZLegacy.logger.warn(MARKER, "glTF animation file has no animations: {}", id)
            return
        }
        gltfAnimations[id] = gltfAnimation
    }

    private fun resolveAnimationBufferPath(id: ResourceLocation, uri: String): String {
        val normalized = uri.replace('\\', '/').removePrefix("./")
        if (normalized.contains(':')) {
            val resource = ResourceLocation(normalized)
            return "assets/${resource.namespace}/animations/${resource.path}"
        }
        val baseDir = id.path.substringBeforeLast('/', "")
        val resolved = if (baseDir.isEmpty()) normalized else "$baseDir/$normalized"
        return "assets/${id.namespace}/animations/$resolved"
    }

    private fun obtainGltfMesh(id: ResourceLocation): StaticMeshData? {
        val meshPath = "geo_models/${id.path}.gltf"
        val classpathStream = openClasspathResource("assets/${id.namespace}/$meshPath")
            ?: openPackAsset(ResourceLocation(id.namespace, meshPath))
        classpathStream ?: return null
        return try {
            val json = classpathStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            GltfMeshParser.parse(json) { uri ->
                val resolvedPath = resolveMeshBufferPath(id, uri)
                openClasspathResource(resolvedPath)?.use { it.readBytes() }
                    ?: openPackAsset(ResourceLocation(id.namespace, resolvedPath.removePrefix("assets/${id.namespace}/")))?.use { it.readBytes() }
            }
        } catch (e: Exception) {
            TACZLegacy.logger.warn(MARKER, "Failed to parse glTF mesh {}: {}", id, e.message)
            null
        }
    }

    private fun resolveMeshBufferPath(id: ResourceLocation, uri: String): String {
        val normalized = uri.replace('\\', '/').removePrefix("./")
        if (normalized.contains(':')) {
            val resource = ResourceLocation(normalized)
            return "assets/${resource.namespace}/geo_models/${resource.path}"
        }
        val baseDir = id.path.substringBeforeLast('/', "")
        val resolved = if (baseDir.isEmpty()) normalized else "$baseDir/$normalized"
        return "assets/${id.namespace}/geo_models/$resolved"
    }

    private fun obtainObjMesh(id: ResourceLocation): StaticMeshData? {
        val meshPath = "geo_models/${id.path}.obj"
        val stream = openClasspathResource("assets/${id.namespace}/$meshPath")
            ?: openPackAsset(ResourceLocation(id.namespace, meshPath))
        stream ?: return null
        return try {
            val text = stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val data = ObjMeshParser.parse(text) { relative ->
                val resolved = resolveObjSidecarPath(id, relative)
                openClasspathResource(resolved)?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
                    ?: openPackAsset(ResourceLocation(id.namespace, resolved.removePrefix("assets/${id.namespace}/")))
                        ?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
            }
            // OBJ models come from arbitrary DCC exports: center the box on the origin and
            // normalize the largest edge to one model unit, so foreign-scale models render sensibly.
            MeshBounds.centerAndNormalize(data, true, true, 1.0F)
            data
        } catch (e: Exception) {
            TACZLegacy.logger.warn(MARKER, "Failed to parse OBJ mesh {}: {}", id, e.message)
            null
        }
    }

    /** Resolve an OBJ sidecar (e.g. a {@code .mtl} library) URI relative to the model's own directory. */
    private fun resolveObjSidecarPath(id: ResourceLocation, uri: String): String {
        val normalized = uri.replace('\\', '/').removePrefix("./")
        if (normalized.contains(':')) {
            val resource = ResourceLocation(normalized)
            return "assets/${resource.namespace}/geo_models/${resource.path}"
        }
        val baseDir = id.path.substringBeforeLast('/', "")
        val resolved = if (baseDir.isEmpty()) normalized else "$baseDir/$normalized"
        return "assets/${id.namespace}/geo_models/$resolved"
    }

    // ------ Script loading ------

    private fun createSecureGlobals(): Globals {
        val globals = Globals()
        globals.load(JseBaseLib())
        globals.load(PackageLib())
        globals.load(Bit32Lib())
        globals.load(TableLib())
        globals.load(org.luaj.vm2.lib.StringLib())
        globals.load(JseMathLib())
        LuaC.install(globals)
        // 建立沙盒：枪包脚本只能通过 require 引用其它枪包脚本，不允许读取/执行本地文件
        globals.set("dofile", LuaValue.NIL)
        globals.set("loadfile", LuaValue.NIL)
        // S9 F01：require 搜索器截断为仅 preload——默认的文件/Java 类搜索器允许
        // require("os")/("io")/("luajava") 恢复系统库，必须摘除（安全记录 2026-11-12 F01）。
        com.tacz.legacy.common.resource.LuaSandbox.hardenRequireToPreload(globals)
        return globals
    }

    private fun loadScriptFromSource(id: ResourceLocation, source: String) {
        val globals = createSecureGlobals()
        for (lib in luaLibraries) {
            lib.install(globals)
        }
        // Install previously loaded scripts as require()-able modules.
        // Gun pack scripts use require("{namespace}_{path}") to reference each other.
        val preload = globals.get("package").get("preload")
        if (preload is LuaTable) {
            for ((scriptId, scriptTable) in scripts) {
                val requireName = "${scriptId.namespace}_${scriptId.path}"
                preload.set(requireName, object : org.luaj.vm2.lib.ZeroArgFunction() {
                    override fun call(): LuaValue = scriptTable
                })
            }
        }
        val chunk = globals.load(source, id.toString())
        val result = chunk.call()
        if (result is LuaTable) {
            // Also mirror constants onto the returned script table for compatibility
            // with scripts that access them through `self`/`this` instead of globals.
            for (lib in luaLibraries) {
                lib.install(result)
            }
            scripts[id] = result
        } else {
            TACZLegacy.logger.warn(MARKER, "Script {} did not return a table", id)
        }
    }

    /**
     * Resolve all pending script sources with a dependency-aware retry loop.
     * Scripts may require() other scripts; we load repeatedly until no progress is made.
     */
    private fun resolveAllScripts() {
        val remaining = LinkedHashMap(pendingScriptSources)
        var lastSize = -1
        while (remaining.isNotEmpty() && remaining.size != lastSize) {
            lastSize = remaining.size
            val iterator = remaining.entries.iterator()
            while (iterator.hasNext()) {
                val (id, source) = iterator.next()
                try {
                    loadScriptFromSource(id, source)
                    iterator.remove()
                } catch (_: Exception) {
                    // Likely a require() for a script not yet loaded — will retry
                }
            }
        }
        if (remaining.isNotEmpty()) {
            for (id in remaining.keys) {
                TACZLegacy.logger.warn(MARKER, "Script {} could not be resolved (unmet require dependency)", id)
            }
        }
        pendingScriptSources.clear()
    }
}
