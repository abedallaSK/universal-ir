"""Adds remotes that build_captures.py cannot read ("more-*"): newer files, raw captures, and more protocols.

Usage: python -I tools/build_more_captures.py <Flipper-IRDB checkout at 677dcea> <probonopd/irdb checkout at 3d8325f> <app/src/main/assets/catalog>

Run after build_catalog.py and build_captures.py. Three groups are read:
- Flipper-IRDB device folders: parsed signals of every protocol the app sends, and raw signals decoded by ir_decode.py;
- probonopd/irdb tables, including device types and protocols build_captures.py skips;
- Flipper-IRDB _Converted_/IR_Plus and _Converted_/Pronto (the _Converted_/CSV folder is irdb again).
As in build_captures.py only factual values (protocol, address, command) are stored; no file and no raw timing is bundled.

A remote is kept when it has a power key and at least five keys (three for fans, heaters, lights and ACs, whose remotes are
small), at least 60 % of its signals could be read, and it brings at least five signals and 25 % of its keys that the
brand's sets of the same device type do not have yet. Entries with ids "more-*" are replaced on every run.
"""
import glob
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_captures as bc  # noqa: E402
import ir_decode as ir  # noqa: E402

FLIPPER_REV, IRDB_REV = "677dcea", "3d8325f"
CATALOG_VERSION = 14
SMALL = {"FAN", "HEATER", "LIGHT", "AIR_CONDITIONER"}
FOLDERS = dict(bc.FOLDERS, ACs="AIR_CONDITIONER", Clocks="OTHER", Computers="OTHER", KVMs="OTHER", Dust_Collectors="OTHER")
OTHER_KIND = dict(bc.OTHER_KIND, Clocks="Clock", Computers="Computer", KVMs="KVM switch", Dust_Collectors="Dust collector")
SKIP_BRANDS = {b.lower() for b in bc.SKIP_BRANDS} | {"(generic)", "generic", "unknown", "universal", "various", "other", "one for all", "test", "led"}

