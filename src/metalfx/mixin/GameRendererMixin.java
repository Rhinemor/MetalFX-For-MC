package metalfx.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import metalfx.NativeMetalFx;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow @Final @Mutable private RenderTarget mainRenderTarget;
    @Unique private RenderTarget metalfx$fullTarget;
    @Unique private RenderTarget metalfx$originalTarget;

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/renderpearl/api/device/GpuDevice;",
            ordinal = 0))
    private void metalfx$startTarget(CallbackInfo ci) {
        metalfx$originalTarget = mainRenderTarget;
        mainRenderTarget = NativeMetalFx.beginPresentationTarget(mainRenderTarget,
                ((GameRenderer) (Object) this).gameRenderState().shouldRenderLevel);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void metalfx$restoreTarget(CallbackInfo ci) {
        NativeMetalFx.endPresentationTarget(mainRenderTarget);
        mainRenderTarget = metalfx$originalTarget;
        metalfx$originalTarget = null;
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
    private void metalfx$begin(CallbackInfo ci) {
        metalfx$fullTarget = mainRenderTarget;
        mainRenderTarget = NativeMetalFx.beginWorld(mainRenderTarget);
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V", shift = At.Shift.AFTER))
    private void metalfx$end(CallbackInfo ci) {
        RenderTarget sceneTarget = mainRenderTarget;
        mainRenderTarget = metalfx$fullTarget;
        metalfx$fullTarget = null;
        NativeMetalFx.finishWorld((GameRenderer) (Object) this, sceneTarget, mainRenderTarget);
        NativeMetalFx.beginPresentationGui(mainRenderTarget, metalfx$originalTarget);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void metalfx$close(CallbackInfo ci) {
        NativeMetalFx.close();
    }
}
