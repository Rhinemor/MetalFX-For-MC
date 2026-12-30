# MetalFX for Minecraft

[English](README.md) · 1.6.2 实验版 · Minecraft Java 版客户端

在 Apple Silicon Mac 上使用 MetalFX 空间超分和实验性插帧。**每个加载器只需一个 MetalFX 文件**。启动时会根据 Minecraft 版本选择游戏原生 Vulkan 或外部渲染模组，两条路径共用设置、按键和内置的 KosmicKrisp 驱动。

## 安装和使用

| 加载器 | 选择一个通用包 | 原生 Vulkan | 需要额外渲染模组 |
| --- | --- | --- | --- |
| Fabric | [`MetalFXForMC-universal-fabric-1.6.2-experimental.jar`](https://github.com/Rhinemor/MetalFX-For-MC/releases/download/v1.6.2-experimental/MetalFXForMC-universal-fabric-1.6.2-experimental.jar) | 26.2、26.3、26.4 | 1.20–1.20.6、1.21–1.21.5、1.21.9–1.21.11、26.1–26.1.2 |
| NeoForge | [`MetalFXForMC-universal-neoforge-1.6.2-experimental.jar`](https://github.com/Rhinemor/MetalFX-For-MC/releases/download/v1.6.2-experimental/MetalFXForMC-universal-neoforge-1.6.2-experimental.jar) | 26.2、26.3、26.4 | 1.20.1、1.21.1、1.21.11 |

1. 使用 Apple Silicon、macOS 27.3 或更高版本和对应的 ARM64 Java。此构建的 MetalFX 桥接库和 KosmicKrisp 驱动以 27.3 为最低部署版本。插帧需要系统和 GPU 支持 MetalFX Frame Interpolation。
2. 退出游戏，移出当前实例 `mods/` 中的其他 MetalFX 文件，包括 1.4 原生版、1.5 分版本包、预览版和独立的 MetalFX for VulkanMod。放入上表符合加载器的一个 JAR。**所有 Fabric 版本都需要 Fabric API。**
3. **26.2、26.3、26.4** 在视频设置中选择 Vulkan 并重启，或使用游戏参数 `--graphicsBackend vulkan`。这三个版本请勿安装 VulkanMod 或 Reforged。
4. **下表中的其他版本** 需要另行下载渲染模组。Fabric 安装 VulkanMod，NeoForge 安装 VulkanMod Reforged。按下表选对应文件，保持渲染模组的倍率为 100%，在 MetalFX 内调整倍率。这些版本无需添加原生 Vulkan 启动参数。
5. 打开「选项 → MetalFX 设置」。**F7** 切换插帧，**F8** 切换超分。两者都可在按键设置中修改。`0.8×` 可用于检查空间超分，`1.0×` 为原始分辨率，超过 `1.0×` 使用超采样。自动插帧会先采样，收益不足时会暂停。强制插帧可能增加延迟或降低总上屏帧率。

模组 ID 沿用 `metalfx`。两条路径均使用 `config/metalfx.properties`，保留原版设置。独立测试包的 `config/metalfx_vulkanmod.properties` 不会被自动改写或导入。启用成功时，启动日志中可找到 `MetalFX selected`，后面会注明游戏版本和所选渲染路径。

## 依赖下载

点击版本号打开对应文件的 Modrinth 页面。Fabric 行的外部渲染模组是 VulkanMod，NeoForge 行为 VulkanMod Reforged。同名版本的下载文件可能对应不同游戏版本，请按行选择。1.21.6–1.21.8、普通 Forge、纯 OpenGL 和其他未列出的组合不在支持范围内。

| 游戏版本 | 实测加载器 | Java | 渲染路径或依赖文件 | Fabric API |
| --- | --- | --- | --- | --- |
| 26.4 | Fabric 0.20.1 | 25 | 原生 Vulkan | [0.169.3+26.4](https://modrinth.com/mod/fabric-api/version/QTMtwM7B) |
| 26.3 | Fabric 0.20.1 | 25 | 原生 Vulkan | [0.169.0+26.3](https://modrinth.com/mod/fabric-api/version/nhe4QKNC) |
| 26.2 | Fabric 0.20.1 | 25 | 原生 Vulkan | [0.161.1+26.2](https://modrinth.com/mod/fabric-api/version/cSTVVyPF) |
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
| 26.4 | NeoForge 26.4.0.25-beta | 25 | 原生 Vulkan | — |
| 26.3 | NeoForge 26.3.0.119 | 25 | 原生 Vulkan | — |
| 26.2 | NeoForge 26.2.0.95 | 25 | 原生 Vulkan | — |
| 1.21.11 | NeoForge 21.11.48 | 21 | [0.3.0-ALPHA+1.21.11](https://modrinth.com/mod/vulkanmod-reforged/version/KggbdG7c) | — |
| 1.21.1 | NeoForge 21.1.266 | 21 | [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) | — |
| 1.20.1 | NeoForge 47.1.106 | 17 | [0.3.0-ALPHA+1.20.1](https://modrinth.com/mod/vulkanmod-reforged/version/k401DukG) | — |

## 兼容性与限制

- 1.20.1 复查了中文设置、韩文语言行以及混排的中文、英文、韩文和数字。在受影响的旧渲染器上，新增字形上传完成后才继续使用图集。已缓存字形沿用常规绘制路径。
- 26.2 使用实心多边形回退。26.3 可跳过可选的线框渲染管线。下文的光影兼容和帧率数据来自此前原生 Vulkan 测试。1.6.0 的全版本实测记录仅适用于当时的构建。1.6.1 的复测范围见[内存测试报告](TEST-REPORT.md)。
- 此前逐版本验证使用 Apple M6、macOS 27.3、默认资源包和短时单人世界。Chimera 在 macOS 27.4 上的实测结果见 [1.6.2 测试报告](TEST-REPORT.md)。插帧仍可能产生运动伪影。整合包、第三方字体和其他设备的效果可能不同。

### NeoForge 1.21.1 的 Chimera 光影适配

1.6.2 的 NeoForge 包已内置 Chimera 适配，修复了 [Issue #1](https://github.com/Rhinemor/MetalFX-For-MC/issues/1) 中按 **F8** 开启超分时出现的黑屏。请搭配 VulkanMod Reforged [0.3.5-ALPHA+1.21.1](https://modrinth.com/mod/vulkanmod-reforged/version/qsEMQHT9) 和原版 [Chimera 0.3.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.3.0) 或 [0.2.0](https://github.com/shayangohar/chimera-shaders/releases/tag/v0.2.0)。移出独立的 `chimera_metalfx_bridge` 后，内置适配才会接管超分。

在 Chimera 中选好光影包、关闭它自带的超分，再按 **F8** 切换 MetalFX 空间超分。自动倍率为 **0.67×**，手动低于 **0.33×** 时按 **0.33×** 处理，达到或超过 **1.0×** 时按原生分辨率渲染。切换倍率会重建光影渲染目标。日志出现 `MetalFX Spatial … (Chimera)` 即表示已生效。MetalFX 处理光影最后一遍输出，Chimera 负责画面方向和原生分辨率的 HUD。没有 final 阶段的光影包沿用 Chimera 的合成方式。Chimera 接管主渲染通道期间会暂停 MetalFX 插帧，关闭光影后恢复原有设置。

感谢 Sresende-UX 提供[桥接原型和复现案例](https://github.com/Sresende-UX/chimera-metalfx-bridge)，详见 [MIT 许可](resources/META-INF/licenses/Chimera-MetalFX-Bridge-LICENSE.txt)。

## 此前的原生 Vulkan 实测

此前已在 Minecraft 26.3 / NeoForge 的同一实例验证 **Sodium `0.9.4+mc26.3`、Iris `1.12.3+mc26.3` 和 Distant Horizons `3.4.1`** 一同加载。Distant Horizons 使用 Blaze3D Vulkan 渲染器。该次测试成功进入世界，并在开启 Complementary Reimagined 光影后记录到生成帧实际显示。启用 Iris 光影包时，插帧走常规路径。

## 原生 Vulkan 的工作原理

1. **Vulkan 与 Metal 互操作**。Minecraft 的渲染指令仍由 Vulkan 驱动处理。KosmicKrisp 在 Apple 的 Metal 上实现 Vulkan，其互操作补丁让模组在同一进程内读取 Vulkan 图像背后的 `MTLTexture`，并用 Metal 共享事件交接 GPU 工作。
2. **空间超分**。Minecraft 按所选倍率渲染世界。低于 `1.0×` 时，MetalFX Spatial Scaler 将世界画面放大到窗口尺寸，再绘制 Minecraft 界面。
3. **实验性插帧**。轮换 Vulkan 渲染目标，保留前后实帧的世界颜色和当前实帧的界面合成。MetalFX 直接读取 Vulkan 的全尺寸 D32 深度。机位和投影完全相同时复用全尺寸零运动纹理，移动时由相邻相机变换和深度计算运动矢量。插值在独立 Metal 队列异步提交，经遮挡与边缘处理后写回 Vulkan 图像。
4. **呈现**。实验路径按固定节奏尝试插入帧，将生成帧排在对应实帧前。它使用八个实帧槽位，稳定运行时实帧的呈现滞后七个实帧间隔。Metal 的上屏回调统计实际呈现的生成帧。

关闭光影的测试路径没有现成逐物体速度缓冲。当前运动重建主要描述相机运动，独立运动的实体、粒子和遮挡边缘仍可能产生插帧伪影。垂直同步关闭时，游戏在正常游玩中解除自身限帧；屏幕的物理刷新率由设备决定。

## 原生模式的性能损耗与预计延迟

以下是同一测试实例、同一机位的四组交叉测试均值。使用 Apple M6、3024×1842、`1.0×`、原生 Vulkan、Metal HUD、关闭光影和垂直同步。性能数据来自采用同一深度与运动复用方案的基准测试。当时的发行包另外验证了游戏启动、按键重绑、配置保存和插帧恢复。

| 设置 | 实渲染 FPS | 实帧上屏 FPS | 生成帧上屏 FPS | 总上屏 FPS |
| --- | ---: | ---: | ---: | ---: |
| 关闭插帧 | 236.0 | 177.5 | 0.0 | 177.5 |
| 实验插帧 | 205.9 | 148.6 | 13.3 | 161.8 |

- **实测损耗**。该场景开启实验插帧后，实渲染下降约 **12.8%**，总上屏下降约 **8.8%**。实际影响随 GPU、分辨率和场景变化。`1.0×` 不触发空间放大，因此这组数据衡量的是插帧成本。
- **GPU 耗时**。静止场景复用深度和零运动纹理后，额外输入准备接近零，MetalFX 插值阶段平均 **9.6 ms**，随后输出处理平均 **1.2 ms**。GPU 工作可以与 Vulkan 实帧部分重叠。
- **预计缓冲延迟**。额外实帧缓冲约为 `7 ÷ 实渲染 FPS` 秒。在约 **206 FPS** 时为 **34 ms**，在 **120 FPS** 时约 **58 ms**，在 **60 FPS** 时约 **117 ms**。这些数字来自队列长度和帧率，实际按键到屏幕响应还包括游戏采样、系统合成和屏幕扫描，尚未用外部设备测量。

## 构建和许可

详见[构建说明](BUILDING.md)、[客户端测试](tests/client/README.md)和[更新说明](RELEASE-NOTES.md)。模组源码采用 [MIT](LICENSE)。内置原生组件的许可声明和驱动补丁见[第三方许可证](resources/META-INF/licenses)。
