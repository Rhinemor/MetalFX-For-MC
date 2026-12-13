package metalfx;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class MetalFxMod implements ClientModInitializer {
    @Override public void onInitializeClient() {
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("metalfx", "controls"));
        var keys = new Controls(category);
        KeyMappingHelper.registerKeyMapping(keys.toggleFrameGeneration);
        KeyMappingHelper.registerKeyMapping(keys.toggleUpscale);
        ClientTickEvents.END_CLIENT_TICK.register(keys::tick);
    }
}
