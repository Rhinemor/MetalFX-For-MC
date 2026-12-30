# MetalFX for Minecraft

[English](README.md) · [简体中文](README.zh-CN.md)

MetalFX for Minecraft adds spatial upscaling and experimental frame generation on Apple Silicon Macs. Version 1.6.2 provides one client JAR per loader. It uses native Vulkan on Minecraft 26.2, 26.3 and 26.4. Earlier supported releases require VulkanMod for Fabric or VulkanMod Reforged for NeoForge. Every Fabric client also needs Fabric API.

Use the [version table](README.md#dependencies) to select your dependencies. Move older MetalFX JARs out of the instance, install one file for your loader and open **Options → MetalFX Settings**. Press **F7** to toggle frame generation and **F8** to toggle upscaling. At 0.8× scale, the world is rendered at 80% of the window's width and height before MetalFX upscales it. At 1.0× the world renders at native resolution. Higher scales use supersampling.

On NeoForge 1.21.1, [Chimera Shaders](README.md#chimera-shaders-on-neoforge-1211) 0.2.0 and 0.3.0 can use MetalFX Spatial. Remove the standalone bridge and disable Chimera's own upscaler. MetalFX frame generation pauses while a Chimera shader pack is active.

Frame generation may increase latency or reduce displayed FPS. Automatic mode measures the benefit and can pause interpolation. See the [README](README.md) for prior native Vulkan benchmarks, compatibility details and build instructions.
