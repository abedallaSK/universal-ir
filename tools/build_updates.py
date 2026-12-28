"""Last catalogue step: newer SmartIR files and two more Linux keymaps, added without removing any published id.

Usage: python -I tools/build_updates.py <zephyrx47/SmartIR at 282d4b1> <smartHomeHub/SmartIR at cab2eae>
           <litinoveweedle/SmartIR at cbccf9c> <Linux checkout at tag v7.3> <app/src/main/assets/catalog>

Run after build_catalog.py, build_captures.py and build_more_captures.py. SmartIR goes through build_catalog.add_smartir, then:
- a set that is already bundled gets the newer file (corrections, more models);
- a set whose codes are bundled under another id for the same brand is left out, and the published id stays;
- Schneider RC902 gets its volume and channel keys (name_rc902);
- where build_catalog keeps the zephyrx47 file and upstream's later file has at least 10 % more usable codes (more modes or
  blade positions), upstream's file is added next to it, so a saved remote keeps the table it was set up with.
Running it again changes nothing.
"""
import json
import os
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_catalog as b  # noqa: E402
import build_index  # noqa: E402

CATALOG_VERSION = 17
# Keymaps whose signals no bundled set has. The others with a complete address repeat remotes that are already here under
# another maker's name, are GPL-2.0-only, or mix several remotes in one table. Left out on purpose: rc-khamsin.c (these are
# Samsung TV codes: the kernel's NECX also covers Samsung's 4.5 ms header) and rc-imon-rsc.c (its header length is not stated).
# file -> (category, brand, models, extra brands)
KEYMAPS = {
    "rc-avermedia-rm-ks.c": ("TV_BOX", "Avermedia", ["RM-KS remote (TV tuner)"], []),
    "rc-msi-digivox-iii.c": ("TV_BOX", "MSI", ["DIGIVOX mini III (TV tuner)"], ["Reddo"]),
}


def digest(d):
    """What a file sends, and for which maker: the same for two copies of one capture."""
    return json.dumps(d.get("commands"), sort_keys=True), d.get("manufacturer", "").strip().lower()


def add_keymaps(linux, out, entries):
    rev, done = b.git_rev(linux), []
    for fname, (category, brand, models, extra) in KEYMAPS.items():
        rel = f"drivers/media/rc/keymaps/{fname}"
        spdx, proto, pending, skipped = b.parse_keymap(os.path.join(linux, rel))
        lic = {"GPL-2.0+": "GPL-2.0-or-later"}.get(spdx, spdx)
        assert lic == "GPL-2.0-or-later", f"{fname}: {spdx} cannot be combined with this app"
        assert not skipped, (fname, skipped)
        cmds = b.name_commands(pending, {})
        protocols = sorted({c["protocol"] for c in cmds})
        pid = protocols[0] if len(protocols) == 1 else "mixed"
        sid, url, lic = "kernel-" + fname[3:-2], f"{b.LINUX_URL}/blob/v7.3/{rel}", f"{lic} (Linux kernel, v7.3)"
        with open(os.path.join(out, "generated", sid + ".json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump({
                "formatVersion": 1, "id": sid, "protocolId": pid, "category": category, "brand": brand, "models": models, "commands": cmds,
                "source": {"repository": "Linux kernel v7.3", "url": url, "path": rel, "license": lic,
                           "attribution": "The Linux kernel contributors; see the file header for its author."},
                "verification": "SOURCE_DISCOVERED",
                "notes": [f"Converted from the Linux kernel keymap {rel} (v7.3, commit {rev[:12]}), RC_PROTO_{proto}. "
                          "Kernel key codes are mapped to this app's command names; unmapped keys keep their kernel name."],
            }, f, ensure_ascii=False, indent=1)
        done.append({
            "id": sid, "category": category, "brand": brand, "models": models, "asset": f"catalog/generated/{sid}.json",
            "format": "canonical", "fingerprintProtocol": pid, "sourceUrl": url, "title": f"{brand} {models[0]} (Linux kernel keymap)",
            "repository": f"Linux kernel v7.3 ({rev[:12]})", "license": lic,
            "evidence": "Scancode table from the Linux kernel keymap for this remote. Not tested by this app.", "extraBrands": extra,
        })
    return [e for e in entries if e["id"] not in {d["id"] for d in done}] + done


