package metalfx;

import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

final class LoaderPaths {
    static Path game() { return FabricLoader.getInstance().getGameDir(); }
    static Path config() { return FabricLoader.getInstance().getConfigDir(); }
    static boolean iris() { return FabricLoader.getInstance().isModLoaded("iris"); }
}
