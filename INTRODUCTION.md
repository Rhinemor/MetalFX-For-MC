# MetalFX-For-Mac Project Introduction

[English README](README.md) · [简体中文 README](README.zh-CN.md)

**Experimental pre-release** · [Download JAR](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar) · [SHA-256 checksum](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar.sha256)

MetalFX-For-Mac brings MetalFX spatial upscaling and experimental frame generation to Minecraft 26.3 on Apple Silicon Macs. It runs on NeoForge and retains Minecraft's Vulkan rendering path through KosmicKrisp. The mod also enables the Metal HUD.

Adjust the render scale from 0.2× to 2.0×. With upscaling enabled, MetalFX enlarges the world image to the window size at scales below 1.0×. A scale of 1.0× renders at native resolution, and scales above 1.0× use supersampling. **F7** toggles frame generation and **F8** toggles upscaling. Both shortcuts can be reassigned in Minecraft's key bindings.

Sodium, Iris, and Distant Horizons were tested together with the Blaze3D Vulkan renderer. The test recorded generated frames being displayed with the Complementary Reimagined shader pack enabled.

> [!WARNING]
> **With shaders off, frame generation reduced total displayed FPS in testing.** At 1.0× and 3024×1842 with VSync off, total displayed FPS fell from **177.5 to 161.8 (−8.8%)**. Press **F7** to turn frame generation off when playing without shaders.

See the [README](README.md) for installation, tested mod versions, how MetalFX works, benchmark results, estimated latency, and build instructions.
