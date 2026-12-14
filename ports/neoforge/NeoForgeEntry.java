package metalfx;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

// NeoForge 47 uses its own annotation and constructor in the v1201 port.
@Mod(value = "metalfx", dist = Dist.CLIENT)
public final class NeoForgeEntry {
    public NeoForgeEntry(ModContainer container) {
        Dispatch.initialize(Selection.current().port(), container);
    }
}
