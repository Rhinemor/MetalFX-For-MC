package metalfx.mixin;

import metalfx.MetalFxScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LayoutSettings;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(OptionsScreen.class)
abstract class OptionsScreenMixin {
    @Redirect(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;ILnet/minecraft/client/gui/layouts/LayoutSettings;)Lnet/minecraft/client/gui/layouts/LayoutElement;"))
    private LayoutElement metalfx$addOptions(GridLayout.RowHelper row, LayoutElement element, int columns, LayoutSettings layout) {
        var parent = (OptionsScreen) (Object) this;
        if (!(element instanceof Button done) || columns != 2) return row.addChild(element, columns, layout);
        done.setWidth(150);
        row.addChild(Button.builder(Component.translatable("metalfx.options.title"),
                button -> Minecraft.getInstance().setScreen(new MetalFxScreen(parent)))
                .width(150).build(), 1, layout);
        return row.addChild(done, 1, layout);
    }
}
