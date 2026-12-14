package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.vulkanmod.render.engine.VkGpuTexture;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.pass.MainPass;
import net.vulkanmod.vulkan.texture.VulkanImage;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import static org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;

// Reforged 1.21.11 presents a separate game texture through presentTexture().
// The world and its depth must follow getMainRenderTarget() as well as MainPass.
// Writing only the swapchain loses the scaled scene at the final game blit.
public final class WorldPass implements MainPass {
    private static RenderTarget redirected;
    private final TextureTarget target;
    private final RenderTarget original;
    private final Framebuffer framebuffer;
    private final MainPass window;

    WorldPass(int width, int height, MainPass window) {
        this.window = window;
        original = Minecraft.getInstance().getMainRenderTarget();
        target = new TextureTarget("MetalFX world", width, height, true, original.useStencil);
        framebuffer = Framebuffer.builder(image(target.getColorTexture()), image(target.getDepthTexture())).build();
    }

    public static RenderTarget active() { return redirected; }
    private static VulkanImage image(GpuTexture t) { return ((VkGpuTexture)t).getVulkanImage(); }
    long color() { return framebuffer.getColorAttachment().getId(); }
    long depth() { return framebuffer.getDepthAttachment().getId(); }
    long output() { return image(original.getColorTexture()).getId(); }
    boolean matches(int width, int height, MainPass pass) {
        return target.width == width && target.height == height && window == pass
                && original == Minecraft.getInstance().getMainRenderTarget();
    }

    @Override public Framebuffer getMainFramebuffer() { return framebuffer; }
    @Override public GpuTexture getColorAttachment() { return target.getColorTexture(); }
    @Override public GpuTextureView getColorAttachmentView() { return target.getColorTextureView(); }
    @Override public GpuTexture getDepthAttachment() { return target.getDepthTexture(); }

    @Override public void rebindMainTarget() {
        if (redirected != null) return;
        redirected = target;
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
    }

    void restoreWindow() {
        redirected = null;
        Renderer.getInstance().endRenderPass();
        // Reforged defers the initial clear until the first HUD pass. Metal
        // has already overwritten the whole surface, so retire that clear.
        ((VkGpuTexture)original.getColorTexture()).completeColorOverwrite();
    }

    @Override public void bindAsTexture() {
        Renderer.getInstance().endRenderPass();
        try (var stack = MemoryStack.stackPush()) {
            var texture = framebuffer.getColorAttachment();
            texture.transitionImageLayout(stack, Renderer.getCommandBuffer(), VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            VTextureSelector.bindTexture(texture);
        }
    }

    @Override public void begin(VkCommandBuffer commands, MemoryStack stack) { rebindMainTarget(); }
    @Override public void end(VkCommandBuffer commands) { window.end(commands); }
    @Override public void onResize() { window.onResize(); }
    @Override public void cleanUp() {
        framebuffer.cleanUp(false);
        target.destroyBuffers();
    }
}
