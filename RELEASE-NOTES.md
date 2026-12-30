# MetalFX for Minecraft 1.6.2 · Experimental

## 简体中文

**Minecraft 1.21.1 的 NeoForge 包已内置 Chimera Shaders 适配。** 修复了启用光影时按 **F8** 打开 MetalFX 空间超分导致的黑屏。MetalFX 会在光影包的 final 阶段结束后放大世界画面，HUD 和文字保持原生分辨率。

- 使用 VulkanMod Reforged [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) 和原版 Chimera [0.2.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.2.0) 或 [0.3.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.3.0)。移出旧 MetalFX 和独立的 `chimera_metalfx_bridge`，只安装本页的 NeoForge JAR。
- VulkanMod 渲染倍率保持 100%，关闭 Chimera 自带的超分，选择光影包后按 **F8**。自动倍率为 0.67×。Chimera 接管渲染时暂停 MetalFX 插帧，按 **K** 关闭光影后恢复原有设置。
- Fabric 支持范围不变，仍需 Fabric API。两个包均适用于 Apple Silicon、macOS 27.3 及以上和对应版本的 ARM64 Java。

[版本与依赖](README.zh-CN.md) · [实测记录](TEST-REPORT.md)

## English

**The NeoForge JAR now includes Chimera Shaders support on Minecraft 1.21.1.** This fixes the black screen when pressing **F8** to enable MetalFX Spatial with shaders active. MetalFX upscales the world after the shader pack’s final pass, keeping the HUD and text at native resolution.

- Use VulkanMod Reforged [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) with stock Chimera [0.2.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.2.0) or [0.3.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.3.0). Remove older MetalFX builds and the standalone `chimera_metalfx_bridge` before installing the NeoForge JAR.
- Keep VulkanMod at 100%, disable Chimera’s own upscaler, select a shader pack and press **F8**. Auto uses 0.67×. MetalFX frame generation pauses while Chimera controls rendering. Press **K** to turn shaders off and restore your saved setting.
- Fabric support is unchanged and still requires Fabric API. Both JARs require Apple Silicon, macOS 27.3 or later and the matching ARM64 Java runtime.

[Versions and dependencies](README.md) · [Test report](TEST-REPORT.md)

Thanks to [Sresende-UX](https://github.com/Sresende-UX) for [issue #1](https://github.com/Rhinemor/MetalFX-For-MC/issues/1) and the [original MIT-licensed bridge](https://github.com/Sresende-UX/chimera-metalfx-bridge).

# MetalFX for Minecraft 1.6.1 · Experimental

## 简体中文

修复原生 Vulkan 强制插帧时反复调整窗口导致的 Metal 内存持续增长。关闭功能或退出世界时会释放相关资源。修正了天空渲染与 Iris 光影切换效果时可能读取已释放纹理的问题。

26.2–26.4 使用原生 Vulkan。较早的受支持版本仍需匹配的 VulkanMod 或 VulkanMod Reforged。Fabric 均需 Fabric API。[查看版本与依赖](README.zh-CN.md)

## English

Fixed growing Metal allocations when repeatedly resizing the window with forced frame generation on native Vulkan. Turning effects off or leaving a world now releases their resources. The sky renderer and Iris now follow changes to the render target, avoiding stale texture reads when switching effects.

Minecraft 26.2–26.4 uses native Vulkan. Earlier supported releases still need the matching VulkanMod or VulkanMod Reforged version. Fabric always requires Fabric API. [Versions and dependencies](README.md)

# MetalFX for Minecraft 1.6.0 · Experimental

## 简体中文

原生 Vulkan 和 VulkanMod 支持现已合并。Fabric 和 NeoForge 各提供一个通用 JAR，启动时自动匹配游戏版本。保留中英文设置、F7 插帧、F8 超分，并修复部分旧版渲染器中中文缺字和韩文色块问题。

- 26.2、26.3、26.4 使用原生 Vulkan，其他支持版本请安装对应的 VulkanMod 或 VulkanMod Reforged。Fabric 均需 Fabric API。
- 升级前请移出旧版和独立测试包。适用于 Apple Silicon、macOS 27.3 起。插帧仍为实验功能。

[查看版本与依赖](README.zh-CN.md)

## English

The same MetalFX JAR now supports native Vulkan and VulkanMod for each loader. The client picks the integration at startup. This update keeps the English and Chinese settings, F7 for frame generation and F8 for upscaling. It also fixes corrupted Chinese glyphs and colored blocks in Korean text on affected older renderers.

- Use native Vulkan on 26.2, 26.3 and 26.4. Earlier supported releases need the matching VulkanMod or VulkanMod Reforged file. Fabric always requires Fabric API.
- Remove old MetalFX JARs and standalone previews before updating. Requires Apple Silicon and macOS 27.3 or later. Frame generation remains experimental.

[Versions and dependencies](README.md)
