"""Outer planets and moons seen from space: equirectangular maps (longitude 0..360 east from the left edge, north up)
for the space scene, drawn like the inner-planet maps and the vanilla Moon: a few flat tones per world with crisp
regions, no smooth gradients. Gas giants are banded with wavy edges, storms and ovals; the moons carry the one or two
features that make each recognisable from afar.

Every map is drawn by a function of (lon, lat) so it can be rendered at any size: map(name, w, h)."""
import math
import os
import random

from modules.inner_orbit import _hex, _value_noise, _ang


def _image(fn, w, h):
    from PIL import Image
    img = Image.new('RGBA', (w, h))
    px = img.load()
    for y in range(h):
        lat = 90 - (y + 0.5) * 180 / h
        for x in range(w):
            lon = (x + 0.5) * 360 / w
            px[x, y] = tuple(fn(lon, lat)) + (255,)
    return img


def _pick(tones, val):
    return tones[max(0, min(len(tones) - 1, int(val * len(tones))))]


# --------------------------------------------------------------------------- Jupiter

JUP = {k: _hex(v) for k, v in dict(zone='#e2d8c3', zone2='#d6c7a6', tan='#c2a57e', belt='#a07f5c', dark='#7d6046',
                                   festoon='#7d8790', polar='#988e7f', polar2='#827869', grs='#c47a52', grs2='#b0603f',
                                   oval='#efe8da').items()}
# bands from north to south: (lat top, lat bottom, tone)
JUP_BANDS = [(90, 62, 'polar2'), (62, 48, 'polar'), (48, 40, 'tan'), (40, 32, 'zone2'), (32, 25, 'belt'), (25, 19, 'zone'),
             (19, 7, 'belt'), (7, -7, 'zone'), (-7, -21, 'belt'), (-21, -32, 'zone'), (-32, -40, 'tan'), (-40, -48, 'zone2'),
             (-48, -62, 'polar'), (-62, -90, 'polar2')]


def jupiter(lon, lat):
    n = JUP_N
    u = lon / 360
    # band edges wave with longitude
    ll = lat + 1.6 * math.sin(math.radians(lon * 7 + lat * 3)) + 1.1 * math.sin(math.radians(lon * 19 - lat * 5))
    tone = 'zone'
    for top, bot, t in JUP_BANDS:
        if bot <= ll < top:
            tone = t
            break
    # mottled polar hoods
    if abs(lat) > 55 and n(u * 3, (90 - lat) / 180) > 0.58:
        tone = 'polar2' if tone == 'polar' else 'polar'
    # dark barges inside the equatorial belts
    if (9 < ll < 15 or -18 < ll < -11) and math.sin(math.radians(lon * 11 + (40 if ll > 0 else 0))) > 0.6:
        tone = 'dark'
    # blue-grey festoons hanging from the north equatorial belt into the equatorial zone
    if 0 < ll < 7:
        for k in range(10):
            fl = k * 36 + 10
            if abs(((lon - fl - (7 - ll) * 2.5) + 180) % 360 - 180) < 2.2 * (ll / 7):
                tone = 'festoon'
    # the Great Red Spot in its pale hollow (south of the equator)
    g = math.hypot(((lon - 290 + 180) % 360 - 180) / 22, (lat + 22) / 8.5)
    if g < 1.3:
        tone = 'zone' if g > 1.0 else ('grs2' if g > 0.6 else 'grs')
    # white ovals along the south temperate belt
    for k in range(5):
        if math.hypot(((lon - 30 - k * 70 + 180) % 360 - 180) / 6, (lat + 36) / 3.4) < 1:
            tone = 'oval'
    return JUP[tone]


JUP_N = _value_noise(9401, [(12, 6), (36, 16)])


# --------------------------------------------------------------------------- Saturn

SAT = [_hex(c) for c in ('#8f7f62', '#a8936f', '#c2ab80', '#d6c194', '#e4d3aa', '#efe3c3')]


