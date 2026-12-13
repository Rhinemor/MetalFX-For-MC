#!/bin/sh
set -eu

if [ "$#" -ne 4 ]; then
    printf '%s\n' 'Usage: ./build.sh <classpath-directory> <libvulkan.1.dylib> <libvulkan_kosmickrisp.dylib> <fabric|neoforge>' >&2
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

project, jdk, classpath_dir, loader, driver = (Path(arg).resolve() for arg in sys.argv[1:6])
loader_id = sys.argv[6]
if loader_id not in ("fabric", "neoforge"):
    raise SystemExit("Unsupported loader")
versions = ("26.2", "26.3", "26.4")
classpaths = {mc: classpath_dir / f"{loader_id}{mc}.txt" for mc in versions}
for path in (*classpaths.values(), loader, driver):
    if not path.is_file():
        raise SystemExit(f"Build input does not exist: {path}")

with (project / "resources/META-INF/neoforge.mods.toml").open("rb") as stream:
    version = tomllib.load(stream)["mods"][0]["version"]

build = project / "build"
build.mkdir(exist_ok=True)
artifact = build / f"MetalFXForMC-26.2-26.4-{loader_id}-{version}.jar"
with tempfile.TemporaryDirectory(prefix="metalfx-build-", dir=build) as temp:
    staging = Path(temp)
    classes = staging / "classes"
    runtime = staging / "metalfx-native/macos-arm64"
    classes.mkdir()
    runtime.mkdir(parents=True)
    resources = staging / "resources"
    shutil.copytree(project / "resources", resources)
    if loader_id == "fabric":
        (resources / "META-INF/neoforge.mods.toml").unlink()
        fabric = (project / "ports/fabric/fabric.mod.json").read_text()
        (resources / "fabric.mod.json").write_text(fabric.replace("MOD_VERSION", version))

    mixins = resources / "metalfx.mixins.json"
    config = json.loads(mixins.read_text())
    common_mixins = config["client"]
    config["client"] = []
    shared = project / "shared/metalfx"
    entry = project / "ports" / loader_id

    def compile_java(mc, sources):
        cp = classpaths[mc].read_text().strip() + ":" + str(classes)
        subprocess.run([jdk / "bin/javac", "-proc:none", "-cp", cp, "-d", classes, *sources], check=True)

    compile_java("26.3", [shared / "NativeMetalFx.java", shared / "ClientPort.java", entry / "LoaderPaths.java"])
    for mc in versions:
        port = "v" + mc.replace(".", "")
        work = staging / port
        shutil.copytree(project / "src", work / "src")
        if mc != "26.3":
            patch = project / "ports" / f"{mc}.patch"
            subprocess.run(["patch", "-p0", "-F0", "-i", patch], cwd=work, check=True)

        # Compile each port against its own game API, including the inlined F7/F8 constants.
        sources = sorted((work / "src").rglob("*.java"))
        sources += sorted((project / "ports" / mc).rglob("*.java"))
        sources += sorted((entry / mc).glob("*.java"))
        generated = work / "generated"
        generated.mkdir()
        for source in sources:
            code = source.read_text().replace("import metalfx.", f"import metalfx.{port}.")
            code = code.replace("package metalfx.mixin;", f"package metalfx.mixin.{port};")
            code = code.replace("package metalfx;", f"package metalfx.{port};\n\nimport metalfx.LoaderPaths;")
            (generated / source.name).write_text(code)
        compile_java(mc, sorted(generated.glob("*.java")))
        names = common_mixins.copy()
        if mc == "26.2":
            names.extend(["VulkanBackendMixin", "VulkanConstMixin"])
            if loader_id == "neoforge":
                names.append("VulkanWindowMixin")
        config["client"].extend(f"{port}.{name}" for name in names)

    mixins.write_text(json.dumps(config, indent=2))
    compile_java("26.3", [shared / "GameVersion.java", shared / "MixinPlugin.java",
                          shared / "Ports.java", entry / "MetalFxMod.java"])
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
