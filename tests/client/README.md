# In-game verification

The checks in this directory are for development. Each opt-in client opens menus, creates a disposable demo world, moves the camera, toggles both hotkeys and exits. Build and launch it in a fresh test directory. Keep `probe.jar` and `snap.dylib` out of a regular game instance and every release package.

## Reproducing the 1.20.1 glyph regression

Build the [two universal JARs](../../BUILDING.md) and use the same named compile classpath, renderer and mapping files. For Fabric, use the named VulkanMod JAR and `merged.tiny` from `tools/prepare.py`. For NeoForge, use the Reforged JAR, the 47.1.106 classpath and `srg.tiny`.

```sh
python3 tests/client/build_probe.py --loader "$LOADER" --classpath "$CP" \
  --metalfx "$MOD" --vulkanmod "$VK" --mappings "$MAPPINGS" --remapper "$TINY" \
  --output build/probe1201
```

1. Install the loader, runtime renderer, the release JAR, `probe.jar` and Fabric API on Fabric. Leave the game on the default resource pack. Use the test game directory as the process working directory.
2. Start in an 854×480 window with 2× backing scale. Set `lang:zh_cn`, `pauseOnLostFocus:false`, `enableVsync:true`, `renderDistance:3`, `simulationDistance:5` and `onboardAccessibility:false` in the test instance's `options.txt`. Leave GUI scale at auto. Keep the window visible during presentation measurements.
3. To check configuration isolation, optionally set both features to false in a separate file named `config/metalfx_vulkanmod.properties` in the disposable test instance. Confirm this file is left unchanged. Save the settings below in `config/metalfx.properties`. Add JVM options `-Dmetalfx.smoketest=true` and `-Dsnap.lib=/absolute/path/to/build/probe1201/snap.dylib`. Capture the entire process output as `console.log` and the numeric exit status as `exit.txt`.

```properties
upscale=true
renderScale=0.8
frameGeneration=true
frameGenerationMode=forced
```

The client opens MetalFX Settings, highlights the Korean row in the language picker, scrolls the language list and renders Latin, Chinese and Korean text in a world. It records monochrome 16×16 glyph source pixels only during a call to `FontTexture.add`. At each checkpoint it waits for the frame fence and reads the actual Metal texture for the atlas. The instrumentation adds no fence to individual glyph uploads. It also reads the real and generated drawables immediately before presentation while the camera is rotating.

```sh
javac --release 17 -d build/probe1201 tests/client/VerifyFrames.java
for stage in settings korean languages text pair hud
do
  java -cp build/probe1201 VerifyFrames "$stage" "$RUN"
done
```

`hud` requires the original menu and game dimensions. It checks for magenta pixels in the Korean row and chat and compares the bright chat pixels against the corresponding generated frame. `pair` samples both images on a five-pixel grid. It rejects blank and duplicate outputs. Always inspect the images as well, including the world behind the HUD. A difference between two images alone cannot establish interpolation quality.

## Native Vulkan 26.2, 26.3 and 26.4

Use the version's named compile classpath, the matching universal JAR and JDK 25. Set `GAME` to `26.2`, `26.3` or `26.4` and `LOADER` to `fabric` or `neoforge`.

```sh
python3 tests/client/build_native_probe.py --game "$GAME" --loader "$LOADER" \
  --classpath "$CP" --metalfx "$MOD" --output build/probe26
```

Install the universal JAR and the generated `probe.jar` in an empty test instance. Include Fabric API only on Fabric. Leave out VulkanMod and Reforged. Select the same forced-generation configuration as above, launch in a visible 540×320 window with `-Dmetalfx.smoketest=true` and the game argument `--graphicsBackend vulkan`. The test visits Options, launches a fresh world and saves `screenshots/game-real.png` and `screenshots/game-generated.png` during a camera turn. Use a fresh directory to prevent filename collisions. To run the image comparison, copy those frames into a temporary directory as `real.png` and `generated.png`, and run `VerifyFrames pair` against that directory.

## Full release checks

`tests/check_jars.py` validates every package against `targets.toml`, including loader metadata, mixins, Java versions, translations, native checksums, license files and exclusions. Pass `--runs` to check the original client output and byte-for-byte identity of the JARs as well. The argument is a JSON object mapping each loader and game combination to a directory relative to the JSON file, e.g. `{"fabric/1.20":"run-120","fabric/1.20.1":"run-1201"}`. The full matrix requires an entry for every game version, even if versions share one artifact.

```sh
python3 tests/check_jars.py --build build/universal --runs "$RUNS_JSON"
```

For other VulkanMod ports, adapt the menu and input mappings to the target version. The log checks expect an isolated single-player client, samples every 20 ticks for 240 ticks, F7 at ticks 80 and 120 and F8 at ticks 160 and 200. Verify that spatial scaling and generation suspend independently, both resume, both display counters advance, and the saved configuration agrees with the final state. The display counters refer to Metal presentation callbacks with positive presentation times. Keep default-mode checks separate from forced-mode checks. Auto can legitimately pause generation.

## Measuring forced frame generation across resizes

Build the native probe above with the additional `--memory` flag. Keep the sampler and test client in a disposable instance. Use a visible 540×320 window, native Vulkan, VSync off, no shaders, and the following `config/metalfx.properties` settings.

```properties
upscale=false
renderScale=1.0
frameGeneration=true
frameGenerationMode=forced
```

Add both `-Dmetalfx.smoketest=true` and `-Dmetalfx.memoryProbe=/absolute/path/to/memory.dylib` to the JVM arguments. This replaces the 240-tick smoke test with a 900-tick test. Look for the direct Vulkan render target message and increasing generated display callbacks. Run each build in its own fresh process.

The probe requests GC before each sample. Compare the `PROBE MEMORY` lines at ticks 100 and 500, after 20 alternating resizes back to the original dimensions. Tick 700 is after F7 turns generation off. Tick 900 is after F7 turns it back on. Display counters restart when the native context is released. Check that Metal allocations return to the same range at equal dimensions and that generated frames resume. Compare process footprint, Metal allocations and heap usage separately. These values overlap. For normal gameplay measurements, omit the memory probe to avoid forced GC.
