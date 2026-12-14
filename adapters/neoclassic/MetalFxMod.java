package metalfx;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

public final class MetalFxMod {
    private final Controls keys = new Controls("key.category.metalfx.controls");

    public MetalFxMod(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new MetalFxScreen(parent));
        container.getEventBus().addListener(this::registerKeys);
        NeoForge.EVENT_BUS.addListener(this::handleKeys);
    }

    private void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(keys.frameKey());
        event.register(keys.upscaleKey());
    }

    private void handleKeys(ClientTickEvent.Post event) {
        keys.tick(net.minecraft.client.Minecraft.getInstance());
    }
}
