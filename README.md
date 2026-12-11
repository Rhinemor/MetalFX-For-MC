# MetalFX-For-Mac

**实验预发行 / Experimental pre-release** · [直接下载 JAR / Download JAR](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar) · [SHA-256](https://github.com/Rhinemor/MetalFX-For-Mac/releases/download/v1.2.7-experimental/metalfx-neoforge-26.3-macos-arm64-1.2.7-experimental.jar.sha256)

> [!WARNING]
> **关闭光影时，插帧实测为负提升。** 在 1.0×、3024×1842、垂直同步关闭的测试中，开启插帧后总上屏帧率从 **177.5 降到 161.8 FPS（−8.8%）**。关闭光影游玩时建议按 **F7** 关闭插帧。
>
> **Shaders off: frame generation reduced total displayed FPS in testing.** At 1.0× and 3024×1842 with VSync off, total displayed FPS fell from **177.5 to 161.8 FPS (−8.8%)**. Press **F7** to turn frame generation off when playing without shaders.

## English overview

MetalFX-For-Mac adds MetalFX spatial upscaling and experimental frame generation to Minecraft 26.3 on Apple Silicon Macs. It uses NeoForge and keeps Minecraft's Vulkan rendering path through KosmicKrisp.

Download the JAR above and place it in your instance's `mods/` directory. Use ARM64 Java 25. **F7** toggles frame generation and **F8** toggles upscaling. Both bindings can be changed under **Options → Controls → Key Binds → MetalFX**.

**Tested mod combination:** Sodium `0.9.4+mc26.3`, Iris `1.12.3+mc26.3`, and Distant Horizons `3.4.1` with its Blaze3D Vulkan renderer. These versions loaded together on Minecraft 26.3/NeoForge. The session reached the world and recorded generated frames being displayed with Complementary Reimagined enabled. Active Iris shader packs use the regular frame-generation path.

Frame generation is experimental. In the documented 1.0× test scene, total presented FPS fell from 177.5 to 161.8. The seven-frame buffer adds an estimated 34 ms at about 206 rendered FPS. See the benchmark below for the test conditions.

为 Apple Silicon Mac 上的 Minecraft 提供 MetalFX 空间超分和实验性插帧。游戏仍通过 Vulkan 渲染，仓库附带 KosmicKrisp 互操作补丁和适用于 NeoForge 的安装包。

## 安装和使用

1. 使用 Apple Silicon Mac、ARM64 Java 25 和 Minecraft 26.3 的 NeoForge 客户端。已验证的组合为 Apple M6、macOS 27.3、Minecraft 26.3 与 NeoForge 26.3.0.119。插帧需要系统和 GPU 支持 MetalFX Frame Interpolation。
2. 在 [Releases](../../releases) 下载实验版 JAR，放进目标实例的 `mods/`。已有旧版 MetalFX 时先移出旧 JAR。
3. 启动后在游戏设置或模组列表打开 MetalFX 设置。默认 **F7** 开关插帧，**F8** 开关超分。在「设置 → 控制 → 按键绑定 → MetalFX」可更改两项按键。

渲染倍率可在 `0.2×` 到 `2.0×` 之间调整。低于 `1.0×` 时开启超分可应用 MetalFX 空间放大，`1.0×` 保持目标分辨率原生渲染，高于 `1.0×` 使用超采样。此模组通过进程环境开启 Metal HUD。当前实验插帧路径在原生分辨率、垂直同步关闭、光影关闭和「强制插帧」模式下工作。

## 模组兼容性

已在 Minecraft 26.3 / NeoForge 的同一实例验证 **Sodium `0.9.4+mc26.3`、Iris `1.12.3+mc26.3` 和 Distant Horizons `3.4.1`** 一同加载。Distant Horizons 使用 Blaze3D Vulkan 渲染器。该次测试成功进入世界，并在开启 Complementary Reimagined 光影后记录到生成帧实际显示。启用 Iris 光影包时，插帧走常规路径。

## 工作原理

1. **Vulkan 与 Metal 互操作**。Minecraft 的渲染指令仍由 Vulkan 驱动处理。KosmicKrisp 在 Apple 的 Metal 上实现 Vulkan，其互操作补丁让模组在同一进程内读取 Vulkan 图像背后的 `MTLTexture`，并用 Metal 共享事件交接 GPU 工作。
2. **空间超分**。Minecraft 按所选倍率渲染世界。低于 `1.0×` 时，MetalFX Spatial Scaler 将世界画面放大到窗口尺寸，再绘制 Minecraft 界面。
3. **实验性插帧**。轮换 Vulkan 渲染目标，保留前后实帧的世界颜色和当前实帧的界面合成。MetalFX 直接读取 Vulkan 的全尺寸 D32 深度。机位和投影完全相同时复用全尺寸零运动纹理，移动时由相邻相机变换和深度计算运动矢量。插值在独立 Metal 队列异步提交，经遮挡与边缘处理后写回 Vulkan 图像。
4. **呈现**。实验路径按固定节奏尝试插入帧，将生成帧排在对应实帧前。它使用八个实帧槽位，稳定运行时实帧的呈现滞后七个实帧间隔。Metal 的上屏回调统计实际呈现的生成帧。

关闭光影的测试路径没有现成逐物体速度缓冲。当前运动重建主要描述相机运动，独立运动的实体、粒子和遮挡边缘仍可能产生插帧伪影。垂直同步关闭时，游戏在正常游玩中解除自身限帧；屏幕的物理刷新率由设备决定。

## 性能损耗与预计延迟

以下是 HMCL 原实例同一机位的四组交叉测试均值。使用 Apple M6、3024×1842、`1.0×`、原生 Vulkan、Metal HUD、关闭光影和垂直同步。性能数据来自采用同一深度与运动复用方案的基准测试。发行包另外验证了游戏启动、按键重绑、配置保存和插帧恢复。

| 设置 | 实渲染 FPS | 实帧上屏 FPS | 生成帧上屏 FPS | 总上屏 FPS |
| --- | ---: | ---: | ---: | ---: |
| 关闭插帧 | 236.0 | 177.5 | 0.0 | 177.5 |
| 实验插帧 | 205.9 | 148.6 | 13.3 | 161.8 |

- **实测损耗**。该场景开启实验插帧后，实渲染下降约 **12.8%**，总上屏下降约 **8.8%**。实际影响随 GPU、分辨率和场景变化。`1.0×` 不触发空间放大，因此这组数据衡量的是插帧成本。
- **GPU 耗时**。静止场景复用深度和零运动纹理后，额外输入准备接近零，MetalFX 插值阶段平均 **9.6 ms**，随后输出处理平均 **1.2 ms**。GPU 工作可以与 Vulkan 实帧部分重叠。
- **预计缓冲延迟**。额外实帧缓冲约为 `7 ÷ 实渲染 FPS` 秒。在约 **206 FPS** 时为 **34 ms**，在 **120 FPS** 时约 **58 ms**，在 **60 FPS** 时约 **117 ms**。这些数字来自队列长度和帧率，实际按键到屏幕响应还包括游戏采样、系统合成和屏幕扫描，尚未用外部设备测量。

## 从源码构建

构建脚本需要 ARM64 Java 25、带 Metal 4 与 MetalFX Frame Interpolation 头文件的 Xcode macOS SDK，以及 Python 3。用 NeoForge 26.3 客户端提供 Java 编译类路径，包含 Minecraft、NeoForge、RenderPearl、LWJGL、Mixin 和 Iris 的相应依赖。类路径文件为一行以冒号分隔的 JAR 路径。

```sh
./build.sh /path/to/compile-classpath.txt \
  /path/to/libvulkan.1.dylib \
  /path/to/libvulkan_kosmickrisp.dylib
```

JAR 输出到 `build/`。发行版使用 Vulkan Loader 1.4.363，以及基于 Mesa 提交 `145812fbcb3f88c34e038c213c721a2c0e626954` 的 KosmicKrisp。构建驱动时请应用仓库中的互操作补丁。用普通 Vulkan 驱动替换时，模组所需的互操作入口可能缺失。

- [Vulkan Loader 源码](https://github.com/KhronosGroup/Vulkan-Loader) · [Mesa 上游源码](https://gitlab.freedesktop.org/mesa/mesa) · [KosmicKrisp 互操作补丁](resources/META-INF/licenses/KosmicKrisp-interop.patch)

模组源码采用 [MIT](LICENSE)。内置原生组件的许可证和声明见 [第三方许可证](resources/META-INF/licenses)。
