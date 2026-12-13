package metalfx.mixin;

import com.mojang.blaze3d.vulkan.VulkanBackend;
import com.mojang.blaze3d.vulkan.init.VulkanFeature;
import java.util.Set;
import java.util.stream.Collectors;
import metalfx.NativeMetalFx;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VulkanBackend.class)
abstract class VulkanBackendMixin {
    @Shadow @Final @Mutable public static Set<VulkanFeature> REQUIRED_DEVICE_FEATURES;

    // 26.2 requires non-solid polygons even for normal gameplay. KosmicKrisp
    // supports filled polygons only. Never request an unsupported device feature.
    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void metalfx$solidPolygons(CallbackInfo ci) {
        if (NativeMetalFx.bundledRuntimeLoaded()) {
            REQUIRED_DEVICE_FEATURES = REQUIRED_DEVICE_FEATURES.stream()
                    .filter(feature -> !feature.name().equals("fillModeNonSolid"))
                    .collect(Collectors.toUnmodifiableSet());
        }
    }
}