def name_rc902(out, entries):
    """Schneider RC902: irdb and LIRC list only what is printed on its arrow keys. On RC5 device 0 (television) commands 16/17 and
    32/33 are volume and channel, so those keys are offered under both names, and the set is filed under televisions."""
    e = next(x for x in entries if x["id"] == "more-irdb-schneider-rc902-code-0")
    path = os.path.join(os.path.dirname(os.path.abspath(out)), e["asset"])
    d = json.load(open(path, encoding="utf-8"))
    by_name = {c["name"]: c for c in d["commands"]}
    for name, label, arrow, code in (("vol_up", "Volume up", "right", 16), ("vol_down", "Volume down", "left", 17),
                                     ("ch_up", "Channel up", "up", 32), ("ch_down", "Channel down", "down", 33)):
        src = by_name[arrow]
        assert (src["protocol"], src["address"], src["command"]) == ("RC5", 0, code), src
        if name not in by_name:
            d["commands"].append({**src, "name": name, "label": label})
    note = ("Volume and channel are the arrow keys' codes, by the RC5 standard for televisions. The LIRC recording of this remote has the "
            "same codes. The TV series are the ones sellers of replacement remotes name for it. Not tested by this app.")
    models = ["RC902 (Scenaro, Screenland, Scinema)"]
    d.update(category="TELEVISION", models=models, notes=[n for n in d.get("notes", []) if n != note] + [note])
    e.update(category="TELEVISION", models=models, title=f"Schneider RC902 ({len(d['commands'])} keys)",
             evidence="One remote table from probonopd/irdb 3d8325f; probonopd/lirc-remotes e4a7580 has the same codes. " + note)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(d, f, ensure_ascii=False, indent=1)


def main(zephyr, upstream, litino, linux, out):
    cat_path = os.path.join(out, "catalog.json")
    cat = json.load(open(cat_path, encoding="utf-8"))
    entries = cat["entries"]
    assets = os.path.dirname(os.path.abspath(out))
    before = len(entries)
    known = {}
    for e in entries:
        known.setdefault(e["brand"].lower(), e["brand"])
    have = {digest(json.load(open(os.path.join(assets, e["asset"]), encoding="utf-8"))): e["id"] for e in entries if e["format"].startswith("smartir")}
    at = {e["id"]: i for i, e in enumerate(entries)}
    updated, added, kept = [], [], []
    with tempfile.TemporaryDirectory() as tmp:
        fresh, taken = [], {}
        for fork, path in (("zephyrx47", zephyr), ("upstream", upstream), ("litinoveweedle", litino)):
            b.add_smartir(fork, path, tmp, fresh, taken, [])
        # Upstream's fuller tables of files that the first repository also has.
        ids = {e["id"] for e in fresh}
        alone = []
        b.add_smartir("upstream", upstream, os.path.join(tmp, "alone"), alone, {}, [])
        for e in alone:
            old = next((x for x in fresh if x["id"] == e["id"].replace("smartir-up-", "smartir-", 1)), None)
            if e["id"] in ids or not old or old["brand"] != e["brand"]:
                continue
            src = os.path.join(tmp, "alone", e["asset"].split("/", 1)[1])
            more = b.usable_codes(json.load(open(src, encoding="utf-8")))[0]
            if more >= 1.1 * b.usable_codes(json.load(open(os.path.join(tmp, old["asset"].split("/", 1)[1]), encoding="utf-8")))[0]:
                shutil.copyfile(src, os.path.join(tmp, e["asset"].split("/", 1)[1]))
                fresh.append(e)
        for e in fresh:
            e["brand"] = known.setdefault(e["brand"].lower(), e["brand"])
            src, dest = os.path.join(tmp, e["asset"].split("/", 1)[1]), os.path.join(assets, e["asset"])
            data = json.load(open(src, encoding="utf-8"))
            if e["id"] in at:
                old = json.load(open(dest, encoding="utf-8"))
                if data == old:
                    continue
                have.pop(digest(old), None)
                have[digest(data)] = e["id"]
                entries[at[e["id"]]] = e
                updated.append(e["id"])
            else:
                if digest(data) in have:
                    kept.append(f'{e["id"]} = {have[digest(data)]}')
                    continue
                entries.append(e)
                added.append(e)
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            shutil.copyfile(src, dest)
    cat["entries"] = add_keymaps(linux, out, entries)
    name_rc902(out, cat["entries"])
    cat["version"] = CATALOG_VERSION
    assert len({e["id"] for e in cat["entries"]}) == len(cat["entries"]), "duplicate ids"
    with open(cat_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(cat, f, ensure_ascii=False, indent=2)
        f.write("\n")
    build_index.main()
    kinds = {}
    for e in added:
        kinds[e["category"]] = kinds.get(e["category"], 0) + 1
    print(f"{before} -> {len(cat['entries'])}; SmartIR added {len(added)} {kinds}, updated {len(updated)}: {updated}")
    print("already bundled under another id:", kept)
    print("\n".join(f'+ {e["id"]} {e["category"]} {e["brand"]} {e["models"]}' for e in added))


if __name__ == "__main__":
    main(*sys.argv[1:6])