# irdb folder names -> device type, by words (first match wins). Folders that match nothing are skipped.
KIND_WORDS = [
    ("AIR_CONDITIONER", r"air ?con"), ("PROJECTOR", r"projector|projection"),
    ("MEDIA_PLAYER", r"dvd|blu-?ray|vcr|d-vhs|laser ?disc|\bld\b|sacd|video recorder"),
    ("TV_BOX", r"\bsat\b|satel|\bdvb|cable|dvr|pvr|set ?top|stb|iptv|xsat|dreambox|hdtv (tuner|receiver)|media (pc|server|manager|center)|digital media"),
    ("LIGHT", r"light|\bled\b|\bdmx\b"), ("FAN", r"\bfan\b"), ("HEATER", r"heater|fireplace"),
    ("AUDIO", r"audio|receiver|amp|stereo|\bcd\b|cd-r|crcd|mini-?disc|\bmd\b|tape|\bdat\b|music|jukebox|radio|ipod|karaoke|boombox|sound|"
              r"speaker|subwoofer|surround|theater|volume|\bhi-?fi\b|tuner|lifestyle|av processor|wave"),
    ("TELEVISION", r"\btv\b|television|plasma|\blcd\b|hdtv|\bdtv\b|display|monitor"),
    ("OTHER", r"switch|scaler|video|camera|cam\b|microscope|lift|screen|router|bluetooth|game|console|controller|control system|walkingpad|elektro|clock"),
]
# Model-name patterns of converted files that carry no device type.
NAME_WORDS = [
    ("AIR_CONDITIONER", r"air ?cond|\bac\b|klima"), ("PROJECTOR", r"projector|beamer|proscreen|\bvpl|\bpowerlite|\bdla-|\bemp-|\belp"),
    ("MEDIA_PLAYER", r"dvd|blu-?ray|\bbdp?\b|\bbd-|vcr|\bvhs|laser ?disc|\bld[ -]|\bhr-|\brmt-[dv]|\bdvp|\bbdp|\bdmr|\bslv|\bud[pt]-"),
    ("TV_BOX", r"\bsat|dvb|receiver box|cable|\bdvr|\bpvr|\bstb|set ?top|iptv|\bhd ?box|media ?box|explorer|dreambox|\bdm ?\d{3,4}|tivo|apple ?tv|dct|dch"),
    ("LIGHT", r"\bled\b|light|rgb|lamp"), ("FAN", r"\bfan\b|ventil"), ("HEATER", r"heater|fireplace|kamin"),
    ("AUDIO", r"audio|\bav[r ]|receiver|\bamp|stereo|\bcd\b|cd player|cassette|\bmd\b|minidisc|tuner|sound|speaker|hi-?fi|\brx-|\btx-|\brc-\d+m|"
              r"preamp|pre-amp|surround|htb|\bmm-|home ?(theat|cinema)|\brm-a|\bstr|\bcdp|\baxr"),
    ("TELEVISION", r"\btv\b|television|plasma|\blcd\b|bravia|viera|aquos|\bpn_|\btc-|\bkdl|\bkv-?\d|\bbn59|\baa59|\bpfl|\d\dpf|\brm-(ed|y|gd)"),
    ("OTHER", r"switch|scaler|camera|\bcam\b|faroudja|matrix|screen"),
]
# Brands that only make one kind of device, for converted files whose names say nothing.
BRAND_KIND = {"dreambox": "TV_BOX", "technisat": "TV_BOX", "kathrein": "TV_BOX", "humax": "TV_BOX", "topfield": "TV_BOX", "strong": "TV_BOX",
              "vu+": "TV_BOX", "comag": "TV_BOX", "skymaster": "TV_BOX", "xsat": "TV_BOX", "opticum": "TV_BOX", "directv": "TV_BOX", "echostar": "TV_BOX",
              "motorola": "TV_BOX", "scientific atlanta": "TV_BOX", "general instrument": "TV_BOX", "pace": "TV_BOX", "tivo": "TV_BOX", "hughes": "TV_BOX",
              "denon": "AUDIO", "onkyo": "AUDIO", "yamaha": "AUDIO", "marantz": "AUDIO", "harman kardon": "AUDIO", "nad": "AUDIO", "rotel": "AUDIO",
              "bose": "AUDIO", "arcam": "AUDIO", "integra": "AUDIO", "kenwood": "AUDIO", "sherwood": "AUDIO", "adcom": "AUDIO", "lexicon": "AUDIO",
              "krell": "AUDIO", "parasound": "AUDIO", "cambridge audio": "AUDIO", "teac": "AUDIO", "technics": "AUDIO",
              "epson": "PROJECTOR", "optoma": "PROJECTOR", "infocus": "PROJECTOR", "runco": "PROJECTOR", "barco": "PROJECTOR", "sim2": "PROJECTOR",
              "vizio": "TELEVISION", "zenith": "TELEVISION", "loewe": "TELEVISION", "metz": "TELEVISION", "proton": "TELEVISION"}


def kind_by_words(text, table):
    t = text.replace("_", " ").lower()
    return next((k for k, rx in table if re.search(rx, t)), None)


def kind_by_keys(names):
    """Device type from the buttons alone, only when they leave little doubt."""
    raw = " ".join(names)
    if re.search(r"eject|open_close|disc_menu|top_menu|key_angle", raw) and "play" in names:
        return "MEDIA_PLAYER"
    if {"guide", "ch_up"} <= names and ({"red"} <= names or "record" in names):
        return "TV_BOX"
    if {"ch_up", "vol_up", "input"} <= names:
        return "TELEVISION"
    if re.search(r"tuner|surround|phono|_cd\b|bass|dsp", raw) and "vol_up" in names:
        return "AUDIO"
    return None


