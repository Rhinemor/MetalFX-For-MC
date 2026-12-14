package check.mix;

import check.Snap;
import java.util.Arrays;
import metalfx.v1201.NativeMetalFx;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.LanguageSelectScreen;
import net.minecraft.client.gui.screens.OptionsScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Development client only. Exercise the real menus, world and registered key mappings.
@Mixin(Minecraft.class)
abstract class Probe {
    @Unique private int checks;
    @Unique private int worldTicks;

    @Inject(method = "tick", at = @At("TAIL"))
    private void check$tick(CallbackInfo ci) {
        if (!Snap.enabled) return;
        var client = (Minecraft)(Object)this;
        if (checks == 0 && (!(client.screen instanceof TitleScreen) || client.getOverlay() != null)) return;
        switch (++checks) {
            case 20 -> Snap.requested = "title";
            case 24 -> {
                System.out.println("PROBE TITLE " + NativeMetalFx.supported());
                client.setScreen(new OptionsScreen(new TitleScreen(), client.options));
            }
            case 30 -> Snap.requested = "options";
            case 32 -> {
                var button = client.screen.children().stream().filter(c -> c instanceof Button b
                        && b.getMessage().getString().contains("MetalFX")).findFirst().orElseThrow();
                ((Button)button).onPress();
            }
            case 41 -> Snap.requested = "settings";
            case 44 -> {
                System.out.println("PROBE SETTINGS " + client.screen.getTitle().getString());
                var manager = client.getLanguageManager();
                var language = manager.getSelected();
                manager.setSelected("ko_kr");
                client.setScreen(new LanguageSelectScreen(client.screen, client.options, manager));
                manager.setSelected(language);
            }
            case 57 -> Snap.requested = "korean";
            case 119 -> Snap.requested = "languages";
            case 125 -> client.createWorldOpenFlows().createFreshLevel("Probe" + System.nanoTime(),
                    MinecraftServer.DEMO_SETTINGS, WorldOptions.DEMO_OPTIONS,
                    WorldPresets::createNormalWorldDimensions);
        }
        if (checks >= 59 && checks <= 115 && checks % 2 == 1) {
            for (var item : client.screen.children()) {
                if (item instanceof AbstractSelectionList<?> list)
                    list.setScrollAmount(list.getMaxScroll() * (checks - 59) / 56.0);
            }
        }
        if (client.level == null || client.screen != null) return;
        Snap.tick = ++worldTicks;
        switch (worldTicks) {
            case 10 -> {
                client.gui.getChat().addMessage(Component.literal("Minecraft 1.20.1  MetalFX  0123456789  AaBbCc"));
                client.gui.getChat().addMessage(Component.literal("简体中文 繁體中文 你好，世界！超分与插帧 한국어 (대한민국)"));
                client.gui.setTitle(Component.literal("文字测试"));
                client.gui.setSubtitle(Component.literal("MetalFX 123 abc 中文"));
                client.gui.setOverlayMessage(Component.literal("欢迎 Welcome 60 FPS"), false);
            }
            case 30 -> {
                Snap.requested = "text";
                client.getWindow().setWindowed(960, 540);
            }
            case 80, 120, 160, 200 -> {
                String name = worldTicks <= 120 ? "toggle_frame_generation" : "toggle_upscale";
                var key = Arrays.stream(client.options.keyMappings)
                        .filter(k -> k.getName().equals("key.metalfx." + name)).findFirst().orElseThrow();
                KeyMapping.click(key.getDefaultKey());
                System.out.println("PROBE KEY " + name + " " + key.getDefaultKey().getName());
            }
            case 90 -> Snap.requested = "hotkey";
            case 105 -> client.options.renderDebug = true;
            case 115 -> Snap.requested = "debug";
            case 125 -> client.options.renderDebug = false;
            case 130 -> client.getWindow().setWindowed(854, 480);
            case 172 -> Snap.requested = "noscale";
            case 175 -> client.player.turn(630, 0);
        }
        if (worldTicks >= 40 && worldTicks < 80) client.player.turn(2.0, 0.2);
        if (worldTicks % 20 == 0) {
            System.out.printf("PROBE WORLD %d supported=%s spatial=%s scaled=%d pairs=%d generated=%d real=%d%n",
                    worldTicks, NativeMetalFx.supported(), NativeMetalFx.spatialApplied(), NativeMetalFx.scaledFrames(),
                    NativeMetalFx.presentedPairs(), NativeMetalFx.displayedFrames(), NativeMetalFx.realFrames());
        }
        if (worldTicks >= 240) client.stop();
    }
}
