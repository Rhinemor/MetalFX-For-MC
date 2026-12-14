package metalfx;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Path;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.Platform;

// Must run before GLFW or VulkanMod opens LWJGL's Vulkan library.
public final class Bootstrap extends metalfx.NativeMetalFx {
    static Path driver;
    private static boolean attempted;

    public static boolean isActive() { return driver != null; }

    public static synchronized void configure() {
        if (attempted) return;
        attempted = true;
        if (Platform.get() != Platform.MACOSX || Platform.getArchitecture() != Platform.Architecture.ARM64) return;
        try {
            var runtime = BundledRuntime.ensureExtracted();
            System.load(runtime.resolve(BundledRuntime.INTEROP).toString());
            if (!setVulkanEnvironment(runtime.resolve(BundledRuntime.ICD).toString()))
                throw new IllegalStateException("Could not configure KosmicKrisp");
            Configuration.VULKAN_LIBRARY_NAME.set(runtime.resolve(BundledRuntime.LOADER).toString());
            driver = runtime.resolve(BundledRuntime.DRIVER);
            LogUtils.getLogger().info("MetalFX configured KosmicKrisp for VulkanMod");
        } catch (IOException | RuntimeException | LinkageError error) {
            LogUtils.getLogger().error("MetalFX could not load its bundled Vulkan runtime", error);
        }
    }
}
