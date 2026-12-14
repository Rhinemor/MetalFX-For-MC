package metalfx.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import metalfx.WorldPass;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class WorldTargetMixin {
    @Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void metalfx$target(CallbackInfoReturnable<RenderTarget> result) {
        var world = WorldPass.active();
        if (world != null) result.setReturnValue(world);
    }
}
