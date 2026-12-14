package metalfx;

import metalfx.mixin.FrameCommands;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.Synchronization;
import net.vulkanmod.vulkan.device.DeviceManager;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkSubmitInfo;
import static org.lwjgl.vulkan.VK10.*;

// VulkanMod before 0.5 has no flushCmds. Finish just the scene, without
// signaling the presentation semaphore. The normal UI submit still owns it.
final class WorldSubmit {
    static void flush() {
        var renderer = Renderer.getInstance();
        var state = (FrameCommands) (Object) renderer;
        var commands = Renderer.getCommandBuffer();
        var queue = DeviceManager.getGraphicsQueue().queue();
        var device = queue.getDevice();
        long fence = state.metalfx$fences().get(Renderer.getCurrentFrame());
        try (var stack = MemoryStack.stackPush()) {
            renderer.endRenderPass();
            check(vkEndCommandBuffer(commands), "finish scene");
            var submit = VkSubmitInfo.calloc(stack).sType$Default().pCommandBuffers(stack.pointers(commands));
            Synchronization.INSTANCE.waitFences();
            check(vkResetFences(device, fence), "reset scene fence");
            check(vkQueueSubmit(queue, submit, fence), "submit scene");
            check(vkWaitForFences(device, fence, true, -1L), "wait for scene");
            // Pipelines, descriptor bindings and dynamic state do not survive
            // a new recording, even though we reuse the same command buffer.
            state.metalfx$resetDescriptors();
            check(vkResetCommandBuffer(commands, 0), "reset command buffer");
            check(vkBeginCommandBuffer(commands, VkCommandBufferBeginInfo.calloc(stack).sType$Default()), "begin UI");
            vkCmdSetDepthBias(commands, 0, 0, 0);
            vkCmdSetLineWidth(commands, 1);
        }
    }

    private static void check(int result, String operation) {
        if (result != VK_SUCCESS) throw new IllegalStateException("Could not " + operation + " (" + result + ")");
    }

    private WorldSubmit() {}
}
