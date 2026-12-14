package metalfx;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.vulkanmod.render.engine.VkGpuTexture;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.framebuffer.RenderPass;
import net.vulkanmod.vulkan.pass.MainPass;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import static org.lwjgl.vulkan.VK10.*;

// Redirect VulkanMod's direct chunk/cloud draws as well as Blaze3D's main target.
// The same depth image remains alive after the hand and HUD start using the window.
final class WorldPass implements MainPass {
    private final TextureTarget target;
    private final Framebuffer framebuffer;
    private final RenderPass pass;
    private final MainPass window;

    WorldPass(int width, int height, MainPass window) {
        this.window = window;
        target = new TextureTarget("MetalFX world", width, height, true);
        framebuffer = Framebuffer.builder(image(target.getColorTexture()), image(target.getDepthTexture())).build();
        var builder = RenderPass.builder(framebuffer);
        builder.getColorAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE);
        builder.getDepthAttachmentInfo().setOps(VK_ATTACHMENT_LOAD_OP_LOAD, VK_ATTACHMENT_STORE_OP_STORE);
        pass = builder.build();
    }

    private static VulkanImage image(GpuTexture t) { return ((VkGpuTexture)t).getVulkanImage(); }
    long color() { return framebuffer.getColorAttachment().getId(); }
    long depth() { return framebuffer.getDepthAttachment().getId(); }
    boolean matches(int width, int height, MainPass original) {
        return target.width == width && target.height == height && window == original;
    }

    @Override public Framebuffer getMainFramebuffer() { return framebuffer; }
    @Override public GpuTexture getColorAttachment() { return target.getColorTexture(); }
    @Override public GpuTextureView getColorAttachmentView() { return target.getColorTextureView(); }
    @Override public GpuTexture getDepthAttachment() { return target.getDepthTexture(); }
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
        Renderer.setViewport(0, 0, target.width, target.height, stack);
    }
    @Override public void end(VkCommandBuffer commands) { window.end(commands); }
    @Override public void onResize() { window.onResize(); }
    @Override public void cleanUp() {
        pass.cleanUp();
        framebuffer.cleanUp(false);
        target.destroyBuffers();
    }
}
