package metalfx.mixin;

import com.mojang.renderpearl.backend.vulkan.VulkanGpuTexture;
import metalfx.NativeMetalFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_STORAGE_BIT;

@Mixin(value = VulkanGpuTexture.class, remap = false)
abstract class VulkanGpuTextureMixin {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/vulkan/VkImageCreateInfo;usage(I)Lorg/lwjgl/vulkan/VkImageCreateInfo;"))
    private int metalfx$storageUsage(int usage) {
        return NativeMetalFx.creatingWritableOutput() ? usage | VK_IMAGE_USAGE_STORAGE_BIT : usage;
    }
}
