package metalfx;

import com.mojang.logging.LogUtils;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import static org.lwjgl.vulkan.VK10.*;

// Chimera owns one MainPassTargets on the render thread. Its pack final is
// in GL row order; only Chimera's own resolve should turn it into host order.
public final class Chimera {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int builtScale, failedScale;
    private static VulkanImage output;

    private Chimera() {}

    static int scale(boolean enabled, int tenths) {
        if (!enabled || tenths >= 10) return 100;
        return tenths == Options.AUTO ? 67 : Math.max(33, tenths * 10);
    }

    static int dimension(int size, int percent) {
        if (percent == 100 || size < 64) return size;
        return Math.max(64, (size * percent + 50) / 100) & ~1;
    }

    private static int requestedScale() {
        var settings = Options.current();
        int scale = scale(settings.upscale(), settings.renderScaleTenths());
        if (scale != failedScale) failedScale = 0;
        return scale == failedScale || !Bootstrap.isActive() ? 100 : scale;
    }

    public static void configure(Args args) {
        builtScale = requestedScale();
        int width = args.get(0), height = args.get(1);
        if (builtScale == 100 || width < 64 || height < 64) return;
        args.set(0, dimension(width, builtScale));
        args.set(1, dimension(height, builtScale));
    }

    public static boolean needsResize() {
        // Zero means Chimera selected an upscaler of its own or has no targets.
        if (builtScale == 0 || builtScale == requestedScale()) return false;
        var swap = Vulkan.getSwapChain();
        return swap != null && swap.getWidth() > 0 && swap.getHeight() > 0;
    }

    public static void release() {
        builtScale = 0;
        if (output != null) output.free();
        output = null;
    }

    public static VulkanImage upscale(VkCommandBuffer commands, VulkanImage source) {
        if (builtScale == 0 || builtScale == 100 || builtScale != requestedScale()
                || source == null || source.getId() == 0 || !Renderer.isRecording()) return source;
        var swap = Vulkan.getSwapChain();
        if (swap == null || swap.getId() == 0) return source;
        int w = swap.getWidth(), h = swap.getHeight();
        if (source.width >= w || source.height >= h || source.width != dimension(w, builtScale)
                || source.height != dimension(h, builtScale)) return source;
        try (var stack = MemoryStack.stackPush()) {
            boolean allocate = output == null || output.width != w || output.height != h || output.format != source.format;
            if (allocate) {
                if (output != null) output.free();
                output = null;
                output = VulkanImage.builder(w, h).setFormat(source.format)
                        .setUsage(VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_SAMPLED_BIT)
                        .setLinearFiltering(true).setClamp(true).createVulkanImage();
            }
            var renderer = Renderer.getInstance();
            renderer.endRenderPass(commands);
            // Transition out of UNDEFINED before Metal writes. Flush waits for
            // the pack final and the previous frame's reads of the cached output.
            output.transitionImageLayout(stack, commands, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            renderer.flushCmds();
            if (!NativeMetalFx.scaleShader(source.getId(), output.getId()))
                throw new IllegalStateException("MetalFX Spatial unavailable");
            output.transitionImageLayout(stack, Renderer.getCommandBuffer(), VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            if (allocate) LOGGER.info("MetalFX Spatial {}x{} -> {}x{} (Chimera)", source.width, source.height, w, h);
            return output;
        } catch (RuntimeException | LinkageError failure) {
            // Resolve the original image this frame and restore native pack
            // dimensions at a safe boundary. A scale change or F8 retries.
            failedScale = builtScale;
            Renderer.scheduleSwapChainUpdate();
            LOGGER.warn("MetalFX Spatial failed, restoring Chimera's native resolution", failure);
            return source;
        }
    }
}
