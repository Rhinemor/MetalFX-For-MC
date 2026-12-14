package metalfx.mixin;

import metalfx.GlfwStartup;
import net.vulkanmod.config.Platform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Reforged calls glfwInit from its mod loading worker. Cocoa requires the
// application thread, so wait for the Minecraft client entry point on macOS.
@Mixin(value = Platform.class, remap = false)
abstract class PlatformMixin {
    @Redirect(method = "init", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwInit()Z"))
    private static boolean metalfx$deferGlfw() { return GlfwStartup.request(); }
}
