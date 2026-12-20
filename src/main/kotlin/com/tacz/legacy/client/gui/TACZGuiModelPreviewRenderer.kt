package com.tacz.legacy.client.gui

import com.tacz.legacy.TACZLegacy
import com.tacz.legacy.api.item.IAttachment
import com.tacz.legacy.api.item.IAmmo
import com.tacz.legacy.api.item.IGun
import com.tacz.legacy.api.item.attachment.AttachmentType
import com.tacz.legacy.client.event.FirstPersonRenderMatrices
import com.tacz.legacy.client.model.BedrockAnimatedModel
import com.tacz.legacy.client.model.BedrockAttachmentModel
import com.tacz.legacy.client.model.BedrockGunModel
import com.tacz.legacy.client.model.bedrock.BedrockModel
import com.tacz.legacy.client.model.functional.BeamRenderer
import com.tacz.legacy.client.renderer.bloom.TACZBloomBridge
import com.tacz.legacy.client.resource.TACZClientAssetManager
import com.tacz.legacy.client.resource.pojo.TransformScale
import com.tacz.legacy.client.resource.pojo.display.ammo.AmmoDisplay
import com.tacz.legacy.client.resource.pojo.display.attachment.AttachmentDisplay
import com.tacz.legacy.client.resource.pojo.display.block.BlockDisplay
import com.tacz.legacy.client.resource.pojo.display.gun.GunDisplay
import com.tacz.legacy.common.item.LegacyBlockItem
import com.tacz.legacy.common.resource.TACZGunPackPresentation
import com.tacz.legacy.common.resource.TACZGunPackRuntimeRegistry
import com.tacz.legacy.common.resource.TACZRuntimeSnapshot
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.GlStateManager
import net.minecraft.client.renderer.RenderHelper
import net.minecraft.item.ItemStack
import net.minecraft.util.ResourceLocation
import org.joml.Matrix4f
import org.joml.Vector3f
import org.lwjgl.BufferUtils
import org.lwjgl.opengl.GL11

internal object TACZGuiPreviewResolver {
    internal enum class PreviewKind {
        GUN,
        ATTACHMENT,
        AMMO,
        BLOCK,
    }

    internal data class PreviewTarget(
        val kind: PreviewKind,
        val displayId: ResourceLocation,
    )

    fun resolve(
        stack: ItemStack,
        snapshot: TACZRuntimeSnapshot = TACZGunPackRuntimeRegistry.getSnapshot(),
    ): PreviewTarget? {
        if (stack.isEmpty) {
            return null
        }
        val item = stack.item
        return when (item) {
            is IGun -> TACZGunPackPresentation.resolveGunDisplayId(snapshot, item.getGunId(stack))
                ?.let { PreviewTarget(PreviewKind.GUN, it) }
            is IAttachment -> TACZGunPackPresentation.resolveAttachmentDisplayId(snapshot, item.getAttachmentId(stack))
                ?.let { PreviewTarget(PreviewKind.ATTACHMENT, it) }
            is IAmmo -> TACZGunPackPresentation.resolveAmmoDisplayId(snapshot, item.getAmmoId(stack))
                ?.let { PreviewTarget(PreviewKind.AMMO, it) }
            is LegacyBlockItem -> TACZGunPackPresentation.resolveBlockDisplayId(snapshot, item.getBlockId(stack))
                ?.let { PreviewTarget(PreviewKind.BLOCK, it) }
            else -> null
        }
    }
}

internal object TACZGuiModelPreviewRenderer {
    private data class ResolvedPreviewModel(
        val modelId: ResourceLocation,
        val modelData: TACZClientAssetManager.ModelData,
        val textureLocation: ResourceLocation,
        val scaleMultiplier: Vector3f,
        val verticalOffset: Float,
        val attachmentModel: BedrockAttachmentModel? = null,
    )

    /** 模型几何中心（基岩版像素坐标），按 ModelData 缓存。 */
    private val modelCenters = java.util.WeakHashMap<TACZClientAssetManager.ModelData, FloatArray?>()

    /** 模型实际渲染包围盒（经过骨骼/方块旋转后的方块坐标），按 ModelData 缓存。 */
    private val modelBoundsCache = java.util.WeakHashMap<TACZClientAssetManager.ModelData, PreviewBounds?>()

