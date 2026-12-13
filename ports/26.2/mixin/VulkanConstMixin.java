package metalfx.mixin;

import com.mojang.blaze3d.platform.PolygonMode;
import com.mojang.blaze3d.vulkan.VulkanConst;
import metalfx.NativeMetalFx;
import org.lwjgl.vulkan.VK10;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VulkanConst.class)
abstract class VulkanConstMixin {
    @Inject(method = "toVk(Lcom/mojang/blaze3d/platform/PolygonMode;)I", at = @At("HEAD"), cancellable = true)
    private static void metalfx$fill(PolygonMode mode, CallbackInfoReturnable<Integer> ci) {
        if (NativeMetalFx.bundledRuntimeLoaded()) ci.setReturnValue(VK10.VK_POLYGON_MODE_FILL);
    }
}
