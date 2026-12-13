package metalfx;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

public final class LoaderPaths {
    static String minecraftVersion() {
        return FabricLoader.getInstance().getModContainer("minecraft").orElseThrow()
                .getMetadata().getVersion().getFriendlyString();
    }

    public static Path game() { return FabricLoader.getInstance().getGameDir(); }
    public static Path config() { return FabricLoader.getInstance().getConfigDir(); }
    public static boolean iris() { return FabricLoader.getInstance().isModLoaded("iris"); }
}
