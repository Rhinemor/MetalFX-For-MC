package metalfx;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// Exercises the real selector with no game or VulkanMod classes on the classpath.
public final class SelectionTest {
    private static void checkChimera(Map<String, String> base, Set<String> names) {
        boolean supported = "1.21.1".equals(base.get("minecraft")) && Targets.RENDERER.equals("VulkanMod Reforged");
        for (String version : Set.of("0.1.0", "0.2.0", "0.3.0", "unknown")) {
            for (boolean bridge : new boolean[]{false, true}) {
                var mods = new HashMap<>(base);
                mods.put("chimera", version);
                if (bridge) mods.put("chimera_metalfx_bridge", "0.1.0");
                var expected = new HashSet<>(names);
                if (supported && version.equals("0.2.0")) expected.add("ChimeraLegacyFormatMixin");
                if (supported && !bridge && (version.equals("0.2.0") || version.equals("0.3.0"))) {
                    expected.add("ChimeraTargetsMixin");
                    expected.add("ChimeraMainPassMixin");
                }
                checkMixins(mods, expected);
                mods.put("flywheel", "1.0.6");
                if (supported && version.equals("0.3.0")) {
                    expected.add("ChimeraUniformMixin");
                    expected.add("ChimeraEmbeddingsMixin");
                }
                checkMixins(mods, expected);
            }
        }
    }

    private static void checkMixins(Map<String, String> mods, Set<String> expected) {
        var actual = Selection.resolve(mods).mixins();
        if (actual.size() != expected.size() || !expected.equals(Set.copyOf(actual)))
            throw new AssertionError(mods + " expected " + expected + ", got " + actual);
    }

    private static void reject(Map<String, String> installed, String reason) {
        try {
            Selection.resolve(installed);
        } catch (IllegalStateException expected) {
            if (expected.getMessage().contains(reason)) return;
            throw new AssertionError(expected);
        }
        throw new AssertionError("Unexpectedly accepted " + installed);
    }

    public static void main(String[] args) {
        int nativeClients = 0;
        for (String line : args) {
            String[] entry = line.split(":", -1);
            String game = entry[0], renderer = entry[1].isEmpty() ? null : entry[1], port = entry[2];
            Set<String> names = Set.copyOf(Arrays.asList(entry[3].split(",")));
            var installed = new HashMap<>(Map.of("minecraft", game, "metalfx", "1.6.2-experimental"));
            if (renderer != null) installed.put("vulkanmod", renderer);
            var selected = Selection.resolve(installed);
            if (!port.equals(selected.port()) || !Objects.equals(renderer, selected.renderer())
                    || selected.isNative() != (renderer == null)
                    || !names.equals(Set.copyOf(selected.mixins())) || names.size() != selected.mixins().size()) {
                throw new AssertionError(game + " resolved to " + selected);
            }
            checkChimera(installed, names);
            installed.put("metalfx_vulkanmod", "1.0.0-experimental");
            reject(installed, "Remove the standalone MetalFX");
            installed.remove("metalfx_vulkanmod");
            if (selected.isNative()) {
                nativeClients++;
                installed.put("vulkanmod", "0.5.2");
                reject(installed, "uses native Vulkan");
            } else {
                installed.remove("vulkanmod");
                reject(installed, "no renderer");
                for (String other : args) {
                    String wrong = other.split(":", -1)[1];
                    if (!wrong.isEmpty() && !wrong.equals(renderer)) {
                        installed.put("vulkanmod", wrong);
                        reject(installed, "requires " + Targets.RENDERER + " " + renderer);
                    }
                }
            }
        }
        if (nativeClients != 3) throw new AssertionError("Wrong number of native clients");
        reject(Map.of(), "version unavailable");
        for (String invalid : Set.of("1.19.4", "1.21.6", "1.21.7", "1.21.8", "26.1.3", "26.5", "unknown")) {
            reject(Map.of("minecraft", invalid), "Unsupported Minecraft");
        }
        System.out.println("Selector accepted " + nativeClients + " native and "
                + (args.length - nativeClients) + " VulkanMod clients and rejected mismatches");
    }
}
