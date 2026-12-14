package metalfx;

import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.framebuffer.RenderPass;
import org.lwjgl.system.MemoryStack;

// VulkanMod 0.5.6 still starts a render pass through the framebuffer.
final class WorldBinding {
    static void bind(RenderPass pass, Framebuffer framebuffer) {
        var renderer = Renderer.getInstance();
        if (renderer.getBoundRenderPass() == pass) return;
        renderer.endRenderPass();
        try (var stack = MemoryStack.stackPush()) {
            framebuffer.beginRenderPass(Renderer.getCommandBuffer(), pass, stack);
        }
    }

    private WorldBinding() {}
}
