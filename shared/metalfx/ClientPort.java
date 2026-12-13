package metalfx;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public interface ClientPort {
    KeyMapping frameKey();
    KeyMapping upscaleKey();
    void tick(Minecraft client);
}
