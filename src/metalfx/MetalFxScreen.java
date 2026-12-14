package metalfx;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public final class MetalFxScreen extends Screen {
    private final Screen parent;
    private boolean error;

    public MetalFxScreen(Screen parent) {
        super(Component.translatable("metalfx.options.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = (width - 210) / 2;
        int y = Math.max(27, height / 2 - 73);
        var settings = Options.current();
        addRenderableWidget(CycleButton.onOffBuilder(settings.upscale()).create(x, y, 210, 20,
                Component.translatable("metalfx.options.upscale"),
                (button, enabled) -> {
                    var current = Options.current();
                    save(button, !enabled, new Options.Settings(enabled, current.frameGeneration(),
                            current.renderScaleTenths(), current.generationMode()));
                }));
        var slider = addRenderableWidget(new RenderScaleSlider(x, y + 24, 164));
        addRenderableWidget(Button.builder(Component.translatable("metalfx.options.render_scale.auto"), button -> {
            saveScale(Options.AUTO);
            slider.reload();
        }).bounds(x + 168, y + 24, 42, 20).build());
        addRenderableWidget(CycleButton.onOffBuilder(settings.frameGeneration())
                .withTooltip(enabled -> Tooltip.create(Component.translatable("metalfx.options.frame_generation.hint")))
                .create(x, y + 48, 210, 20,
                Component.translatable("metalfx.options.frame_generation"),
                (button, enabled) -> {
                    var current = Options.current();
                    save(button, !enabled, new Options.Settings(current.upscale(), enabled,
                            current.renderScaleTenths(), current.generationMode()));
                }));
        addRenderableWidget(CycleButton.builder((Options.GenerationMode mode) ->
                        Component.translatable("metalfx.options.frame_generation." + mode.id()), settings.generationMode())
                .withValues(Options.GenerationMode.values())
                .withTooltip(mode -> Tooltip.create(Component.translatable(mode == Options.GenerationMode.FORCED
                        ? "metalfx.options.frame_generation.forced_hint" : "metalfx.options.frame_generation.mode_hint")))
                .create(x, y + 72, 210, 20, Component.translatable("metalfx.options.frame_generation.mode"),
                        (button, mode) -> {
                            var current = Options.current();
                            save(button, current.generationMode(), new Options.Settings(current.upscale(), current.frameGeneration(),
                                    current.renderScaleTenths(), mode));
                        }));
        var vsync = minecraft.options.enableVsync();
        addRenderableWidget(CycleButton.onOffBuilder(vsync.get())
                .withTooltip(enabled -> Tooltip.create(Component.translatable("metalfx.options.vsync.hint")))
                .create(x, y + 96, 210, 20, Component.translatable("options.vsync"), (button, enabled) -> {
                    vsync.set(enabled);
                    minecraft.options.save();
                    NativeMetalFx.invalidateGenerationStatus();
                }));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(x, y + 144, 210, 20).build());
    }

    private <T> void save(CycleButton<T> button, T previous, Options.Settings settings) {
        if (!save(settings)) button.setValue(previous);
    }

    private boolean save(Options.Settings settings) {
        try {
            Options.set(settings);
            error = false;
            return true;
        } catch (IOException failure) {
            error = true;
            LogUtils.getLogger().error("Could not save the MetalFX options", failure);
            return false;
        }
    }

    private void saveScale(int scale) {
        var current = Options.current();
        if (current.renderScaleTenths() != scale) {
            save(new Options.Settings(current.upscale(), current.frameGeneration(), scale,
                    current.generationMode()));
        }
    }

    private final class RenderScaleSlider extends AbstractSliderButton {
        private static final int STEPS = Options.HIGHEST_SCALE - Options.LOWEST_SCALE;
        private static final int AUTO_THUMB = 9;
        private boolean adjusting;

        private RenderScaleSlider(int x, int y, int width) {
            super(x, y, width, 20, Component.empty(), 0.0);
            setTooltip(Tooltip.create(Component.translatable("metalfx.options.render_scale.hint")));
            reload();
        }

        private int scale() {
            return Options.LOWEST_SCALE + (int) Math.round(value * STEPS);
        }

        private void reload() {
            int stored = Options.current().renderScaleTenths();
            int thumb = stored == Options.AUTO ? AUTO_THUMB : stored;
            value = (thumb - Options.LOWEST_SCALE) / (double) STEPS;
            updateMessage();
        }

        @Override
        protected void setValue(double value) {
            super.setValue(Math.round(Math.max(0.0, Math.min(value, 1.0)) * STEPS) / (double) STEPS);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            adjusting = true;
            super.onClick(event, doubleClick);
        }

        @Override
        public void onRelease(MouseButtonEvent event) {
            super.onRelease(event);
            if (!adjusting) return;
            adjusting = false;
            saveScale(scale());
            reload();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (isActive() && canChangeValue && (event.isLeft() || event.isRight())) {
                setValue(value + (event.isLeft() ? -1.0 : 1.0) / STEPS);
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        protected void applyValue() {
            if (!adjusting) {
                saveScale(scale());
                reload();
            }
        }

        @Override
        protected void updateMessage() {
            Component label = !adjusting && Options.current().renderScaleTenths() == Options.AUTO
                    ? Component.translatable("metalfx.options.render_scale.auto")
                    : Component.literal(Options.scaleText(scale()) + "×");
            setMessage(Component.translatable("options.generic_value",
                    Component.translatable("metalfx.options.render_scale"), label));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int y = Math.max(27, height / 2 - 73);
        graphics.centeredText(font, title, width / 2, y - 25, 0xFFFFFFFF);
        graphics.centeredText(font, NativeMetalFx.frameGenerationStatus(), width / 2, y + 125, 0xFFCFCFCF);
        if (error || !NativeMetalFx.supported()) {
            String key = error ? "metalfx.options.save_failed" : "metalfx.options.backend_required";
            graphics.centeredText(font, Component.translatable(key), width / 2, y - 12, 0xFFFFAA55);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
