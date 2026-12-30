# MetalFX 1.6.2 Experimental

## Chimera Shaders on NeoForge 1.21.1

We tested the [black screen reported in issue #1](https://github.com/Rhinemor/MetalFX-For-MC/issues/1) in separate offline worlds on Apple M6, macOS 27.4 and ARM64 Java 21. The client used NeoForge 21.1.266, VulkanMod Reforged 0.3.5-ALPHA+1.21.1 and KosmicKrisp. Both stock Chimera versions ran with Complementary Reimagined r5.9.3 on High, Chimera upscaling off and no standalone bridge.

| Client | F8 off and on | Scale and resize | Shader toggle |
| --- | --- | --- | --- |
| Chimera 0.2.0 | World stayed visible | Auto, 0.8× and resize passed | K restored VulkanMod and then Chimera |
| Chimera 0.3.0 | World stayed visible | Auto, 0.8× and resize passed | K restored VulkanMod and then Chimera |
| Without Chimera | Regular VulkanMod scaling toggled | Auto only | No shader pack |

Auto scaled 858×482 to 1280×720. The 0.8× setting scaled 1024×576 to 1280×720, then 1104×624 to 1380×780 after resizing. The [capture checks](tests/client/README.md#chimera-shaders-on-neoforge-1211) sampled the world behind the HUD. The scaling counter stopped while F8 was off and advanced again after F8 was turned back on.

With frame generation set to Forced, the client displayed generated frames after K disabled shaders. Once Chimera resumed, the generated frame count stopped increasing and real frames continued to display. The test covers these transitions in short sessions. It does not measure FPS gains, long-term stability or compatibility with other packs.

In the first run without Chimera, frame submissions continued but the display callback counters stalled. Captures and the F8 scaling checks passed. A separate repeat with the same JAR recorded 516 generated frame callbacks by tick 200. The cause of the stall is unknown.

## Build and verification scope

The two universal JARs were built incrementally from the verified 1.6.1 release. We compiled the shared selector and target tables for both loaders and rebuilt the NeoForge 1.21.1 adapter. The other game adapters and bundled native libraries are byte-identical to 1.6.1. Both JARs passed package and selector checks covering 22 Fabric and 6 NeoForge combinations, including optional mod detection and rejection of mismatched renderers. Only NeoForge 1.21.1 was launched for 1.6.2.

## 中文摘要

在 Apple M6、macOS 27.4、ARM64 Java 21 和 NeoForge 21.1.266 上，分别使用原版 Chimera 0.2.0 和 0.3.0 配合 Complementary Reimagined r5.9.3。两组均通过 F8 超分开关、0.8× 设置、窗口缩放和 K 切换光影测试，世界画面保持可见。关闭光影后恢复插帧，重新开启光影后暂停。未安装 Chimera 的实例也通过了 F8 开关测试。

未安装 Chimera 的首次测试中，帧提交继续，截帧正常，但上屏回调计数停滞。单独复测同一个 JAR 时，到第 200 tick 已记录 516 个生成帧上屏回调。首次停滞的原因尚未确定。

本次沿用 1.6.1 中未改动的游戏适配器和原生库。两个通用包的 28 种组合均通过版本选择检查，实际进入游戏的范围仅为 NeoForge 1.21.1。未测试长期稳定性和帧率收益。

# MetalFX 1.6.1 Experimental

## Memory regression

In Minecraft 26.3 on NeoForge, repeated window resizing with forced frame generation increased Metal allocations in 1.6.0. Version 1.6.1 uses the standard MetalFX interpolator by default on this path and keeps asynchronous presentation.

Tests ran on Apple M6, macOS 27.3, native Vulkan, VSync off, no shaders, and upscaling off. The window alternated between 1080×640 and 1280×720 pixels 20 times and returned to the original size. The test requested Java GC every 100 ticks. Values show Metal device allocations in MiB.

| Build | Start | After 20 resizes | F7 off | F7 back on |
| --- | ---: | ---: | ---: | ---: |
| 1.6.0 | 941 | 1512 | 1512 | 1512 |
| 1.6.1 | 938 | 938 | 900 | 938 |

Generated frames resumed after F7 in 1.6.1. Display callbacks stalled during part of the 1.6.0 run, so these results describe memory only. See the [reproduction steps](tests/client/README.md#measuring-forced-frame-generation-across-resizes).

## Compatibility

Both release JARs passed the client checks on 1.20.1, 26.2, 26.3 and 26.4, for eight in-game runs. Checks included resizing, toggling both effects, capturing real and generated frames, and confirming presentation callbacks. The 1.20.1 checks also covered Chinese and Korean glyphs. All 28 supported game and loader combinations passed the version selector checks. Only the eight combinations above were launched in the client matrix for this update.

A separate 26.3 NeoForge run with Iris, Sodium, Distant Horizons and Complementary Reimagined passed a full F7/F8 off and on cycle. These short tests cover the resize and toggle regressions. Total game memory can still increase as chunks load and Vulkan memory pools grow. Long sessions and other shader packs may behave differently.

## 中文摘要

在 26.3 NeoForge 上关闭光影、垂直同步和超分，开启强制插帧，反复调整窗口尺寸 20 次。1.6.0 的 Metal 分配从 941 增至 1512 MiB，1.6.1 从 938 回到 938 MiB。按 F7 关闭插帧后降至 900 MiB，重新开启后恢复至 938 MiB，生成帧正常上屏。

Fabric 和 NeoForge 的 1.20.1、26.2、26.3、26.4 共八组通过游戏内测试。全部 28 种组合通过版本选择检查。另在 26.3 NeoForge 上启用 Iris 光影和远景模组，完成关闭及恢复插帧与超分的测试。以上为短时测试，区块加载、远景数据和 Vulkan 内存池扩容仍可能增加进程占用。
