"""Verify the two universal artifacts, loader metadata, binary dispatch and optional client runs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess as sp
import tempfile
import tomllib
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
TARGETS = tomllib.loads((ROOT / "targets.toml").read_text())
MOD = "metalfx"
PKG = "metalfx"
BASE = PKG.replace(".", "/") + "/"
MIXINS = MOD + ".mixins.json"
RUNTIME = MOD + "-native/macos-arm64/"
NEO = "META-INF/neoforge.mods.toml"
OLD_NEO = "META-INF/mods.toml"
FILENAME = "MetalFXForMC-universal-{}-" + TARGETS["version"] + ".jar"


NATIVE = ("26.2", "26.3", "26.4")
assert tuple(TARGETS["native"]) == NATIVE


def groups(loader):
    return {v: {"mc": [v]} for v in NATIVE} | TARGETS[loader]


def verify_metadata(jar, loader, games):
    specs = TARGETS[loader]
    files = set(jar.namelist())
    if loader == "fabric":
        assert not files.intersection((NEO, OLD_NEO))
        meta = json.loads(jar.read("fabric.mod.json"))
        assert meta["id"] == MOD and meta["name"] == "MetalFX for Minecraft"
        assert meta["version"] == TARGETS["version"] and meta["environment"] == "client"
        assert meta["breaks"] == {"metalfx_vulkanmod": "*"}
        assert meta["mixins"] == [MIXINS]
        deps = meta["depends"]
        assert deps["java"] == ">=17" and "fabric-api" in deps and "fabricloader" in deps
        assert set(deps["minecraft"]) == {"=" + mc for mc in games}
        assert "vulkanmod" not in deps
        assert meta["entrypoints"] == {k: [PKG + ".FabricEntry"] for k in ("preLaunch", "client")}
        assert BASE + "FabricEntry.class" in files
    else:
        assert "fabric.mod.json" not in files
        assert b"MixinConfigs: metalfx.mixins.json" in jar.read("META-INF/MANIFEST.MF")
        assert BASE + "NeoForgeEntry.class" in files and BASE + "Forge47.class" in files
        for path, versions in ((OLD_NEO, ["1.20.1"]), (NEO, ["1.21.1", "1.21.11", *NATIVE])):
            meta = tomllib.loads(jar.read(path).decode())
            assert len(meta["mods"]) == 1
            module = meta["mods"][0]
            assert module["modId"] == MOD and module["displayName"] == "MetalFX for Minecraft"
            assert module["version"] == TARGETS["version"]
            deps = {d["modId"]: d for d in meta["dependencies"][MOD]}
            assert deps["minecraft"]["versionRange"] == ",".join("[" + v + "]" for v in versions)
            renderer = sorted(specs[v]["vulkanmod"] for v in versions if v not in NATIVE)
            assert deps["vulkanmod"]["versionRange"] == ",".join("[" + v + "]" for v in renderer)
            assert deps["minecraft"]["side"] == deps["vulkanmod"]["side"] == "CLIENT"
            if path == NEO:
                assert meta["mixins"] == [{"config": MIXINS}]
                assert deps["minecraft"]["type"] == "required"
                assert deps["vulkanmod"]["type"] == deps["iris"]["type"] == "optional"
                assert deps["metalfx_vulkanmod"]["type"] == "incompatible"
            else:
                assert deps["minecraft"]["mandatory"] and deps["vulkanmod"]["mandatory"]


def mixins(loader, mc):
    if mc in NATIVE:
        names = {"GameRendererMixin", "MinecraftMixin", "OptionsScreenMixin",
                 "NativeLibrariesBootstrapMixin", "ScreenshotMixin", "VulkanGpuTextureMixin"}
        if mc in ("26.2", "26.3"):
            names.add("SkyRendererMixin")
        if mc == "26.2":
            names.update({"VulkanBackendMixin", "VulkanConstMixin"})
            if loader == "neoforge":
                names.add("VulkanWindowMixin")
        return names
    names = {"GameRendererMixin", "RendererMixin", "OptionsScreenMixin"}
    if loader == "neoforge":
        names.update({"EarlyClientMixin", "PlatformMixin", "ExtensionsMixin"})
        if mc in {"1.20.1", "1.21.1"}:
            names.update({"SurfaceMixin", "FontTextureMixin"})
    if mc in {"1.20.2", "1.20.4", "1.20.6"}:
        names.update({"FontTextureMixin", "FrameCommands"})
    if mc == "1.20.2" or (mc == "1.21.11" and loader == "neoforge"):
        names.add("WorldTargetMixin")
    if mc == "1.21.5":
        names.add("WorldDepthMixin")
    if mc != "26.1.2":
        names.add("LevelRendererMixin")
    return names


def check_selector(path, cases):
    with tempfile.TemporaryDirectory() as work:
        sp.run(["javac", "--release", "17", "-proc:none", "-cp", path, "-d", work,
                ROOT / "tests/SelectionTest.java"], check=True)
        sp.run(["java", "-cp", os.pathsep.join([work, str(path)]), PKG + ".SelectionTest", *cases], check=True)


def verify_package(path, loader):
    specs = groups(loader)
    games = [v for spec in specs.values() for v in spec["mc"]]
    assert len(games) == len(set(games)) == (22 if loader == "fabric" else 6)
    with ZipFile(path) as jar:
        files = set(jar.namelist())
        assert len(files) == len(jar.namelist()) and jar.testzip() is None
        assert not any(n.startswith(("check/", "net/", "dev/", "assets/metalfx_vulkanmod/", "metalfx_vulkanmod-native/"))
                       or n.endswith((".jar", ".java", ".log", ".py", ".class.bak")) for n in files)
        assert {"LICENSE", "META-INF/licenses/Vulkan-Loader-LICENSE.txt",
                "META-INF/licenses/Mesa-license.rst", "META-INF/licenses/KosmicKrisp-interop.patch"} <= files
        verify_metadata(jar, loader, games)
        config = json.loads(jar.read(MIXINS))
        assert config["plugin"] == PKG + ".MixinPlugin" and config["package"] == PKG + ".mixin"
        assert config["compatibilityLevel"] == "JAVA_17" and config["required"]
        assert not config.get("client") and not config.get("mixins")
        for cls in ("Selection", "MixinPlugin", "Dispatch", "Targets", "NativeMetalFx", "LoaderInfo"):
            assert BASE + cls + ".class" in files
        cases, expected_mixins = [], set()
        for mc, spec in specs.items():
            assert spec["mc"][-1] == mc
            identifier = "v" + mc.replace(".", "")
            folder = BASE + identifier + "/"
            for name in ("MetalFxMod", "NativeMetalFx", "Options", "BundledRuntime", "Controls", "MetalFxScreen"):
                assert folder + name + ".class" in files
            for name in ("WorldPass", "Scene", "Bootstrap"):
                assert (folder + name + ".class" in files) == (mc not in NATIVE)
            assert (folder + "IrisCompatibility.class" in files) == (mc in NATIVE)
            chimera = loader == "neoforge" and mc == "1.21.1"
            assert (folder + "Chimera.class" in files) == chimera
            names = mixins(loader, mc)
            expected_mixins.update(BASE + "mixin/" + identifier + "/" + n + ".class" for n in names)
            if chimera:
                assert "META-INF/licenses/Chimera-MetalFX-Bridge-LICENSE.txt" in files
                expected_mixins.update(BASE + "mixin/" + identifier + "/Chimera" + n + "Mixin.class"
                                       for n in ("MainPass", "Targets", "LegacyFormat", "Uniform", "Embeddings"))
            for version in spec["mc"]:
                cases.append(":".join((version, spec.get("vulkanmod", ""), identifier, ",".join(sorted(names)))))
        assert expected_mixins == {n for n in files if n.startswith(BASE + "mixin/") and n.endswith(".class")
                                   and "$" not in n}
        for name in files:
            if name.endswith(".class"):
                code = jar.read(name)
                assert name.startswith(BASE) and int.from_bytes(code[6:8], "big") == 61
                assert not any(signature in code for signature in (
                    b"metalfx/legacy", b"key.metalfx_vulkanmod.", b"metalfx_vulkanmod.properties",
                    b"metalfx_vulkanmod-native/", b"libMetalFXForVulkanMod", b"/Users/", b"/metalfxvk/"))
                if any(name.startswith(f"metalfx/{folder}v{mc.replace('.', '')}/")
                       for folder in ("", "mixin/") for mc in NATIVE):
                    assert b"net/vulkanmod/" not in code, name
        assert {file for file in files if file.endswith(".dylib")} == {
            RUNTIME + name for name in ("libMinecraftMetalFx.dylib", "libvulkan.1.dylib", "libvulkan_kosmickrisp.dylib")}
        en, zh = (json.loads(jar.read(f"assets/{MOD}/lang/{lang}.json")) for lang in ("en_us", "zh_cn"))
        assert en.keys() == zh.keys() and len(en) >= 28
        assert all(MOD in key and en[key] and zh[key] and "\ufffd" not in en[key] + zh[key]
                   and en[key].count("%s") == zh[key].count("%s") for key in en)
        lines = jar.read(RUNTIME + "checksum.properties").decode().splitlines()
        assert lines[0] == "id=" + hashlib.sha256(("\n".join(lines[1:]) + "\n").encode()).hexdigest()[:24]
        native_files = dict(line.split("=", 1) for line in lines[1:])
        assert native_files.keys() == {"libMinecraftMetalFx.dylib", "libvulkan.1.dylib",
                                       "libvulkan_kosmickrisp.dylib", "icd.json"}
        bridge = jar.read(RUNTIME + "libMinecraftMetalFx.dylib")
        assert b"@rpath/libMinecraftMetalFx.dylib" in bridge and b"/Users/" not in bridge
        assert b"VULKANMOD_FORWARD_Z" in bridge
        for method in ("create", "destroy", "schedulePresent", "displayedFrames", "displayRefreshRate",
                       "setVulkanEnvironment", "composite", "generate", "copyGenerated", "rescale", "interpolate",
                       "asyncReady", "traceVulkanFrame", "submitEarlyMotion", "asyncOutputReady", "fallbackScale",
                       "vulkanFrameSubmitted"):
            assert b"Java_metalfx_NativeMetalFx_" + method.encode() in bridge
        for name, digest in native_files.items():
            assert hashlib.sha256(jar.read(RUNTIME + name)).hexdigest() == digest
    check_selector(path, cases)
    return native_files


def verify_run(directory, path, loader, version):
    """Read an isolated client run. The counters come from the mod and Metal presentation handlers."""
    assert (directory / "exit.txt").read_text().strip() == "0"
    assert (directory / "mods" / path.name).read_bytes() == path.read_bytes()
    log = (directory / "console.log").read_text()
    selected = next(mc for mc, t in groups(loader).items() if version in t["mc"])
    port = "v" + selected.replace(".", "")
    renderer = "VulkanMod" if loader == "fabric" else "VulkanMod Reforged"
    native = version in NATIVE
    backend = "native Vulkan" if native else renderer + " " + TARGETS[loader][selected]["vulkanmod"]
    assert log.count(f"MetalFX selected {port} for Minecraft {version} / {backend}") == 1
    assert (directory / ".metalfx").is_dir() and not (directory / ".metalfx_vulkanmod").exists()
    assert len(list((directory / "mods").glob("MetalFX*.jar"))) == 1
    assert "PROBE TITLE true" in log and "PROBE SETTINGS MetalFX " in log
    assert ("MetalFX initialized on native Vulkan" in log) == native
    assert ("MetalFX initialized on VulkanMod" in log) != native
    if native:
        for mod in (directory / "mods").glob("*.jar"):
            with ZipFile(mod) as other:
                assert not any(file.startswith("net/vulkanmod/") for file in other.namelist())
    assert "MetalFX Spatial " in log and "KosmicKrisp" in log
    for term in ("MetalFX disabled", "interpolation stopped", "Mixin apply failed", "Game crashed", "FATAL ERROR"):
        assert term not in log, term
    for action, button in (("frame_generation", "f7"), ("upscale", "f8")):
        assert log.count(f"PROBE KEY toggle_{action} key.keyboard.{button}") == 2
    samples = re.findall(r"PROBE WORLD (\d+) supported=true spatial=(true|false) scaled=(\d+) "
                         r"pairs=(\d+) generated=(\d+) real=(\d+)", log)
    data = {int(t): (active == "true", int(s), int(p), int(g), int(r)) for t, active, s, p, g, r in samples}
    assert sorted(data) == list(range(20, 241, 20))
    assert data[60][3] > 0 and data[240][3] > data[220][3] and data[240][4] > data[220][4]
    assert all(data[t][0] == (t not in (180, 200)) for t in range(40, 241, 20))
    assert data[120][2] == data[100][2] and data[160][2] > data[140][2]
    assert data[200][1] == data[180][1] and data[220][1] > data[200][1]
    assert len(set(re.findall(r"MetalFX Spatial (\d+x\d+ -> \d+x\d+)", log))) >= 2
    settings = (directory / "config/metalfx.properties").read_text()
    assert "frameGeneration=true" in settings and "upscale=true" in settings
    for frame in ("real", "generated"):
        if native:
            capture = directory / "screenshots" / f"game-{frame}.png"
        else:
            assert f"PROBE SNAP {frame} true" in log
            capture = directory / f"{frame}.png"
        assert capture.stat().st_size > 1024
    return data[240][1:]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build", type=Path, default=ROOT / "build/universal")
    parser.add_argument("--runs", type=Path, help='JSON map of "loader/mc" to isolated client directory')
    args = parser.parse_args()
    runs = json.loads(args.runs.read_text()) if args.runs else None
    checked = set()
    binaries = []
    for loader in ("fabric", "neoforge"):
        artifact = args.build / FILENAME.format(loader)
        binaries.append(verify_package(artifact, loader))
        print("OK", artifact.name, hashlib.sha256(artifact.read_bytes()).hexdigest(), flush=True)
        for group in groups(loader).values():
            for game in group["mc"]:
                key = f"{loader}/{game}"
                if runs is not None:
                    print(key, verify_run(args.runs.parent / runs[key], artifact, loader, game))
                checked.add(key)
    assert binaries[0] == binaries[1]
    if runs is not None:
        assert set(runs) == checked
        print("Verified", len(checked), "client sessions")


if __name__ == "__main__":
    main()
