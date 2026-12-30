"""Select sources for each distinct renderer, Minecraft GUI and loader API."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
here = ROOT / 'adapters'


def relocate(text, port):
    # Repackage Java declarations and imports only. Leave JNI references,
    # resource keys, config names and Mixin string targets untouched.
    return (text.replace('package metalfx.mixin;', f'package metalfx.mixin.{port};')
                .replace('package metalfx;', f'package metalfx.{port};')
                .replace('import metalfx.', f'import metalfx.{port}.')
                .replace(f'import metalfx.{port}.mixin.', f'import metalfx.mixin.{port}.'))


def adapt(source, mc, loader, port):
    modern = mc == '26.1.2'
    classic = tuple(map(int, mc.split('.'))) < (1, 21, 9)
    early_renderer = mc in ('1.20.2', '1.20.4', '1.20.6')
    fabric = loader == 'fabric'
    text = relocate(source.read_text(), port)
    text = text.replace('minecraft.gui.setScreen(', 'minecraft.setScreen(')
    text = text.replace('Minecraft.getInstance().gui.setScreen(', 'Minecraft.getInstance().setScreen(')
    if not modern:
        text = text.replace('keymapping.v1.KeyMappingHelper', 'keybinding.v1.KeyBindingHelper')
        text = text.replace('KeyMappingHelper.registerKeyMapping', 'KeyBindingHelper.registerKeyBinding')
        text = text.replace('GuiGraphicsExtractor','GuiGraphics').replace('extractRenderState(', 'render(')
        text = text.replace('graphics.centeredText(', 'graphics.drawCenteredString(')
    if mc not in ('26.1.2','1.21.11'):
        text = text.replace('Identifier', 'ResourceLocation')
        text = text.replace('mode.id()), settings.generationMode())', 'mode.id())).withInitialValue(settings.generationMode())')
        if source.stem == 'MetalFxScreen':
            # setValue is private on older sliders. Let vanilla handle mouse input
            # and quantize only when releasing the slider or using the keyboard.
            text = text[:text.index('        @Override\n        protected void setValue')] + text[text.index('        @Override\n        public void onClick'):]
            text = text[:text.index('        @Override\n        public boolean keyPressed')] + text[text.index('        @Override\n        protected void updateMessage'):]
            text = text.replace('        @Override\n        protected void updateMessage', """        @Override
        protected void applyValue() {
            if (adjusting) return;
            int current = Options.current().renderScaleTenths();
            int thumb = current == Options.AUTO ? AUTO_THUMB : current;
            int step = Double.compare(value, (thumb - Options.LOWEST_SCALE) / (double) STEPS);
            saveScale(Math.max(Options.LOWEST_SCALE, Math.min(Options.HIGHEST_SCALE, thumb + step)));
            reload();
        }

        @Override
        protected void updateMessage""")
    if classic:
        text = text.replace('KeyMapping.Category category','String category')
        text = text.replace('client.getWindow().handle()', 'client.getWindow().getWindow()')
        text = text.replace('camera.position()', 'camera.getPosition()')
        text = text.replace('import net.minecraft.client.input.KeyEvent;','')
        text = text.replace('import net.minecraft.client.input.MouseButtonEvent;','')
        text = text.replace('MouseButtonEvent event, boolean doubleClick','double mouseX, double mouseY')
        text = text.replace('MouseButtonEvent event','double mouseX, double mouseY')
        text = text.replace('onClick(event, doubleClick)','onClick(mouseX, mouseY)')
        text = text.replace('onRelease(event)','onRelease(mouseX, mouseY)')
        for dim in ('width','height'):
            text = text.replace(f'target.{dim} = ', f'target.{dim} = target.view{dim.capitalize()} = ')
    # Reforged moves these two calls into overloads on specific releases.
    if not fabric and mc == '1.21.11' and source.stem == 'RendererMixin':
        text = text.replace('method = "beginFrame"', 'method = "beginFrame(I)V"')
    if not fabric and mc == '1.21.1' and source.stem == 'PlatformMixin':
        text = text.replace('method = "init"', 'method = "init(Z)V"')
    if source.stem == 'GameRendererMixin' and mc in ('1.21.3', '1.21.4'):
        text = text.replace('RenderSystem;clear(IZ)V', 'RenderSystem;clear(I)V')
    if source.stem == 'WorldPass' and mc in ('1.21.4', '1.21.5'):
        text = text.replace('Renderer.getInstance().beginRenderPass(pass, framebuffer)', 'WorldBinding.bind(pass, framebuffer)')
        text = text.replace('@Override public Framebuffer getMainFramebuffer', 'public Framebuffer getMainFramebuffer')
        text = text.replace('@Override public VulkanImage getDepthAttachment', 'public VulkanImage getDepthAttachment')
        if mc == '1.21.5':
            text = text.replace('final class WorldPass', 'public final class WorldPass')
            text = text.replace('@Override public GpuTexture getDepthAttachment', 'public GpuTexture getDepthAttachment')
            text = ''.join(line for line in text.splitlines(keepends=True) if 'GpuTextureView' not in line)
    if mc == '1.20.6':
        text = text.replace('screens.options.OptionsScreen', 'screens.OptionsScreen')
    if early_renderer:
        text = text.replace('Renderer.getInstance().flushCmds()', 'WorldSubmit.flush()')
        text = text.replace('framebuffer.getWidth(), framebuffer.getHeight(), stack);', 'framebuffer.getWidth(), framebuffer.getHeight());')
    if mc == '1.20.2':
        text = text.replace('vulkan.device.DeviceManager', 'vulkan.DeviceManager')
        text = text.replace('DeviceManager.vkDevice', 'DeviceManager.device')
        text = text.replace('vulkan.pass.MainPass', 'vulkan.passes.MainPass')
    if (classic and not fabric) or early_renderer:
        text = text.replace('renderer.getSwapChain()', 'net.vulkanmod.vulkan.Vulkan.getSwapChain()')
        text = text.replace('Renderer.getInstance().getSwapChain()', 'net.vulkanmod.vulkan.Vulkan.getSwapChain()')
    return text


def collect(mc, loader, java):
    modern = mc == '26.1.2'
    game_version = tuple(map(int, mc.split('.')))
    classic = game_version < (1, 21, 9)
    early_renderer = mc in ('1.20.2', '1.20.4', '1.20.6')
    fabric = loader == 'fabric'
    neo20 = not fabric and mc == '1.20.1'
    neo1211 = not fabric and mc == '1.21.1'
    sync_glyphs = early_renderer or (not fabric and classic)
    offscreen = mc == '1.20.2' or (not fabric and mc == '1.21.11')
    groups = ['common', loader, 'mc26' if modern else 'mc121']
    if classic:
        groups.append('fabric1211' if fabric else 'neoclassic')
    if mc in ('1.21.4', '1.21.5'):
        groups.append('compat056')
    if sync_glyphs:
        groups.append('fontsync')
    if early_renderer:
        groups.append('vk04')
    if offscreen:
        groups.extend(['offscreen', 'vk039' if fabric else 'neogpu'])
    if mc == '1.21.5':
        groups.append('mc1215')
    if neo20:
        groups.append('neo120')
    if neo1211:
        groups.append('neo1211')
    if java == 17:
        groups.append('mc120')
    # The world target and the point where Minecraft clears depth change
    # independently of the input and settings APIs.
    renderer = 'gpu' if game_version >= (1, 21, 5) else 'classic'
    if offscreen:
        world_pass = 'vk039' if fabric else 'neogpu'
    elif renderer == 'gpu':
        world_pass = 'gpu'
    elif fabric and mc in ('1.21.1', '1.21.4'):
        world_pass = 'fabric1211'
    else:
        world_pass = 'aliases'
    files = [here/renderer/'mixin/GameRendererMixin.java', here/world_pass/'WorldPass.java']
    shared = ROOT / 'src/metalfx'
    entry = ROOT / 'ports' / loader
    files.extend(shared / name for name in ('BundledRuntime.java', 'Options.java',
                                           'FrameGenerationBudget.java', 'MetalFxScreen.java'))
    if java != 17:
        files.append(shared / 'mixin/OptionsScreenMixin.java')
    if not neo20:
        files.append(entry / 'LoaderPaths.java')
    if not classic:
        files.append(entry / 'MetalFxMod.java')
    for group in groups:
        for file in sorted((here/group).rglob('*.java')):
            if neo1211 and group != 'neo1211' and file.stem in ('RendererMixin', 'SurfaceMixin'):
                continue
            if offscreen and group == 'common' and file.stem == 'WindowTarget':
                continue
            if file.stem == 'WorldPass':
                continue
            if neo20 and group in ('neoforge','neoclassic') and file.stem in ('LoaderPaths','MetalFxMod'):
                continue
            if java == 17 and group == 'mc121' and file.stem == 'LevelRendererMixin':
                continue
            files.append(file)
    if len({file.name for file in files}) != len(files):
        raise ValueError(f'Duplicate adapter source for {loader} {mc}')
    return files
