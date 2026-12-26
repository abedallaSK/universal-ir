"""Consumer IR protocols in Python: `encode` mirrors ConsumerProtocols.kt, `decode` turns a raw capture into factual
protocol values (protocol, address, command). Used by build_more_captures.py; a decoded value is only accepted when its
own checks (inverse bytes, checksums, parity) pass. Self-test: python -I tools/ir_decode.py <flipperzero-firmware checkout>
"""

# Address and command widths of every protocol the app can send.
RANGES = {"NEC": (8, 8), "NECext": (16, 16), "NEC42": (13, 8), "Samsung32": (8, 8), "SamsungExt": (16, 8), "SIRC": (5, 7),
          "SIRC15": (8, 7), "SIRC20": (13, 7), "RC5": (5, 6), "RC5X": (5, 7), "RC6": (8, 8), "Kaseikyo": (26, 10), "JVC": (8, 8),
          "Pioneer": (8, 8), "Sharp": (5, 8), "Denon": (5, 8), "Mitsubishi": (8, 8), "RCA": (4, 8), "RCA38": (4, 8),
          "Symphony": (4, 8), "Samsung36": (20, 8), "GICable": (4, 8), "Bose": (1, 8)}


def fits(p, a, c):
    r = RANGES.get(p)
    return r is not None and 0 <= a < (1 << r[0]) and 0 <= c < (1 << r[1])


def rev(v, n):
    return int(format(v, f"0{n}b")[::-1], 2)


def kaseikyo_bytes(address, command):
    m, n = (address >> 8) & 0xFF, (address >> 16) & 0xFF
    x = m ^ n
    b2 = ((x ^ (x >> 4)) & 0xF) | (((address >> 4) & 0xF) << 4)
    b3 = (address & 0xF) | ((command & 0xF) << 4)
    b4 = (((address >> 24) & 3) << 6) | (command >> 4)
    return [m, n, b2, b3, b4, b2 ^ b3 ^ b4]


def kaseikyo_from_bytes(b):
    """(address, command), or None when the parity nibble or checksum is wrong."""
    a = b[0] << 8 | b[1] << 16 | (b[2] >> 4) << 4 | (b[3] & 0xF) | (b[4] >> 6) << 24
    c = (b[3] >> 4) | (b[4] & 0x3F) << 4
    return (a, c) if kaseikyo_bytes(a, c) == list(b) else None


def gi_check(a, c):
    return -(a + (c & 0xF) + (c >> 4)) & 0xF


def near(v, ref, tol=0.25):
    return abs(v - ref) <= max(ref * tol, 130)


def frames(t, gap=8000):
    """Splits a raw capture at long spaces; each frame starts and ends with a mark."""
    out, cur = [], []
    for i, v in enumerate(t):
        if i % 2 and v >= gap:
            if cur:
                out.append(cur)
            cur = []
        else:
            cur.append(v)
    if cur:
        out.append(cur if len(cur) % 2 else cur[:-1])
    return out


def pd_bits(body, mark, zero, one):
    """Pulse-distance bits (LSB-first list) of `mark space ... mark`, or None."""
    if len(body) % 2 == 0:
        return None
    if not all(near(m, mark, 0.45) for m in body[0::2]):
        return None
    bits, mid = [], (zero + one) / 2
    for s in body[1::2]:
        if s < zero * 0.5 or s > one * 1.4:
            return None
        bits.append(int(s > mid))
    return bits


def num(bits):
    return sum(b << i for i, b in enumerate(bits))


def manchester(f, unit):
    """Half-bit levels of a frame (list of 0/1), or None."""
    lv = []
    for i, v in enumerate(f):
        n = round(v / unit)
        if n not in (1, 2, 3) or abs(v - n * unit) > unit * 0.4:
            return None
        lv += [1 - i % 2] * n
    return lv


