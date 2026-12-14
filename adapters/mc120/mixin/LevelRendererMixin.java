package metalfx.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import metalfx.Scene;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void metalfx$matrices(PoseStack stack, float tick, long time, boolean outline, Camera camera,
                                 GameRenderer game, LightTexture light, Matrix4f projection, CallbackInfo ci) {
        Scene.view.set(stack.last().pose());
        Scene.projection.set(projection);
    }
}
