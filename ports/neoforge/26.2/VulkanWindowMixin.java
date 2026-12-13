package metalfx.mixin;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.GpuBackend;
import com.mojang.blaze3d.vulkan.VulkanBackend;
import metalfx.NativeMetalFx;
import net.neoforged.fml.loading.EarlyLoadingScreenController;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
abstract class VulkanWindowMixin {
    @Unique private static long metalfx$loadingWindow;

    // NeoForge 26.2 normally reuses a GLFW OpenGL window. Vulkan requires
    // GLFW_NO_API. Finish the normal handoff, then let Minecraft create its
    // own surface with the Vulkan backend's hints. FML can still repaint its
    // hidden loading window while startup completes.
    @Redirect(method = "createGlfwWindow", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/fml/loading/EarlyLoadingScreenController;current()Lnet/neoforged/fml/loading/EarlyLoadingScreenController;"))
    private static EarlyLoadingScreenController metalfx$separateWindows(
            int width, int height, String title, long monitor, GpuBackend backend) {
        var controller = EarlyLoadingScreenController.current();
        if (controller == null || !(backend instanceof VulkanBackend) || !NativeMetalFx.bundledRuntimeLoaded()) {
            return controller;
        }
        long handle = controller.takeOverGlfwWindow();
        if (handle > 0) {
            // The loading renderer hands over its context from a worker thread.
            // Initialize the render thread dispatch table for FML periodicTick.
            org.lwjgl.opengl.GL.createCapabilities();
            GLFW.glfwHideWindow(handle);
            metalfx$loadingWindow = handle;
        }
        return null;
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void metalfx$releaseLoadingWindow(CallbackInfo ci) {
        if (metalfx$loadingWindow != 0) {
            if (GLFW.glfwGetCurrentContext() == metalfx$loadingWindow) {
                org.lwjgl.opengl.GL.setCapabilities(null);
                GLFW.glfwMakeContextCurrent(0);
            }
            GLFW.glfwDestroyWindow(metalfx$loadingWindow);
            metalfx$loadingWindow = 0;
        }
    }
}
