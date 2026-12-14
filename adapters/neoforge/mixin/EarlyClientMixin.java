package metalfx.mixin;

import metalfx.Bootstrap;
import metalfx.GlfwStartup;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Minecraft.class, priority = 1500)
abstract class EarlyClientMixin {
    @Inject(method = "<clinit>", at = @At("HEAD"))
    private static void metalfx$configure(CallbackInfo ci) {
        Bootstrap.configure();
        GlfwStartup.initialize();
    }
}