def signals(path):
    """(rows, total) of a Flipper file: rows are (name, protocol, address, command); raw signals are decoded."""
    rows, total, blk = [], 0, {}

    def flush():
        nonlocal total
        if "name" not in blk or "type" not in blk:
            return
        total += 1
        try:
            if blk["type"] == "raw":
                freq = int(blk.get("frequency", "38000"))
                got = ir.decode(blk["data"].split(), freq)
                if got:
                    rows.append((blk["name"],) + got)
                return
            p, a, c = blk["protocol"], bc.le(blk["address"]), bc.le(blk["command"])
        except (KeyError, ValueError):
            return
        if p == "NECext" and (a >> 8) == ((a & 0xFF) ^ 0xFF) and (c >> 8) == ((c & 0xFF) ^ 0xFF):
            p, a, c = "NEC", a & 0xFF, c & 0xFF
        elif p == "NEC":
            a, c = a & 0xFF, c & 0xFF
        elif p == "RC5X":
            c = (c & 0x3F) | 0x40
        elif p == "RC5" and c >= 64:
            p, c = "RC5X", (c & 0x3F) | 0x40
        if ir.fits(p, a, c):
            rows.append((blk["name"], p, a, c))
    for line in open(path, encoding="utf-8", errors="replace"):
        line = line.strip()
        if line.startswith("#") or line.startswith("name:"):
            flush()
            blk = {}
        if ":" in line and not line.startswith("#"):
            k, v = line.split(":", 1)
            blk[k.strip()] = v.strip()
    flush()
    return rows, total


def map_irdb(proto, d, s, f):
    """(protocol, address, command) for an irdb row, as IrdbCsvImporter.mapIrdb; None when it cannot be sent."""
    p = proto.strip().upper()
    if p in ("NEC", "NEC1", "NEC2"):
        return ("NEC", d, f) if s < 0 or s == d ^ 0xFF else ("NECext", d | s << 8, f | (f ^ 0xFF) << 8)
    if p in ("NECX1", "NECX2"):
        return ("Samsung32", d, f) if s < 0 or s == d else ("SamsungExt", d | s << 8, f)
    if p in ("SONY12", "SONY15", "RC6"):
        return {"SONY12": "SIRC", "SONY15": "SIRC15", "RC6": "RC6"}[p], d, f
    if p == "SONY20":
        return "SIRC20", d | max(s, 0) << 5, f
    if p == "RC5":
        return ("RC5X" if f >= 64 else "RC5"), d, f
    if p in ("JVC", "JVC{2}"):
        return "JVC", d, f
    if p == "PIONEER":
        return ("Pioneer", d, f) if s < 0 or s == d ^ 0xFF else None
    if p == "AIWA":
        return ("NEC42", d | s << 8, f) if 0 <= s < 32 else None
    if p in ("MITSUBISHI", "SHARP", "SHARP{1}", "DENON", "DENON{1}", "G.I.CABLE"):
        return {"M": "Mitsubishi", "S": "Sharp", "D": "Denon", "G": "GICable"}[p[0]], d, f
    if p in ("RCA", "RCA-38"):
        return (p.replace("-", ""), ir.rev(d, 4), ir.rev(f, 8)) if 0 <= d < 16 and 0 <= f < 256 else None
    raw = None
    if p == "PANASONIC":
        raw = (2, 32, d, s, f)
    elif p == "JVC-48":
        raw = (3, 1, d, s, f)
    elif p == "DENON-K" and 0 <= d < 16 and 0 <= s < 16 and 0 <= f < 4096:
        raw = (84, 50, d << 4, s | (f & 0xF) << 4, f >> 4)
    if raw and all(0 <= x < 256 for x in raw):
        r = ir.kaseikyo_from_bytes(list(raw) + [raw[2] ^ raw[3] ^ raw[4]])
        return ("Kaseikyo",) + r if r else None
    return None


def irdb_rows(path):
    import csv
    rows, total = [], 0
    with open(path, encoding="utf-8", errors="replace") as fh:
        for row in csv.reader(fh):
            if len(row) < 5 or row[0] == "functionname":
                continue
            total += 1
            try:
                m = map_irdb(row[-4], int(row[-3]), int(row[-2]), int(row[-1]))
            except ValueError:
                continue
            if m and ir.fits(*m):
                rows.append((",".join(row[:-4]),) + m)
    return rows, total


