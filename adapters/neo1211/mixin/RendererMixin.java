package metalfx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.nio.IntBuffer;
import java.util.ArrayList;
import metalfx.Bootstrap;
import metalfx.NativeMetalFx;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

// Chimera 0.2.0 redirects both calls to Streamline even on macOS.
// Wrap the operation so its redirects can still apply on that release.
@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
    @Shadow private ArrayList<Long> inFlightFences;

    @WrapOperation(method = "beginFrame", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I"))
    private int metalfx$acquire(VkDevice device, long chain, long timeout, long semaphore, long fence,
                                IntBuffer index, Operation<Integer> original) {
        if (!Bootstrap.isActive()) return original.call(device, chain, timeout, semaphore, fence, index);
        return NativeMetalFx.acquire(device, chain, timeout, semaphore, fence, index);
    }

    @WrapOperation(method = "submitFrame", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
    private int metalfx$present(VkQueue queue, VkPresentInfoKHR info, Operation<Integer> original) {
        if (!Bootstrap.isActive()) return original.call(queue, info);
        return NativeMetalFx.present(queue, info, inFlightFences.get(Renderer.getCurrentFrame()));
    }
}
