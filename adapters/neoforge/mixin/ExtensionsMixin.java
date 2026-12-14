package metalfx.mixin;

import metalfx.GlfwStartup;
import net.vulkanmod.vulkan.Vulkan;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.PointerBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = {Vulkan.class, DeviceManager.class}, remap = false)
abstract class ExtensionsMixin {
    @Redirect(method = {"getRequiredInstanceExtensions", "getRequiredExtensions"}, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFWVulkan;glfwGetRequiredInstanceExtensions()Lorg/lwjgl/PointerBuffer;"))
    private static PointerBuffer metalfx$extensions() { return GlfwStartup.extensions(); }
}
