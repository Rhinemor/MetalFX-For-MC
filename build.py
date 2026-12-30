#!/usr/bin/env python3
"""Build a universal MetalFX for Minecraft client JAR per loader."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess as sp
import tempfile
import tomllib
from zipfile import ZipFile, ZIP_DEFLATED, ZipInfo

from tools.adapters import adapt, collect, relocate

ROOT = Path(__file__).resolve().parent
PORTS = ROOT / "ports"
SHARED = ROOT / "shared/metalfx"
TARGETS = tomllib.loads((ROOT / "targets.toml").read_text())
MOD = "metalfx"
PKG = "metalfx"
NAME = "MetalFX for Minecraft"
MIXINS = MOD + ".mixins.json"
BRIDGE = "libMinecraftMetalFx.dylib"
RUNTIME = MOD + "-native/macos-arm64"
VERSION = TARGETS["version"]
NATIVE = TARGETS["native"]


def groups(loader):
    result = {v: {"mc": [v], "java": 25} for v in NATIVE}
    if result.keys() & TARGETS[loader].keys():
        raise ValueError(f"Conflicting renderer groups for {loader}")
    result.update(TARGETS[loader])
    return result


def port(mc):
    return "v" + mc.replace(".", "")


def jar_name(loader):
    return f"MetalFXForMC-universal-{loader}-{VERSION}.jar"


def native(runtime, binaries, jdk):
    runtime.mkdir(parents=True)
    sp.run(["xcrun", "clang++", "-arch", "arm64", "-std=c++17", "-fobjc-arc", "-O2",
            "-dynamiclib", "-install_name", "@rpath/" + BRIDGE, "-Wall", "-Wextra",
            f"-I{jdk / 'include'}", f"-I{jdk / 'include/darwin'}",
            "-framework", "Foundation", "-framework", "AppKit", "-framework", "QuartzCore",
            "-framework", "Metal", "-framework", "MetalFX",
            ROOT / "NativeMetalFx.mm", "-o", runtime / BRIDGE], check=True)
    for name in ("libvulkan.1.dylib", "libvulkan_kosmickrisp.dylib"):
        shutil.copyfile(binaries / name, runtime / name)
    (runtime / "icd.json").write_text('{"file_format_version":"1.0.0","ICD":{"api_version":"1.4.0",'
                                      '"library_path":"./libvulkan_kosmickrisp.dylib"}}\n')
    checksums = "".join(f"{p.name}={hashlib.sha256(p.read_bytes()).hexdigest()}\n"
                        for p in sorted(runtime.iterdir()))
    identity = hashlib.sha256(checksums.encode("ascii")).hexdigest()[:24]
    (runtime / "checksum.properties").write_text(f"id={identity}\n" + checksums)


def write_json(path, data):
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n")


def neo_metadata(versions, old):
    def ranges(items):
        return ",".join(f"[{v}]" for v in items)

    header = f'''modLoader="javafml"
loaderVersion="[{'47' if old else '4'},)"
license="MIT; bundled native components have separate notices"
[[mods]]
modId="{MOD}"
version="{VERSION}"
displayName="{NAME}"
description="MetalFX upscaling and frame generation on Apple Silicon using native Vulkan or VulkanMod Reforged."
'''
    if not old:
        header += f'[[mixins]]\nconfig="{MIXINS}"\n'
    required = "mandatory=true" if old else 'type="required"'
    # NeoForge 47 serves 1.20.1 only, so its dependency can be mandatory.
    # Modern FML also serves the native games. Selection checks the exact pair.
    specs = TARGETS["neoforge"]
    renderers = sorted(specs[v]["vulkanmod"] for v in versions if v in specs)
    links = [("minecraft", ranges(versions), "NONE", required),
             ("vulkanmod", ranges(renderers), "AFTER", required if old else 'type="optional"')]
    if not old:
        links.extend([("iris", "*", "AFTER", 'type="optional"'),
                      ("metalfx_vulkanmod", "[0,)", "NONE", 'type="incompatible"')])
    for dependency, allowed, ordering, constraint in links:
        header += f'''[[dependencies.{MOD}]]
modId="{dependency}"
{constraint}
versionRange="{allowed}"
ordering="{ordering}"
side="CLIENT"
'''
    return header


def metadata(stage, loader):
    specs = groups(loader)
    fabric = loader == "fabric"
    games = [v for spec in specs.values() for v in spec["mc"]]
    if len(set(games)) != len(games):
        raise ValueError(f"Overlapping Minecraft groups in {loader}")
    (stage / "META-INF").mkdir(exist_ok=True)
    manifest = "Manifest-Version: 1.0\r\n"
    if fabric:
        entry = PKG + ".FabricEntry"
        write_json(stage / "fabric.mod.json", {
            "schemaVersion": 1, "id": MOD, "version": VERSION, "name": NAME, "license": "MIT",
            "environment": "client",
            "description": "MetalFX upscaling and frame generation on Apple Silicon using native Vulkan or VulkanMod.",
            "entrypoints": {"preLaunch": [entry], "client": [entry]},
            "mixins": [MIXINS],
            "depends": {"fabricloader": ">=0.19.5", "fabric-api": "*", "java": ">=17",
                        "minecraft": ["=" + mc for mc in games]},
            "breaks": {"metalfx_vulkanmod": "*"}
        })
    else:
        # FML 47 reads mods.toml and the manifest. Current FML uses neoforge.mods.toml.
        manifest += "MixinConfigs: " + MIXINS + "\r\n"
        write_json(stage / "pack.mcmeta", {"pack": {"pack_format": 15, "description": NAME}})
        (stage / "META-INF/mods.toml").write_text(neo_metadata(["1.20.1"], True))
        current = sorted((mc for mc in games if mc != "1.20.1"), key=lambda s: tuple(map(int, s.split("."))))
        (stage / "META-INF/neoforge.mods.toml").write_text(neo_metadata(current, False))
    (stage / "META-INF/MANIFEST.MF").write_bytes((manifest + "\r\n").encode())
    write_json(stage / MIXINS, {
        "required": True, "minVersion": "0.8", "package": PKG + ".mixin",
        "compatibilityLevel": "JAVA_17", "plugin": PKG + ".MixinPlugin",
        "injectors": {"defaultRequire": 1}
    })


def compile_java(jdk, output, cp, sources):
    # FML 47 scans every class even if that adapter will never be initialized.
    # Compile against each real game API but use a common Java 17 class format.
    sp.run([jdk / "bin/javac", "--release", "17", "-proc:none", "-encoding", "UTF-8",
            "-cp", os.pathsep.join(map(str, cp)), "-d", output, *sources], check=True)


def classpath(source, temp, loader, mc, spec):
    if mc in NATIVE:
        if "vulkanmod" in source:
            raise ValueError(f"Native Minecraft {mc} must build without VulkanMod")
        return source["classpath"].read_text().strip().split(os.pathsep)
    renderer = source["vulkanmod"]
    cp = source["classpath"].read_text().strip().split(os.pathsep) + [str(renderer)]
    if loader == "neoforge" and mc == "1.21.1":
        # Reforged and Chimera both wrap Vulkan calls. Use the same
        # MixinExtras that FML loads from NeoForge, only at compile time.
        for path in cp:
            if not Path(path).match("neoforge-*-universal.jar"):
                continue
            with ZipFile(path) as neo:
                for name in neo.namelist():
                    if name.startswith("META-INF/jarjar/mixinextras-neoforge-") and name.endswith(".jar"):
                        extra = temp / Path(name).name
                        extra.write_bytes(neo.read(name))
                        cp.append(str(extra))
            break
    with ZipFile(renderer) as jar:
        if loader == "fabric":
            module = json.loads(jar.read("fabric.mod.json"))
            matching = module["id"] == "vulkanmod" and module["version"] == spec["vulkanmod"]
        else:
            meta = "META-INF/mods.toml" if mc == "1.20.1" else "META-INF/neoforge.mods.toml"
            mods = tomllib.loads(jar.read(meta).decode())["mods"]
            matching = any(mod["modId"] == "vulkanmod" and mod["version"] == spec["vulkanmod"]
                           for mod in mods)
        if not matching:
            raise ValueError(f"{renderer} does not match {loader} {mc} and renderer {spec['vulkanmod']}")
        for lib in jar.namelist():
            if lib.startswith(("META-INF/jars/lwjgl-vulkan-", "META-INF/jarjar/lwjgl-vulkan-")) and "natives" not in lib:
                path = temp / Path(lib).name
                path.write_bytes(jar.read(lib))
                cp.append(str(path))
    return list(dict.fromkeys(cp))


def build_port(jdk, temp, stage, loader, mc, spec, source, remapper):
    identifier = port(mc)
    renderer = spec.get("vulkanmod", "native Vulkan")
    print(f"Compiling {loader} {', '.join(spec['mc'])} with {renderer} ({identifier})")
    work = temp / identifier
    work.mkdir()
    cp = classpath(source, work, loader, mc, spec)
    if mc in NATIVE:
        # Apply the game API differences before relocating the source package.
        shutil.copytree(ROOT / "src", work / "src")
        if mc != "26.3":
            sp.run(["patch", "-p0", "-F0", "-i", PORTS / f"{mc}.patch"], cwd=work, check=True)
        files = sorted((work / "src").rglob("*.java")) + sorted((PORTS / mc).rglob("*.java"))
        files += sorted((PORTS / loader / mc).glob("*.java"))
        files += [PORTS / loader / name for name in ("LoaderPaths.java", "MetalFxMod.java")]
    else:
        files = collect(mc, loader, spec["java"])
        if loader == "neoforge" and mc == "1.21.1":
            # Only this renderer delegates the main pass to Chimera.
            index = files.index(ROOT / "adapters/common/NativeMetalFx.java")
            patched = work / "src/NativeMetalFx.java"
            patched.parent.mkdir()
            shutil.copyfile(files[index], patched)
            sp.run(["patch", "-p0", "-F0", "-i", ROOT / "adapters/neo1211/NativeMetalFx.patch"],
                   cwd=patched.parent, check=True)
            files[index] = patched
    mixins = sorted(f.stem for f in files if f.parent.name == "mixin" or f.stem.endswith("Mixin"))
    for file in files:
        out = work / file.name
        if out.exists():
            raise ValueError(f"Duplicate source {file}")
        out.write_text(relocate(file.read_text(), identifier) if mc in NATIVE
                       else adapt(file, mc, loader, identifier))
    classes = work / "classes"
    compile_java(jdk, classes, [stage, *cp], sorted(work.glob("*.java")))
    if (loader == "fabric" and spec["java"] < 25) or (loader == "neoforge" and mc == "1.20.1"):
        named, output = work / "named.jar", work / "runtime.jar"
        sp.run([jdk / "bin/jar", "--create", "--file", named, "-C", classes, "."], check=True)
        # Different SRG overrides can supply different debug parameter names
        # for the same method. Keep the compiler's names and map only symbols.
        flags = ["--skipLocalVariableMapping"] if loader == "neoforge" else []
        sp.run([jdk / "bin/java", "-XX:ActiveProcessorCount=5", "-jar", remapper, named, output,
                source["mappings"], "named", "intermediary" if loader == "fabric" else "srg",
                *cp, "--mixin", "--ignoreConflicts", *flags], check=True)
        with ZipFile(output) as jar:
            contents = {p: jar.read(p) for p in jar.namelist() if p.endswith(".class")}
    else:
        contents = {p.relative_to(classes).as_posix(): p.read_bytes() for p in classes.rglob("*.class")}
    for path, data in contents.items():
        root = PKG.replace(".", "/") + "/"
        if not path.startswith((root + identifier + "/", root + "mixin/" + identifier + "/")) or (stage / path).exists():
            raise ValueError(f"Unexpected or duplicate class {path}")
        target = stage / path
        target.parent.mkdir(exist_ok=True, parents=True)
        target.write_bytes(data)
    return mixins, cp


def emit_dispatch(temp, loader, mixins):
    specs = groups(loader)
    fabric = loader == "fabric"
    renderer = "VulkanMod" if fabric else "VulkanMod Reforged"
    header = f"package {PKG};\n\n"
    code = header + 'import java.util.List;\n\nfinal class Targets {\n'
    code += f'    static final String RENDERER = "{renderer}";\n'
    code += '    static Selection forGame(String version) {\n        return switch (version) {\n'
    for mc, spec in specs.items():
        games = ", ".join(map(json.dumps, spec["mc"]))
        names = ", ".join(map(json.dumps, mixins[mc]))
        code += f'            case {games} -> new Selection("{port(mc)}", {json.dumps(spec.get("vulkanmod"))}, List.of({names}));\n'
    code += '''            default -> throw new IllegalStateException("Unsupported Minecraft version " + version);
        };
    }
}
'''
    (temp / "Targets.java").write_text(code)
    code = header + "final class Dispatch {\n"
    if fabric:
        methods = [("configure(String port)", "{pkg}.Bootstrap.configure()"),
                   ("initialize(String port)", "new {pkg}.MetalFxMod().onInitializeClient()")]
    else:
        methods = [("initialize(String port, net.neoforged.fml.ModContainer container)",
                    "new {pkg}.MetalFxMod(container)")]
    for method, call in methods:
        code += "    static void " + method + " {\n        switch (port) {\n"
        for mc in specs:
            if method.startswith("configure") and mc in NATIVE:
                continue
            if not fabric and mc == "1.20.1":
                continue
            invocation = call.format(pkg=f"{PKG}.{port(mc)}")
            code += f'            case "{port(mc)}" -> {invocation};\n'
        code += '''            default -> throw new IllegalStateException("Unknown adapter " + port);
        }
    }
'''
    (temp / "Dispatch.java").write_text(code + "}\n")


def build(args, jdk, temp, loader, inputs):
    work = temp / loader
    stage = work / "stage"
    shutil.copytree(ROOT / "resources", stage)
    shutil.copyfile(ROOT / "LICENSE", stage / "LICENSE")
    metadata(stage, loader)
    bridge = SHARED / "NativeMetalFx.java"
    compile_java(jdk, stage, [], [bridge])
    mixins, cps = {}, {}
    for mc, spec in groups(loader).items():
        mixins[mc], cps[mc] = build_port(jdk, work, stage, loader, mc, spec,
                                         inputs[loader][mc], args.remapper)
    emit_dispatch(work, loader, mixins)
    if loader == "neoforge":
        compile_java(jdk, stage, cps["1.20.1"], [PORTS / "forge47/Forge47.java"])
    shared = [p for p in sorted(SHARED.glob("*.java")) if p != bridge]
    shared += [PORTS / loader / "LoaderInfo.java", PORTS / loader / ("FabricEntry.java" if loader == "fabric"
                                                                  else "NeoForgeEntry.java"),
               work / "Targets.java", work / "Dispatch.java"]
    compile_java(jdk, stage, [stage, *cps["1.21.1"]], shared)
    shutil.copytree(temp / "runtime", stage / RUNTIME)
    artifact = work / jar_name(loader)
    with ZipFile(artifact, "w") as archive:
        manifest = stage / "META-INF/MANIFEST.MF"
        for file in [manifest, *sorted(stage.rglob("*"))]:
            if file == manifest and archive.namelist():
                continue
            name = file.relative_to(stage).as_posix()
            if file.is_dir():
                archive.writestr(ZipInfo(name + "/"), b"")
            else:
                archive.writestr(ZipInfo(name), file.read_bytes(), compress_type=ZIP_DEFLATED, compresslevel=9)
    return artifact


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inputs", type=Path, required=True, help="Local classpath and renderer map (JSON)")
    parser.add_argument("--runtime", type=Path, required=True, help="Patched KosmicKrisp and Vulkan loader directory")
    parser.add_argument("--remapper", type=Path, required=True, help="TinyRemapper fat JAR")
    parser.add_argument("--loader", choices=("fabric", "neoforge", "both"), default="both")
    parser.add_argument("--output", type=Path, default=ROOT / "build/universal")
    args = parser.parse_args()
    jdk = Path(os.environ.get("METALFX_JDK") or sp.check_output(
        ["/usr/libexec/java_home", "-v", "25"], text=True).strip())
    inputs = json.loads(args.inputs.read_text())
    for group in inputs.values():
        for entry in group.values():
            for key, path in entry.items():
                entry[key] = (args.inputs.parent / path).resolve()
    args.output.mkdir(exist_ok=True, parents=True)
    loaders = ("neoforge", "fabric") if args.loader == "both" else (args.loader,)
    with tempfile.TemporaryDirectory(prefix="universal-", dir=args.output) as name:
        work = Path(name)
        native(work / "runtime", args.runtime, jdk)
        for loader in loaders:
            artifact = build(args, jdk, work, loader, inputs)
            print(artifact.replace(args.output / artifact.name))


if __name__ == "__main__":
    main()
