#!/bin/sh
set -eu

if [ "$#" -ne 3 ] && [ "$#" -ne 5 ]; then
    printf '%s\n' 'Usage: ./build.sh <classpath.txt> <libvulkan.1.dylib> <libvulkan_kosmickrisp.dylib> [fabric|neoforge 26.2|26.3|26.4]' >&2
    exit 2
fi

project=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
metalfx_jdk=${METALFX_JDK:-$(/usr/libexec/java_home -v 25)}
python3 - "$project" "$metalfx_jdk" "$@" <<'PY'
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import tomllib

project, jdk, classpath_file, loader, driver = (Path(arg).resolve() for arg in sys.argv[1:6])
loader_id, mc = sys.argv[6:] or ["neoforge", "26.3"]
if loader_id not in ("fabric", "neoforge") or mc not in ("26.2", "26.3", "26.4"):
    raise SystemExit("Unsupported loader or Minecraft version")
for path in (classpath_file, loader, driver):
    if not path.is_file():
        raise SystemExit(f"Build input does not exist: {path}")

with (project / "resources/META-INF/neoforge.mods.toml").open("rb") as stream:
    version = tomllib.load(stream)["mods"][0]["version"]

build = project / "build"
build.mkdir(exist_ok=True)
artifact = build / f"metalfx-{loader_id}-{mc}-macos-arm64-{version}.jar"
with tempfile.TemporaryDirectory(prefix="metalfx-build-", dir=build) as temp:
    staging = Path(temp)
    classes = staging / "classes"
    runtime = staging / "metalfx-native/macos-arm64"
    classes.mkdir()
    runtime.mkdir(parents=True)
    shutil.copytree(project / "src", staging / "src")
    patch = project / "ports" / f"{mc}.patch"
    if mc != "26.3":
        subprocess.run(["patch", "-p0", "-F0", "-i", patch], cwd=staging, check=True)
    sources = sorted((staging / "src").rglob("*.java")) + sorted((project / "ports" / loader_id).glob("*.java"))
    sources += sorted((project / "ports" / mc).rglob("*.java"))
    sources += sorted((project / "ports" / loader_id / mc).glob("*.java"))
    resources = staging / "resources"
    shutil.copytree(project / "resources", resources)
    if mc == "26.2":
        mixins = resources / "metalfx.mixins.json"
        config = json.loads(mixins.read_text())
        config["client"].extend(["VulkanBackendMixin", "VulkanConstMixin"])
        if loader_id == "neoforge":
            config["client"].append("VulkanWindowMixin")
        mixins.write_text(json.dumps(config, indent=2))
    neo = resources / "META-INF/neoforge.mods.toml"
    if loader_id == "fabric":
        neo.unlink()
        fabric = (project / "ports/fabric/fabric.mod.json").read_text()
        (resources / "fabric.mod.json").write_text(fabric.replace("MC_VERSION", mc).replace("MOD_VERSION", version))
    else:
        neo.write_text(neo.read_text().replace("[26.3,26.4)", f"[{mc}]"))
    subprocess.run([jdk / "bin/javac", "-proc:none", "-cp", classpath_file.read_text().strip(),
                    "-d", classes, *sources], check=True)
    subprocess.run(["xcrun", "clang++", "-arch", "arm64", "-std=c++17", "-fobjc-arc", "-O2", "-dynamiclib",
                    "-Wall", "-Wextra", f"-I{jdk / 'include'}", f"-I{jdk / 'include/darwin'}",
                    "-framework", "Foundation", "-framework", "AppKit", "-framework", "QuartzCore",
                    "-framework", "Metal", "-framework", "MetalFX", project / "NativeMetalFx.mm",
                    "-o", runtime / "libMinecraftMetalFx.dylib"], check=True)
    shutil.copyfile(loader, runtime / "libvulkan.1.dylib")
    shutil.copyfile(driver, runtime / "libvulkan_kosmickrisp.dylib")
    (runtime / "icd.json").write_text(
        '{"file_format_version":"1.0.0","ICD":{"api_version":"1.4.0","library_path":"./libvulkan_kosmickrisp.dylib"}}\n')
    files = ("libvulkan.1.dylib", "libvulkan_kosmickrisp.dylib", "libMinecraftMetalFx.dylib", "icd.json")
    checksums = "".join(f"{name}={hashlib.sha256((runtime / name).read_bytes()).hexdigest()}\n" for name in files)
    identity = hashlib.sha256(checksums.encode("ascii")).hexdigest()[:24]
    (runtime / "checksum.properties").write_text(f"id={identity}\n" + checksums)
    jar = staging / artifact.name
    subprocess.run([jdk / "bin/jar", "--create", "--file", jar, "-C", classes, ".",
                    "-C", resources, ".", "-C", staging, "metalfx-native",
                    "-C", project, "LICENSE"], check=True)
    jar.replace(artifact)
print(artifact)
PY