def decode_frame(f, freq, nxt=None):
    if len(f) < 15:
        return None
    m, s = f[0], f[1]
    body = f[2:]
    if near(m, 9000, 0.12) and near(s, 4500, 0.15):
        bits = pd_bits(body, 560, 560, 1690)
        if bits and len(bits) == 32:
            b = [num(bits[i:i + 8]) for i in range(0, 32, 8)]
            if b[2] ^ b[3] == 0xFF and b[0] ^ b[1] == 0xFF:
                if 39_500 <= freq <= 40_500 and m < 8800:
                    return "Pioneer", b[0], b[2]
                return "NEC", b[0], b[2]
            return "NECext", b[0] | b[1] << 8, b[2] | b[3] << 8
        if bits and len(bits) == 42:
            a, ai, c, ci = num(bits[:13]), num(bits[13:26]), num(bits[26:34]), num(bits[34:])
            if a ^ ai == 0x1FFF and c ^ ci == 0xFF:
                return "NEC42", a, c
    if near(m, 8820, 0.1) and near(s, 4410, 0.12) and len(body) == 33:
        bits = pd_bits(body, 490, 2205, 4410)
        if bits and gi_check(num(bits[8:12]), num(bits[:8])) == num(bits[12:]) and max(body[1::2]) > 3500:
            return "GICable", num(bits[8:12]), num(bits[:8])
    if 7900 < m < 8750 and near(s, 4200, 0.1) and near(s, 4200, 0.1):
        bits = pd_bits(body, 527, 527, 1581)
        if bits and len(bits) == 16:
            return "JVC", num(bits[:8]), num(bits[8:])
    if near(m, 4500, 0.1) and near(s, 4500, 0.1):
        bits = pd_bits(body, 560, 560, 1690)
        if bits and len(bits) == 32:
            b = [num(bits[i:i + 8]) for i in range(0, 32, 8)]
            if b[2] ^ b[3] == 0xFF:
                return ("Samsung32", b[0], b[2]) if b[0] == b[1] else ("SamsungExt", b[0] | b[1] << 8, b[2])
    if near(m, 4500, 0.1) and near(s, 4500, 0.1) and len(body) == 75 and near(body[33], 4800, 0.15):
        hi, lo = pd_bits(body[:33], 560, 560, 1690), pd_bits(body[34:], 560, 560, 1690)
        if hi and lo and num(lo[4:12]) ^ num(lo[12:]) == 0xFF:
            return "Samsung36", num(hi) | num(lo[:4]) << 16, num(lo[4:12])
    if near(m, 1000, 0.12) and near(s, 1500, 0.12) and len(body) == 33:
        bits = pd_bits(body, 500, 500, 1500)
        if bits and num(bits[:8]) ^ num(bits[8:]) == 0xFF:
            return "Bose", 0, rev(num(bits[:8]), 8)
    if near(m, 3456, 0.12) and near(s, 1728, 0.15):
        bits = pd_bits(body, 432, 432, 1296)
        if bits and len(bits) == 48:
            r = kaseikyo_from_bytes([num(bits[i:i + 8]) for i in range(0, 48, 8)])
            if r:
                return ("Kaseikyo",) + r
    if near(m, 3840, 0.12) and near(s, 3840, 0.12):
        bits = pd_bits(body, 480, 960, 1920)
        if bits and len(bits) == 24:
            a, c, ai, ci = num(bits[:4]), num(bits[4:12]), num(bits[12:16]), num(bits[16:])
            if a ^ ai == 0xF and c ^ ci == 0xFF:
                return ("RCA38" if freq < 45_000 else "RCA"), a, c
    if near(m, 2400, 0.12) and near(s, 600, 0.3) and len(f) % 2 == 1:
        marks, spaces = f[2::2], f[3::2]
        if all(near(x, 600, 0.35) for x in spaces) and all(near(x, 600, 0.35) or near(x, 1200, 0.25) for x in marks):
            bits = [int(x > 900) for x in marks]
            p = {12: "SIRC", 15: "SIRC15", 20: "SIRC20"}.get(len(bits))
            if p:
                return p, num(bits[7:]), num(bits[:7])
    if near(m, 2666, 0.12) and near(s, 889, 0.2):
        lv = manchester(body, 444)
        # start 1, mode 000, toggle (double width), 8 address, 8 command; 1 = mark, space
        if lv is not None:
            lv += [0] * (2 * 4 + 4 + 32 - len(lv))
            if len(lv) == 44:
                pairs = [lv[i:i + 2] for i in range(0, 8, 2)] + [[lv[8], lv[10]]] + [lv[i:i + 2] for i in range(12, 44, 2)]
                if all(p[0] != p[1] for p in pairs) and lv[8] == lv[9] and lv[10] == lv[11]:
                    b = [p[0] for p in pairs]
                    if b[:4] == [1, 0, 0, 0]:
                        v = int("".join(map(str, b[5:])), 2)
                        return "RC6", v >> 8, v & 0xFF
    if 600 < m < 2000 and 34_000 <= freq <= 38_500:
        lv = manchester(f, 889)
        # The first half bit (space) is not visible; 1 = space, mark
        if lv is not None:
            lv = [0] + lv
            lv += [0] * (28 - len(lv))
            if len(lv) == 28 and all(lv[i] != lv[i + 1] for i in range(0, 28, 2)):
                b = [lv[i + 1] for i in range(0, 28, 2)]
                v = int("".join(map(str, b[3:])), 2)
                c = (v & 0x3F) | (0 if b[1] else 0x40)
                return ("RC5X" if c >= 64 else "RC5"), v >> 6, c
    if len(f) == 31 and nxt and len(nxt) == 31 and m < 420:
        b1, b2 = pd_bits(f, 264, 792, 1848), pd_bits(nxt, 264, 792, 1848)
        # Second frame repeats the address with command and the two trailer bits inverted.
        if b1 and b2 and b1[:5] == b2[:5] and all(x != y for x, y in zip(b1[5:], b2[5:])):
            b = b1 if b1[13:] in ([1, 0], [0, 0]) else b2
            if b[13:] in ([1, 0], [0, 0]):
                return ("Sharp" if b[13] else "Denon"), num(b[:5]), num(b[5:13])
    if len(f) == 33 and m < 450 and 31_000 <= freq <= 40_000:
        bits = pd_bits(f, 300, 900, 2100)
        if bits and len(bits) == 16 and max(f[1::2]) > 1700 and min(f[1::2]) < 1250:
            return "Mitsubishi", num(bits[:8]), num(bits[8:])
    if len(f) == 23:
        # 12 bits, MSB first; 1 = long mark + short space, 0 = short mark + long space (fans, coolers, heaters)
        bits = []
        for i, x in enumerate(f[0::2]):
            if near(x, 1250, 0.2):
                bits.append(1)
            elif near(x, 420, 0.35):
                bits.append(0)
            else:
                return None
            if i < 11 and not near(f[2 * i + 1], 420 if bits[-1] else 1250, 0.35):
                return None
        v = int("".join(map(str, bits)), 2)
        return "Symphony", v >> 8, v & 0xFF
    return None


