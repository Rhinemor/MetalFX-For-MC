package metalfx.mixin;

import java.util.ArrayList;
import net.vulkanmod.vulkan.Renderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = Renderer.class, remap = false)
public interface FrameCommands {
    @Accessor("inFlightFences")
    ArrayList<Long> metalfx$fences();
    @Invoker("resetDescriptors")
    void metalfx$resetDescriptors();
}
