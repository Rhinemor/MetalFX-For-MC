package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.vulkanmod.vulkan.passes.MainPass;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkImageMemoryBarrier;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

final class WindowTarget {
    // Each offscreen target has its own dimensions. Never resize the original.
    static void dimensions(RenderTarget target, int width, int height) {}

    static long output(WorldPass world, long image) {
        return world.output();
    }

    static void rebind(WorldPass world, MainPass window) {
        world.restoreWindow();
    }

    // 0.3.9's image utility rejects PRESENT_SRC_KHR. Transition only the
    // extra drawable. The real frame follows VulkanMod's usual presentation.
    static void prepareDrawable(MemoryStack stack, VkCommandBuffer commands, VulkanImage image) {
        int old = image.getCurrentLayout();
        var barrier = VkImageMemoryBarrier.calloc(1, stack);
        barrier.sType$Default().image(image.getId()).oldLayout(old).newLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED).dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED);
        if (old == VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            barrier.srcAccessMask(VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT);
        barrier.subresourceRange().aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1);
        vkCmdPipelineBarrier(commands, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                0, null, null, barrier);
        image.setCurrentLayout(VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
    }

    private WindowTarget() {}
}
