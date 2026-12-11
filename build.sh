#!/bin/sh
set -eu

if [ "$#" -ne 3 ]; then
    printf '%s\n' 'Usage: ./build.sh <classpath.txt> <libvulkan.1.dylib> <libvulkan_kosmickrisp.dylib>' >&2
    exit 2
fi

project=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
metalfx_jdk=${METALFX_JDK:-$(/usr/libexec/java_home -v 25)}
python3 - "$project" "$metalfx_jdk" "$@" <<'PY'
import hashlib
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import tomllib

project, jdk, classpath_file, loader, driver = (Path(arg).resolve() for arg in sys.argv[1:])
for path in (classpath_file, loader, driver):
    if not path.is_file():
        raise SystemExit(f"Build input does not exist: {path}")

with (project / "resources/META-INF/neoforge.mods.toml").open("rb") as stream:
    version = tomllib.load(stream)["mods"][0]["version"]

build = project / "build"
build.mkdir(exist_ok=True)
artifact = build / f"metalfx-neoforge-26.3-macos-arm64-{version}.jar"
with tempfile.TemporaryDirectory(prefix="metalfx-build-", dir=build) as temp:
    staging = Path(temp)
    classes = staging / "classes"
    runtime = staging / "metalfx-native/macos-arm64"
    classes.mkdir()
    runtime.mkdir(parents=True)
    sources = sorted((project / "src").rglob("*.java"))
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
                    "-C", project / "resources", ".", "-C", staging, "metalfx-native",
                    "-C", project, "LICENSE"], check=True)
    jar.replace(artifact)
print(artifact)
PY
