package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.vulkanmod.vulkan.pass.MainPass;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

final class WindowTarget {
    static void dimensions(RenderTarget target, int width, int height) {}

    static long output(WorldPass world, long image) {
        return world.output();
    }

    static void rebind(WorldPass world, MainPass window) {
        world.restoreWindow();
    }

    static void prepareDrawable(MemoryStack stack, VkCommandBuffer commands, VulkanImage image) {
        image.transitionImageLayout(stack, commands, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
    }

    private WindowTarget() {}
}
