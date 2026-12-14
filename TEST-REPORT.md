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
