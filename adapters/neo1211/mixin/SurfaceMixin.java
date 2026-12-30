package metalfx.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import metalfx.Bootstrap;
import metalfx.GlfwStartup;
import net.vulkanmod.vulkan.Vulkan;
import org.lwjgl.system.JNI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Vulkan.class, remap = false)
abstract class SurfaceMixin {
    @WrapOperation(method = "createSurface", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFWVulkan;nglfwCreateWindowSurface(JJJJ)I"))
    private static int metalfx$surface(long instance, long window, long allocator, long surface,
                                       Operation<Integer> original) {
        if (!Bootstrap.isActive()) return original.call(instance, window, allocator, surface);
        return JNI.callPPPPI(instance, window, allocator, surface, GlfwStartup.function("glfwCreateWindowSurface"));
    }
}
