package metalfx.mixin;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Flywheel's per-instance pose has the same layout as the view uniforms.
@Mixin(targets = "net.chimera.flywheel.Embeddings", remap = false)
abstract class ChimeraEmbeddingsMixin {
    @Redirect(method = "flush", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;getToAddress(J)Lorg/joml/Matrix4fc;"))
    private Matrix4fc metalfx$writePose(Matrix4f matrix, long address) {
        matrix.get(MemoryUtil.memFloatBuffer(address, 16));
        return matrix;
    }
}
