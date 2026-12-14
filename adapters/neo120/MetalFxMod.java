package metalfx;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod("metalfx")
public final class MetalFxMod {
    public MetalFxMod(IEventBus bus, ModContainer container) {
        if (FMLEnvironment.dist == Dist.CLIENT) new Client(bus, container);
    }

    private static final class Client {
        private final Controls keys = new Controls("key.category.metalfx.controls");
        Client(IEventBus bus, ModContainer container) {
            container.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                    () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new MetalFxScreen(parent)));
            bus.addListener(this::registerKeys);
            MinecraftForge.EVENT_BUS.addListener(this::handleKeys);
        }
        private void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(keys.frameKey());
            event.register(keys.upscaleKey());
        }
        private void handleKeys(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) keys.tick(net.minecraft.client.Minecraft.getInstance());
        }
    }
}
