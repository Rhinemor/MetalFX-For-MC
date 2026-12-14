#!/usr/bin/env python3
"""Prepare a local Mojang-named classpath for a remapped Fabric build, or join SRG mappings."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZipFile, is_zipfile

HERE = Path(__file__).resolve().parent
MODULES = ("fabric-api-base", "fabric-key-binding-api-v1", "fabric-key-mapping-api-v1",
           "fabric-lifecycle-events-v1")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--remapper", type=Path, required=True, help="TinyRemapper fat JAR with Mapping IO")
    parser.add_argument("--client-mappings", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--intermediary", type=Path, help="Fabric intermediary-v2 JAR or Tiny v2 file")
    group.add_argument("--srg", type=Path, help="MCPConfig merged TSRG mappings for NeoForge 1.20.1")
    parser.add_argument("--client", type=Path, help="Unmodified client JAR")
    parser.add_argument("--fabric-api", type=Path)
    parser.add_argument("--vulkanmod", type=Path, help="Unmodified VulkanMod mod JAR")
    parser.add_argument("--libraries", type=Path, help="Colon-separated game libraries, Fabric Loader and mixin dependencies")
    args = parser.parse_args()
    if not args.srg and not all((args.client, args.fabric_api, args.vulkanmod, args.libraries)):
        parser.error("Fabric also needs --client, --fabric-api, --vulkanmod and --libraries")
    java = Path(os.environ["METALFX_JDK"]) / "bin/java" if "METALFX_JDK" in os.environ else "java"
    out = args.output.resolve()
    out.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(dir=out) as name:
        work = Path(name)
        mappings = args.srg or args.intermediary
        if is_zipfile(mappings):
            with ZipFile(mappings) as archive:
                mappings = work / "intermediary.tiny"
                mappings.write_bytes(archive.read("mappings/mappings.tiny"))
        merged = work / "merged.tiny"
        subprocess.run([java, "-cp", args.remapper, HERE / "Mappings.java", mappings,
                        args.client_mappings, merged], check=True)
        if args.srg:
            merged.replace(out / "srg.tiny")
            return

        def remap(source, dest, source_ns, target_ns, *classpath):
            subprocess.run([java, "-Xmx1500m", "-XX:ActiveProcessorCount=5", "-jar", args.remapper,
                            source, dest, merged, source_ns, target_ns, *classpath, "--ignoreConflicts"], check=True)

        client = work / "game-int.jar"
        remap(args.client, work / "game.jar", "official", "named")
        remap(args.client, client, "official", "intermediary")
        remap(args.vulkanmod, work / "vk.jar", "intermediary", "named", client)
        jars = ["game.jar", "vk.jar"]
        with ZipFile(args.fabric_api) as api:
            for module in MODULES:
                entries = [item for item in api.namelist() if item.startswith("META-INF/jars/" + module + "-")
                           and item.endswith(".jar")]
                if not entries:
                    continue
                if len(entries) != 1:
                    raise ValueError(f"Ambiguous Fabric API module {module}")
                input_jar = work / f"{module}-int.jar"
                input_jar.write_bytes(api.read(entries[0]))
                jars.append(f"{module}-named.jar")
                remap(input_jar, work / jars[-1], "intermediary", "named", client)
        if len(jars) < 5:
            raise ValueError("Missing Fabric API base, key binding or lifecycle module")
        cp = [args.libraries.read_text().strip(), *(str(out / jar) for jar in jars)]
        (work / "compile.cp").write_text(os.pathsep.join(cp) + "\n")
        for file in ("merged.tiny", *jars, "compile.cp"):
            (work / file).replace(out / file)


if __name__ == "__main__":
    main()
