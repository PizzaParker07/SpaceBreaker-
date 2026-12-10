"""Rocketry "hero" pass: the rocket part sheets at twice the resolution, with the detail of real launch hardware
painted on top of the base drawing (tools/textures/modules/rocketry.py): panel seams and rivets, stencilled lettering,
spray-on insulation foam, heat-tinted nozzles, the capsule's heat tiles and its status lights.

The sheets keep their layout (the models' UVs are relative), each sheet pixel becomes 2x2 texels. Side views are
addressed in texels: column c (0..63) across the 32 px body, height y (0..63) from the bottom of the region.
"""
import math
import random

from PIL import Image

from sbtex.core import Canvas, clustered, mix, ramp

K = 2  # texels per sheet pixel

# hero palette (rocketry only)
FOAM = ramp('#4a1d08', '#6b2c0e', '#8a3d14', '#a54d1b', '#bd5f24', '#d0742f', '#e08b40')
TILE = ramp('#0c0d0f', '#141518', '#1c1e21', '#26282c', '#33363b')
STENCIL_BLACK = (24, 25, 28)
STENCIL_WHITE = (236, 237, 240)
AMBER = (255, 176, 46)
CYAN = (88, 226, 232)
TEMPER = [(214, 178, 96), (176, 118, 78), (120, 82, 132), (78, 104, 168)]  # straw .. purple .. blue

# 3x5 stencil font (rows top to bottom)
FONT = {
    'S': ['###', '#..', '###', '..#', '###'], 'P': ['###', '#.#', '###', '#..', '#..'],
    'A': ['###', '#.#', '###', '#.#', '#.#'], 'C': ['###', '#..', '#..', '#..', '###'],
    'E': ['###', '#..', '##.', '#..', '###'], 'B': ['##.', '#.#', '##.', '#.#', '##.'],
    'R': ['##.', '#.#', '##.', '#.#', '#.#'], 'K': ['#.#', '#.#', '##.', '#.#', '#.#'],
    '-': ['...', '...', '###', '...', '...'], '0': ['###', '#.#', '#.#', '#.#', '###'],
    '1': ['.#.', '##.', '.#.', '.#.', '###'], '2': ['###', '..#', '###', '#..', '###'],
    '3': ['###', '..#', '.##', '..#', '###'], '4': ['#.#', '#.#', '###', '..#', '..#'],
    '7': ['###', '..#', '.#.', '.#.', '.#.'], ' ': ['...', '...', '...', '...', '...'],
}


def up(cv):
    """The sheet at K times the size, pixel for pixel."""
    out = Canvas(cv.w * K, cv.h * K)
    out.img = cv.img.resize((cv.w * K, cv.h * K), Image.NEAREST)
    out.p = out.img.load()
    return out


class Side:
    """Texel access to one side view region of an upscaled sheet."""

    def __init__(self, cv, region=(0, 0)):
        self.cv = cv
        self.ox, self.oy = region[0] * K, region[1] * K

    def xy(self, c, y):
        return self.ox + c, self.oy + 32 * K - 1 - y

    def get(self, c, y):
        if not (0 <= c < 32 * K and 0 <= y < 32 * K):
            return None
        px = self.cv.p[self.xy(c, y)]
        return px if px[3] > 0 else None

    def put(self, c, y, col):
        if self.get(c, y) is not None:
            self.cv.p[self.xy(c, y)] = (int(col[0]), int(col[1]), int(col[2]), 255)

    def darken(self, c, y, f):
        px = self.get(c, y)
        if px is not None:
            self.put(c, y, tuple(v * f for v in px[:3]))

    def rows(self):
        """Lowest and highest opaque row of the body (the widest columns)."""
        ys = [y for y in range(32 * K) if self.get(32, y) is not None]
        return (min(ys), max(ys)) if ys else (0, -1)


def lum(px):
    return 0.299 * px[0] + 0.587 * px[1] + 0.114 * px[2]


def grey(px, tol=14):
    return max(px[:3]) - min(px[:3]) <= tol


def text(side, s, c0, y_top, col, scale=1):
    """Stencil text, left to right from column c0, its top row at y_top."""
    c = c0
    for ch in s:
        glyph = FONT[ch]
        for r, line in enumerate(glyph):
            for i, on in enumerate(line):
                if on == '#':
                    for a in range(scale):
                        for b in range(scale):
                            side.put(c + i * scale + a, y_top - r * scale - b, col)
        c += 4 * scale


def text_width(s, scale=1):
    return len(s) * 4 * scale - scale


