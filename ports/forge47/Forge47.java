package metalfx;

import java.util.HashMap;
import java.util.Map;
import net.minecraftforge.fml.loading.LoadingModList;

final class Forge47 {
    static Map<String, String> mods() {
        var versions = new HashMap<String, String>();
        for (var mod : LoadingModList.get().getMods())
            versions.put(mod.getModId(), mod.getVersion().toString());
        return versions;
    }
}
