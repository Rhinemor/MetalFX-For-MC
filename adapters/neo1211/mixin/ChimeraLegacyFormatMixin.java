package metalfx.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import metalfx.Bootstrap;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkFormatProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import static org.lwjgl.vulkan.VK10.*;

// 0.2.0 rejects the entire post chain when Complementary requests an
// RGB(A)8_SNORM target without blending support. 0.3.0 handles this itself.
@Mixin(targets = "net.chimera.shaderpack.PackConfig", remap = false)
abstract class ChimeraLegacyFormatMixin {
    @ModifyReturnValue(method = "formatCode", at = @At("RETURN"))
    private static Integer metalfx$colorTarget(Integer format) {
        if (format == null || format != VK_FORMAT_R8G8B8A8_SNORM || !Bootstrap.isActive()
                || DeviceManager.physicalDevice == null) return format;
        try (var stack = MemoryStack.stackPush()) {
            var properties = VkFormatProperties.calloc(stack);
            vkGetPhysicalDeviceFormatProperties(DeviceManager.physicalDevice, format, properties);
            if ((properties.optimalTilingFeatures() & VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BLEND_BIT) == 0)
                return VK_FORMAT_R16G16B16A16_SFLOAT;
        }
        return format;
    }
}
