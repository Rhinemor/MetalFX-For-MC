package metalfx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import metalfx.Chimera;
import metalfx.NativeMetalFx;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.chimera.render.ChimeraMainPass", remap = false)
abstract class ChimeraMainPassMixin implements NativeMetalFx.ShaderPass {
    @Inject(method = "begin", at = @At("HEAD"))
    private void metalfx$checkScale(CallbackInfo ci) {
        if (Chimera.needsResize()) Renderer.scheduleSwapChainUpdate();
    }

    // Chimera chooses either the drawable or its full-size output target.
    // Preserve its own Y flip and the subsequent native-resolution HUD.
    @WrapOperation(method = "showFinal", require = 2, at = {
            @At(value = "INVOKE", target = "Lnet/chimera/render/ChimeraMainPass;resolveWorldToScreen(Lorg/lwjgl/vulkan/VkCommandBuffer;Lnet/vulkanmod/vulkan/texture/VulkanImage;)V"),
            @At(value = "INVOKE", target = "Lnet/chimera/render/ChimeraMainPass;resolveWorldToOutput(Lorg/lwjgl/vulkan/VkCommandBuffer;Lnet/vulkanmod/vulkan/texture/VulkanImage;)V")
    })
    private void metalfx$resolve(@Coerce Object pass, VkCommandBuffer commands, VulkanImage image, Operation<Void> resolve) {
        var source = Chimera.upscale(commands, image);
        resolve.call(pass, Renderer.getCommandBuffer(), source);
    }
}
