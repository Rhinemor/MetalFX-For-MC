# MetalFX-For-Mac

[English](README.md) · [项目简介](INTRODUCTION.md)

**1.4.0 实验版** · Minecraft 26.2 / 26.3 / 26.4 · Fabric + Fabric API 或 NeoForge · 仅限 Vulkan

[GitHub 发布页](https://github.com/Rhinemor/MetalFX-For-MC/releases)

> [!WARNING]
> **关闭光影时，插帧实测为负提升。** 在 1.0×、3024×1842、垂直同步关闭的测试中，开启插帧后总上屏帧率从 **177.5 降到 161.8 FPS（−8.8%）**。关闭光影游玩时建议按 **F7** 关闭插帧。

## 项目概述

MetalFX-For-Mac 通过内置的 KosmicKrisp Vulkan 驱动为 Apple Silicon Mac 提供 MetalFX 空间超分和实验性插帧。

## 安装和使用

| 加载器 | 文件名 |
| --- | --- |
| Fabric | `MetalFXForMC-26.2-26.4-fabric-1.4.0-experimental.jar` |
| NeoForge | `MetalFXForMC-26.2-26.4-neoforge-1.4.0-experimental.jar` |

1. 使用 Apple Silicon Mac 和 ARM64 Java 25。先从实例的 `mods/` 移出旧版，再按加载器选择一个 JAR 放入。每个 JAR 都支持上述三个游戏版本。Fabric 还需安装匹配游戏版本的 Fabric API。插帧需要系统和 GPU 支持 MetalFX Frame Interpolation。
2. 在视频设置中选择 Vulkan 并重启，或使用游戏参数 `--graphicsBackend vulkan`。26.1 系列仅有 OpenGL，未提供适配。26.2 使用实心多边形回退，线框调试显示受限。26.3 的驱动会跳过可选的线框渲染管线。
3. 在游戏选项中打开 MetalFX 设置。**F7** 开关插帧，**F8** 开关超分。两项均可在按键绑定中修改。

渲染倍率可在 `0.2×` 到 `2.0×` 之间调整。低于 `1.0×` 时开启超分可应用 MetalFX 空间放大，`1.0×` 保持目标分辨率原生渲染，高于 `1.0×` 使用超采样。此模组通过进程环境开启 Metal HUD。实验性的深度复用插帧路径在原生分辨率、垂直同步关闭、光影关闭和「强制插帧」模式下工作。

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

需要 ARM64 Java 25、带 Metal 4 和 MetalFX 插帧头文件的 Xcode SDK、Python 3.11+ 及 patch。类路径文件为一行，以冒号分隔，包含目标版本的客户端与依赖、Mixin、Iris 编译依赖及对应加载器。Fabric 需包含 Fabric API 的 base、key mapping 和 lifecycle 模块。构建 Fabric 版时，在同一目录下放入 `fabric26.2.txt`、`fabric26.3.txt`、`fabric26.4.txt` 三个类路径文件。构建 NeoForge 版时，将文件名前缀和最后一个参数均改为 `neoforge`。构建脚本按游戏版本分别编译，启动时自动选择匹配的渲染代码、按键映射和 Mixin。

```sh
./build.sh /path/to/classpaths \
  /path/to/libvulkan.1.dylib \
  /path/to/libvulkan_kosmickrisp.dylib fabric
```

JAR 输出到 `build/`。两个加载器均构建完成后，可运行 `python3 tests/check_jars.py` 检查打包结果。发行版使用 Vulkan Loader 1.4.363，以及基于 Mesa 提交 `145812fbcb3f88c34e038c213c721a2c0e626954` 的 KosmicKrisp。构建驱动时请应用仓库中的互操作补丁。用普通 Vulkan 驱动替换时，模组所需的互操作入口可能缺失。

- [Vulkan Loader 源码](https://github.com/KhronosGroup/Vulkan-Loader) · [Mesa 上游源码](https://gitlab.freedesktop.org/mesa/mesa) · [KosmicKrisp 互操作补丁](resources/META-INF/licenses/KosmicKrisp-interop.patch)

## 许可证

模组源码采用 [MIT](LICENSE)。内置原生组件的许可证和声明见 [第三方许可证](resources/META-INF/licenses)。
