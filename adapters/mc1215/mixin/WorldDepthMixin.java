package metalfx.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import metalfx.WorldPass;
import net.minecraft.client.Minecraft;
import net.vulkanmod.vulkan.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 1.21.5 exposes the color attachment via MainPass but keeps vanilla's
// getDepthTexture(). Pair the scaled color with its own matching depth.
@Mixin(RenderTarget.class)
abstract class WorldDepthMixin {
    @Inject(method = "getDepthTexture", at = @At("HEAD"), cancellable = true)
    private void metalfx$depth(CallbackInfoReturnable<GpuTexture> result) {
        var minecraft = Minecraft.getInstance();
        if (minecraft != null && (Object)this == minecraft.getMainRenderTarget()
                && Renderer.getInstance().getMainPass() instanceof WorldPass world) {
            result.setReturnValue(world.getDepthAttachment());
        }
    }
}
