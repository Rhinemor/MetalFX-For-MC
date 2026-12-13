package metalfx;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

final class Ports {
    static ClientPort create(KeyMapping.Category category) {
        return switch (GameVersion.CURRENT) {
            case v262 -> new metalfx.v262.Controls(category);
            case v263 -> new metalfx.v263.Controls(category);
            case v264 -> new metalfx.v264.Controls(category);
        };
    }

    static Screen screen(Screen parent) {
        return switch (GameVersion.CURRENT) {
            case v262 -> new metalfx.v262.MetalFxScreen(parent);
            case v263 -> new metalfx.v263.MetalFxScreen(parent);
            case v264 -> new metalfx.v264.MetalFxScreen(parent);
        };
    }
}
