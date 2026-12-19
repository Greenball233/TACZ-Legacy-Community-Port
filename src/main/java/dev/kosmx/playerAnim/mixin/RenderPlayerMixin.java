package dev.kosmx.playerAnim.mixin;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.RenderPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * First-person pass marker + per-frame tick delta sync.
 * <p>
 * 1.12.2 的 {@code RenderPlayer.applyRotations} 对应上游 {@code PlayerRenderer#setupRotations}：
 * 在它 RETURN 时身体朝向已经算完。这里只把每帧 partialTick 同步进动画处理器，
 * 供 {@code ModelBipedAnimationMixin} 取部件插值使用；body 根矩阵平移/旋转按上游默认
 * 关闭（bodyAdjust=false），不接入。
 */
@Mixin(RenderPlayer.class)
public abstract class RenderPlayerMixin {

    @Inject(method = "renderRightArm", at = @At("HEAD"))
    private void playeranimator$firstPersonRightStart(AbstractClientPlayer player, CallbackInfo ci) {
        FirstPersonMode.setFirstPersonPass(true);
    }

    @Inject(method = "renderRightArm", at = @At("RETURN"))
    private void playeranimator$firstPersonRightEnd(AbstractClientPlayer player, CallbackInfo ci) {
        FirstPersonMode.setFirstPersonPass(false);
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"))
    private void playeranimator$firstPersonLeftStart(AbstractClientPlayer player, CallbackInfo ci) {
        FirstPersonMode.setFirstPersonPass(true);
    }

    @Inject(method = "renderLeftArm", at = @At("RETURN"))
    private void playeranimator$firstPersonLeftEnd(AbstractClientPlayer player, CallbackInfo ci) {
        FirstPersonMode.setFirstPersonPass(false);
    }

    @Inject(method = "applyRotations", at = @At("RETURN"))
    private void playeranimator$syncTickDelta(AbstractClientPlayer player, float ageInTicks,
                                             float rotationYaw, float partialTicks, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.isGamePaused()) return;

        AnimationApplier applier = ((IAnimatedPlayer) player).playerAnimator_getAnimation();
        applier.setTickDelta(partialTicks);
    }
}