def norm(brand):
    return re.sub(r"[^a-z0-9+]", "", brand.lower())


def pretty(brand, known):
    """The catalogue's spelling of a brand when it has one; otherwise shouting names are title-cased."""
    b = brand.replace("_", " ").strip()
    b = bc.BRAND_NAMES.get(b, b)
    if norm(b) in known:
        return known[norm(b)]
    return " ".join(w.capitalize() if w.isupper() and len(w) > 4 else w for w in b.split())


def candidates(flipper, irdb, known):
    """(source, path, category or None, brand, model, rows, total)"""
    for folder, cat in FOLDERS.items():
        for f in sorted(glob.glob(os.path.join(flipper, folder, "**", "*.ir"), recursive=True)):
            rel = os.path.relpath(f, flipper).replace(os.sep, "/")
            parts = rel.split("/")
            if len(parts) < 3 or parts[1].lower() in SKIP_BRANDS:
                continue
            model = bc.model_of(parts[-1], parts[1])
            if folder in OTHER_KIND:
                model = f"{OTHER_KIND[folder]} · {model}"
            yield ("flipper", rel, cat, pretty(bc.brand_of(parts[1]), known), model) + signals(f)
    codes = os.path.join(irdb, "codes")
    for f in sorted(glob.glob(os.path.join(codes, "*", "*", "*.csv"))):
        rel = os.path.relpath(f, codes).replace(os.sep, "/")
        brand, kind, fname = rel.split("/")
        kind_text = re.sub(r"^Unknown_", "", kind)
        cat = bc.IRDB_TYPES.get(kind) or kind_by_words(kind_text, KIND_WORDS)
        if not cat or brand.lower() in SKIP_BRANDS:
            continue
        dev, _, sub = os.path.splitext(fname)[0].partition(",")
        code = dev if sub in ("", "-1") else f"{dev}.{sub}"
        yield ("irdb", rel, cat, pretty(brand, known), f"{kind_text} · code {code}") + irdb_rows(f)
    for sub in ("IR_Plus", "Pronto"):
        for f in sorted(glob.glob(os.path.join(flipper, "_Converted_", sub, "*", "*", "**", "*.ir"), recursive=True)):
            rel = os.path.relpath(f, flipper).replace(os.sep, "/")
            parts = rel.split("/")
            if parts[3].lower() in SKIP_BRANDS:
                continue
            brand = pretty(parts[3], known)
            model = bc.model_of(parts[-1], parts[3])
            cat = kind_by_words(model, NAME_WORDS) or BRAND_KIND.get(brand.lower())
            yield ("flipper", rel, cat, brand, model) + signals(f)


