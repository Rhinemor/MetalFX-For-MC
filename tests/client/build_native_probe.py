#!/usr/bin/env python3
"""Build a test-only smoke client for one native Vulkan game and loader."""
import argparse
import json
import os
from pathlib import Path
import subprocess as sp
from tempfile import TemporaryDirectory
from zipfile import ZipFile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--loader", choices=("fabric", "neoforge"), required=True)
parser.add_argument("--game", choices=("26.2", "26.3", "26.4"), required=True)
parser.add_argument("--classpath", type=Path, required=True)
parser.add_argument("--metalfx", type=Path, required=True)
parser.add_argument("--output", type=Path, required=True)
parser.add_argument("--memory", action="store_true", help="Build the optional macOS memory sampler")
args = parser.parse_args()
jdk = Path(os.environ.get("METALFX_JDK") or sp.check_output(
    ["/usr/libexec/java_home", "-v", "25"], text=True).strip())
source = (Path(__file__).parent / "native/Probe.java").read_text()
source = source.replace("metalfx.v263.", "metalfx.v" + args.game.replace(".", "") + ".")
if args.game == "26.2":
    source = source.replace("client.options))", "client.options, false))")
args.output.mkdir(exist_ok=True, parents=True)
with TemporaryDirectory(dir=args.output) as name:
    work = Path(name)
    src = work / "Probe.java"
    src.write_text(source)
    cp = args.classpath.read_text().strip() + os.pathsep + str(args.metalfx)
    native = Path(__file__).parent / "native"
    sp.run([jdk / "bin/javac", "-proc:none", "-cp", cp, "-d", work, src, native / "Memory.java"], check=True)
    if args.memory:
        sp.run(["xcrun", "clang++", "-arch", "arm64", "-std=c++17", "-dynamiclib", "-fobjc-arc",
                f"-I{jdk / 'include'}", f"-I{jdk / 'include/darwin'}", "-framework", "Metal",
                "-framework", "Foundation", native / "Memory.mm", "-o", args.output / "memory.dylib"], check=True)
    with ZipFile(work / "probe.jar", "w") as archive:
        archive.write(work / "check/mix/Probe.class", "check/mix/Probe.class")
        archive.write(work / "check/Memory.class", "check/Memory.class")
        archive.writestr("probe.mixins.json", json.dumps({
            "required": True, "minVersion": "0.8", "package": "check.mix", "compatibilityLevel": "JAVA_25",
            "client": ["Probe"], "injectors": {"defaultRequire": 1}
        }))
        if args.loader == "fabric":
            archive.writestr("fabric.mod.json", json.dumps({
                "schemaVersion": 1, "id": "probe", "environment": "client", "version": "1.0.0",
                "mixins": ["probe.mixins.json"]
            }))
        else:
            archive.writestr("META-INF/neoforge.mods.toml", '''modLoader="lowcodefml"
loaderVersion="*"
license="MIT"
[[mods]]
modId="probe"
version="1.0.0"
displayName="MetalFX test client"
[[mixins]]
config="probe.mixins.json"
''')
    (work / "probe.jar").replace(args.output / "probe.jar")
print(args.output / "probe.jar")
