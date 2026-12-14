package check;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;

public final class Snap {
    public static final boolean enabled = Boolean.getBoolean("metalfx.smoketest");
    public static final Set<Long> glyphs = new LinkedHashSet<>();
    public static int tick;
    public static boolean grabbed, inFont;
    public static String requested;
    private static final String driver;

    static {
        if (enabled) {
            System.load(System.getProperty("snap.lib"));
            var properties = new Properties();
            try (var stream = metalfx.NativeMetalFx.class.getResourceAsStream("/metalfx-native/macos-arm64/checksum.properties")) {
                properties.load(stream);
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
            driver = Path.of(".metalfx", "macos-arm64-" + properties.getProperty("id"),
                    "libvulkan_kosmickrisp.dylib").toAbsolutePath().toString();
        } else {
            driver = null;
        }
    }

    private static native boolean capture(String path, long image, String file);

    public static void read(String type, long image) {
        System.out.println("PROBE SNAP " + type + " " + capture(driver, image, type + ".png"));
    }
}
