package metalfx;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;

final class Options {
    static final int AUTO = 0;
    static final int LOWEST_SCALE = 2;
    static final int HIGHEST_SCALE = 20;

    enum GenerationMode {
        AUTO, PRIORITY, FORCED;

        String id() { return name().toLowerCase(Locale.ROOT); }

        static GenerationMode read(Properties data) {
            String value = data.getProperty("frameGenerationMode");
            if (value == null) {
                return Boolean.parseBoolean(data.getProperty("prioritizeFrameGeneration")) ? PRIORITY : AUTO;
            }
            for (var mode : values()) if (mode.id().equals(value)) return mode;
            return AUTO;
        }
    }

    record Settings(boolean upscale, boolean frameGeneration, int renderScaleTenths, GenerationMode generationMode) {}

    private static int parseScale(String value) {
        try {
            int scale = new java.math.BigDecimal(value).movePointRight(1).intValueExact();
            return scale >= LOWEST_SCALE && scale <= HIGHEST_SCALE ? scale : AUTO;
        } catch (NumberFormatException | ArithmeticException ignored) {
            return AUTO;
        }
    }

    static String scaleText(int scale) {
        return java.math.BigDecimal.valueOf(scale, 1).toPlainString();
    }

    private static Settings saved = load();

    private Options() {}

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("metalfx.properties");
    }

    private static Settings load() {
        Properties data = new Properties();
        Path config = file();
        if (!Files.isRegularFile(config)) config = config.resolveSibling("iterationfx.properties");
        if (!Files.isRegularFile(config)) return null;
        try (var input = Files.newInputStream(config)) {
            data.load(input);
            return new Settings(
                    Boolean.parseBoolean(data.getProperty("upscale", "true")),
                    Boolean.parseBoolean(data.getProperty("frameGeneration", "true")),
                    parseScale(data.getProperty("renderScale", "auto")),
                    GenerationMode.read(data));
        } catch (IOException | IllegalArgumentException error) {
            LogUtils.getLogger().warn("Could not read the MetalFX options", error);
            return null;
        }
    }

    static Settings current() {
        if (saved != null) return saved;
        return new Settings(
                Boolean.parseBoolean(System.getProperty("metalfx.upscale", "true")),
                Boolean.parseBoolean(System.getProperty("metalfx.framegen", "true")),
                AUTO, GenerationMode.AUTO);
    }

    static void set(Settings settings) throws IOException {
        var config = file();
        Files.createDirectories(config.getParent());
        var temp = Files.createTempFile(config.getParent(), "metalfx-", ".tmp");
        try {
            var data = new Properties();
            data.setProperty("upscale", Boolean.toString(settings.upscale()));
            data.setProperty("frameGeneration", Boolean.toString(settings.frameGeneration()));
            data.setProperty("frameGenerationMode", settings.generationMode().id());
            data.setProperty("renderScale", settings.renderScaleTenths() == AUTO
                    ? "auto" : scaleText(settings.renderScaleTenths()));
            try (var output = Files.newOutputStream(temp)) {
                data.store(output, "MetalFX");
            }
            Files.move(temp, config, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            boolean changed = !current().equals(settings);
            saved = settings;
            if (changed) NativeMetalFx.invalidateGenerationStatus();
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
