package metalfx.mixin;

import java.nio.IntBuffer;
import java.util.ArrayList;
import metalfx.NativeMetalFx;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = Renderer.class, remap = false)
abstract class RendererMixin {
    @Shadow private ArrayList<Long> inFlightFences;

    @Redirect(method = "beginFrame", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkAcquireNextImageKHR(Lorg/lwjgl/vulkan/VkDevice;JJJJLjava/nio/IntBuffer;)I"))
    private int metalfx$acquire(VkDevice device, long chain, long timeout, long semaphore, long fence, IntBuffer index) {
        return NativeMetalFx.acquire(device, chain, timeout, semaphore, fence, index);
    }

    @Redirect(method = "submitFrame", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
    private int metalfx$present(VkQueue queue, VkPresentInfoKHR info) {
        return NativeMetalFx.present(queue, info, inFlightFences.get(Renderer.getCurrentFrame()));
    }
}
