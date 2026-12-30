# MetalFX for Minecraft

[简体中文](README.zh-CN.md) · 1.6.2 experimental · Minecraft Java Edition client

Use MetalFX spatial upscaling and experimental frame generation on an Apple Silicon Mac. **Install one MetalFX JAR for your loader.** The client selects the appropriate native Vulkan or VulkanMod integration at startup. Both use the same controls, settings, and bundled KosmicKrisp driver.

## Installation and use

| Loader | Choose one JAR | Native Vulkan | External renderer required |
| --- | --- | --- | --- |
| Fabric | [`MetalFXForMC-universal-fabric-1.6.2-experimental.jar`](https://github.com/Rhinemor/MetalFX-For-MC/releases/download/v1.6.2-experimental/MetalFXForMC-universal-fabric-1.6.2-experimental.jar) | 26.2, 26.3, 26.4 | 1.20–1.20.6, 1.21–1.21.5, 1.21.9–1.21.11, 26.1–26.1.2 |
| NeoForge | [`MetalFXForMC-universal-neoforge-1.6.2-experimental.jar`](https://github.com/Rhinemor/MetalFX-For-MC/releases/download/v1.6.2-experimental/MetalFXForMC-universal-neoforge-1.6.2-experimental.jar) | 26.2, 26.3, 26.4 | 1.20.1, 1.21.1, 1.21.11 |

1. Use Apple Silicon, macOS 27.3 or later and the ARM64 Java runtime listed below. Both the MetalFX bridge and KosmicKrisp driver target macOS 27.3. Frame generation requires MetalFX Frame Interpolation support from macOS and the GPU.
2. Quit Minecraft. Move older MetalFX files out of this instance’s `mods/` directory, including the native 1.4 release, game-specific 1.5 builds, previews and standalone MetalFX for VulkanMod. Put one JAR from the table in `mods/`. **Install Fabric API for every Fabric version.**
3. **On 26.2, 26.3 and 26.4**, select Vulkan in Video Settings and restart, or pass `--graphicsBackend vulkan` as a game argument. Leave VulkanMod and Reforged out of these instances.
4. **On earlier versions listed below**, install the linked VulkanMod file for Fabric or VulkanMod Reforged for NeoForge. Keep the renderer’s own scale at 100% and set the scale in MetalFX. These clients do not need the native Vulkan launch argument.
5. Open **Options → MetalFX Settings**. Press **F7** to toggle frame generation and **F8** to toggle upscaling. Reassign them in Key Binds. Try `0.8×` for spatial upscaling. At `1.0×` Minecraft renders at native resolution. Higher scales use supersampling. Automatic mode measures performance and may pause generation. Forced interpolation can add latency or reduce total displayed FPS.

Both paths retain mod ID `metalfx` and the original `config/metalfx.properties` file. The standalone preview’s `config/metalfx_vulkanmod.properties` is left untouched and is not imported. Search startup logs for `MetalFX selected` to confirm the selected game adapter and renderer.

## Dependencies

Follow the file link for your exact game version. External renderer links point to VulkanMod on Fabric and VulkanMod Reforged on NeoForge. Some game releases have separate downloads with the same renderer version number. This build excludes 1.21.6–1.21.8, regular Forge, OpenGL-only configurations and unlisted combinations.

| Minecraft | Tested loader | Java | Renderer or exact dependency | Fabric API |
| --- | --- | --- | --- | --- |
| 26.4 | Fabric 0.20.1 | 25 | Native Vulkan | [0.169.3+26.4](https://modrinth.com/mod/fabric-api/version/QTMtwM7B) |
| 26.3 | Fabric 0.20.1 | 25 | Native Vulkan | [0.169.0+26.3](https://modrinth.com/mod/fabric-api/version/nhe4QKNC) |
| 26.2 | Fabric 0.20.1 | 25 | Native Vulkan | [0.161.1+26.2](https://modrinth.com/mod/fabric-api/version/cSTVVyPF) |
| 26.1.2 | Fabric 0.20.1 | 25 | [0.6.8+26.1.2](https://modrinth.com/mod/vulkanmod/version/CEmnv55N) | [0.155.4+26.1.2](https://modrinth.com/mod/fabric-api/version/1Tj1Vv5F) |
| 26.1.1 | Fabric 0.20.1 | 25 | [0.6.8+26.1.2](https://modrinth.com/mod/vulkanmod/version/CEmnv55N) | [0.145.4+26.1.1](https://modrinth.com/mod/fabric-api/version/E1uEPd5j) |
| 26.1 | Fabric 0.20.1 | 25 | [0.6.8+26.1.2](https://modrinth.com/mod/vulkanmod/version/CEmnv55N) | [0.145.1+26.1](https://modrinth.com/mod/fabric-api/version/ddqzOW93) |
| 1.21.11 | Fabric 0.20.1 | 21 | [0.6.8+1.21.11](https://modrinth.com/mod/vulkanmod/version/hWKRTXbQ) | [0.141.7+1.21.11](https://modrinth.com/mod/fabric-api/version/aBAd8A8F) |
| 1.21.10 | Fabric 0.20.1 | 21 | [0.6.6](https://modrinth.com/mod/vulkanmod/version/jkDMvvWU) | [0.138.4+1.21.10](https://modrinth.com/mod/fabric-api/version/tV4Gc0Zo) |
| 1.21.9 | Fabric 0.20.1 | 21 | [0.6.6](https://modrinth.com/mod/vulkanmod/version/jkDMvvWU) | [0.134.1+1.21.9](https://modrinth.com/mod/fabric-api/version/vczmWJBj) |
| 1.21.5 | Fabric 0.20.1 | 21 | [0.5.6](https://modrinth.com/mod/vulkanmod/version/7pYvUnJk) | [0.128.2+1.21.5](https://modrinth.com/mod/fabric-api/version/kKEGlsne) |
| 1.21.4 | Fabric 0.20.1 | 21 | [0.5.6](https://modrinth.com/mod/vulkanmod/version/RAtVo03C) | [0.119.4+1.21.4](https://modrinth.com/mod/fabric-api/version/p96k10UR) |
| 1.21.3 | Fabric 0.20.1 | 21 | [0.5.3](https://modrinth.com/mod/vulkanmod/version/mr9uxFGT) | [0.114.1+1.21.3](https://modrinth.com/mod/fabric-api/version/wLq4rGsB) |
| 1.21.2 | Fabric 0.20.1 | 21 | [0.5.3](https://modrinth.com/mod/vulkanmod/version/mr9uxFGT) | [0.106.1+1.21.2](https://modrinth.com/mod/fabric-api/version/UEjZZNue) |
| 1.21.1 | Fabric 0.20.1 | 21 | [0.6.7+1.21.1](https://modrinth.com/mod/vulkanmod/version/2eqroDKD) | [0.116.19+1.21.1](https://modrinth.com/mod/fabric-api/version/xAFIszFy) |
| 1.21 | Fabric 0.20.1 | 21 | [0.6.7+1.21.1](https://modrinth.com/mod/vulkanmod/version/2eqroDKD) | [0.102.0+1.21](https://modrinth.com/mod/fabric-api/version/oGwyXeEI) |
| 1.20.6 | Fabric 0.20.1 | 21 | [0.4.2](https://modrinth.com/mod/vulkanmod/version/bPsylH8I) | [0.100.8+1.20.6](https://modrinth.com/mod/fabric-api/version/ocg4hG3t) |
| 1.20.5 | Fabric 0.20.1 | 21 | [0.4.2](https://modrinth.com/mod/vulkanmod/version/bPsylH8I) | [0.97.8+1.20.5](https://modrinth.com/mod/fabric-api/version/GCdY4I8I) |
| 1.20.4 | Fabric 0.20.1 | 17 | [0.4.7](https://modrinth.com/mod/vulkanmod/version/hZjQjfpD) | [0.97.3+1.20.4](https://modrinth.com/mod/fabric-api/version/BPX6fK06) |
| 1.20.3 | Fabric 0.20.1 | 17 | [0.4.7](https://modrinth.com/mod/vulkanmod/version/hZjQjfpD) | [0.91.1+1.20.3](https://modrinth.com/mod/fabric-api/version/Yolngp3s) |
| 1.20.2 | Fabric 0.20.1 | 17 | [0.3.9](https://modrinth.com/mod/vulkanmod/version/nC4iQVVW) | [0.91.6+1.20.2](https://modrinth.com/mod/fabric-api/version/8GVp7wDk) |
| 1.20.1 | Fabric 0.20.1 | 17 | [0.5.2](https://modrinth.com/mod/vulkanmod/version/ZhvilXaM) | [0.92.13+1.20.1](https://modrinth.com/mod/fabric-api/version/yrEIcolH) |
| 1.20 | Fabric 0.20.1 | 17 | [0.5.2](https://modrinth.com/mod/vulkanmod/version/ZhvilXaM) | [0.83.0+1.20](https://modrinth.com/mod/fabric-api/version/n2c5lxAo) |
| 26.4 | NeoForge 26.4.0.25-beta | 25 | Native Vulkan | — |
| 26.3 | NeoForge 26.3.0.119 | 25 | Native Vulkan | — |
| 26.2 | NeoForge 26.2.0.95 | 25 | Native Vulkan | — |
| 1.21.11 | NeoForge 21.11.48 | 21 | [0.3.0-ALPHA+1.21.11](https://modrinth.com/mod/vulkanmod-reforged/version/KggbdG7c) | — |
| 1.21.1 | NeoForge 21.1.266 | 21 | [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) | — |
| 1.20.1 | NeoForge 47.1.106 | 17 | [0.3.0-ALPHA+1.20.1](https://modrinth.com/mod/vulkanmod-reforged/version/k401DukG) | — |

## Compatibility and limitations

- The 1.20.1 checks cover Chinese settings, the Korean language selection row, and mixed Latin, Chinese, Korean and numeric text. On affected older renderers the mod waits for new glyph uploads to complete before using the atlas. Cached glyphs follow the normal drawing path.
- On 26.2 solid polygons replace unsupported wireframe rendering. On 26.3 the driver can skip optional wireframe pipelines. The shader and performance observations below come from earlier native Vulkan tests. The full 1.6.0 test matrix covers that earlier build. See the [1.6.1 memory report](TEST-REPORT.md) for the retested combinations.
- Earlier tests used Apple M6, macOS 27.3, short single-player sessions and default resources. See the [1.6.2 test report](TEST-REPORT.md) for Chimera results on macOS 27.4. Interpolated frames may show motion artifacts. Results can vary with hardware, modpacks and third-party fonts.

### Chimera Shaders on NeoForge 1.21.1

The 1.6.2 NeoForge JAR includes Chimera support and fixes the black screen reported in [issue #1](https://github.com/Rhinemor/MetalFX-For-MC/issues/1) when pressing **F8**. Use VulkanMod Reforged [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) with an unmodified [Chimera 0.3.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.3.0) or [0.2.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.2.0). Remove the separate `chimera_metalfx_bridge` JAR to use the built-in integration.

Select a shader pack in Chimera, turn off its own upscaler and press **F8** to toggle MetalFX Spatial. Auto uses **0.67×** for the pack. Manual values below **0.33×** use **0.33×**, and values at or above **1.0×** keep the pack at native resolution. Changing scale rebuilds the pack targets. Look for `MetalFX Spatial … (Chimera)` in the log. MetalFX scales the pack's final image before Chimera orients it and draws the HUD. Packs without a final pass use Chimera's own resolve. MetalFX frame generation pauses while Chimera owns the main pass and follows the saved setting again when shaders are off.

Thanks to Sresende-UX for the [original bridge and test case](https://github.com/Sresende-UX/chimera-metalfx-bridge) ([MIT notice](resources/META-INF/licenses/Chimera-MetalFX-Bridge-LICENSE.txt)).

## Previous native Vulkan tests

**Sodium `0.9.4+mc26.3`, Iris `1.12.3+mc26.3`, and Distant Horizons `3.4.1`** were tested together in the same Minecraft 26.3 NeoForge instance. Distant Horizons used its Blaze3D Vulkan renderer. The test reached the world and recorded generated frames being displayed with the Complementary Reimagined shader pack enabled. When an Iris shader pack is active, the mod uses the standard frame-generation path.

## How the native Vulkan path works

1. **Vulkan and Metal interoperability.** The Vulkan driver still handles Minecraft's rendering commands. KosmicKrisp implements Vulkan on top of Apple's Metal. The interoperability patch lets the mod access the `MTLTexture` objects backing Vulkan images in the same process and synchronize GPU work with Metal shared events.
2. **Spatial upscaling.** Minecraft renders the world at the selected scale. With upscaling enabled below `1.0×`, MetalFX Spatial Scaler enlarges the world image to the window size. Minecraft then draws its interface.
3. **Experimental frame generation.** The mod rotates through Vulkan render targets, keeping the world color from two adjacent rendered frames and the interface composited for the current frame. MetalFX reads the full-resolution D32 depth texture directly from Vulkan. When the camera pose and projection are identical, the mod reuses a full-resolution zero-motion texture. When the camera moves, it reconstructs motion vectors from adjacent camera transforms and depth. The mod submits interpolation asynchronously on a separate Metal command queue, then processes occlusions and edges before writing the result back to a Vulkan image.
4. **Presentation.** The experimental path attempts interpolation at a fixed cadence and schedules each generated frame ahead of its corresponding rendered frame. It uses eight rendered-frame slots. In steady state, presentation of rendered frames lags by seven rendered-frame intervals. Metal's presentation callback counts the generated frames that were actually displayed.

The tested path with shaders off has no per-object motion vector buffer. Motion reconstruction primarily describes camera movement, so independently moving entities, particles, and occlusion boundaries can show interpolation artifacts. With VSync disabled, the game lifts its own frame-rate cap during normal gameplay. The display's physical refresh rate depends on the device.

## Native performance overhead and estimated latency

The table shows averages from four alternating test runs at the same camera position in one test instance. The tests used an Apple M6 at 3024×1842 and `1.0×` render scale, with native Vulkan and the Metal HUD enabled and shaders and VSync disabled. The benchmark build used the same depth and motion reuse implementation. Game startup, key rebinding, saving settings, and resuming frame generation were also verified in the earlier release build.

| Setting | Rendered FPS | Displayed rendered FPS | Displayed generated FPS | Total displayed FPS |
| --- | ---: | ---: | ---: | ---: |
| Frame generation off | 236.0 | 177.5 | 0.0 | 177.5 |
| Experimental frame generation on | 205.9 | 148.6 | 13.3 | 161.8 |

- **Measured overhead.** In this scene, experimental frame generation reduced rendered FPS by about **12.8%** and total displayed FPS by about **8.8%**. The impact varies with the GPU, resolution, and scene. Spatial scaling is inactive at `1.0×`, so this test isolates the cost of frame generation.
- **GPU timings.** With the camera stationary, reusing depth and the zero-motion texture brought additional input preparation time close to zero. MetalFX interpolation averaged **9.6 ms**, and subsequent output processing averaged **1.2 ms**. Some of this GPU work can overlap with Vulkan rendering.
- **Estimated buffering latency.** The extra frame buffering adds about `7 ÷ rendered FPS` seconds, or roughly **34 ms** at **206 FPS**, **58 ms** at **120 FPS**, and **117 ms** at **60 FPS**. These estimates come from the queue depth and rendered frame rate. Input-to-display latency also includes game input sampling, system compositing, and display scanout. It has yet to be measured with external equipment.

## Building and license

See the [build instructions](BUILDING.md), [client verification](tests/client/README.md) and [release notes](RELEASE-NOTES.md). The mod uses the [MIT license](LICENSE). See [third-party notices](resources/META-INF/licenses/) for the bundled native components and driver patch.
