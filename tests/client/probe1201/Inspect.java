package check.mix;

import check.Snap;
import java.util.Set;
import metalfx.v1201.NativeMetalFx;
import net.vulkanmod.vulkan.Renderer;
import org.lwjgl.vulkan.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = NativeMetalFx.class, remap = false)
abstract class Inspect {
    @Inject(method = "beginWorld", at = @At("HEAD"))
    private static void check$motion(CallbackInfo ci) {
        if (!Snap.enabled || Snap.tick <= 35 || Snap.tick >= 80) return;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return;
        player.turn(2.0, 0);
        if (Snap.tick == 36) player.setXRot(-22.0f);
    }

    @Inject(method = "present", at = @At("HEAD"))
    private static void check$ui(VkQueue queue, VkPresentInfoKHR info, long fence, CallbackInfoReturnable<Integer> ci) {
        String name = Snap.requested;
        if (name == null) return;
        Snap.requested = null;
        if (VK10.vkWaitForFences(queue.getDevice(), fence, true, -1L) != VK10.VK_SUCCESS)
            throw new IllegalStateException("Frame fence failed");
        if (Set.of("languages", "settings", "text", "korean").contains(name)) {
            for (long texture : Snap.glyphs) Snap.read(name + "-atlas-" + Long.toHexString(texture), texture);
        }
        Snap.read(name, Renderer.getInstance().getSwapChain().getColorAttachment().getId());
    }

    @Redirect(method = "presentGenerated", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/KHRSwapchain;vkQueuePresentKHR(Lorg/lwjgl/vulkan/VkQueue;Lorg/lwjgl/vulkan/VkPresentInfoKHR;)I"))
    private static int check$read(VkQueue queue, VkPresentInfoKHR info) {
        if (!Snap.grabbed && Snap.tick >= 60) {
            Snap.grabbed = true;
            var chain = Renderer.getInstance().getSwapChain();
            Snap.read("real", chain.getColorAttachment().getId());
            Snap.read("generated", chain.getImages().get(info.pImageIndices().get(0)).getId());
        }
        return KHRSwapchain.vkQueuePresentKHR(queue, info);
    }
}
