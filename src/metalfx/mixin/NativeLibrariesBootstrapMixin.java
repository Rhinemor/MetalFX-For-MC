package metalfx.mixin;

import com.mojang.blaze3d.platform.NativeLibrariesBootstrap;
import metalfx.NativeMetalFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NativeLibrariesBootstrap.class)
abstract class NativeLibrariesBootstrapMixin {
    @Inject(method = "tryLoadingVulkan", at = @At("HEAD"))
    private static void metalfx$configureVulkan(CallbackInfoReturnable<Boolean> ci) {
        NativeMetalFx.configureLocalRuntime();
    }
}
