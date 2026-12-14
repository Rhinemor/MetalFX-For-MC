package metalfx.mixin;

import metalfx.GlfwStartup;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.JNI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = Vulkan.class, remap = false)
abstract class SurfaceMixin {
    @Redirect(method = "createSurface", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFWVulkan;nglfwCreateWindowSurface(JJJJ)I"))
    private static int metalfx$surface(long instance, long window, long allocator, long surface) {
        return JNI.callPPPPI(instance, window, allocator, surface, GlfwStartup.function("glfwCreateWindowSurface"));
    }
}
