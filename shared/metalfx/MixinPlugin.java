package metalfx;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class MixinPlugin implements IMixinConfigPlugin {
    private String prefix;

    @Override public void onLoad(String mixinPackage) {
        prefix = mixinPackage + ".";
    }

    // Only return matching classes. Even parsing an inactive mixin can resolve
    // names that are absent from this release or use a different mapping set.
    @Override public List<String> getMixins() {
        if (MixinEnvironment.getCurrentEnvironment().getSide() == MixinEnvironment.Side.SERVER)
            return List.of();
        Selection selected = Selection.current();
        return selected.mixins().stream().map(name -> selected.port() + "." + name).toList();
    }

    @Override public boolean shouldApplyMixin(String target, String mixin) {
        return mixin.startsWith(prefix + Selection.current().port() + ".");
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