    private data class PreviewBounds(
        val minX: Float,
        val minY: Float,
        val minZ: Float,
        val maxX: Float,
        val maxY: Float,
        val maxZ: Float,
    )

    private data class PreviewFitResult(
        val scaleFactor: Float,
        val centerX: Float,
        val centerY: Float,
    )

    /** 预览解析失败原因去重上报，避免每帧刷屏。 */
    private val debugReported = HashSet<String>()

    fun renderStackPreview(
        stack: ItemStack,
        centerX: Float,
        centerY: Float,
        scale: Float,
        yaw: Float = -30.0f,
        pitch: Float = 12.0f,
        refitAttachmentType: AttachmentType = AttachmentType.NONE,
        fitWidth: Float = 0.0f,
        fitHeight: Float = 0.0f,
    ): Boolean {
        if (stack.isEmpty || scale <= 0.0f) {
            return false
        }
        val target = TACZGuiPreviewResolver.resolve(stack) ?: return debugFail(null, "resolve ${stack.item.registryName}")
        if (target.kind == TACZGuiPreviewResolver.PreviewKind.GUN && renderGunStackPreview(stack, target.displayId, centerX, centerY, scale, yaw, pitch, refitAttachmentType, fitWidth, fitHeight)) {
            return true
        }
        val resolved = when (target.kind) {
            TACZGuiPreviewResolver.PreviewKind.GUN -> resolveGun(target.displayId)
            TACZGuiPreviewResolver.PreviewKind.ATTACHMENT -> resolveAttachment(stack, target.displayId)
            TACZGuiPreviewResolver.PreviewKind.AMMO -> resolveAmmo(target.displayId)
            TACZGuiPreviewResolver.PreviewKind.BLOCK -> resolveBlock(target.displayId)
        } ?: return false
        return renderModel(stack, resolved, centerX, centerY, scale, yaw, pitch)
    }

    private fun renderGunStackPreview(
        stack: ItemStack,
        displayId: ResourceLocation,
        centerX: Float,
        centerY: Float,
        scale: Float,
        yaw: Float,
        pitch: Float,
        refitAttachmentType: AttachmentType,
        fitWidth: Float = 0.0f,
        fitHeight: Float = 0.0f,
    ): Boolean {
        val display: GunDisplay = TACZClientAssetManager.getGunDisplay(displayId) ?: return false
        val displayInstance = TACZClientAssetManager.getGunDisplayInstance(displayId) ?: return false
        val model = displayInstance.gunModel ?: return false
        val textureId = displayInstance.modelTexture ?: return false
        val textureLocation = TACZClientAssetManager.getTextureLocation(textureId) ?: return false
        val scaleMultiplier = transformScaleMultiplier(display.transform?.scale, 1.0f)
        val modelData = display.modelLocation?.let(TACZClientAssetManager::getModel)

        val mc = Minecraft.getMinecraft()
        mc.textureManager.bindTexture(textureLocation)

        // 工作台预览（不对准某个配件槽位）时按枪模型几何中心居中，不套用改装界面视角矩阵；
        // 保留配件槽位时继续走 applyPreviewViewMatrix。
        val gunCenter = if (refitAttachmentType == AttachmentType.NONE) {
            modelData?.let(::modelCenter)
        } else {
            null
        }

        var drawCenterX = centerX
        var drawCenterY = centerY
        var drawScale = scale
        if (fitWidth > 0.0f && fitHeight > 0.0f && refitAttachmentType == AttachmentType.NONE && gunCenter != null) {
            val bounds = modelData?.let(::modelBounds)
            if (bounds != null) {
                val fit = computePreviewFit(
                    bounds = bounds,
                    gunCenter = gunCenter,
                    centerX = centerX,
                    centerY = centerY,
                    scale = scale,
                    scaleMultiplier = scaleMultiplier,
                    yaw = yaw,
                    pitch = pitch,
                    fitWidth = fitWidth,
                    fitHeight = fitHeight,
                )
                drawScale = scale * fit.scaleFactor
                drawCenterX = fit.centerX
                drawCenterY = fit.centerY
            }
        }

        GlStateManager.pushMatrix()
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f)
        GlStateManager.translate(drawCenterX, drawCenterY, 300.0f)
        GlStateManager.scale(drawScale * scaleMultiplier.x, drawScale * scaleMultiplier.y, drawScale * scaleMultiplier.z)
        GlStateManager.rotate(180.0f, 0.0f, 0.0f, 1.0f)
        GlStateManager.rotate(yaw, 0.0f, 1.0f, 0.0f)
        GlStateManager.rotate(pitch, 1.0f, 0.0f, 0.0f)
        if (gunCenter == null) {
            applyPreviewViewMatrix(model, refitAttachmentType)
        } else {
            GlStateManager.rotate(GUN_PREVIEW_SIDE_YAW, 0.0f, 1.0f, 0.0f)
        }
        if (gunCenter != null) {
            GlStateManager.translate(gunCenter[0] / 16.0f, 1.5f - gunCenter[1] / 16.0f, -gunCenter[2] / 16.0f)
        } else {
            GlStateManager.translate(0.0f, 1.8f, 0.0f)
        }
        GlStateManager.scale(-1.0f, -1.0f, 1.0f)

