package metalfx;

import net.minecraft.client.KeyMapping;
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

    private final Controls keys = new Controls(CATEGORY);

    public MetalFxMod(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new MetalFxScreen(parent));
        container.getEventBus().addListener(this::registerKeys);
        NeoForge.EVENT_BUS.addListener(this::handleKeys);
    }

    private void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(keys.toggleFrameGeneration);
        event.register(keys.toggleUpscale);
    }

    private void handleKeys(ClientTickEvent.Post event) {
        keys.tick(net.minecraft.client.Minecraft.getInstance());
    }
}
