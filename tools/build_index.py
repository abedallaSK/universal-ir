"""Writes app/src/main/assets/catalog/updates.json: catalogue version + a checksum of every code file.

The app's "Update codes" button reads this file from the main branch on GitHub and downloads only the files whose checksum it
does not have, so publishing new codes needs no new APK: raise CATALOG_VERSION, rebuild the catalogue, run this, merge to main.

Usage: python -I tools/build_index.py      (build_updates.py runs it; BundledCatalogTest checks it)
"""
import hashlib
import json
import os

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets")
# Lowest versionCode that understands this catalogue. Raise it when the codes need a new protocol, format or device type;
# older apps then ask for an app update instead of downloading codes they cannot send.
MIN_APP = 13


def main():
    files = {}
    for folder, _, names in os.walk(os.path.join(ASSETS, "catalog")):
        for name in names:
            path = os.path.relpath(os.path.join(folder, name), ASSETS).replace(os.sep, "/")
            if name == "updates.json" or name.startswith("LICENSE"):
                continue
            with open(os.path.join(folder, name), "rb") as f:
                data = f.read().replace(b"\r\n", b"\n")  # as git stores it and GitHub serves it
            files[path] = hashlib.sha256(data).hexdigest()[:32]
    with open(os.path.join(ASSETS, "catalog", "catalog.json"), encoding="utf-8") as f:
        version = json.load(f)["version"]
    with open(os.path.join(ASSETS, "catalog", "updates.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"version": version, "minApp": MIN_APP, "files": dict(sorted(files.items()))}, f, indent=0)
        f.write("\n")
    print(f"updates.json: version {version}, {len(files)} files")


if __name__ == "__main__":
    main()
