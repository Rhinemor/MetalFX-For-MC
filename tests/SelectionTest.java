package metalfx;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// Exercises the real selector with no game or VulkanMod classes on the classpath.
public final class SelectionTest {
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
            var installed = new HashMap<>(Map.of("minecraft", game, "metalfx", "1.6.0-experimental"));
            if (renderer != null) installed.put("vulkanmod", renderer);
            var selected = Selection.resolve(installed);
            if (!port.equals(selected.port()) || !Objects.equals(renderer, selected.renderer())
                    || selected.isNative() != (renderer == null)
                    || !names.equals(Set.copyOf(selected.mixins())) || names.size() != selected.mixins().size()) {
                throw new AssertionError(game + " resolved to " + selected);
            }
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
