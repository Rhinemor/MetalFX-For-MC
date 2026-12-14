#!/usr/bin/env python3
"""Extract the two pinned open-source runtime libraries from a universal release."""
import argparse
import hashlib
from pathlib import Path
from zipfile import ZipFile

FILES = {
    "libvulkan.1.dylib": "0bcd62c6b3bcba4ef7c82344da3eb058892bb00b56b75ac6a6e7c8765a208c85",
    "libvulkan_kosmickrisp.dylib": "7c6ca81e281ea5cf56a258a085bb253cbbf9c0e08f98087602f179b473f6c6da",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    with ZipFile(args.jar) as jar:
        pending = []
        for name, expected in FILES.items():
            data = jar.read("metalfx-native/macos-arm64/" + name)
            if hashlib.sha256(data).hexdigest() != expected:
                parser.error(f"Runtime version mismatch for {name}")
            target = args.output / name
            if target.exists():
                if target.read_bytes() != data:
                    parser.error(f"Refusing to overwrite a different file at {target}")
            else:
                pending.append((target, data))
    args.output.mkdir(exist_ok=True, parents=True)
    for target, data in pending:
        with target.open("xb") as file:
            file.write(data)
    print(f"Verified the pinned driver and loader in {args.output}")


if __name__ == "__main__":
    main()