def saturn(lon, lat):
    # soft pale-gold bands, a wide bright equatorial zone, darker toward the poles
    b = 0.55 + 0.32 * math.cos(math.radians(lat) * 2.2) * 0.5 + 0.12 * math.sin(math.radians(lat * 9 + 2.5 * math.sin(math.radians(lon * 4))))
    b -= 0.25 * max(0.0, (abs(lat) - 50) / 40)
    # the north polar hexagon: a six-sided jet ring
    if lat > 70:
        a = math.radians(lon)
        r = 90 - lat
        hexr = 13.5 / math.cos((a % (math.pi / 3)) - math.pi / 6)
        if abs(r - hexr) < 1.6:
            return SAT[1]
        if r < 3:
            return SAT[0]
    # a small white storm in the north
    if math.hypot(((lon - 120 + 180) % 360 - 180) / 5, (lat - 40) / 2.2) < 1:
        return SAT[5]
    return _pick(SAT, b)


# --------------------------------------------------------------------------- Uranus and Neptune

URA = [_hex(c) for c in ('#8fc4cc', '#9ccfd5', '#aad8dc', '#bde2e4')]


def uranus(lon, lat):
    # almost featureless cyan, faint bands, a brighter polar cap on the sunlit pole
    b = 0.45 + 0.12 * math.sin(math.radians(lat * 5)) + 0.08 * math.sin(math.radians(lat * 13 + lon * 0.5))
    if lat < -55:
        b = 0.8 if lat < -65 else 0.62
    return _pick(URA, b)


NEP = [_hex(c) for c in ('#1d2f6e', '#25408a', '#2f52a4', '#3d65b8', '#5a82c8', '#e8eef6')]


def neptune(lon, lat):
    b = 0.5 + 0.12 * math.sin(math.radians(lat * 6 + 3 * math.sin(math.radians(lon * 2)))) - 0.15 * max(0.0, (abs(lat) - 55) / 35)
    tone = _pick(NEP[:5], b)
    # the great dark spot with bright companion clouds on its edge
    d = math.hypot(((lon - 210 + 180) % 360 - 180) / 11, (lat + 20) / 5)
    if d < 1:
        return NEP[0]
    if 1 <= d < 1.5 and math.sin(math.radians(lon * 9)) > 0.3 and lat < -20:
        return NEP[5]
    # high white cirrus streaks
    for sl, sla, ln in ((60, -42, 28), (300, 25, 22), (150, 30, 16), (20, -68, 30)):
        if abs(lat - sla) < 0.9 and abs(((lon - sl + 180) % 360) - 180) < ln:
            return NEP[5]
    return tone


# --------------------------------------------------------------------------- the moons

IO = [_hex(c) for c in ('#1b1612', '#6e2f1b', '#b5512e', '#b39a58', '#ddc35e', '#e9d985', '#f2efd8', '#8a7558')]
IO_N = _value_noise(9411, [(16, 8), (48, 22), (120, 60)])
IO_VENTS = [(255, -19, 8), (310, 10, 5), (95, 5, 5.5), (180, -40, 4.5), (40, 30, 4), (130, -25, 4.5), (350, -60, 4), (210, 45, 4),
            (70, -5, 4.2), (280, 55, 3.6)]


def io(lon, lat):
    n = IO_N
    u = lon / 360
    v = (90 - lat) / 180
    val = n(u, v)
    tone = IO[4] if val < 0.5 else IO[5] if val < 0.62 else IO[6]
    # the poles are darker and redder
    if abs(lat) > 55 + (n(u * 2, v) - 0.5) * 12:
        tone = IO[3] if abs(lat) < 70 else IO[7]
    for k, (vl, vla, r) in enumerate(IO_VENTS):
        d = _ang(lon, lat, vl, vla)
        if k == 0 and abs(d - r * 2.4) < r * 0.6 * (0.8 + 0.5 * n(u * 5, v)):
            tone = IO[2]          # the big red plume ring
        if d < r * (0.6 + 0.5 * n(u * 7 + k, v)):
            tone = IO[0] if d < r * 0.35 else IO[1]
    return tone


EUR = [_hex(c) for c in ('#7a4a32', '#9a6a4a', '#c8b49a', '#ddd0bd', '#ece4d6')]
EUR_N = _value_noise(9421, [(14, 7), (40, 18)])


