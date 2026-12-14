package metalfx;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

final class LoaderInfo {
    static Map<String, String> mods() {
        Map<String, String> versions = new HashMap<>();
        var loader = FabricLoader.getInstance();
        for (String id : List.of("minecraft", "vulkanmod", "metalfx_vulkanmod")) {
            loader.getModContainer(id).ifPresent(mod ->
                    versions.put(id, mod.getMetadata().getVersion().getFriendlyString()));
        }
        return versions;
    }
}
