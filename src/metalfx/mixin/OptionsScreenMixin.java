package metalfx.mixin;

import metalfx.MetalFxScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(OptionsScreen.class)
abstract class OptionsScreenMixin {
    @ModifyArg(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/layouts/HeaderAndFooterLayout;addToContents(Lnet/minecraft/client/gui/layouts/LayoutElement;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement metalfx$addOptions(LayoutElement contents) {
        var parent = (OptionsScreen) (Object) this;
        ((GridLayout) contents).addChild(Button.builder(Component.translatable("metalfx.options.title"),
                button -> Minecraft.getInstance().gui.setScreen(new MetalFxScreen(parent)))
                .width(150).build(), 5, 0, 1, 2);
        return contents;
    }
}
