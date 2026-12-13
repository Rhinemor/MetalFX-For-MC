package metalfx;

import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

final class LoaderPaths {
    static Path game() { return FMLPaths.GAMEDIR.get(); }
    static Path config() { return FMLPaths.CONFIGDIR.get(); }
    static boolean iris() { return ModList.get().isLoaded("iris"); }
}