def decode(timings, freq=38_000):
    """(protocol, address, command) of a raw capture whose readable frames all agree, or None."""
    for gap in (8000, 4500):
        fs = frames([abs(int(x)) for x in timings], gap)
        got = [decode_frame(f, freq, fs[i + 1] if i + 1 < len(fs) else None) for i, f in enumerate(fs)]
        vals = [g for g in got if g and fits(*g)]
        if vals and len(set(vals)) == 1:
            return vals[0]
        if vals:
            return None
    return None


# ---- Encoding (same timings as ConsumerProtocols.kt), used to prove decode(encode(x)) == x
def _pd(hdr, bits, mark, zero, one):
    out = list(hdr)
    for b in bits:
        out += [mark, one if b else zero]
    return out + [mark]


def lsb(v, n):
    return [(v >> i) & 1 for i in range(n)]


def encode(p, a, c):
    """(carrier, timings) for the pulse-distance and pulse-width protocols."""
    inv = c ^ 0xFF
    if p == "NEC42":
        return 38_000, _pd((9000, 4500), lsb(a | (a ^ 0x1FFF) << 13 | c << 26 | inv << 34, 42), 560, 560, 1690)
    if p == "SamsungExt":
        return 38_000, _pd((4500, 4500), lsb(a | c << 16 | inv << 24, 32), 560, 560, 1690)
    if p == "Kaseikyo":
        return 37_000, _pd((3456, 1728), [x for b in kaseikyo_bytes(a, c) for x in lsb(b, 8)], 432, 432, 1296)
    if p == "JVC":
        bits = lsb(a | c << 8, 16)
        first = _pd((8432, 4216), bits, 527, 527, 1581)
        again = _pd((), bits, 527, 527, 1581)
        return 38_000, first + [59_080 - sum(first)] + again
    if p == "Pioneer":
        f = _pd((8500, 4225), lsb(a | (a ^ 0xFF) << 8 | c << 16 | inv << 24, 32), 500, 500, 1500)
        return 40_000, f + [26_000] + f
    if p in ("RCA", "RCA38"):
        f = _pd((3680, 3680), lsb(a | c << 4 | (a ^ 0xF) << 12 | inv << 16, 24), 460, 920, 1840)
        return (58_000 if p == "RCA" else 38_700), f + [7_360] + f
    if p in ("Sharp", "Denon"):
        t = 1 if p == "Sharp" else 0
        f1 = _pd((), lsb(a | c << 5 | t << 13, 15), 264, 792, 1848)
        f2 = _pd((), lsb(a | inv << 5 | (t ^ 3) << 13, 15), 264, 792, 1848)
        return 38_000, f1 + [43_560] + f2 + [43_560] + f1
    if p == "Mitsubishi":
        f = _pd((), lsb(a | c << 8, 16), 300, 900, 2100)
        return 33_000, f + [24_000] + f
    if p == "Symphony":
        f = []
        for i in range(11, -1, -1):
            f += [1250, 420] if ((a << 8 | c) >> i) & 1 else [420, 1250]
        gap, one = f[-1] + 7_000, f[:-1]
        return 38_000, one + [gap] + one + [gap] + one
    if p == "Samsung36":
        return 38_000, _pd((4500, 4500), lsb(a & 0xFFFF, 16), 560, 560, 1690) + [4500] + \
            _pd((), lsb(a >> 16 | c << 4 | inv << 12, 20), 560, 560, 1690)
    if p == "GICable":
        return 38_700, _pd((8820, 4410), lsb(c | a << 8 | gi_check(a, c) << 12, 16), 490, 2205, 4410) + [41_160, 8820, 2205, 490]
    if p == "Bose":
        f = _pd((1000, 1500), lsb(rev(c, 8) | rev(inv, 8) << 8, 16), 500, 500, 1500)
        return 38_000, f + [50_000] + f
    raise ValueError(p)


