package metalfx.mixin;

import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// JOML 1.10.5's getToAddress requires a particular JVM field layout. The
// buffer API writes the same column-major mat4 even when that check fails.
@Mixin(targets = "net.chimera.flywheel.UniformBlock", remap = false)
abstract class ChimeraUniformMixin {
    @Redirect(method = "set", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4fc;getToAddress(J)Lorg/joml/Matrix4fc;"))
    private Matrix4fc metalfx$writeUniform(Matrix4fc matrix, long address) {
        matrix.get(MemoryUtil.memFloatBuffer(address, 16));
        return matrix;
    }
}
