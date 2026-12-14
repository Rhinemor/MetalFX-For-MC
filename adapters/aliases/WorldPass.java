package metalfx;

import net.vulkanmod.gl.GlTexture;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.framebuffer.RenderPass;
import net.vulkanmod.vulkan.pass.MainPass;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import static org.lwjgl.vulkan.VK10.*;

// Reforged and VulkanMod 0.5 expose Vulkan images as texture registry IDs.
final class WorldPass implements MainPass {
    private final Framebuffer framebuffer;
    private final RenderPass pass;
    private final MainPass window;
    private final int colorAlias, depthAlias;

    WorldPass(int width, int height, MainPass window) {
        this.window = window;
        framebuffer = Framebuffer.builder(width, height, 1, true).build();
        var builder = RenderPass.builder(framebuffer);
        builder.getColorAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE)
                .setFinalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        builder.getDepthAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE);
        pass = builder.build();
        colorAlias = GlTexture.genTextureId();
        depthAlias = GlTexture.genTextureId();
        GlTexture.bindIdToImage(colorAlias, framebuffer.getColorAttachment());
        GlTexture.bindIdToImage(depthAlias, framebuffer.getDepthAttachment());
    }

    long color() { return framebuffer.getColorAttachment().getId(); }
    long depth() { return framebuffer.getDepthAttachment().getId(); }
    boolean matches(int width, int height, MainPass original) {
        return framebuffer.getWidth() == width && framebuffer.getHeight() == height && window == original;
    }

    public Framebuffer getMainFramebuffer() { return framebuffer; }
    public int getColorAttachmentGlId() { return colorAlias; }
    public int getDepthAttachmentGlId() { return depthAlias; }
    public VulkanImage getColorAttachment() { return framebuffer.getColorAttachment(); }
    public VulkanImage getDepthAttachment() { return framebuffer.getDepthAttachment(); }

    @Override public void rebindMainTarget() {
        var renderer = Renderer.getInstance();
        if (renderer.getBoundRenderPass() == pass) return;
        renderer.endRenderPass();
        try (var stack = MemoryStack.stackPush()) {
            framebuffer.beginRenderPass(Renderer.getCommandBuffer(), pass, stack);
            Renderer.setViewport(0, 0, framebuffer.getWidth(), framebuffer.getHeight(), stack);
        }
    }

    @Override public void bindAsTexture() {
        var renderer = Renderer.getInstance();
        if (renderer.getBoundRenderPass() == pass) renderer.endRenderPass();
        try (var stack = MemoryStack.stackPush()) {
            var texture = framebuffer.getColorAttachment();
            texture.transitionImageLayout(stack, Renderer.getCommandBuffer(), VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            VTextureSelector.bindTexture(texture);
        }
    }

    @Override public void begin(VkCommandBuffer commands, MemoryStack stack) { rebindMainTarget(); }
    @Override public void end(VkCommandBuffer commands) { window.end(commands); }
    private static void removeAlias(int id) {
        GlTexture.setVulkanImage(id, null);
        GlTexture.glDeleteTextures(id);
    }
    public void cleanUp() {
        pass.cleanUp();
        removeAlias(colorAlias);
        removeAlias(depthAlias);
        framebuffer.cleanUp(true);
    }
}
