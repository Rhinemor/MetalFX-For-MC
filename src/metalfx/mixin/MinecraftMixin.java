package metalfx.mixin;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import metalfx.NativeMetalFx;
import net.minecraft.client.FramerateLimiter;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Redirect(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuSurface;blitFromTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTextureView;)V"))
    private void metalfx$blit(GpuSurface surface, CommandEncoder encoder, GpuTextureView realFrame) {
        surface.blitFromTexture(encoder, NativeMetalFx.beforeBlit(realFrame, encoder));
    }

    @Redirect(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V"))
    private void metalfx$submitRealFrame(CommandEncoder encoder) {
        NativeMetalFx.submitRealFrame(encoder);
    }

    @Redirect(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuSurface;present()V"))
    private void metalfx$present(GpuSurface surface) {
        NativeMetalFx.present(surface);
    }

    @Redirect(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/FramerateLimiter;limitDisplayFPS(I)V"))
    private void metalfx$limitDisplayFps(int limit) {
        var client = (Minecraft) (Object) this;
        if (client.options.enableVsync().get() || client.level == null || client.gui.screen() != null
                || client.isPaused() || client.getWindow().isIconified() || !NativeMetalFx.supported()) {
            FramerateLimiter.limitDisplayFPS(limit);
        }
    }
}