NEW_PROTOCOLS = ("NEC42", "SamsungExt", "Kaseikyo", "JVC", "Pioneer", "Sharp", "Denon", "Mitsubishi", "RCA", "RCA38", "Symphony",
                 "Samsung36", "GICable", "Bose")


def _self_test(fw):
    import glob
    import os
    import random
    rnd = random.Random(7)
    for p in NEW_PROTOCOLS:
        for _ in range(400):
            a, c = rnd.randrange(1 << RANGES[p][0]), rnd.randrange(1 << RANGES[p][1])
            if p == "Bose":
                a = 0
            if p == "SamsungExt" and (a & 0xFF) == a >> 8:
                continue
            f, t = encode(p, a, c)
            assert sum(t) < 2_000_000
            assert decode(t, f) == (p, a, c), (p, hex(a), hex(c), decode(t, f))
    print("round trip ok:", ", ".join(NEW_PROTOCOLS))
    # Flipper firmware's own unit-test captures: raw input -> expected values.
    for path in sorted(glob.glob(os.path.join(fw, "**", "*.irtest"), recursive=True)):
        raws, exp, kind, cur = {}, {}, None, {}
        for line in open(path):
            k, _, v = line.strip().partition(": ")
            if k == "name":
                kind = v
            elif k == "data" and kind.startswith("decoder_input"):
                raws[kind[13:]] = [int(x) for x in v.split()][1:]
            elif k == "protocol" and kind.startswith("decoder_expected"):
                cur = {"p": v}
                exp.setdefault(kind[16:], []).append(cur)
            elif k in ("address", "command") and kind.startswith("decoder_expected"):
                cur[k] = sum(int(x, 16) << 8 * i for i, x in enumerate(v.split()))
        good = bad = none = 0
        for n, t in raws.items():
            want = {(e["p"], e["address"], e["command"]) for e in exp.get(n, [])}
            if len(want) != 1:
                continue
            freq = {"SIRC": 40_000, "RC5": 36_000, "RC5X": 36_000, "RC6": 36_000, "Pioneer": 40_000}.get(next(iter(want))[0], 38_000)
            got = decode(t, freq)
            if got and got[0] == "RC5X":
                got = ("RC5X", got[1], got[2] & 0x3F)  # Flipper keeps RC5X commands without the field bit
            if got and got[0] == "RCA38":
                got = ("RCA",) + got[1:]
            if got is None:
                none += 1
            elif got in want:
                good += 1
            else:
                bad += 1
                print("  differs", os.path.basename(path), n, want, got)
        print(f"{os.path.basename(path)}: {good} equal, {none} not decoded, {bad} different")


if __name__ == "__main__":
    import sys
    _self_test(sys.argv[1])
