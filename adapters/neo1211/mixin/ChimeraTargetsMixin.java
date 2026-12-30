package metalfx.mixin;

import metalfx.Chimera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(targets = "net.chimera.render.MainPassTargets", remap = false)
abstract class ChimeraTargetsMixin {
    // Only the first constructor runs when Chimera has no upscaler of its
    // own. Leave the DLSS/FSR branch and full-size output targets alone.
    @ModifyArgs(method = "createResources", at = @At(value = "INVOKE",
            target = "Lnet/chimera/render/PackRenderSize;<init>(II)V", ordinal = 0))
    private void metalfx$renderSize(Args args) {
        Chimera.configure(args);
    }

    @Inject(method = "serveSwapchain", at = @At("RETURN"), cancellable = true)
    private void metalfx$resize(CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && Chimera.needsResize()) result.setReturnValue(false);
    }

    @Inject(method = "cleanUpFramebuffersAndPasses", at = @At("HEAD"))
    private void metalfx$release(CallbackInfo ci) {
        Chimera.release();
    }
}
