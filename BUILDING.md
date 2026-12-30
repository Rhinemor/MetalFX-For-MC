# Building MetalFX for Minecraft

The build produces one Fabric JAR and one NeoForge JAR. Each combines native Vulkan and game-specific VulkanMod adapters. Game files, loader libraries, VulkanMod, mappings and test clients stay outside the release JARs.

## Toolchain and runtime

Use an Apple Silicon Mac, ARM64 JDK 25, Python 3.11 or newer, TinyRemapper 0.15.0 fat JAR, the patch utility, and Xcode with the MetalFX frame interpolation SDK. Set `DEVELOPER_DIR` if your preferred Xcode is outside the default location. Set `METALFX_JDK` to override `/usr/libexec/java_home -v 25`. Use the same JDK on PATH for mapping and verification tools.

The Vulkan loader and patched KosmicKrisp driver are binary inputs. To reproduce this release you can extract both from either universal JAR. The helper checks each binary against a pinned SHA-256 and skips the old bridge. The build always recompiles the bridge from [NativeMetalFx.mm](NativeMetalFx.mm) and [Interop.inc](adapters/Interop.inc). For driver development see the [interop patch](resources/META-INF/licenses/KosmicKrisp-interop.patch) and [third-party notices](resources/META-INF/licenses/).

```sh
python3 tools/runtime.py "$RELEASE_JAR" build/runtime
cp inputs.example.json inputs.json
```

## Game and renderer inputs

Use [targets.toml](targets.toml) to select the exact renderer for each compilation target. The last game release in each group is the compile target. Each loader in [inputs.example.json](inputs.example.json) maps those targets to one, two or three local paths. Paths in the JSON file are resolved relative to its directory.

- `classpath` points to a file containing colon-separated absolute paths for the compiler. Include Minecraft, the loader, Mixin, ASM, game libraries and the required Fabric API modules on Fabric.
- `vulkanmod` points to the named renderer JAR for remapped Fabric games, or the original dependency for Fabric 26.1.2 and NeoForge. The build checks its mod ID and version and reads the bundled LWJGL Vulkan library when present.
- `mappings` is required for Fabric before 26.1 and NeoForge 1.20.1. It points to a Tiny v2 file with `named` and `intermediary` or `srg` namespaces.

The default input layout uses `build/<loader>/<game>/` directories. Adjust `inputs.json` to use your own locations. No game downloads, account details or launcher settings are required by the build scripts.

### Native 26.2, 26.3 and 26.4 clients

All six native targets use a named classpath only. Supply the matching game, loader, library and Iris compile-time dependencies. Fabric needs the API base, key mapping and lifecycle modules. Build NeoForge with its patched named classes. Keep VulkanMod off the native compile classpath. The generator starts from 26.3 sources and applies the patches in `ports/` inside temporary directories. The two native libraries supplied to the build are Vulkan Loader 1.4.363 and KosmicKrisp based on Mesa commit `145812fbcb3f88c34e038c213c721a2c0e626954`. The latter requires the bundled interoperability patch.

### Fabric 1.20 and 1.21 groups

Supply the client and official client mappings from the same release, Fabric intermediary v2, the matching Fabric API, and the original VulkanMod JAR. The libraries file must contain absolute paths to game libraries, Fabric Loader, ASM and Mixin. This example prepares the target for 1.20 and 1.20.1.

```sh
python3 tools/prepare.py --output build/fabric/1.20.1 --remapper "$TINY" \
  --client "$CLIENT" --client-mappings "$CLIENT_MAPPINGS" --intermediary "$INTERMEDIARY" \
  --libraries "$LIBRARIES" --fabric-api "$API" --vulkanmod "$VK"
```

### Fabric 26.1 group

Use the unmodified named 26.1.2 client, its game libraries, Fabric Loader and API, Mixin and ASM for `compile.cp`. Use the original VulkanMod 0.6.8+26.1.2 JAR. This group does not use remapping.

### NeoForge with VulkanMod Reforged

Use a compile classpath containing the target's patched named game classes, FML, NeoForge, Mixin, ASM and game libraries. Tested loader versions are listed in the [installation table](README.md#dependencies). Point `vulkanmod` at the Reforged JAR for each game release.

For NeoForge 47.1.106, put the named 1.20.1 client before the patched SRG classes on the compile classpath. Generate `srg.tiny` from the merged TSRG mappings for that loader and the official game mappings.

```sh
python3 tools/prepare.py --output build/neoforge/1.20.1 --remapper "$TINY" \
  --srg "$MERGED_TSRG" --client-mappings "$CLIENT_MAPPINGS"
```

For NeoForge 21.1.266 include `neoforge-21.1.266-universal.jar` in the 1.21.1 classpath. The build reads the nested MixinExtras 0.5.5 library for this adapter only. If your toolchain already extracts nested libraries, you can supply MixinExtras directly. Chimera is an optional runtime mod. The compiler does not need Chimera or Flywheel, and the MetalFX JAR bundles neither mod.

The build applies [the Chimera main pass changes](adapters/neo1211/NativeMetalFx.patch) to a temporary copy of the shared renderer for NeoForge 1.21.1 only.

## Build and verification

```sh
python3 build.py --inputs inputs.json --remapper "$TINY" --runtime build/runtime
python3 tests/check_jars.py
```

The default output is `build/universal/`. Use `--output DIR` to change the output directory and `--build DIR` with the checker. For development, `--loader fabric` or `--loader neoforge` builds just one loader. The full checker expects both JARs.

Each adapter compiles against its target API. The class file level stays at Java 17 so older FML scanning can parse all classes. Each game still needs its own Java runtime. The generated selection table checks Minecraft and the renderer together. Mixin requests classes for that adapter only. Fabric prelaunch configures the bundled Vulkan runtime only for the VulkanMod path. The native path configures it when Minecraft loads Vulkan. NeoForge 47 has its own FML descriptor and entry point. Modern FML uses a separate descriptor for NeoForge 21 and 26. The descriptor can only express a global optional dependency, so the selector enforces the exact game and renderer pair before activating the adapter. Both paths share the same JNI library. Its depth convention is set per renderer at creation. Reforged 1.20.1 uses TinyRemapper without SRG local-variable renaming to avoid nondeterministic debug names.

The checker verifies metadata, JVM class versions, mixins, translation keys, ABI and checksums. It compiles a small Java test against the actual JARs to reject unsupported releases, wrong or missing renderers and the standalone VulkanMod edition. See [client tests](tests/client/README.md) for the opt-in 1.20.1 smoke client and the expected 28-session verification format.
