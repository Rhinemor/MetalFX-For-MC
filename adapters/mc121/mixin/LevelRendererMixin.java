package metalfx.mixin;

import metalfx.Scene;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @ModifyVariable(method = "renderLevel", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private Matrix4f metalfx$view(Matrix4f value) {
        Scene.view.set(value);
        return value;
    }

    @ModifyVariable(method = "renderLevel", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private Matrix4f metalfx$projection(Matrix4f value) {
        Scene.projection.set(value);
        return value;
    }
}
