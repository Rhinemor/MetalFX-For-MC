package metalfx.mixin;

import metalfx.Bootstrap;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.vulkanmod.vulkan.Synchronization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Old VulkanMod and Reforged submit adjacent glyph copies independently. On KosmicKrisp
// a later update can partially overwrite a previous glyph in the same atlas.
// Wait only on successful insertions. Drawing cached text never takes this path.
@Mixin(FontTexture.class)
abstract class FontTextureMixin {
    @Inject(method = "add", at = @At("RETURN"))
    private void metalfx$finishGlyph(CallbackInfoReturnable<BakedGlyph> result) {
        if (result.getReturnValue() != null && Bootstrap.isActive()) Synchronization.INSTANCE.waitFences();
    }
}
