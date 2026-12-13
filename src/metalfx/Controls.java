package metalfx;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class Controls implements metalfx.ClientPort {
    private final KeyMapping toggleFrameGeneration;
    private final KeyMapping toggleUpscale;

    public Controls(KeyMapping.Category category) {
        toggleFrameGeneration = new KeyMapping("key.metalfx.toggle_frame_generation", InputConstants.KEY_F7, category);
        toggleUpscale = new KeyMapping("key.metalfx.toggle_upscale", InputConstants.KEY_F8, category);
    }

    @Override public KeyMapping frameKey() { return toggleFrameGeneration; }
    @Override public KeyMapping upscaleKey() { return toggleUpscale; }

    @Override public void tick(Minecraft client) {
        boolean playing = client.player != null && client.gui.screen() == null && client.gui.overlay() == null;
        while (toggleFrameGeneration.consumeClick()) {
            if (playing) {
                var settings = Options.current();
                boolean enabled = !settings.frameGeneration();
                update(client, new Options.Settings(settings.upscale(), enabled, settings.renderScaleTenths(),
                        settings.generationMode()), "metalfx.options.frame_generation", enabled);
            }
        }
        while (toggleUpscale.consumeClick()) {
            if (playing) {
                var settings = Options.current();
                boolean enabled = !settings.upscale();
                update(client, new Options.Settings(enabled, settings.frameGeneration(), settings.renderScaleTenths(),
                        settings.generationMode()), "metalfx.options.upscale", enabled);
            }
        }
    }

    private static void update(Minecraft client, Options.Settings settings, String label, boolean enabled) {
        try {
            Options.set(settings);
            client.player.sendOverlayMessage(Component.translatable("metalfx.key.status",
                    Component.translatable(label), Component.translatable(enabled ? "options.on" : "options.off")));
        } catch (IOException failure) {
            LogUtils.getLogger().error("Could not save the MetalFX options", failure);
            client.player.sendOverlayMessage(Component.translatable("metalfx.options.save_failed"));
        }
    }
}
