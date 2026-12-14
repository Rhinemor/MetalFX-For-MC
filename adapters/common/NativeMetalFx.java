package metalfx;

import com.mojang.logging.LogUtils;
import java.nio.IntBuffer;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.framebuffer.SwapChain;
import net.vulkanmod.vulkan.pass.MainPass;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.glfw.GLFWNativeCocoa;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;
import org.slf4j.Logger;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK10.*;

public final class NativeMetalFx extends metalfx.NativeMetalFx {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final FrameGenerationBudget budget = new FrameGenerationBudget();
    private static final Matrix4f previous = new Matrix4f();
    private static final float[] transforms = new float[64];
    private static Vec3 previousCamera, previousDirection;
    private static Object level;
    private static WorldPass world;
    private static MainPass window;
    private static long handle, acquiredChain, acquireFence, previousTime, refreshChecked, image, depth;
    private static int originalWidth, originalHeight, cadence, phase, pairs, scaled, refreshRate = 60;
    private static boolean disabled, generationFailed, capture, eligible, historyReset, spatial, synced;
    private static boolean loggedResize, loggedGeneration, pairPhase, usedGeneration, usedScaling;
    private static float seconds, fov;

    public static boolean supported() {
        if (disabled || Bootstrap.driver == null || DeviceManager.physicalDevice == null) return false;
        if (handle != 0) return true;
        try (var stack = MemoryStack.stackPush()) {
            var driver = VkPhysicalDeviceDriverProperties.calloc(stack).sType$Default();
            var device = VkPhysicalDeviceProperties2.calloc(stack).sType$Default().pNext(driver.address());
            VK11.vkGetPhysicalDeviceProperties2(DeviceManager.physicalDevice, device);
            if (!driver.driverNameString().contains("KosmicKrisp") && !driver.driverInfoString().contains("KosmicKrisp"))
                throw new IllegalStateException("Unexpected Vulkan driver " + driver.driverNameString());
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    // Screens can query support after a world closes. Only a world draw may
    // create a new native context.
    private static boolean active() {
        if (!supported()) return false;
        if (handle != 0) return true;
        try {
            handle = create(Bootstrap.driver.toString(), true);
            if (handle == 0) throw new IllegalStateException("Metal texture export unavailable");
            LOGGER.info("MetalFX initialized on VulkanMod / {}", DeviceManager.deviceProperties.deviceNameString());
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    private static void fail(Throwable e) {
        if (!disabled) LOGGER.error("MetalFX disabled, restoring VulkanMod rendering", e);
        disabled = true;
        spatial = capture = false;
        invalidateGenerationStatus();
    }

    private static void noGeneration(Throwable e) {
        if (!generationFailed) LOGGER.error("MetalFX interpolation stopped, preserving real frames", e);
        generationFailed = true;
        invalidateGenerationStatus();
    }

    private static long fence(VkDevice device) {
        if (acquireFence == 0) {
            try (var stack = MemoryStack.stackPush()) {
                var out = stack.mallocLong(1);
                check(vkCreateFence(device, VkFenceCreateInfo.calloc(stack).sType$Default(), null, out), "create acquire fence");
                acquireFence = out.get(0);
            }
        } else check(vkResetFences(device, acquireFence), "reset acquire fence");
        return acquireFence;
    }

    private static void check(int result, String op) {
        if (result != VK_SUCCESS) throw new IllegalStateException("Vulkan failed to " + op + " (" + result + ")");
    }

    // VulkanMod waits on the image semaphore at its final submit. Its earlier
    // flushCmds() for the world needs the drawable to be available already.
    public static int acquire(VkDevice device, long chain, long timeout, long semaphore, long original, IntBuffer index) {
        capture = false;
        acquiredChain = 0;
        var client = Minecraft.getInstance();
        var settings = Options.current();
        boolean idle = client == null || client.level == null || disabled
                || (!settings.upscale() && !settings.frameGeneration());
        // Never dispose of a redirected target while it is bound. Wait for
        // outstanding Vulkan draws only on a transition that releases resources.
        if (window == null && (handle != 0 || acquireFence != 0)
                && (idle || (usedGeneration && !settings.frameGeneration())
                         || (usedScaling && !settings.upscale()))) {
            if (world != null) check(vkDeviceWaitIdle(device), "retire MetalFX world target");
            close();
        }
        if (client == null || client.level == null) {
            spatial = false;
            level = null;
            previousCamera = null;
        }
        if (original != VK_NULL_HANDLE || idle || Bootstrap.driver == null)
            return vkAcquireNextImageKHR(device, chain, timeout, semaphore, original, index);
        long waiting;
        try {
            waiting = fence(device);
        } catch (RuntimeException error) {
            fail(error);
            return vkAcquireNextImageKHR(device, chain, timeout, semaphore, original, index);
        }
        int result = vkAcquireNextImageKHR(device, chain, timeout, semaphore, waiting, index);
        if (result == VK_SUCCESS || result == VK_SUBOPTIMAL_KHR) {
            check(vkWaitForFences(device, waiting, true, -1L), "wait for drawable");
            acquiredChain = chain;
        }
        return result;
    }

    public static void beginWorld() {
        spatial = false;
        var client = Minecraft.getInstance();
        var renderer = Renderer.getInstance();
        var swap = renderer.getSwapChain();
        var settings = Options.current();
        if (level != client.level) {
            level = client.level;
            invalidateGenerationStatus();
        }
        if (window != null || client.level == null || disabled
                || (!settings.upscale() && !settings.frameGeneration())) return;
        // Reforged can defer acquisition to the first world draw on non-tick
        // frames. Acquire before changing its main target, on every frame.
        if (!Renderer.isRecording()) renderer.beginFrame();
        if (acquiredChain == 0 || acquiredChain != swap.getId() || !Renderer.isRecording() || !active()) return;
        var target = client.getMainRenderTarget();
        int width = swap.getWidth(), height = swap.getHeight();
        if (width <= 0 || height <= 0 || width != target.width || height != target.height) {
            previousCamera = null;
            return;
        }
        synced = client.options.enableVsync().get();
        int rate = 0;
        if (settings.frameGeneration() && !generationFailed && client.screen == null
                && client.getOverlay() == null && !client.isPaused()) {
            long now = System.nanoTime();
            if (synced && now - refreshChecked > TimeUnit.SECONDS.toNanos(1)) {
                int hz = displayRefreshRate(GLFWNativeCocoa.glfwGetCocoaWindow(client.getWindow().handle()));
                if (hz > 0) refreshRate = hz;
                refreshChecked = now;
            }
            rate = budget.update(now, synced ? refreshRate : 0, synced ? client.options.framerateLimit().get() : 0,
                    ((long)width << 32) | height, displayedFrames(handle,0), displayedFrames(handle,1), settings.generationMode());
        } else budget.suspendSampling();
        if (rate != cadence) { cadence = rate; phase = 0; previousCamera = null; }
        capture = rate > 0 && phase <= 1;
        pairPhase = rate == 1 || phase == 1;
        if (rate > 0) phase = (phase + 1) % rate;
        double scale = !settings.upscale() ? 1 : settings.renderScaleTenths() == Options.AUTO ? 0.9 : settings.renderScaleTenths()/10.0;
        int maxSize = DeviceManager.deviceProperties.limits().maxImageDimension2D();
        scale = Math.min(scale, (double)maxSize / Math.max(width,height));
        int w = Math.max(1,(int)Math.round(width * scale)), h = Math.max(1,(int)Math.round(height * scale));
        if (!capture && w == width && h == height) { loggedResize = false; return; }
        try {
            var original = renderer.getMainPass();
            if (world == null || !world.matches(w,h,original)) {
                var newWorld = new WorldPass(w,h,original);
                if (world != null) world.cleanUp();
                world = newWorld;
                loggedResize = false;
                previousCamera = null;
            }
            originalWidth = width;
            originalHeight = height;
            image = swap.getColorAttachment().getId();
            depth = world.depth();
            window = original;
            WindowTarget.dimensions(target, w, h);
            renderer.setMainPass(world);
            world.rebindMainTarget();
            Renderer.setViewport(0,0,w,h);
        } catch (RuntimeException | LinkageError e) {
            restore();
            fail(e);
        }
    }

    private static void restore() {
        if (window == null) return;
        var renderer = Renderer.getInstance();
        var target = Minecraft.getInstance().getMainRenderTarget();
        WindowTarget.dimensions(target, originalWidth, originalHeight);
        renderer.setMainPass(window);
        window = null;
        WindowTarget.rebind(world, renderer.getMainPass());
        Renderer.setViewport(0,0,originalWidth,originalHeight);
    }

    public static void finishWorld(GameRenderer game) {
        if (window == null) return;
        try {
            Renderer.getInstance().flushCmds();
            int result = composite(handle, world.color(), WindowTarget.output(world, image));
            usedScaling |= result == 1;
            if (result != 0 && result != 1) throw new IllegalStateException("MetalFX scaler returned " + result);
            var fb = world.getMainFramebuffer();
            spatial = result == 1 && fb.getWidth() < originalWidth;
            if (spatial) scaled++;
            if (!loggedResize && result == 1) {
                LOGGER.info("MetalFX {} {}x{} -> {}x{} (VulkanMod)", spatial ? "Spatial" : "Supersampling",
                        fb.getWidth(),fb.getHeight(),originalWidth,originalHeight);
                loggedResize = true;
            }
            if (capture) Scene.capture(game);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        } finally {
            restore();
        }
    }

    static void camera(Vec3 pos, Vec3 direction, Matrix4fc projection, Matrix4fc view, float cameraFov) {
        // The negative-height viewport flips Y. Convert [0,1] to [-1,1]
        // for reprojection and retain reversed [0,1] for the MetalFX API.
        var vp = new Matrix4f().m11(-1).m22(2).m32(-1).mul(projection).mul(view);
        long now = System.nanoTime(), elapsed = now - previousTime;
        double distance = previousCamera == null ? 0 : previousCamera.distanceToSqr(pos);
        double alignment = previousDirection == null ? 1 : direction.dot(previousDirection);
        historyReset = previousCamera == null || elapsed > 350_000_000L || distance > 16
                || alignment < Math.cos(Math.toRadians(35)) || !vp.isFinite();
        eligible = pairPhase && !historyReset && distance <= 0.81 && alignment >= Math.cos(Math.toRadians(6));
        previousDirection = direction;
        Vec3 shift = historyReset ? Vec3.ZERO : pos.subtract(previousCamera);
        vp.invert(new Matrix4f()).get(transforms,0);
        new Matrix4f(historyReset ? vp : previous).translate((float)shift.x,(float)shift.y,(float)shift.z).get(transforms,16);
        view.get(transforms,32);
        new Matrix4f().m22(-1).m32(1).mul(projection).get(transforms,48);
        previous.set(vp);
        previousCamera = pos;
        previousTime = now;
        seconds = historyReset ? 1f/60 : elapsed / 1e9f;
        fov = cameraFov;
    }

    public static int present(VkQueue queue, VkPresentInfoKHR real, long finished) {
        if (!capture || disabled || generationFailed || window != null) return vkQueuePresentKHR(queue, real);
        capture = false;
        var swap = Renderer.getInstance().getSwapChain();
        if (acquiredChain != swap.getId() || swap.getColorAttachment().getId() != image)
            return vkQueuePresentKHR(queue, real);
        boolean generated = false;
        int extra = VK_SUCCESS;
        try {
            check(vkWaitForFences(queue.getDevice(), finished, true, -1L), "wait for UI");
            usedGeneration = true;
            int result = generate(handle, depth, image, transforms, historyReset, seconds, fov, eligible);
            if (result < 0) throw new IllegalStateException("MetalFX interpolator unavailable");
            if (result > 0 && eligible) {
                extra = presentGenerated(queue, swap);
                generated = extra == VK_SUCCESS || extra == VK_SUBOPTIMAL_KHR;
            }
        } catch (RuntimeException | LinkageError e) {
            noGeneration(e);
        }
        if (generated) schedulePresent(handle, synced ? 1 : 6, synced ? 1.0/refreshRate : 0.00025);
        int result;
        try {
            result = vkQueuePresentKHR(queue, real);
        } finally {
            if (generated) schedulePresent(handle, 0, 0);
        }
        if (generated && result == VK_SUCCESS) {
            pairs++;
            if (!loggedGeneration || pairs % 300 == 0) {
                LOGGER.info("MetalFX presented {} generated and real frame pairs, {} display callbacks (VulkanMod)",
                        pairs, displayedFrames());
                loggedGeneration = true;
            }
        }
        if (result == VK_SUCCESS && (extra == VK_SUBOPTIMAL_KHR || extra == VK_ERROR_OUT_OF_DATE_KHR)) return extra;
        return result;
    }

    // Only borrow a second drawable when it is immediately available. This
    // never modifies the real image, nor consumes VulkanMod's signal semaphore.
    private static int presentGenerated(VkQueue queue, SwapChain swap) {
        try (var stack = MemoryStack.stackPush()) {
            var device = queue.getDevice();
            var index = stack.mallocInt(1);
            long waiting = fence(device);
            int result = vkAcquireNextImageKHR(device, swap.getId(), 0L, VK_NULL_HANDLE, waiting, index);
            if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR) {
                if (result != VK_TIMEOUT && result != VK_NOT_READY && result != VK_ERROR_OUT_OF_DATE_KHR) check(result, "acquire generated frame");
                return result;
            }
            check(vkWaitForFences(device, waiting, true, -1L), "wait for generated drawable");
            var out = swap.getImages().get(index.get(0));
            if (out.getCurrentLayout() != VK_IMAGE_LAYOUT_PRESENT_SRC_KHR) {
                var graphics = DeviceManager.getGraphicsQueue();
                var commands = graphics.beginCommands();
                WindowTarget.prepareDrawable(stack, commands.getHandle(), out);
                long submitted = graphics.submitCommands(commands);
                check(vkWaitForFences(device,submitted,true,-1L), "transition generated drawable");
                commands.reset();
            }
            boolean copied = copyGenerated(handle, out.getId());
            var info = VkPresentInfoKHR.calloc(stack).sType$Default().swapchainCount(1)
                    .pSwapchains(stack.longs(swap.getId())).pImageIndices(index);
            if (copied) schedulePresent(handle, 2, synced ? 1.0/refreshRate : 0);
            int posted;
            try {
                posted = vkQueuePresentKHR(queue,info);
            } finally {
                schedulePresent(handle,0,0);
            }
            if (!copied) throw new IllegalStateException("Could not copy generated drawable");
            if (posted != VK_SUCCESS && posted != VK_SUBOPTIMAL_KHR && posted != VK_ERROR_OUT_OF_DATE_KHR)
                check(posted, "present generated frame");
            return posted != VK_SUCCESS ? posted : result;
        }
    }

    public static int presentedPairs() { return pairs; }
    public static int displayedFrames() { return handle == 0 ? 0 : (int)displayedFrames(handle,1); }
    public static int realFrames() { return handle == 0 ? 0 : (int)displayedFrames(handle,0); }
    public static boolean spatialApplied() { return spatial; }
    public static int scaledFrames() { return scaled; }

    static void invalidateGenerationStatus() {
        previousCamera = null;
        phase = cadence = 0;
        capture = false;
        budget.reset();
    }

    static Component frameGenerationStatus() {
        String key = "metalfx.status.";
        if (!Options.current().frameGeneration()) return Component.translatable(key + "off");
        if (!supported() || generationFailed) return Component.translatable(key + "unavailable");
        int fps = (int)Math.round(budget.generatedFps());
        return switch (budget.state()) {
            case MEASURING, PROBING -> Component.translatable(key + "measuring");
            case DISPLAY_LIMIT -> Component.translatable(key + "display_limit", (int)Math.round(budget.baselineFps()), refreshRate);
            case NO_GAIN -> Component.translatable(key + "no_gain");
            case FORCED -> Component.translatable(key + "forced", fps);
            case UNSYNCED -> Component.translatable(key + "unsynced", fps);
            case GENERATING -> Component.translatable(key + "active", fps);
        };
    }

    public static void close() {
        restore();
        if (world != null) world.cleanUp();
        world = null;
        level = null;
        if (handle != 0) destroy(handle);
        handle = 0;
        if (acquireFence != 0) vkDestroyFence(DeviceManager.vkDevice, acquireFence, null);
        acquireFence = 0;
        acquiredChain = image = depth = previousTime = 0;
        previousDirection = null;
        spatial = eligible = pairPhase = loggedResize = usedGeneration = usedScaling = false;
        invalidateGenerationStatus();
    }
}
