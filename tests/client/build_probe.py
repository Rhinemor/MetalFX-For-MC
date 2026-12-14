#!/usr/bin/env python3
"""Build a separate, opt-in 1.20.1 test mod. Never include it in the distribution."""
import argparse
import json
import os
from pathlib import Path
import subprocess as sp
from tempfile import TemporaryDirectory
from zipfile import ZipFile

here = Path(__file__).resolve().parent
src = here / "probe1201"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--loader", choices=("fabric", "neoforge"), required=True)
parser.add_argument("--classpath", type=Path, required=True)
parser.add_argument("--metalfx", type=Path, required=True)
parser.add_argument("--vulkanmod", type=Path, required=True)
parser.add_argument("--mappings", type=Path, required=True)
parser.add_argument("--remapper", type=Path, required=True)
parser.add_argument("--output", type=Path, default=here.parents[1] / "build/probe1201")
args = parser.parse_args()
neo = args.loader == "neoforge"
jdk = Path(os.environ.get("METALFX_JDK") or sp.check_output(["/usr/libexec/java_home", "-v", "25"], text=True).strip())
out = args.output.resolve()
out.mkdir(parents=True, exist_ok=True)
with TemporaryDirectory(dir=out) as name:
    work = Path(name)
    cp = args.classpath.read_text().strip().split(os.pathsep) + [str(args.metalfx), str(args.vulkanmod)]
    with ZipFile(args.vulkanmod) as renderer:
        for lib in renderer.namelist():
            if "/lwjgl-vulkan-" in lib and lib.endswith(".jar") and "natives" not in lib:
                (work / "vulkan.jar").write_bytes(renderer.read(lib))
                cp.append(str(work / "vulkan.jar"))
    cp = list(dict.fromkeys(cp))
    other = []
    if neo:
        source = (src / "Inspect.java").read_text().replace(
            "Renderer.getInstance().getSwapChain()", "net.vulkanmod.vulkan.Vulkan.getSwapChain()")
        (work / "Inspect.java").write_text(source)
        (work / "Entry.java").write_text(
            'package check; @net.minecraftforge.fml.common.Mod("probe") public final class Entry {}\n')
        other.append(work / "Entry.java")
    sources = [src / (n + ".java") for n in ("Probe", "Snap", "GlyphCheck", "FontTrace")]
    sources.append((work if neo else src) / "Inspect.java")
    sp.run([jdk / "bin/javac", "--release", "17", "-proc:none", "-cp", os.pathsep.join(cp),
            "-d", work, *sources, *other], check=True)
    sp.run(["xcrun", "clang++", "-arch", "arm64", "-std=c++17", "-fobjc-arc", "-dynamiclib",
            "-install_name", "@rpath/snap.dylib", "-framework", "AppKit", "-framework", "Metal",
            "-framework", "Foundation", f"-I{jdk / 'include'}", f"-I{jdk / 'include/darwin'}",
            src / "Snap.mm", "-o", work / "snap.dylib"], check=True)
    with ZipFile(work / "probe-named.jar", "w") as archive:
        for java in sorted((work / "check").rglob("*.class")):
            archive.write(java, java.relative_to(work))
        archive.writestr("probe.mixins.json", json.dumps({
            "required": True, "minVersion": "0.8", "package": "check.mix", "compatibilityLevel": "JAVA_17",
            "client": ["Probe", "Inspect", "GlyphCheck", "FontTrace"], "injectors": {"defaultRequire": 1}
        }))
        if neo:
            archive.writestr("pack.mcmeta", json.dumps({"pack": {"pack_format": 15, "description": "Smoke client"}}))
            archive.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMixinConfigs: probe.mixins.json\n\n")
            archive.writestr("META-INF/mods.toml", '''modLoader="javafml"
loaderVersion="[47,)"
license="MIT"
[[mods]]
modId="probe"
version="1.0.0"
displayName="MetalFX test client"
''')
        else:
            archive.writestr("fabric.mod.json", json.dumps({
                "schemaVersion": 1, "id": "probe", "environment": "client", "version": "1.0.0",
                "mixins": ["probe.mixins.json"]
            }))
    sp.run([jdk / "bin/java", "-XX:ActiveProcessorCount=4", "-jar", args.remapper, work / "probe-named.jar",
            work / "probe.jar", args.mappings, "named", "srg" if neo else "intermediary",
            *cp, "--mixin", "--ignoreConflicts"], check=True)
    for filename in ("probe.jar", "snap.dylib"):
        (work / filename).replace(out / filename)
print(out)
