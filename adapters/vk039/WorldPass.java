package metalfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.vulkanmod.gl.GlFramebuffer;
import net.vulkanmod.vulkan.framebuffer.Framebuffer;
import net.vulkanmod.vulkan.passes.MainPass;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;

// 0.3.9 uses LegacyMainPass. Its final operation blits the game's offscreen
// color attachment to the drawable. Composite there before it draws the HUD.
public final class WorldPass implements MainPass {
    private static RenderTarget redirected;
    private final TextureTarget scaled;
    private final RenderTarget original;
    private final MainPass window;

    WorldPass(int width, int height, MainPass window) {
        this.window = window;
        original = Minecraft.getInstance().getMainRenderTarget();
        scaled = new TextureTarget(width, height, true, Minecraft.ON_OSX);
    }

    public static RenderTarget active() { return redirected; }
    private static Framebuffer framebuffer(RenderTarget target) {
        return GlFramebuffer.getFramebuffer(target.frameBufferId).getFramebuffer();
    }
    Framebuffer getMainFramebuffer() { return framebuffer(scaled); }
    long color() { return getMainFramebuffer().getColorAttachment().getId(); }
    long depth() { return getMainFramebuffer().getDepthAttachment().getId(); }
    long output() { return framebuffer(original).getColorAttachment().getId(); }

    boolean matches(int width, int height, MainPass pass) {
        return scaled.width == width && scaled.height == height && window == pass
                && original == Minecraft.getInstance().getMainRenderTarget();
    }

    void rebindMainTarget() {
        redirected = scaled;
        scaled.bindWrite(true);
    }

    void restoreWindow() {
        redirected = null;
        scaled.unbindWrite();
        original.bindWrite(true);
    }

    @Override public void mainTargetBindWrite() { scaled.bindWrite(true); }
    @Override public void mainTargetUnbindWrite() { scaled.unbindWrite(); }
    @Override public void begin(VkCommandBuffer commands, MemoryStack stack) { rebindMainTarget(); }
    @Override public void end(VkCommandBuffer commands) { window.end(commands); }
    void cleanUp() { scaled.destroyBuffers(); }
}
