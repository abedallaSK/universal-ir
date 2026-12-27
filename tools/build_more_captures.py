"""Adds remotes that build_captures.py cannot read ("more-*"): newer files, raw captures, and more protocols.

Usage: python -I tools/build_more_captures.py <Flipper-IRDB checkout at 677dcea> <probonopd/irdb checkout at 3d8325f>
           <probonopd/lirc-remotes checkout at e4a7580> <bengtmartensson/GirrLib checkout at 9c1ddcf> <app/src/main/assets/catalog>

Run after build_catalog.py and build_captures.py. Five groups are read:
- Flipper-IRDB device folders: parsed signals of every protocol the app sends, and raw signals decoded by ir_decode.py;
- probonopd/irdb tables, including device types and protocols build_captures.py skips, and the LIRC-derived "Unknown_<remote>"
  tables, whose folder names only the remote: their device type is worked out from the name, the buttons or the brand;
- Flipper-IRDB _Converted_/IR_Plus and _Converted_/Pronto (the _Converted_/CSV folder is irdb again);
- probonopd/lirc-remotes: the LIRC remotes database (sourceforge.net/p/lirc-remotes) with every key decoded to protocol values;
- GirrLib (public domain).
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

FLIPPER_REV, IRDB_REV, LIRC_REV, GIRR_REV = "677dcea", "3d8325f", "e4a7580", "9c1ddcf"
LIRC_URL, GIRR_URL = "https://github.com/probonopd/lirc-remotes", "https://github.com/bengtmartensson/GirrLib"
CATALOG_VERSION = 15
SMALL = {"FAN", "HEATER", "LIGHT", "AIR_CONDITIONER"}
FOLDERS = dict(bc.FOLDERS, ACs="AIR_CONDITIONER", Clocks="OTHER", Computers="OTHER", KVMs="OTHER", Dust_Collectors="OTHER")
OTHER_KIND = dict(bc.OTHER_KIND, Clocks="Clock", Computers="Computer", KVMs="KVM switch", Dust_Collectors="Dust collector")
SKIP_BRANDS = {b.lower() for b in bc.SKIP_BRANDS} | {"(generic)", "generic", "unknown", "universal", "various", "other", "one for all", "test", "led",
                                                        "animax"}  # decoded as Kathrein, but recorded with another header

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


# LIRC-derived remotes whose type the general rules can't tell, or would get wrong: checked by hand against their buttons.
REMOTE_KIND = {"schneider/rc202": "TELEVISION",  # teletext keys, picture, AV
               "schneider/fb2000": "TELEVISION",  # RC5 device 0 (TV) with playback keys on device 5 (VCR)
               "schneider/rc-193": "MEDIA_PLAYER",  # angle, zoom, subtitle plus radio band and tuning
               "schneider/rc-116": "AUDIO", "schneider/rc-114": "AUDIO", "schneider/festival2000": "AUDIO", "schneider/music-center": "AUDIO",
               "schneider/svc568rc": "MEDIA_PLAYER", "schneider/rc206": "TELEVISION",
               "panasonic/tx-28ck2f": "TELEVISION",
               "schneider/rc901": "TV_BOX", "schneider/rc902": "TV_BOX"}  # EPG, radio, record, live


def plain_name(raw):
    """LIRC key names without KEY_, and with the direction a "+", "-", "<" or ">" stands for spelled out."""
    if bc.canon(raw):
        return raw
    n = re.sub(r"^(X_)?KEY_", "", raw)
    if re.fullmatch(r"on_?of+", n, re.I):
        return "power"
    m = re.fullmatch(r"(.*?[A-Za-z0-9])[ _]*([+\-<>])", n)
    return f"{m.group(1)} {'up' if m.group(2) in '+>' else 'down'}" if m else n


def kind_of_unknown(brand, model, raw_names, names, brand_kinds, by_signals):
    """Device type of an irdb "Unknown_<model>" table, or None when nothing points to one."""
    fixed = REMOTE_KIND.get(f"{brand}/{model}".lower()) or kind_by_words(model, NAME_WORDS) or BRAND_KIND.get(brand.lower())
    # Another remote of the brand sends the same signals: the strongest hint there is.
    fixed = fixed or by_signals
    if fixed:
        return fixed
    raw = " ".join(raw_names).lower()
    has = lambda rx: re.search(rx, raw) is not None  # noqa: E731
    channels, volume, play = "ch_up" in names, "vol_up" in names, "play" in names
    if has(r"angle|eject|open|title|disc"):
        return "MEDIA_PLAYER" if play else None
    if has(r"epg|guide|\bsat|radio|favou?rite|key_list|pvr|timeshift") and (channels or has(r"key_red|\bred\b")):
        return "TV_BOX"
    if has(r"reveal|videotext|teletext|key_text|\bvt\b|\bmix\b|\bhold\b") or (channels and volume and not play):
        return "TELEVISION"
    if has(r"tuner|phono|bass|dsp|surround|tape|\bcd\b|band") and volume:
        return "AUDIO"
    if len(brand_kinds) == 1:
        return next(iter(brand_kinds))
    if play and volume and not channels:
        return "MEDIA_PLAYER"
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


# irdb / DecodeIR names whose device and function are stored unchanged.
SIMPLE = {"RECS80": "RECS80", "VELLEMAN": "Velleman", "THOMSON": "Thomson", "PROTON": "Proton", "PANASONIC_OLD": "PanasonicOld", "EMERSON": "Emerson",
          "SCATL-6": "ScAtl6", "AKAI": "Akai", "DIRECTV": "DirecTV", "NOKIA12": "Nokia12", "BLAUPUNKT": "Blaupunkt", "BLAUPUNKT{BODY}": "Blaupunkt",
          "KONKA": "Konka", "KATHREIN": "Kathrein", "DGTEC": "Dgtec"}


def map_irdb(proto, d, s, f):
    """(protocol, address, command) for an irdb row, as IrdbCsvImporter.mapIrdb; None when it cannot be sent."""
    p = proto.strip().upper()
    if p in ("NEC", "NEC1", "NEC2"):
        return ("NEC", d, f) if s < 0 or s == d ^ 0xFF else ("NECext", d | s << 8, f | (f ^ 0xFF) << 8)
    if p in ("NECX", "NECX1", "NECX2"):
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
    if p in ("MITSUBISHI", "SHARP", "SHARP{1}", "SHARP{2}", "DENON", "DENON{1}", "DENON{2}", "G.I.CABLE", "G.I. CABLE{1}"):
        return {"M": "Mitsubishi", "S": "Sharp", "D": "Denon", "G": "GICable"}[p[0]], d, f
    if p in SIMPLE:
        return SIMPLE[p], d, f
    if p == "DISH_NETWORK" and 0 <= d < 32 and s < 32:
        return "Dish", d | max(s, 0) << 5, f
    if p == "FUJITSU":
        return "Fujitsu56", d | (d if s < 0 else s) << 8, f
    if p == "ZENITH" and 5 <= d <= 8 and s in (0, 1) and f < 1 << d:
        return "Zenith", d - 5 | s << 2, f
    if p == "MCE" and 0 <= d < 128 and s >= 0:
        return "MCE", d | s << 7, f
    if p == "RC6-6-20" and 0 <= d < 256 and s >= 0:
        return "RC6-6-20", d | s << 8, f
    if p in ("REPLAY", "NOKIA", "XMP-1", "XMP") and 0 <= d < 256 and s >= 0:
        return {"R": "Replay", "N": "Nokia24", "X": "XMP"}[p[0]], d | s << 8, f
    if p == "SAMSUNG20" and 0 <= d < 64 and s >= 0:
        return "Samsung20", d | s << 6, f
    if p == "CANALSAT" and 0 <= d < 128 and s >= 0:
        return "CanalSat", d | s << 7, f
    if p == "THOMSON7" and 0 <= d < 16 and 0 <= f < 128:
        return "Thomson", d | (f & 1) << 4, f >> 1
    if p == "F12" and 0 <= d < 8 and s in (0, 1) and 0 <= f < 256:  # the 12-bit fan code with other bit names
        return "Symphony", ir.rev(d, 3) << 1 | s, ir.rev(f, 8)
    m = re.fullmatch(r"TIVO UNIT=(\d+)", p)
    if m and s >= 0 and 0 <= f < 256:  # NEC timing; the last byte holds the unit and half of the inverted command
        return "NECext", d | s << 8, f | (int(m.group(1)) | ((f ^ 0xFF) >> 4) << 4) << 8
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


def pronto_timings(ccf):
    """(timings, carrier) of a learned Pronto code: its first sequence, or the repeat when there is none."""
    w = [int(x, 16) for x in ccf.split()]
    if len(w) < 8 or w[0] != 0 or not w[1]:
        return None, 0
    unit = w[1] * 0.241246
    body = w[4:4 + 2 * (w[2] or w[3])]
    return [round(x * unit) for x in body], round(1_000_000 / unit)


def lirc_remotes(path):
    """[(name, rows, total)] of a lirc2xml file. Read with patterns: about 230 files are not well-formed XML."""
    import html
    text = open(path, encoding="utf-8", errors="replace").read()
    for m in re.finditer(r'<remote name="([^"]*)">(.*?)(?=<remote name=|\Z)', text, re.S):
        rows, codes = [], re.findall(r'<code name="([^"]*)"[^>]*>(.*?)</code>', m.group(2), re.S)
        for name, body in codes:
            got = []
            for d in re.finditer(r'<decoding protocol="([^"]*)" device="(-?\d+)" subdevice="(-?\d+)" obc="(-?\d+)"', body):
                v = map_irdb(d.group(1), int(d.group(2)), int(d.group(3)), int(d.group(4)))
                if v and ir.fits(*v):
                    got.append(v)
            if not got:
                c = re.search(r"<ccf>([0-9a-fA-F\s]+)</ccf>", body)
                t, freq = pronto_timings(c.group(1)) if c else (None, 0)
                v = ir.decode(t, freq) if t else None
                got = [v] if v else []
            if len(set(got)) == 1:
                rows.append((html.unescape(name),) + got[0])
        yield html.unescape(m.group(1)), rows, len(codes)


GIRR_CLASS = {"tv": "TELEVISION", "projector": "PROJECTOR", "bluray": "MEDIA_PLAYER", "ultra bluray": "MEDIA_PLAYER", "dvd": "MEDIA_PLAYER", "vcr": "MEDIA_PLAYER",
              "ld": "MEDIA_PLAYER", "laserdisk": "MEDIA_PLAYER", "sat": "TV_BOX", "cable": "TV_BOX", "stb": "TV_BOX", "streamer": "TV_BOX", "video streamer": "TV_BOX",
              "media player": "TV_BOX", "media streamer": "TV_BOX", "mediacenter": "TV_BOX", "light": "LIGHT", "hvac": "AIR_CONDITIONER"}


def girr_remotes(path):
    """[(brand, model, category, rows, total)] of a Girr file; parameters are inherited from the command set."""
    import xml.etree.ElementTree as ET
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError:
        return
    local = lambda e: e.tag.rsplit("}", 1)[-1]  # noqa: E731

    def params(node, base):
        got = dict(base)
        for ps in (c for c in node if local(c) == "parameters"):
            if ps.get("protocol"):
                got["protocol"] = ps.get("protocol")
            for q in ps:
                if local(q) == "parameter":
                    got[q.get("name")] = q.get("value")
        return got
    for rem in (e for e in root.iter() if local(e) == "remote"):
        rows, total = [], 0
        for cs in (e for e in rem.iter() if local(e) == "commandSet"):
            base = params(cs, {})
            for cmd in (e for e in cs if local(e) == "command"):
                total += 1
                p = params(cmd, base)
                try:
                    v = map_irdb(p["protocol"], int(p.get("D", 0)), int(p.get("S", -1)), int(cmd.get("F") or p["F"]))
                except (KeyError, ValueError):
                    continue
                if v and ir.fits(*v):
                    rows.append((re.sub(r"^cmd_(?=\d)", "", cmd.get("name", "")),) + v)
        kind = (rem.get("deviceClass") or "").lower()
        cat = GIRR_CLASS.get(kind) or kind_by_words(kind, KIND_WORDS) or ("AUDIO" if re.search(r"avr|\bha\b|headphone", kind) else None)
        yield rem.get("manufacturer") or "", rem.get("model") or rem.get("name") or "", cat, rows, total


def norm(brand):
    return re.sub(r"[^a-z0-9+]", "", brand.lower())


def pretty(brand, known):
    """The catalogue's spelling of a brand when it has one; otherwise shouting names are title-cased."""
    b = brand.replace("_", " ").strip()
    b = bc.BRAND_NAMES.get(b, b)
    if norm(b) in known:
        return known[norm(b)]
    if b.islower():
        return b.upper() if len(b) <= 3 else b.title()
    return " ".join(w.capitalize() if w.isupper() and len(w) > 4 else w for w in b.split())


