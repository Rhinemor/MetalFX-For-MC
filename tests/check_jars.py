"""Check both cross-version JARs after running build.sh for each loader."""
import hashlib
import json
from pathlib import Path
import tomllib
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
NEO = "META-INF/neoforge.mods.toml"
VERSION = tomllib.loads((ROOT / "resources" / NEO).read_text())["mods"][0]["version"]
VERSIONS = ("26.2", "26.3", "26.4")


def check(loader):
    path = ROOT / "build" / f"MetalFXForMC-26.2-26.4-{loader}-{VERSION}.jar"
    with ZipFile(path) as jar:
        files = set(jar.namelist())
        assert len(files) == len(jar.namelist()) and jar.testzip() is None
        if loader == "fabric":
            assert NEO not in files
            meta = json.loads(jar.read("fabric.mod.json"))
            assert meta["version"] == VERSION and "fabric-api" in meta["depends"]
            assert meta["depends"]["minecraft"] == ["=" + mc for mc in VERSIONS]
        else:
            assert "fabric.mod.json" not in files
            meta = tomllib.loads(jar.read(NEO).decode())
            assert meta["mods"][0]["version"] == VERSION
            dep = next(d for d in meta["dependencies"]["metalfx"] if d["modId"] == "minecraft")
            assert dep["versionRange"] == ",".join(f"[{mc}]" for mc in VERSIONS)

        config = json.loads(jar.read("metalfx.mixins.json"))
        assert config["plugin"] == "metalfx.MixinPlugin" and "metalfx/MixinPlugin.class" in files
        assert "metalfx/NativeMetalFx.class" in files
        expected = set()
        for mc in VERSIONS:
            port = "v" + mc.replace(".", "")
            for name in ("Controls", "MetalFxScreen", "NativeMetalFx"):
                assert f"metalfx/{port}/{name}.class" in files
            names = ["GameRenderer", "Minecraft", "OptionsScreen", "NativeLibrariesBootstrap",
                     "Screenshot", "VulkanGpuTexture"]
            if mc == "26.2":
                names += ["VulkanBackend", "VulkanConst"]
                if loader == "neoforge":
                    names.append("VulkanWindow")
            expected.update(f"{port}.{name}Mixin" for name in names)
        assert sorted(config["client"]) == sorted(expected)
        for name in expected:
            assert (config["package"] + "." + name).replace(".", "/") + ".class" in files

        en, zh = (json.loads(jar.read(f"assets/metalfx/lang/{lang}.json")) for lang in ("en_us", "zh_cn"))
        assert en.keys() == zh.keys() and all(en[k].count("%s") == zh[k].count("%s") for k in en)
        native = "metalfx-native/macos-arm64/"
        for line in jar.read(native + "checksum.properties").decode().splitlines()[1:]:
            name, digest = line.split("=")
            assert hashlib.sha256(jar.read(native + name)).hexdigest() == digest
    print("OK", path.name)


if __name__ == "__main__":
    for selected in ("fabric", "neoforge"):
        check(selected)
