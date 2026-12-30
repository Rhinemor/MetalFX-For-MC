package metalfx;

import java.util.List;
import java.util.Map;

// Only loader metadata is safe here. Touching a renderer class before Mixin
// has selected the client adapter can prevent its transformations from running.
record Selection(String port, String renderer, List<String> mixins) {
    private static Selection current;

    boolean isNative() { return renderer == null; }

    static Selection resolve(Map<String, String> installed) {
        String game = installed.get("minecraft");
        if (game == null) throw new IllegalStateException("Minecraft version unavailable");
        if (installed.containsKey("metalfx_vulkanmod")) {
            throw new IllegalStateException("Remove the standalone MetalFX for VulkanMod JAR. "
                    + "请移除独立版 MetalFX for VulkanMod，只保留一个 MetalFX 通用包。");
        }
        Selection selected = Targets.forGame(game);
        String actual = installed.get("vulkanmod");
        if (selected.isNative()) {
            if (actual != null) {
                throw new IllegalStateException("MetalFX on Minecraft " + game + " uses native Vulkan. Remove "
                        + Targets.RENDERER + " " + actual + ". 此版本使用原生 Vulkan，请移除外部渲染模组。");
            }
        } else if (!selected.renderer.equals(actual)) {
            throw new IllegalStateException("MetalFX on Minecraft " + game + " requires "
                    + Targets.RENDERER + " " + selected.renderer + ". Found "
                    + (actual == null ? "no renderer" : actual) + ". 请安装对应版本的 "
                    + Targets.RENDERER + " " + selected.renderer + "。");
        }
        // Only NeoForge 1.21.1 packages these optional hooks. Keep the
        // standalone bridge in sole control if the user still has it.
        String chimera = installed.get("chimera");
        boolean legacy = "0.2.0".equals(chimera);
        boolean integrate = (legacy || "0.3.0".equals(chimera))
                && !installed.containsKey("chimera_metalfx_bridge");
        var mixins = selected.mixins.stream().filter(name -> switch (name) {
            case "ChimeraLegacyFormatMixin" -> legacy;
            case "ChimeraUniformMixin", "ChimeraEmbeddingsMixin" ->
                    "0.3.0".equals(chimera) && "1.0.6".equals(installed.get("flywheel"));
            case "ChimeraMainPassMixin", "ChimeraTargetsMixin" -> integrate;
            default -> true;
        }).toList();
        return new Selection(selected.port, selected.renderer, mixins);
    }

    static synchronized Selection current() {
        if (current == null) {
            var installed = LoaderInfo.mods();
            current = resolve(installed);
            System.getLogger("metalfx").log(System.Logger.Level.INFO,
                    "MetalFX selected " + current.port + " for Minecraft " + installed.get("minecraft") + " / "
                    + (current.isNative() ? "native Vulkan" : Targets.RENDERER + " " + current.renderer));
        }
        return current;
    }
}