def candidates(flipper, irdb, lirc, girr, known):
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
        # No type in the folder name: main() works it out from the buttons.
        if (not cat and not kind.startswith("Unknown_")) or brand.lower() in SKIP_BRANDS:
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
    for f in sorted(glob.glob(os.path.join(girr, "Girr", "*", "**", "*.girr"), recursive=True)):
        rel = os.path.relpath(f, girr).replace(os.sep, "/")
        for brand, model, cat, rows, total in girr_remotes(f):
            if cat and brand and brand.lower() not in SKIP_BRANDS:
                yield "girr", rel, cat, pretty(brand, known), bc.model_of(model, brand), rows, total
    for f in sorted(glob.glob(os.path.join(lirc, "*", "*.xml"))):
        rel = os.path.relpath(f, lirc).replace(os.sep, "/")
        folder = rel.split("/")[0]
        if norm(folder) in {norm(b) for b in SKIP_BRANDS} or folder in LIRC_NOT_BRANDS:
            continue
        for name, rows, total in lirc_remotes(f):
            file = os.path.splitext(os.path.basename(f))[0]
            # Many remotes are only called after their brand or "remote"; the file name is the model then.
            if not re.search(r"\d", name) or re.search(r"home|lircd", name, re.I):
                name = file if norm(name) in ("", norm(folder), "remote", "tv", "vcr", "dvd", "lircdconf") or "home" in name.lower() else name
            model = re.sub(rf"^{re.escape(folder)}[ _.\-]+", "", name, flags=re.I) or name
            yield "lirc", rel, None, pretty(folder, known), model, rows, total


