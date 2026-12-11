package metalfx.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import metalfx.NativeMetalFx;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
    @Redirect(method = "grab(Lnet/minecraft/client/Minecraft;Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
    private static RenderTarget metalfx$screenshotTarget(GameRenderer renderer) {
        return NativeMetalFx.lastPresentationTarget(renderer.mainRenderTarget());
    }
}