def seams(side, y0, y1, every_c=16, every_y=24, rivets=True, seed=1):
    """Panel seams: a dark line with a light edge below/right, rivets along them."""
    rng = random.Random(seed)
    for y in range(y0, y1 + 1):
        for c in range(every_c, 64, every_c):
            side.darken(c, y, 0.82)
            side.darken(c + 1, y, 1.06)
            if rivets and (y - y0) % 4 == 2:
                side.darken(c - 2, y, 0.9)
                side.darken(c + 3, y, 0.9)
    for y in range(y0 + every_y, y1, every_y):
        for c in range(64):
            side.darken(c, y, 0.8)
            side.darken(c, y - 1, 1.05)
    # a few panels a shade off (real panels never match exactly)
    for _ in range(3):
        pc = rng.randrange(0, 64 // every_c) * every_c
        py = rng.randrange(y0, max(y0 + 1, y1 - every_y))
        for y in range(py + 1, min(y1, py + every_y)):
            for c in range(pc + 2, pc + every_c):
                side.darken(c, y, 0.96)


def foam(side, y0, y1, seed):
    """Spray-on insulation foam: orange-brown, mottled, the cylinder shading kept from the base drawing."""
    n = clustered(64, 64, seed, passes=2)
    fine = random.Random(seed)
    for y in range(y0, y1 + 1):
        for c in range(64):
            px = side.get(c, y)
            if px is None or not grey(px, 30):
                continue
            shade = min(1.0, lum(px) / 235.0)
            v = shade * 0.85 + (n[y % 64][c] - 0.5) * 0.45 + (fine.random() - 0.5) * 0.12
            # sprayed in horizontal passes: a faint band every few texels
            v -= 0.06 if (y // 3) % 5 == 0 else 0
            side.put(c, y, FOAM[max(0, min(len(FOAM) - 1, int(round(v * (len(FOAM) - 1)))))])


def heat_tint(side, strength=0.42):
    """Nozzle temper colours on the bell (copper and niobium tones): straw at the throat, blue at the exit."""
    ys = [y for y in range(64) for c in range(64)
          if (px := side.get(c, y)) is not None and not grey(px, 18) and px[0] >= px[2]]
    if not ys:
        return
    lo, hi = min(ys), max(ys)
    for y in range(lo, hi + 1):
        t = 1 - (y - lo) / max(1, hi - lo)
        f = t * (len(TEMPER) - 1)
        i = min(len(TEMPER) - 2, int(f))
        tint = mix(TEMPER[i], TEMPER[i + 1], f - i)
        for c in range(64):
            px = side.get(c, y)
            if px is None or (grey(px, 18) and lum(px) > 40) or px[0] < px[2]:
                continue
            l = lum(px) / 255
            side.put(c, y, mix(px[:3], tuple(v * (0.55 + 0.9 * l) for v in tint), strength))


def tiles(side, y0, y1, size=6):
    """Black heat tiles on the dark parts of a capsule: a staggered grid of hairline gaps."""
    for y in range(y0, y1 + 1):
        row = (y - y0) // size
        for c in range(64):
            px = side.get(c, y)
            if px is None or not grey(px, 16) or lum(px) > 95:
                continue
            gap = (y - y0) % size == 0 or (c + (size // 2) * (row % 2)) % size == 0
            side.put(c, y, TILE[0] if gap else TILE[min(len(TILE) - 1, int(lum(px) / 95 * (len(TILE) - 1)) + 1)])


def light(side, c, y, col):
    """A small status light: a bright core with a dim rim."""
    side.put(c, y, col)
    side.put(c + 1, y, col)
    for dc, dy in ((-1, 0), (2, 0), (0, 1), (1, 1), (0, -1), (1, -1)):
        side.put(c + dc, y + dy, mix(col, (30, 30, 34), 0.55))


# ------------------------------------------------------------------------------------------------ parts

def tank(cv, name, h):
    out = up(cv)
    s = Side(out)
    y0, y1 = 2, h * K - 3
    if name == 'fuel_tank_large':
        foam(s, y0, y1 - 14, 71)
        seams(s, y0, y1 - 14, every_c=32, every_y=20, rivets=False, seed=72)
        # a white cable tray running up the foam
        for y in range(y0, y1 - 14):
            for c in (44, 45, 46):
                s.put(c, y, (226, 226, 228) if c < 46 else (186, 188, 192))
        text(s, 'SB-1', 32 - text_width('SB-1', 2) // 2, y1 - 3, STENCIL_WHITE, 2)
    elif name == 'fuel_tank_medium':
        seams(s, y0, y1, seed=73)
        band = [y for y in range(h * K) if (px := s.get(30, y)) is not None and lum(px) < 90]
        if band:
            word = 'SPACEBREAKER'
            text(s, word, 32 - text_width(word) // 2, max(band) - (max(band) - min(band) - 4) // 2, STENCIL_WHITE)
    else:
        seams(s, y0, y1, seed=74)
        # roll pattern: black and white quarters at the top, read by cameras during the climb
        for y in range(y1 - 9, y1 - 1):
            for c in range(64):
                if (c // 16) % 2 == 0:
                    s.put(c, y, mix(STENCIL_BLACK, s.get(c, y)[:3], 0.2))
        text(s, 'SB', 40, y1 - 14, STENCIL_BLACK, 2)
    return out


def insulated(cv):
    out = up(cv)
    s = Side(out)
    rng = random.Random(81)
    for y in range(64):
        for c in range(64):
            px = s.get(c, y)
            if px is None or grey(px, 30):
                continue
            r = rng.random()
            if r < 0.07:
                s.put(c, y, mix(px[:3], (255, 246, 200), 0.45))      # crinkle highlight
            elif r < 0.14:
                s.put(c, y, tuple(v * 0.78 for v in px[:3]))         # crease shadow
    return out


def engine(cv):
    out = up(cv)
    heat_tint(Side(out))
    return out


def capsule(cv, seed):
    out = up(cv)
    s = Side(out)
    lo, hi = s.rows()
    tiles(s, lo, hi)
    # status lights either side of the hatch: amber (port) and cyan (starboard)
    light(s, 13, lo + (hi - lo) // 3, AMBER)
    light(s, 49, lo + (hi - lo) // 3, CYAN)
    return out


def white_shell(cv, seed, every_y=18):
    out = up(cv)
    s = Side(out)
    lo, hi = s.rows()
    seams(s, lo + 1, hi - 1, every_c=16, every_y=every_y, seed=seed)
    return out


def stringers(cv):
    out = up(cv)
    s = Side(out)
    lo, hi = s.rows()
    for y in range(lo + 2, hi - 1):
        for c in range(4, 64, 8):
            s.darken(c, y, 1.35)
            s.darken(c + 1, y, 0.75)
    for c in range(2, 64, 4):
        s.darken(c, lo + 1, 1.6)
        s.darken(c, hi - 1, 1.6)
    return out


LIMIT = 12  # STYLE.md: model sheets and hero parts


def enhance(name, cv):
    """The hero version of one part sheet, within the colour budget of a hero part."""
    from modules.rocketry import limit_colours
    return limit_colours(_enhance(name, cv), LIMIT)


def _enhance(name, cv):
    if name.startswith('fuel_tank') and name.endswith('insulated'):
        return insulated(cv)
    if name.startswith('fuel_tank'):
        return tank(cv, name, {'small': 16, 'medium': 24, 'large': 32}[name.split('_')[2]])
    if name.endswith('engine'):
        return engine(cv)
    if name in ('crew_capsule', 'crew_capsule_large'):
        return capsule(cv, 91)
    if name in ('nose_cone', 'cargo_module', 'fins'):
        return white_shell(cv, 92)
    if name == 'interstage':
        return stringers(cv)
    return up(cv)


def spec_rule(c):
    """LabPBR specular for the hero sheets, by material: smoothness, F0 (>= 230 = metal), porosity, emission."""
    if c[3] == 0:
        return None
    r, g, b = c[0], c[1], c[2]
    l = lum(c)
    hi, lo = max(r, g, b), min(r, g, b)
    sat = (hi - lo) / max(1, hi)
    if tuple(c[:3]) in (AMBER, CYAN):
        return 200, 30, 0, 180                      # status lights: glossy lens, glowing
    if r > g > b and g < r * 0.6 and sat > 0.6:
        return 50, 30, 60, 255                      # spray-on foam: rough, porous
    if r >= g >= b and sat > 0.3 and l >= 90:
        return 205, 240, 0, 255                     # gold foil, copper: polished metal
    if r >= g >= b and sat > 0.2:
        return 185, 235, 0, 255                     # heat-tinted nozzle metal
    if sat < 0.12 and l > 175:
        return 170, 30, 0, 255                      # painted panels
    if sat < 0.15 and 80 <= l <= 175:
        return 195, 232, 0, 255                     # bare aluminium and steel
    if l < 60:
        return 70, 30, 0, 255                       # black tiles, carbon: matte
    return None
