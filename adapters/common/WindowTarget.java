package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.vulkanmod.vulkan.pass.MainPass;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import net.vulkanmod.vulkan.texture.VulkanImage;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

// VulkanMod draws directly to the drawable. Change the reported dimensions
// only for the world and put them back before the hand and HUD.
final class WindowTarget {
    static void dimensions(RenderTarget target, int width, int height) {
        target.width = width;
        target.height = height;
    }

    static long output(WorldPass world, long image) {
        return image;
    }

    static void rebind(WorldPass world, MainPass window) {
        window.rebindMainTarget();
    }

    static void prepareDrawable(MemoryStack stack, VkCommandBuffer commands, VulkanImage image) {
        image.transitionImageLayout(stack, commands, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
    }

    private WindowTarget() {}
}
