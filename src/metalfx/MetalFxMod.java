package metalfx;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "metalfx", dist = Dist.CLIENT)
public final class MetalFxMod {
    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath("metalfx", "controls"));

    private final KeyMapping toggleFrameGeneration =
            new KeyMapping("key.metalfx.toggle_frame_generation", InputConstants.KEY_F7, CATEGORY);
    private final KeyMapping toggleUpscale =
            new KeyMapping("key.metalfx.toggle_upscale", InputConstants.KEY_F8, CATEGORY);

    public MetalFxMod(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new MetalFxScreen(parent));
        container.getEventBus().addListener(this::registerKeys);
        NeoForge.EVENT_BUS.addListener(this::handleKeys);
    }

    private void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(toggleFrameGeneration);
        event.register(toggleUpscale);
    }

    private void handleKeys(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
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