# Folders of the LIRC database that are receivers, software or collections, not the maker of a remote.
LIRC_NOT_BRANDS = {"images", "atiusb", "devinput", "creative_infracd", "imon", "tools", "misc", "mceusb", "streamzap", "serial", "macmini", "userspace"}


def commands_of(rows, kind):
    """(commands, names, signals) with every name and every signal once."""
    cmds, names, frames = [], set(), set()
    for raw, p, a, c in rows:
        name = (bc.light_name(raw) if kind == "LIGHT" else None) or bc.canon(raw) or ("key_" + bc.slug(raw).replace("-", "_"))
        if name == "key_" or name in names or (p, a, c) in frames:
            continue
        names.add(name)
        frames.add((p, a, c))
        label = bc.LABEL.get(name) or (name.split(":", 1)[1].replace("_", " ").title() if ":" in name else None) or bc.clean_label(raw)
        cmds.append({"name": name, "label": label, "kind": "parsed", "protocol": p, "address": a, "command": c})
    return cmds, names, frames


def main(flipper, irdb, lirc, girr, out):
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

    have0 = {k: set(v) for k, v in have.items()}
    brand_kinds = {}
    for e in entries:
        brand_kinds.setdefault(norm(e["brand"]), set()).add(e["category"])
    ready, untyped = [], 0
    for src, rel, kind, brand, model, rows, total in candidates(flipper, irdb, lirc, girr, known):
        guessed = False
        unknown = src in ("irdb", "lirc") and not kind
        if unknown:  # KEY_TUNER -> tuner; typed tables keep the names they were published with
            rows = [(plain_name(x[0]),) + x[1:] for x in rows]
        cmds, names, frames = commands_of(rows, kind)
        if unknown:
            # Most of the same signals as another remote of the brand: the same type of device.
            share = {k: len(frames & v) / max(1, len(frames)) for (b, k), v in have0.items() if b == norm(brand)}
            best = [k for k, v in share.items() if v >= 0.4 and v == max(share.values())]
            kind = kind_of_unknown(brand, rel.split("/")[1].replace("Unknown_", "", 1) if src == "irdb" else model, {x[0] for x in rows}, names, brand_kinds.get(norm(brand), set()), best[0] if len(best) == 1 else None)
        kind = kind or kind_by_keys(names)
        # Nothing tells the type, but the remote has a power key: listed under other devices rather than left out.
        if not kind and {"power", "power_on"} & names:
            kind, guessed = "OTHER", True
            if {"Dish", "DirecTV"} & {x[1] for x in rows}:
                kind = "TV_BOX"
            if not unknown:  # not published before, so the names can be the clearer ones
                cmds, names, frames = commands_of([(plain_name(x[0]),) + x[1:] for x in rows if x[0].lower() != "unknown"], kind)
            untyped += 1
        if not kind or not total or len(rows) < 0.6 * total or len(cmds) < (3 if kind in SMALL or f"{brand}/{model}".lower() in REMOTE_KIND else 5):
            continue
        if not ({"power", "power_on"} & names or (kind == "OTHER" and len(cmds) >= 6)):
            continue
        if model.split(" ·")[0].lower() == "test":
            continue
        ready.append((src, rel, kind, brand, model, cmds, frames, unknown, guessed))
    # Typed remotes first, so a guessed one never replaces a set people already use; then device folders before converted
    # files (better names), then the fullest remotes.
    ready.sort(key=lambda r: (r[8], {"girr": 1, "lirc": 3}.get(r[0], 2 if r[7] else 0), "_Converted_" in r[1], -len(r[5]), r[1]))

    gen = os.path.join(out, "generated", "more")
    os.makedirs(gen, exist_ok=True)
    for old in glob.glob(os.path.join(gen, "*.json")):
        os.remove(old)
    new, ids = [], set()
    for src, rel, kind, brand, model, cmds, frames, _, guessed in ready:
        mine = have.setdefault((norm(brand), kind), set())
        if guessed:  # must be new to the brand, whatever the type
            mine = set().union(*(v for (b, _), v in have.items() if b == norm(brand)))
        fresh = len(frames - mine)
        if fresh < (3 if kind in SMALL or len(frames) < 5 else 5) or fresh < 0.25 * len(frames):
            continue
        have.setdefault((norm(brand), kind), set()).update(frames)
        brand = known.setdefault(norm(brand), brand)
        base = "more-" + ("" if src == "flipper" else src + "-") + bc.slug(f"{brand}-{model}")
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
        elif src == "lirc":
            name, repo = f"the LIRC remotes database (probonopd/lirc-remotes {LIRC_REV}, {rel})", f"probonopd/lirc-remotes {LIRC_REV} (values only"
            base_url, url = LIRC_URL, f"{LIRC_URL}/blob/{LIRC_REV}/{quoted}"
        elif src == "girr":
            name, repo = f"GirrLib {GIRR_REV} ({rel})", f"bengtmartensson/GirrLib {GIRR_REV} (values only"
            base_url, url = GIRR_URL, f"{GIRR_URL}/blob/{GIRR_REV}/{quoted}"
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
    print(len(new), "remotes", dict(sorted(by.items())), "| new brands", len({norm(e["brand"]) for e in new} - before), "| type unknown but with a power key, candidates for OTHER:", untyped)


if __name__ == "__main__":
    main(*sys.argv[1:6])