def main(flipper, irdb, out):
    cat_path = os.path.join(out, "catalog.json")
    cat = json.load(open(cat_path, encoding="utf-8"))
    entries = [e for e in cat["entries"] if not e["id"].startswith("more-")]
    known, have = {}, {}
    for e in entries:
        known.setdefault(norm(e["brand"]), e["brand"])
        p = os.path.join(os.path.dirname(out), e["asset"])
        if e["format"] == "canonical":
            sig = {(c.get("protocol"), c.get("address"), c.get("command")) for c in json.load(open(p, encoding="utf-8"))["commands"]}
        elif e["format"] == "flipper_ir":
            sig = {r[1:] for r in signals(p)[0]}
        else:
            continue
        for b in [e["brand"]] + e.get("extraBrands", []):
            have.setdefault((norm(b), e["category"]), set()).update(sig)

    ready = []
    for src, rel, kind, brand, model, rows, total in candidates(flipper, irdb, known):
        cmds, names, frames = [], set(), set()
        for raw, p, a, c in rows:
            name = (bc.light_name(raw) if kind == "LIGHT" else None) or bc.canon(raw) or ("key_" + bc.slug(raw).replace("-", "_"))
            if name == "key_" or name in names or (p, a, c) in frames:
                continue
            names.add(name)
            frames.add((p, a, c))
            label = bc.LABEL.get(name) or (name.split(":", 1)[1].replace("_", " ").title() if ":" in name else None) or bc.clean_label(raw)
            cmds.append({"name": name, "label": label, "kind": "parsed", "protocol": p, "address": a, "command": c})
        kind = kind or kind_by_keys(names)
        if not kind or not total or len(rows) < 0.6 * total or len(cmds) < (3 if kind in SMALL else 5):
            continue
        if not ({"power", "power_on"} & names or (kind == "OTHER" and len(cmds) >= 6)):
            continue
        ready.append((src, rel, kind, brand, model, cmds, frames))
    # Device folders before converted files (better names), then the fullest remotes first.
    ready.sort(key=lambda r: ("_Converted_" in r[1], -len(r[5]), r[1]))

    gen = os.path.join(out, "generated", "more")
    os.makedirs(gen, exist_ok=True)
    for old in glob.glob(os.path.join(gen, "*.json")):
        os.remove(old)
    new, ids = [], set()
    for src, rel, kind, brand, model, cmds, frames in ready:
        mine = have.setdefault((norm(brand), kind), set())
        fresh = len(frames - mine)
        if fresh < (3 if kind in SMALL else 5) or fresh < 0.25 * len(frames):
            continue
        mine |= frames
        brand = known.setdefault(norm(brand), brand)
        base = "more-" + ("irdb-" if src == "irdb" else "") + bc.slug(f"{brand}-{model}")
        sid, n = base, 2
        while sid in ids:
            sid, n = f"{base}-{n}", n + 1
        ids.add(sid)
        protos = sorted({c["protocol"] for c in cmds})
        pid = protos[0] if len(protos) == 1 else "mixed"
        quoted = rel.replace("%", "%25").replace(" ", "%20").replace("#", "%23")
        if src == "irdb":
            name, repo = f"probonopd/irdb {IRDB_REV} (codes/{rel})", f"probonopd/irdb {IRDB_REV} (values only"
            base_url, url = bc.IRDB_URL, f"{bc.IRDB_URL}/blob/{IRDB_REV}/codes/{quoted}"
        else:
            name, repo = f"Flipper-IRDB {FLIPPER_REV} ({rel})", f"Flipper-IRDB {FLIPPER_REV} (values only"
            base_url, url = bc.URL, f"{bc.URL}/blob/{FLIPPER_REV}/{quoted}"
        note = f"One remote table from {name}. Only its protocol values are used; it is not cross-checked by a second source."
        with open(os.path.join(gen, sid + ".json"), "w", encoding="utf-8", newline="\n") as fh:
            json.dump({"formatVersion": 1, "id": sid, "protocolId": pid, "category": kind, "brand": brand, "models": [model],
                       "commands": cmds, "source": {"repository": repo + ")", "url": base_url, "license": bc.LICENSE, "attribution": rel},
                       "verification": "SOURCE_DISCOVERED", "notes": [note]}, fh, ensure_ascii=False, separators=(",", ":"))
        new.append({"id": sid, "category": kind, "brand": brand, "models": [model], "asset": f"catalog/generated/more/{sid}.json",
                    "format": "canonical", "fingerprintProtocol": pid, "sourceUrl": url, "title": f"{model} ({len(cmds)} keys)",
                    "repository": repo + ", file not bundled)", "license": bc.LICENSE, "evidence": note, "extraBrands": []})
    cat["version"] = CATALOG_VERSION
    cat["entries"] = entries + new
    with open(cat_path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(cat, fh, ensure_ascii=False, indent=2)
        fh.write("\n")
    before = {norm(e["brand"]) for e in entries}
    by = {}
    for e in new:
        by[e["category"]] = by.get(e["category"], 0) + 1
    print(len(new), "remotes", dict(sorted(by.items())), "| new brands", len({norm(e["brand"]) for e in new} - before))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], sys.argv[3])
