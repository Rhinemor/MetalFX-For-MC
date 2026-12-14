package metalfx;

import net.vulkanmod.gl.VkGlTexture;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.framebuffer.RenderPass;
import net.vulkanmod.vulkan.pass.MainPass;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import static org.lwjgl.vulkan.VK10.*;

// Older VulkanMod exposes its Vulkan images through integer texture names.
// They are local entries in VulkanMod's texture registry, not GL resources.
final class WorldPass implements MainPass {
    private final Framebuffer framebuffer;
    private final RenderPass pass;
    private final MainPass window;
    private final VkGlTexture color;

    WorldPass(int width, int height, MainPass window) {
        this.window = window;
        framebuffer = Framebuffer.builder(width, height, 1, true).build();
        var builder = RenderPass.builder(framebuffer);
        builder.getColorAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE)
                .setFinalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        builder.getDepthAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE);
        pass = builder.build();
        color = VkGlTexture.getTexture(VkGlTexture.genTextureId());
        color.setVulkanImage(framebuffer.getColorAttachment());
    }

    long color() { return framebuffer.getColorAttachment().getId(); }
    long depth() { return framebuffer.getDepthAttachment().getId(); }
    boolean matches(int width, int height, MainPass original) {
        return framebuffer.getWidth() == width && framebuffer.getHeight() == height && window == original;
    }

    @Override public Framebuffer getMainFramebuffer() { return framebuffer; }
    @Override public VkGlTexture getColorAttachment() { return color; }
    @Override public VulkanImage getDepthAttachment() { return framebuffer.getDepthAttachment(); }
    @Override public void rebindMainTarget() { Renderer.getInstance().beginRenderPass(pass, framebuffer); }

    @Override public void bindAsTexture() {
        var renderer = Renderer.getInstance();
        if (renderer.getBoundFramebuffer() == framebuffer) renderer.endRenderPass();
        try (var stack = MemoryStack.stackPush()) {
            var texture = framebuffer.getColorAttachment();
            texture.transitionImageLayout(stack, Renderer.getCommandBuffer(), VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            VTextureSelector.bindTexture(texture);
        }
    }

    @Override public void begin(VkCommandBuffer commands, MemoryStack stack) {
        rebindMainTarget();
        Renderer.setViewport(0, 0, framebuffer.getWidth(), framebuffer.getHeight(), stack);
    }
    @Override public void end(VkCommandBuffer commands) { window.end(commands); }
    @Override public void onResize() { window.onResize(); }
    @Override public void cleanUp() {
        pass.cleanUp();
        framebuffer.cleanUp(false);
        framebuffer.getDepthAttachment().free();
        VkGlTexture.glDeleteTextures(color.id);
    }
}
