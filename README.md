# MetalFX-For-Mac

[简体中文简介](README.zh-CN.md)

**Experimental pre-release** · [Download JAR](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar) · [SHA-256 checksum](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar.sha256)

> [!WARNING]
> **With shaders off, frame generation reduced total displayed FPS in testing.** At 1.0× and 3024×1842 with VSync off, total displayed FPS fell from **177.5 to 161.8 (−8.8%)**. Press **F7** to turn frame generation off when playing without shaders.

## Overview

MetalFX-For-Mac adds MetalFX spatial upscaling and experimental frame generation to Minecraft 26.3 on Apple Silicon Macs. It runs on NeoForge and retains Minecraft's Vulkan rendering path through KosmicKrisp. This repository includes the KosmicKrisp interoperability patch and provides a downloadable NeoForge JAR.

See the [project introduction](INTRODUCTION.md) for a standalone overview.

## Installation and use

1. Use an Apple Silicon Mac, ARM64 Java 25, and a Minecraft 26.3 NeoForge client. The tested combination was Apple M6, macOS 27.3, Minecraft 26.3, and NeoForge 26.3.0.119. Frame generation requires MetalFX Frame Interpolation support from macOS and the GPU.
2. Download the experimental JAR from [Releases](https://github.com/Rhinemor/MetalFX-For-Mac/releases) and place it in the target instance's `mods/` directory. Move any older MetalFX JAR out of that directory first.
3. Launch Minecraft and open the MetalFX settings from the game settings or the mod list. By default, **F7** toggles frame generation and **F8** toggles upscaling. Change either shortcut under **Options → Controls → Key Binds → MetalFX**.

The render scale ranges from `0.2×` to `2.0×`. Below `1.0×`, enabling upscaling applies MetalFX spatial scaling. At `1.0×`, the game renders at native resolution. Above `1.0×`, it uses supersampling. The mod enables the Metal HUD through the game's process environment. The experimental depth-reuse path runs at native resolution with VSync and shaders off and forced frame generation enabled.

## Mod compatibility

**Sodium `0.9.4+mc26.3`, Iris `1.12.3+mc26.3`, and Distant Horizons `3.4.1`** were tested together in the same Minecraft 26.3 NeoForge instance. Distant Horizons used its Blaze3D Vulkan renderer. The test reached the world and recorded generated frames being displayed with the Complementary Reimagined shader pack enabled. When an Iris shader pack is active, the mod uses the standard frame-generation path.

## How it works

1. **Vulkan and Metal interoperability.** The Vulkan driver still handles Minecraft's rendering commands. KosmicKrisp implements Vulkan on top of Apple's Metal. The interoperability patch lets the mod access the `MTLTexture` objects backing Vulkan images in the same process and synchronize GPU work with Metal shared events.
2. **Spatial upscaling.** Minecraft renders the world at the selected scale. With upscaling enabled below `1.0×`, MetalFX Spatial Scaler enlarges the world image to the window size. Minecraft then draws its interface.
3. **Experimental frame generation.** The mod rotates through Vulkan render targets, keeping the world color from two adjacent rendered frames and the interface composited for the current frame. MetalFX reads the full-resolution D32 depth texture directly from Vulkan. When the camera pose and projection are identical, the mod reuses a full-resolution zero-motion texture. When the camera moves, it reconstructs motion vectors from adjacent camera transforms and depth. The mod submits interpolation asynchronously on a separate Metal command queue, then processes occlusions and edges before writing the result back to a Vulkan image.
4. **Presentation.** The experimental path attempts interpolation at a fixed cadence and schedules each generated frame ahead of its corresponding rendered frame. It uses eight rendered-frame slots. In steady state, presentation of rendered frames lags by seven rendered-frame intervals. Metal's presentation callback counts the generated frames that were actually displayed.

The tested path with shaders off has no per-object motion vector buffer. Motion reconstruction primarily describes camera movement, so independently moving entities, particles, and occlusion boundaries can show interpolation artifacts. With VSync disabled, the game lifts its own frame-rate cap during normal gameplay. The display's physical refresh rate depends on the device.

## Performance overhead and estimated latency

The table shows averages from four alternating test runs at the same camera position in the main HMCL instance. The tests used an Apple M6 at 3024×1842 and `1.0×` render scale, with native Vulkan and the Metal HUD enabled and shaders and VSync disabled. The benchmark build used the same depth and motion reuse implementation. Game startup, key rebinding, saving settings, and resuming frame generation were also verified in the release build.

| Setting | Rendered FPS | Displayed rendered FPS | Displayed generated FPS | Total displayed FPS |
| --- | ---: | ---: | ---: | ---: |
| Frame generation off | 236.0 | 177.5 | 0.0 | 177.5 |
| Experimental frame generation on | 205.9 | 148.6 | 13.3 | 161.8 |

- **Measured overhead.** In this scene, experimental frame generation reduced rendered FPS by about **12.8%** and total displayed FPS by about **8.8%**. The impact varies with the GPU, resolution, and scene. Spatial scaling is inactive at `1.0×`, so this test isolates the cost of frame generation.
- **GPU timings.** With the camera stationary, reusing depth and the zero-motion texture brought additional input preparation time close to zero. MetalFX interpolation averaged **9.6 ms**, and subsequent output processing averaged **1.2 ms**. Some of this GPU work can overlap with Vulkan rendering.
- **Estimated buffering latency.** The extra frame buffering adds about `7 ÷ rendered FPS` seconds, or roughly **34 ms** at **206 FPS**, **58 ms** at **120 FPS**, and **117 ms** at **60 FPS**. These estimates come from the queue depth and rendered frame rate. Input-to-display latency also includes game input sampling, system compositing, and display scanout. It has yet to be measured with external equipment.

## Build from source

The build script requires ARM64 Java 25, an Xcode macOS SDK with Metal 4 and MetalFX Frame Interpolation headers, and Python 3. Use a NeoForge 26.3 client to assemble the Java compile classpath with the corresponding Minecraft, NeoForge, RenderPearl, LWJGL, Mixin, and Iris dependencies. The classpath file should contain a single line of colon-separated JAR paths.

```sh
./build.sh /path/to/compile-classpath.txt \
  /path/to/libvulkan.1.dylib \
  /path/to/libvulkan_kosmickrisp.dylib
```

The JAR is written to `build/`. The release uses Vulkan Loader 1.4.363 and KosmicKrisp based on Mesa commit `145812fbcb3f88c34e038c213c721a2c0e626954`. Apply the repository's interoperability patch when building the driver. A standard Vulkan driver may lack the interoperability entry points the mod needs.

- [Vulkan Loader source](https://github.com/KhronosGroup/Vulkan-Loader) · [Upstream Mesa source](https://gitlab.freedesktop.org/mesa/mesa) · [KosmicKrisp interoperability patch](resources/META-INF/licenses/KosmicKrisp-interop.patch)

## License

The mod source is licensed under the [MIT License](LICENSE). See the [third-party licenses](resources/META-INF/licenses) for licenses and notices covering bundled native components.