def _arcs(lon, lat, seed, count, width):
    """Distance (degrees) to the nearest of `count` great-circle arcs."""
    rng = random.Random(seed)
    best = 99.0
    p = (math.cos(math.radians(lat)) * math.cos(math.radians(lon)), math.cos(math.radians(lat)) * math.sin(math.radians(lon)),
         math.sin(math.radians(lat)))
    for _ in range(count):
        a, b = rng.uniform(0, 2 * math.pi), math.acos(rng.uniform(-1, 1))
        nrm = (math.sin(b) * math.cos(a), math.sin(b) * math.sin(a), math.cos(b))
        dot = p[0] * nrm[0] + p[1] * nrm[1] + p[2] * nrm[2]
        best = min(best, abs(math.degrees(math.asin(max(-1.0, min(1.0, dot))))))
    return best / width


def europa(lon, lat):
    n = EUR_N
    u = lon / 360
    v = (90 - lat) / 180
    tone = EUR[4] if n(u, v) < 0.55 else EUR[3]
    # mottled reddish terrain in broad patches
    if n(u * 2 + 0.3, v) > 0.64:
        tone = EUR[2]
    # the lineae: reddish-brown crack bands with dark centres, crossing the whole moon
    d = _arcs(lon + 4 * (n(u * 3, v) - 0.5), lat, 9422, 8, 2.4)
    if d < 1:
        tone = EUR[0] if d < 0.35 else EUR[1]
    return tone


GAN = [_hex(c) for c in ('#4f453c', '#675a4c', '#857766', '#a99c8a', '#c9c0b2', '#e4ded4')]
GAN_N = _value_noise(9431, [(10, 5), (30, 14), (90, 40)])


def ganymede(lon, lat):
    n = GAN_N
    u = lon / 360
    v = (90 - lat) / 180
    # big dark ancient regions cut by bright grooved terrain
    dark = n(u, v) > 0.52
    tone = GAN[1] if dark else GAN[3]
    if dark and n(u * 4, v) > 0.6:
        tone = GAN[0]
    if not dark and math.sin(math.radians(lon * 10 * (0.6 + n(u * 2 + 0.5, v)) + lat * 14 * n(u + 0.3, v) + 160 * n(u * 2, v))) > 0.6:
        tone = GAN[4]
    # frosty poles
    if abs(lat) > 62 + 6 * (n(u * 3, v) - 0.5):
        tone = GAN[4] if abs(lat) < 72 else GAN[5]
    # a bright young crater with rays
    d = _ang(lon, lat, 200, 18)
    if d < 5:
        tone = GAN[5]
    elif d < 22 and math.sin(math.atan2(lat - 18, lon - 200) * 9) > 0.8 and n(u * 9, v) > 0.45:
        tone = GAN[4]
    return tone


CAL = [_hex(c) for c in ('#2f2a25', '#433b33', '#5b5045', '#7a6e60', '#bdb3a4', '#e6e0d6')]
CAL_N = _value_noise(9441, [(12, 6), (40, 18), (120, 60)])
CAL_CRATERS = [(random.Random(9442 + i).uniform(0, 360), math.degrees(math.asin(random.Random(9542 + i).uniform(-1, 1))),
                random.Random(9642 + i).uniform(0.6, 2.4)) for i in range(160)]


def callisto(lon, lat):
    n = CAL_N
    u = lon / 360
    v = (90 - lat) / 180
    tone = _pick(CAL[:4], 0.25 + (n(u, v) - 0.5) * 1.4 + 0.25)
    # the great multi-ring basin: a bright centre and pale rings
    d = _ang(lon, lat, 56, 15)
    if d < 11:
        tone = CAL[4]
    elif d < 40 and abs(math.sin(d * 0.45)) < 0.22:
        tone = CAL[3]
    # bright young craters peppering the dark crust
    for cl, cla, r in CAL_CRATERS:
        if abs(cla - lat) < r + 0.5:
            dd = _ang(lon, lat, cl, cla)
            if dd < r:
                tone = CAL[5] if dd < r * 0.5 else CAL[4]
    return tone


TIT = [_hex(c) for c in ('#a8631f', '#b8722a', '#c98636', '#d69a48', '#e0ad5e')]


