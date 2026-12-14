package metalfx;

import java.nio.file.Path;
import net.minecraftforge.fml.loading.FMLPaths;

public final class LoaderPaths {
    public static Path game() { return FMLPaths.GAMEDIR.get(); }
    public static Path config() { return FMLPaths.CONFIGDIR.get(); }
}