        RenderHelper.enableGUIStandardItemLighting()
        GlStateManager.enableLighting()
        GlStateManager.enableRescaleNormal()
        GlStateManager.enableBlend()
        GlStateManager.disableCull()
        GlStateManager.tryBlendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA,
            GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE,
            GlStateManager.DestFactor.ZERO,
        )
        // enable_transparency：半透明枪模型在 GUI 预览里同样关闭 alpha test，否则贴图 alpha 被裁成硬边。
        if (displayInstance.isEnableTransparency) {
            GlStateManager.disableAlpha()
        } else {
            GlStateManager.enableAlpha()
        }

        displayInstance.setActiveGunTexture(textureLocation)
        model.renderHand = false
        val previousBeamContext = BeamRenderer.pushRenderContext(BeamRenderer.RenderContext.GUI_PREVIEW)
        try {
            model.render(stack)
        } finally {
            BeamRenderer.popRenderContext(previousBeamContext)
        }
        captureBloomIfSupported(textureLocation, model) {
            model.renderHand = false
            model.renderBloom(stack)
        }
        model.cleanAnimationTransform()
        model.cleanCameraAnimationTransform()

        GlStateManager.enableAlpha()
        GlStateManager.enableCull()
        GlStateManager.disableBlend()
        GlStateManager.disableRescaleNormal()
        RenderHelper.disableStandardItemLighting()
        GlStateManager.popMatrix()
        return true
    }

    private fun applyPreviewViewMatrix(model: BedrockGunModel, refitAttachmentType: AttachmentType) {
        val matrix = previewViewMatrix(model, refitAttachmentType)
        GlStateManager.translate(0.0f, 1.5f, 0.0f)
        multiplyMatrix(matrix)
        GlStateManager.translate(0.0f, -1.5f, 0.0f)
    }

    private fun previewViewMatrix(model: BedrockGunModel, refitAttachmentType: AttachmentType): Matrix4f {
        val nodePath = FirstPersonRenderMatrices.fromBedrockPath(model.getRefitAttachmentViewPath(refitAttachmentType))
        return FirstPersonRenderMatrices.buildPositioningNodeInverse(nodePath)
    }

    private fun multiplyMatrix(matrix: Matrix4f) {
        MATRIX_BUFFER.clear()
        matrix.get(MATRIX_BUFFER)
        MATRIX_BUFFER.rewind()
        GL11.glMultMatrix(MATRIX_BUFFER)
    }

    private fun resolveGun(displayId: ResourceLocation): ResolvedPreviewModel? {
        val display: GunDisplay = TACZClientAssetManager.getGunDisplay(displayId) ?: return null
        val modelId = display.modelLocation ?: return null
        val textureId = display.modelTexture ?: return null
        val modelData = TACZClientAssetManager.getModel(modelId) ?: return null
        val textureLocation = TACZClientAssetManager.getTextureLocation(textureId) ?: return null
        return ResolvedPreviewModel(
            modelId = modelId,
            modelData = modelData,
            textureLocation = textureLocation,
            scaleMultiplier = transformScaleMultiplier(display.transform?.scale, 1.0f),
            verticalOffset = 1.8f,
        )
    }

    private fun resolveAttachment(stack: ItemStack, displayId: ResourceLocation): ResolvedPreviewModel? {
        val display: AttachmentDisplay = TACZClientAssetManager.getAttachmentDisplay(displayId) ?: return null
        val modelId = display.model ?: return null
        val textureId = display.texture ?: return null
        val modelData = TACZClientAssetManager.getModel(modelId) ?: return null
        val textureLocation = TACZClientAssetManager.getTextureLocation(textureId) ?: return null
        // 优先取 ClientAttachmentIndex 的 BedrockAttachmentModel：其构造器隐藏 division 等光学节点，
        // 否则回退裸 BedrockModel 时瞄具遮罩/十字分划会被当普通几何体渲染出来。
        val attachmentId = (stack.item as? IAttachment)?.getAttachmentId(stack)
        val attachmentModel = attachmentId?.let { TACZClientAssetManager.getAttachmentIndex(it)?.attachmentModel }
        return ResolvedPreviewModel(
            modelId = modelId,
            modelData = modelData,
            textureLocation = textureLocation,
            scaleMultiplier = Vector3f(1.0f, 1.0f, 1.0f),
            verticalOffset = 1.65f,
            attachmentModel = attachmentModel,
        )
    }

    private fun resolveAmmo(displayId: ResourceLocation): ResolvedPreviewModel? {
        val display: AmmoDisplay = TACZClientAssetManager.getAmmoDisplay(displayId) ?: return null
        val modelId = display.modelLocation ?: return null
        val textureId = display.modelTexture ?: return null
        val modelData = TACZClientAssetManager.getModel(modelId) ?: return null
        val textureLocation = TACZClientAssetManager.getTextureLocation(textureId) ?: return null
        return ResolvedPreviewModel(
            modelId = modelId,
            modelData = modelData,
            textureLocation = textureLocation,
            scaleMultiplier = transformScaleMultiplier(display.transform?.scale, 0.95f),
            verticalOffset = 1.6f,
        )
    }

    private fun resolveBlock(displayId: ResourceLocation): ResolvedPreviewModel? {
        val display: BlockDisplay = TACZClientAssetManager.getBlockDisplay(displayId) ?: return null
        val modelId = display.modelLocation ?: return null
        val textureId = display.modelTexture ?: return null
        val modelData = TACZClientAssetManager.getModel(modelId) ?: return null
        val textureLocation = TACZClientAssetManager.getTextureLocation(textureId) ?: return null
        return ResolvedPreviewModel(
            modelId = modelId,
            modelData = modelData,
            textureLocation = textureLocation,
            scaleMultiplier = Vector3f(1.0f, 1.0f, 1.0f),
            verticalOffset = 1.4f,
        )
    }

    private fun renderModel(
        stack: ItemStack,
        resolved: ResolvedPreviewModel,
        centerX: Float,
        centerY: Float,
        scale: Float,
        yaw: Float,
        pitch: Float,
    ): Boolean {
        // 附件优先用 BedrockAttachmentModel（隐藏 division 光学节点），否则取缓存的静态裸模型；
        // 两者都取不到返回 false，调用方才会回退 2D 图标。
        val model: BedrockModel = resolved.attachmentModel
            ?: TACZClientAssetManager.getStaticBlockModel(resolved.modelId)
            ?: return false
        val mc = Minecraft.getMinecraft()
        mc.textureManager.bindTexture(resolved.textureLocation)

        GlStateManager.pushMatrix()
        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f)
        GlStateManager.translate(centerX, centerY, 300.0f)
        GlStateManager.scale(scale * resolved.scaleMultiplier.x, scale * resolved.scaleMultiplier.y, scale * resolved.scaleMultiplier.z)
        GlStateManager.rotate(180.0f, 0.0f, 0.0f, 1.0f)
        GlStateManager.rotate(yaw, 0.0f, 1.0f, 0.0f)
        GlStateManager.rotate(pitch, 1.0f, 0.0f, 0.0f)
        // 以模型几何包围盒中位数中心为旋转/显示中心，避免非 1x1 模型（工作台、高配件）偏移；取不到才回退固定偏移。
        val center = modelCenter(resolved.modelData)
        if (center != null) {
            GlStateManager.translate(center[0] / 16.0f, 1.5f - center[1] / 16.0f, -center[2] / 16.0f)
        } else {
            GlStateManager.translate(0.0f, resolved.verticalOffset, 0.0f)
        }
        GlStateManager.scale(-1.0f, -1.0f, 1.0f)

        RenderHelper.enableGUIStandardItemLighting()
        GlStateManager.enableLighting()
        GlStateManager.enableRescaleNormal()
        GlStateManager.enableBlend()
        GlStateManager.disableCull()
        GlStateManager.tryBlendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA,
            GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
            GlStateManager.SourceFactor.ONE,
            GlStateManager.DestFactor.ZERO,
        )

        if (model is BedrockAttachmentModel) {
            model.render(stack, null)
        } else {
            model.render()
        }
        captureBloomIfSupported(resolved.textureLocation, model) {
            if (model is BedrockAttachmentModel) {
                model.renderBloom(stack, null)
            } else {
                model.renderBloom()
            }
        }

        GlStateManager.enableCull()
        GlStateManager.disableBlend()
        GlStateManager.disableRescaleNormal()
        RenderHelper.disableStandardItemLighting()
        GlStateManager.popMatrix()
        return true
    }

    private fun captureBloomIfSupported(
        texture: ResourceLocation,
        model: BedrockModel,
        renderBloom: () -> Unit,
    ) {
        when (model) {
            is BedrockAnimatedModel -> {
                val snapshot = model.captureRenderState()
                TACZBloomBridge.captureCurrentModelBloom(texture) {
                    model.restoreRenderState(snapshot)
                    renderBloom()
                    model.cleanAnimationTransform()
                    model.cleanCameraAnimationTransform()
                }
            }
            else -> {
                TACZBloomBridge.captureCurrentModelBloom(texture, renderBloom)
            }
        }
    }

    private fun transformScaleMultiplier(scale: TransformScale?, fallback: Float): Vector3f {
        val vector = scale?.fixed ?: scale?.thirdPerson ?: scale?.ground
            ?: return Vector3f(fallback, fallback, fallback)
        // 非有限值回退安全比例；其余逐轴保留作者比例，不做平均。
        if (!vector.x.isFinite() || !vector.y.isFinite() || !vector.z.isFinite()) {
            return Vector3f(fallback, fallback, fallback)
        }
        return Vector3f(vector.x, vector.y, vector.z)
    }

    /**
     * 计算模型所有方块中心点的逐轴中位数（基岩版像素）作为预览居中基准。
     * 中位数对远离主体的离群骨骼不敏感；左右对称模型（附件、方块）与包围盒中心等价。
     */
    private fun modelCenter(modelData: TACZClientAssetManager.ModelData): FloatArray? {
        modelCenters[modelData]?.let { return it }
        val bones = modelData.pojo.geometryModelNew?.bones ?: modelData.pojo.geometryModelLegacy?.bones
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        val zs = ArrayList<Float>()
        bones.orEmpty().forEach { bone ->
            bone.cubes.orEmpty().forEach { cube ->
                val origin = cube.origin
                val size = cube.size
                if (origin != null && size != null && origin.size >= 3 && size.size >= 3) {
                    xs.add(origin[0] + size[0] / 2.0f)
                    ys.add(origin[1] + size[1] / 2.0f)
                    zs.add(origin[2] + size[2] / 2.0f)
                }
            }
        }
        val center = if (xs.isEmpty()) null else floatArrayOf(median(xs), median(ys), median(zs))
        modelCenters[modelData] = center
        return center
    }

    private fun median(values: ArrayList<Float>): Float {
        values.sort()
        val size = values.size
        if (size % 2 == 1) return values[size / 2]
        return (values[size / 2 - 1] + values[size / 2]) / 2.0f
    }

    /**
     * 计算预览模型实际渲染包围盒（方块坐标，已应用骨骼与方块旋转）。
     * 与 BedrockModel/BedrockPart 的坐标转换保持一致，用于把超重型枪械（如 ocle:locjm）
     * 的 3D 预览缩放到 HUD 卡片区域内，避免巨型模型溢出到整个屏幕底部。
     */
    private fun modelBounds(modelData: TACZClientAssetManager.ModelData): PreviewBounds? {
        if (modelBoundsCache.containsKey(modelData)) {
            return modelBoundsCache[modelData]
        }
        val bounds = computeModelBounds(modelData)
        modelBoundsCache[modelData] = bounds
        return bounds
    }

    private fun computeModelBounds(modelData: TACZClientAssetManager.ModelData): PreviewBounds? {
        val bones = modelData.pojo.geometryModelNew?.bones
            ?: modelData.pojo.geometryModelLegacy?.bones
            ?: return null
        val boneByName = HashMap<String, com.tacz.legacy.client.resource.pojo.model.BonesItem>()
        for (bone in bones) {
            val name = bone.name ?: continue
            boneByName.putIfAbsent(name, bone)
        }
        val matrixCache = HashMap<String, Matrix4f>()
        val visiting = HashSet<String>()

        fun resolveBoneMatrix(name: String): Matrix4f? {
            matrixCache[name]?.let { return Matrix4f(it) }
            if (!visiting.add(name)) return null
            val bone = boneByName[name]
            if (bone == null) {
                visiting.remove(name)
                return null
            }
            val local = Matrix4f()
            val pivot = bone.pivot
            val parentName = bone.parent
            if (pivot != null && pivot.size >= 3) {
                val parentPivot = parentName?.let { boneByName[it]?.pivot }
                if (parentPivot != null && parentPivot.size >= 3) {
                    local.translate(
                        (pivot[0] - parentPivot[0]) / 16.0f,
                        (parentPivot[1] - pivot[1]) / 16.0f,
                        (pivot[2] - parentPivot[2]) / 16.0f,
                    )
                } else {
                    local.translate(pivot[0] / 16.0f, (24.0f - pivot[1]) / 16.0f, pivot[2] / 16.0f)
                }
            }
            val rotation = bone.rotation
            if (rotation != null && rotation.size >= 3) {
                local.rotateZ(Math.toRadians(rotation[2].toDouble()).toFloat())
                local.rotateY(Math.toRadians(rotation[1].toDouble()).toFloat())
                local.rotateX(Math.toRadians(rotation[0].toDouble()).toFloat())
            }
            val result = if (parentName != null) {
                val parentMatrix = resolveBoneMatrix(parentName)
                if (parentMatrix != null) parentMatrix.mul(local) else local
            } else {
                local
            }
            visiting.remove(name)
            matrixCache[name] = Matrix4f(result)
            return result
        }

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var hasGeometry = false

        for (bone in bones) {
            val boneName = bone.name ?: continue
            val boneWorld = resolveBoneMatrix(boneName) ?: continue
            val bonePivot = bone.pivot
            for (cube in bone.cubes.orEmpty()) {
                val origin = cube.origin
                val size = cube.size
                if (origin == null || size == null || origin.size < 3 || size.size < 3) continue
                val cubeRotation = cube.rotation
                val cubePivot = cube.pivot
                val cubeMatrix = if (cubeRotation != null && cubeRotation.size >= 3 &&
                    cubePivot != null && cubePivot.size >= 3 && bonePivot != null && bonePivot.size >= 3
                ) {
                    Matrix4f(boneWorld).translate(
                        (cubePivot[0] - bonePivot[0]) / 16.0f,
                        (bonePivot[1] - cubePivot[1]) / 16.0f,
                        (cubePivot[2] - bonePivot[2]) / 16.0f,
                    ).rotateZ(Math.toRadians(cubeRotation[2].toDouble()).toFloat())
                        .rotateY(Math.toRadians(cubeRotation[1].toDouble()).toFloat())
                        .rotateX(Math.toRadians(cubeRotation[0].toDouble()).toFloat())
                } else {
                    boneWorld
                }
                val originX: Float
                val originY: Float
                val originZ: Float
                if (cubeRotation != null && cubePivot != null && cubePivot.size >= 3) {
                    originX = (origin[0] - cubePivot[0]) / 16.0f
                    originY = (cubePivot[1] - origin[1] - size[1]) / 16.0f
                    originZ = (origin[2] - cubePivot[2]) / 16.0f
                } else if (bonePivot != null && bonePivot.size >= 3) {
                    originX = (origin[0] - bonePivot[0]) / 16.0f
                    originY = (bonePivot[1] - origin[1] - size[1]) / 16.0f
                    originZ = (origin[2] - bonePivot[2]) / 16.0f
                } else {
                    continue
                }
                val sizeX = size[0] / 16.0f
                val sizeY = size[1] / 16.0f
                val sizeZ = size[2] / 16.0f
                for (ix in 0..1) {
                    for (iy in 0..1) {
                        for (iz in 0..1) {
                            val v = Vector3f(
                                originX + if (ix == 0) 0.0f else sizeX,
                                originY + if (iy == 0) 0.0f else sizeY,
                                originZ + if (iz == 0) 0.0f else sizeZ,
                            )
                            cubeMatrix.transformPosition(v)
                            if (v.x < minX) minX = v.x
                            if (v.y < minY) minY = v.y
                            if (v.z < minZ) minZ = v.z
                            if (v.x > maxX) maxX = v.x
                            if (v.y > maxY) maxY = v.y
                            if (v.z > maxZ) maxZ = v.z
                            hasGeometry = true
                        }
                    }
                }
            }
        }
        return if (hasGeometry) PreviewBounds(minX, minY, minZ, maxX, maxY, maxZ) else null
    }

    private fun computePreviewFit(
        bounds: PreviewBounds,
        gunCenter: FloatArray,
        centerX: Float,
        centerY: Float,
        scale: Float,
        scaleMultiplier: Vector3f,
        yaw: Float,
        pitch: Float,
        fitWidth: Float,
        fitHeight: Float,
    ): PreviewFitResult {
        val matrix = Matrix4f()
        matrix.translate(centerX, centerY, 300.0f)
        matrix.scale(scale * scaleMultiplier.x, scale * scaleMultiplier.y, scale * scaleMultiplier.z)
        matrix.rotateZ(Math.PI.toFloat())
        matrix.rotateY(Math.toRadians(yaw.toDouble()).toFloat())
        matrix.rotateX(Math.toRadians(pitch.toDouble()).toFloat())
        matrix.rotateY(Math.toRadians(GUN_PREVIEW_SIDE_YAW.toDouble()).toFloat())
        matrix.translate(gunCenter[0] / 16.0f, 1.5f - gunCenter[1] / 16.0f, -gunCenter[2] / 16.0f)
        matrix.scale(-1.0f, -1.0f, 1.0f)

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        val xs = floatArrayOf(bounds.minX, bounds.maxX)
        val ys = floatArrayOf(bounds.minY, bounds.maxY)
        val zs = floatArrayOf(bounds.minZ, bounds.maxZ)
        for (x in xs) {
            for (y in ys) {
                for (z in zs) {
                    val v = Vector3f(x, y, z)
                    matrix.transformPosition(v)
                    if (v.x < minX) minX = v.x
                    if (v.y < minY) minY = v.y
                    if (v.x > maxX) maxX = v.x
                    if (v.y > maxY) maxY = v.y
                }
            }
        }
        val width = maxX - minX
        val height = maxY - minY
        if (!width.isFinite() || !height.isFinite() || width <= 1.0e-4f || height <= 1.0e-4f) {
            return PreviewFitResult(1.0f, centerX, centerY)
        }
        val fit = minOf(1.0f, fitWidth / width, fitHeight / height)
        if (!fit.isFinite() || fit <= 0.0f) {
            return PreviewFitResult(1.0f, centerX, centerY)
        }
        val boxCenterX = (minX + maxX) * 0.5f
        val boxCenterY = (minY + maxY) * 0.5f
        val offsetX = (boxCenterX - centerX) * fit
        val offsetY = (boxCenterY - centerY) * fit
        return PreviewFitResult(fit, centerX - offsetX, centerY - offsetY)
    }

    private fun debugFail(id: ResourceLocation?, reason: String): Boolean {
        if (debugReported.add("$id/$reason")) {
            TACZLegacy.logger.info("[PreviewDebug] gun preview failed id={} reason={}", id, reason)
        }
        return false
    }

    private const val GUN_PREVIEW_SIDE_YAW: Float = 90.0f
    private val MATRIX_BUFFER = BufferUtils.createFloatBuffer(16)
}
