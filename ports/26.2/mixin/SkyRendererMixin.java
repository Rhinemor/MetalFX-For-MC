package metalfx.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    // The constructor caches the first frame's target. It can be a retired
    // MetalFX texture after a mode change, or a different slot on every frame.
    @Redirect(method = {"renderSkyDisc", "renderSunriseAndSunset", "renderSun", "renderMoon",
            "renderStars", "renderDarkDisc", "renderEndSky", "renderEndFlash"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/SkyRenderer;renderTarget:Lcom/mojang/blaze3d/pipeline/RenderTarget;"),
            require = 16)
    private RenderTarget metalfx$currentSkyTarget(SkyRenderer sky) {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
}