def titan(lon, lat):
    # from space only the orange haze shows: a darker hood over the north pole, a faint darker equatorial band
    b = 0.6 - 0.12 * math.exp(-(lat / 18) ** 2) * (0.7 + 0.3 * math.sin(math.radians(lon * 2)))
    if lat > 55:
        b = 0.25 if lat > 68 else 0.4
    if lat < -60:
        b = 0.75
    return _pick(TIT, b)


ENC = [_hex(c) for c in ('#5f86a6', '#8fb2cb', '#d8e2ea', '#eef3f7', '#fbfcfd')]
ENC_N = _value_noise(9451, [(14, 7), (48, 22)])


def enceladus(lon, lat):
    n = ENC_N
    u = lon / 360
    v = (90 - lat) / 180
    tone = ENC[3] if n(u, v) < 0.56 else ENC[2]
    if n(u * 3, v) > 0.7:
        tone = ENC[4]
    # the south polar tiger stripes: four parallel blue-grey fractures
    if lat < -48:
        for k in range(4):
            off = -1.5 + k
            stripe = -66 + off * 6.5 + 2.4 * math.sin(math.radians(lon * 2 + k * 40))
            if abs(lat - stripe) < 2.0 and (lon % 360) < 300:
                return ENC[0] if abs(lat - stripe) < 1.0 else ENC[1]
    return tone


TRI = [_hex(c) for c in ('#3a3433', '#7a8e86', '#98a69e', '#c9b6b0', '#dcc6bf', '#ece0db')]
TRI_N = _value_noise(9461, [(16, 8), (50, 24), (130, 60)])
TRI_STREAKS = [(random.Random(9462 + i).uniform(0, 360), random.Random(9562 + i).uniform(-75, -25)) for i in range(22)]


def triton(lon, lat):
    n = TRI_N
    u = lon / 360
    v = (90 - lat) / 180
    if lat < -10 + 8 * (n(u * 3, v) - 0.5):
        # the pink southern cap, streaked with dark plume deposits all blown the same way
        tone = TRI[4] if n(u, v) < 0.55 else TRI[5]
        for sl, sla in TRI_STREAKS:
            dl = ((lon - sl + 180) % 360) - 180
            dla = lat - sla
            if 0 < dl < 20 and abs(dla - dl * 0.35) < 2.2 * (1 - dl / 20):
                return TRI[0]
        return tone
    # cantaloupe terrain: grey-green dimples
    w = 30 * (n(u * 4, v) - 0.5)
    c = math.sin(math.radians((lon + w) * 9)) * math.sin(math.radians((lat - w) * 10)) + (n(u * 3, v) - 0.5) * 1.6
    return TRI[1] if c > 0.45 else TRI[2] if c > -0.2 else TRI[3]


MAPS = {'jupiter': jupiter, 'saturn': saturn, 'uranus': uranus, 'neptune': neptune, 'io': io, 'europa': europa,
        'ganymede': ganymede, 'callisto': callisto, 'titan': titan, 'enceladus': enceladus, 'triton': triton}
GIANTS = ('jupiter', 'saturn', 'uranus', 'neptune')


def export(save):
    """orbit_<body>.png: giants 1024 x 512, moons 512 x 256 (the space scene's maps, read by the sky renderer)."""
    out = os.path.join(os.path.dirname(__file__), '..', '..', '..', 'src', 'main', 'resources', 'assets', 'spacebreaker',
                       'textures', 'environment')
    for name in MAPS:
        w, h = (1024, 512) if name in GIANTS else (512, 256)
        render(name, w, h).save(os.path.join(out, 'orbit_' + name + '.png'))


def render(name, w, h):
    return _image(MAPS[name], w, h)


def preview(out_dir, w=512, h=256):
    """Draft sheet of all maps, for review before the space scene format is fixed."""
    from PIL import Image
    names = list(MAPS)
    sheet = Image.new('RGBA', (w * 3, h * ((len(names) + 2) // 3)), (0, 0, 0, 255))
    for i, k in enumerate(names):
        sheet.paste(render(k, w, h), ((i % 3) * w, (i // 3) * h))
    sheet.save(os.path.join(out_dir, 'outer_orbit_preview.png'))
