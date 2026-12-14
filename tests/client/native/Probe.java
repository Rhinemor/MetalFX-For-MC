package check.mix;

import metalfx.v263.NativeMetalFx;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Opt in on a disposable client. Never included in the release mod.
@Mixin(Minecraft.class)
abstract class Probe {
    @Unique private int checks;
    @Unique private int worldTicks;

    @Inject(method = "tick", at = @At("TAIL"))
    private void check$tick(CallbackInfo ci) {
        var client = (Minecraft)(Object)this;
        if (!Boolean.getBoolean("metalfx.smoketest") || !client.isGameLoadFinished()) return;
        switch (++checks) {
            case 24 -> {
                System.out.println("PROBE TITLE " + NativeMetalFx.supported());
                client.gui.setScreen(new OptionsScreen(new TitleScreen(), client.options));
            }
            case 32 -> {
                var button = client.gui.screen().children().stream().filter(c -> c instanceof Button b
                        && b.getMessage().getString().contains("MetalFX")).findFirst().orElseThrow();
                ((Button)button).onPress(null);
            }
            case 44 -> {
                System.out.println("PROBE SETTINGS " + client.gui.screen().getTitle().getString());
                client.createWorldOpenFlows().createFreshLevel("Probe" + System.nanoTime(),
                        MinecraftServer.DEMO_SETTINGS, WorldOptions.DEMO_OPTIONS,
                        WorldPresets::createNormalWorldDimensions, new TitleScreen());
            }
        }
        if (client.level == null || client.gui.screen() != null) return;
        ++worldTicks;
        if (System.getProperty("metalfx.memoryProbe") != null) {
            if (worldTicks % 100 == 0) {
                check.Memory.sample(worldTicks, NativeMetalFx.presentedPairs(), NativeMetalFx.displayedFrames());
            }
            if (worldTicks >= 101 && worldTicks < 501 && worldTicks % 20 == 1) {
                if (worldTicks % 40 == 21) client.getWindow().setWindowed(640, 360);
                else client.getWindow().setWindowed(540, 320);
            }
            if (worldTicks == 541 || worldTicks == 701) {
                KeyMapping.click(KeyMapping.get("key.metalfx.toggle_frame_generation").getDefaultKey());
            }
            if (worldTicks >= 900) client.stop();
            return;
        }
        switch (worldTicks) {
            case 30 -> client.getWindow().setWindowed(640, 360);
            case 40 -> client.player.setXRot(-17.0f);
            case 58 -> System.setProperty("metalfx.testSample", "game");
            case 80, 120, 160, 200 -> {
                String action = worldTicks <= 120 ? "toggle_frame_generation" : "toggle_upscale";
                var key = KeyMapping.get("key.metalfx." + action);
                KeyMapping.click(key.getDefaultKey());
                System.out.println("PROBE KEY " + action + " " + key.getDefaultKey().getName());
            }
            case 130 -> client.getWindow().setWindowed(540, 320);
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
