package check.mix;

import check.Snap;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FontTexture.class)
abstract class FontTrace {
    @Inject(method = "add", at = @At("HEAD"))
    private void check$begin(CallbackInfoReturnable<BakedGlyph> ci) { Snap.inFont = Snap.enabled; }

    @Inject(method = "add", at = @At("RETURN"))
    private void check$end(CallbackInfoReturnable<BakedGlyph> ci) { Snap.inFont = false; }
}
