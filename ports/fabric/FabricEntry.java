package metalfx;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

public final class FabricEntry implements ClientModInitializer, PreLaunchEntrypoint {
    @Override public void onPreLaunch() {
        // Configure KosmicKrisp before VulkanMod initializes GLFW.
        var selection = Selection.current();
        if (!selection.isNative()) Dispatch.configure(selection.port());
    }

    @Override public void onInitializeClient() {
        Dispatch.initialize(Selection.current().port());
    }
}
