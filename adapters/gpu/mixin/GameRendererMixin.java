package metalfx.mixin;

import metalfx.NativeMetalFx;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void metalfx$world(CallbackInfo ci) {
        NativeMetalFx.beginWorld();
    }

    // Before the hand pass clears scene depth. At this point chunks, particles
    // and entities have all been submitted to VulkanMod's world target.
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;", ordinal = 0))
    private void metalfx$hand(CallbackInfo ci) {
        NativeMetalFx.finishWorld((GameRenderer)(Object)this);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void metalfx$restore(CallbackInfo ci) {
        NativeMetalFx.finishWorld((GameRenderer)(Object)this);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void metalfx$close(CallbackInfo ci) { NativeMetalFx.close(); }
}
