package metalfx;

import java.util.HashMap;
import java.util.Map;
import net.neoforged.fml.loading.LoadingModList;

final class LoaderInfo {
    static Map<String, String> mods() {
        // NeoForge 47 still uses the net.minecraftforge package. Keep its
        // typed references in their own class so neither FML loads both APIs.
        try {
            Class.forName("net.neoforged.fml.loading.LoadingModList", false, LoaderInfo.class.getClassLoader());
        } catch (ClassNotFoundException oldFml) {
            return Forge47.mods();
        }
        return Modern.mods();
    }

    private static class Modern {
        static Map<String, String> mods() {
            var versions = new HashMap<String, String>();
            for (var mod : LoadingModList.get().getMods())
                versions.put(mod.getModId(), mod.getVersion().toString());
            return versions;
        }
    }
}
