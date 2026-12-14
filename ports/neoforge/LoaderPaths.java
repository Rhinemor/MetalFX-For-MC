package metalfx;

import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

public final class LoaderPaths {
    public static Path game() { return FMLPaths.GAMEDIR.get(); }
    public static Path config() { return FMLPaths.CONFIGDIR.get(); }
    public static boolean iris() { return ModList.get().isLoaded("iris"); }
}
