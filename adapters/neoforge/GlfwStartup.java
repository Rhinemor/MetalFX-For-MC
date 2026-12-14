package metalfx;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.Configuration;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.JNI;
import static org.lwjgl.system.MemoryUtil.*;
import org.lwjgl.system.Platform;

public final class GlfwStartup {
    private static volatile boolean pending;

    public static boolean request() {
        if (Platform.get() != Platform.MACOSX) return GLFW.glfwInit();
        pending = true;
        return false;
    }

    public static long function(String name) {
        long address = GLFW.getLibrary().getFunctionAddress(name);
        if (address == 0) throw new IllegalStateException("Missing GLFW function " + name);
        return address;
    }

    // NeoForge puts GLFW in a parent class loader and Vulkan in Reforged's
    // child loader. The macOS GLFWVulkan initializer cannot see VK there.
    // Use GLFW's C entry points and LWJGL 3.3's library-path setting directly.
    public static PointerBuffer extensions() {
        try (var stack = MemoryStack.stackPush()) {
            var count = stack.callocInt(1);
            long names = JNI.callPP(memAddress(count), function("glfwGetRequiredInstanceExtensions"));
            return memPointerBufferSafe(names, count.get(0));
        }
    }

    public static void initialize() {
        if (Bootstrap.driver != null) {
            long path = function("_glfw_vulkan_library");
            if (memGetAddress(path) == NULL) {
                memPutAddress(path, memAddress(memUTF8(Configuration.VULKAN_LIBRARY_NAME.get())));
            }
        }
        if (pending) {
            pending = false;
            if (!GLFW.glfwInit()) throw new IllegalStateException("GLFW initialization failed on the macOS main thread");
        }
    }
}
