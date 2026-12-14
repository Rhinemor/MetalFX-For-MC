package check.mix;

import check.Snap;
import java.nio.ByteBuffer;
import net.vulkanmod.vulkan.texture.VulkanImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Observe the source before submission. This mixin never changes uploads or waits for them.
@Mixin(value = VulkanImage.class, remap = false, priority = 1900)
abstract class GlyphCheck {
    @Inject(method = "uploadSubTextureAsync(IIIIIIIILjava/nio/ByteBuffer;)V", at = @At("HEAD"))
    private void check$glyph(int level, int w, int h, int x, int y, int skipY, int skipX, int row,
                             ByteBuffer data, CallbackInfo ci) {
        var image = (VulkanImage)(Object)this;
        if (!Snap.inFont || level != 0 || w != 16 || h != 16 || image.width != 256 || image.height != 256) return;
        if (skipY != 0 || skipX != 0 || (row != 0 && row != w) || data.remaining() < w * h * 4)
            throw new IllegalStateException("Unsupported glyph source layout");
        Snap.glyphs.add(image.getId());
        var bits = new StringBuilder(w * h);
        for (int i = 0; i < w * h; i++) bits.append(data.getInt(data.position() + i * 4) == 0 ? '0' : '1');
        System.out.printf("GLYPH %x %d %d %d %d %d %d %d %s%n", image.getId(), x, y, w, h, row, skipY, skipX, bits);
    }
}
