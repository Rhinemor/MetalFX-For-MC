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
