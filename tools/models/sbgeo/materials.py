"""Painters for the flagship materials (docs/STYLE.md section 0), drawn per face at the face's own size.
Each painter takes a sbgeo.Face; sizes in texels are c.w x c.h, and c.px(model_px) converts model pixels."""
from sbtex.core import fbm

WHITE = [(176, 182, 190), (206, 211, 217), (226, 229, 233), (244, 246, 248)]   # seam, shade, paint, highlight
OFFWHITE = [(170, 168, 160), (204, 201, 192), (222, 219, 210), (238, 236, 228)]
BOLT = (104, 110, 120)
BOLT_HI = (196, 202, 210)
ALU = [(116, 124, 134), (146, 154, 164), (174, 182, 190), (204, 210, 216)]
FOAM = [(170, 74, 24), (204, 100, 34), (226, 126, 50), (244, 160, 84)]
FOIL = [(170, 122, 36), (206, 158, 58), (228, 186, 84), (248, 222, 136)]
TILE = [(14, 15, 18), (28, 30, 34), (40, 43, 48), (58, 62, 68)]
HAZ = [(236, 184, 36), (24, 24, 26)]
GLASS_EDGE = (160, 200, 220)
WATER = [(40, 104, 176, 150), (60, 130, 200, 150)]
LENS = {'cyan': ((70, 210, 236), (196, 246, 255)), 'amber': ((255, 168, 36), (255, 222, 140)),
        'red': ((236, 60, 48), (255, 160, 140)), 'white': ((230, 236, 240), (255, 255, 255))}
DARK_LENS = ((34, 52, 60), (60, 84, 96))


def _fill(c, col):
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = col


def panel(ramp=WHITE, bolts=True, seams=True, mottle=True):
    """Painted panel: soft mottling, a lit top/left lip, a dark seam round the edge (the gap to the next panel)
    and bolts one model pixel in from the corners on faces big enough for them."""
    def paint(c):
        n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(4), 1.0), (c.px(2), 0.4)], grain=0.04)
        for y in range(c.h):
            for x in range(c.w):
                c.cv[x, y] = ramp[1] if mottle and n[y][x] > 0.88 else ramp[2]
        if c.w >= 3 and c.h >= 3:
            for x in range(c.w):
                c.cv[x, 1 if c.h > 4 else 0] = ramp[3]
            for y in range(c.h):
                c.cv[1 if c.w > 4 else 0, y] = ramp[3]
        if seams and c.w >= 4 and c.h >= 4:
            for x in range(c.w):
                c.cv[x, 0] = ramp[0]
                c.cv[x, c.h - 1] = ramp[0]
            for y in range(c.h):
                c.cv[0, y] = ramp[0]
                c.cv[c.w - 1, y] = ramp[0]
        if bolts and c.w_px >= 5 and c.h_px >= 4:
            # 1 model px bolt heads one model px in from each corner: dark ring, steel face, a lit texel
            s_ = max(1, c.px(1))
            i = c.px(1)
            for bx, by in ((i, i), (c.w - i - s_, i), (i, c.h - i - s_), (c.w - i - s_, c.h - i - s_)):
                for yy in range(s_):
                    for xx in range(s_):
                        edge = xx in (0, s_ - 1) or yy in (0, s_ - 1)
                        c.cv[bx + xx, by + yy] = BOLT if edge or s_ < 3 else ALU[2]
                if s_ >= 3:
                    c.cv[bx + 1, by + 1] = BOLT_HI
    return paint


def aluminium(c):
    """Brushed aluminium: long faint streaks along the face's longer side, a lit first and a dark last row."""
    along_x = c.w >= c.h
    lines = {}
    for y in range(c.h):
        for x in range(c.w):
            k = y if along_x else x
            if k not in lines:
                lines[k] = c.rng.random()
            v = lines[k] + c.rng.random() * 0.15
            c.cv[x, y] = ALU[3] if v > 0.9 else ALU[1] if v < 0.12 else ALU[2]
    for x in range(c.w):
        c.cv[x, 0] = ALU[3]
        c.cv[x, c.h - 1] = ALU[0]


def foam(c):
    # sprayed foam: lumps about a model pixel across, pits between them, paler crests
    n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(2), 1.0), (c.px(1), 0.7)], grain=0.08)
    for y in range(c.h):
        for x in range(c.w):
            v = n[y][x]
            c.cv[x, y] = FOAM[0] if v < 0.14 else FOAM[1] if v < 0.48 else FOAM[2] if v < 0.86 else FOAM[3]


def foil(c):
    """Gold multi-layer insulation: crinkled facets and a few diagonal creases catching the light."""
    n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(2), 1.0), (c.px(4), 0.5)], grain=0.05)
    creases = [(c.rng.randint(-c.h, c.w), c.rng.choice((1, -1))) for _ in range(max(1, c.w * c.h // (40 * c.d * c.d)))]
    for y in range(c.h):
        for x in range(c.w):
            col = FOIL[1] if n[y][x] < 0.42 else FOIL[2]
            for c0, s in creases:
                if x * s + y == c0:
                    col = FOIL[3] if n[y][x] > 0.5 else FOIL[0]
            c.cv[x, y] = col


def tiles(c):
    """Black heat tiles on a 4 model-px grid, each a shade apart, dark gaps, a soft lit top edge."""
    step = c.px(4)
    for y in range(c.h):
        for x in range(c.w):
            tx, ty = x // step, y // step
            base = TILE[1] if (tx * 31 + ty * 17) % 3 else TILE[2]
            if x % step == 0 or y % step == 0:
                c.cv[x, y] = TILE[0]
            elif y % step == 1:
                c.cv[x, y] = TILE[3]
            else:
                c.cv[x, y] = base


def hazard(c):
    """Yellow and black stripes at 45 degrees, 1.5 model px wide."""
    w = max(2, c.px(1.5))
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = HAZ[0] if ((x + y) // w) % 2 == 0 else HAZ[1]


def graphite(c):
    """Dark bezel / housing with a lit upper lip."""
    _fill(c, TILE[1])
    for x in range(c.w):
        c.cv[x, 0] = TILE[3]
        c.cv[x, c.h - 1] = TILE[0]


def vents(c):
    """Rear louvres: black slots every model pixel and a half in a graphite face."""
    _fill(c, TILE[2])
    step = max(2, c.px(1.5))
    for y in range(step, c.h - 1, step):
        for x in range(1, c.w - 1):
            c.cv[x, y] = TILE[0]
            c.cv[x, y - 1] = TILE[3]


def glass(c):
    """Clear window: transparent, with an aluminium frame round the edge and a glint."""
    for y in range(c.h):
        for x in range(c.w):
            if x == 0 or y == 0 or x == c.w - 1 or y == c.h - 1:
                c.cv[x, y] = ALU[2]
    gx = max(1, c.w // 4)
    for y in range(1, c.h - 1):
        if y % 4 != 3 and gx < c.w - 1:
            c.cv[gx, y] = (232, 244, 250, 140)


def water(c):
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = WATER[1] if y == 0 else WATER[0]


def bubble(c):
    _fill(c, (220, 240, 255, 200))


def band(col):
    def paint(c):
        _fill(c, col)
        for x in range(c.w):
            c.cv[x, 0] = tuple(min(255, v + 30) for v in col)
    return paint


def lens(colour, lit=True):
    """A status lens: a dark rim and a glowing (or dark) centre with a hot spot."""
    def paint(c):
        base, hot = LENS[colour] if lit else DARK_LENS
        _fill(c, base)
        if c.w >= 2 and c.h >= 2:
            c.cv[0, 0] = hot
        if lit:
            for y in range(c.h):
                for x in range(c.w):
                    c.glow[x, y] = c.cv[x, y]
    return paint


def solid(col):
    def paint(c):
        _fill(c, col)
    return paint


def steel_frame(c):
    """Painted structural steel (launch tower white): flat paint, a lit edge on the long side, a darker last row."""
    along_x = c.w >= c.h
    for y in range(c.h):
        for x in range(c.w):
            k = y if along_x else x
            n = c.h if along_x else c.w
            c.cv[x, y] = WHITE[3] if k == 0 else WHITE[0] if k == n - 1 else WHITE[2]


SOLAR = [(14, 26, 62), (22, 38, 86), (32, 52, 108), (54, 78, 140)]     # cell blue, dark to light
SILVER = (196, 204, 214)
BACKSHEET = (226, 229, 233)
CELL_GAP = (12, 18, 40)


def solar_cells(c):
    """Photovoltaic cells: deep blue squares two model pixels across with clipped corners and dark gaps between them,
    two thin silver busbars across each cell, a soft sheen across the glass towards one corner."""
    cell = max(4, c.px(2))
    for y in range(c.h):
        for x in range(c.w):
            cx, cy = x % cell, y % cell
            if cx == 0 or cy == 0:
                c.cv[x, y] = CELL_GAP
                continue
            corner = (cx in (1, cell - 1)) and (cy in (1, cell - 1))
            if corner:
                c.cv[x, y] = CELL_GAP
                continue
            if cx in (cell // 3, 2 * cell // 3):
                c.cv[x, y] = SILVER
                continue
            sheen = (x / max(1, c.w) + y / max(1, c.h)) / 2
            base = SOLAR[1] if cy % 2 else SOLAR[0]
            if sheen > 0.72:
                base = SOLAR[2] if cy % 2 else SOLAR[1]
            c.cv[x, y] = base
    # every few cells a faint highlight streak (the glass catching the sky)
    for y in range(c.h):
        for x in range(c.w):
            if (x - y) % (cell * 5) == 0 and c.cv[x, y][:3] in (SOLAR[0], SOLAR[1]):
                c.cv[x, y] = SOLAR[3]


ROCK = [(74, 70, 66), (98, 93, 86), (122, 116, 106), (150, 143, 132)]
JAW = [(40, 44, 50), (66, 72, 80), (104, 112, 122)]


def rock(c):
    """Broken ore: grey-brown lumps, a darker crack network and lit facets."""
    n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(2), 1.0), (c.px(1), 0.5)], grain=0.08)
    for y in range(c.h):
        for x in range(c.w):
            v = n[y][x]
            c.cv[x, y] = ROCK[0] if v < 0.22 else ROCK[1] if v < 0.5 else ROCK[2] if v < 0.82 else ROCK[3]


def jaw(c):
    """Manganese-steel jaw plate: dark steel with horizontal teeth, each a lit ridge over a shadowed groove."""
    pitch = max(3, c.px(1))
    for y in range(c.h):
        k = y % pitch
        col = JAW[2] if k == 0 else JAW[0] if k == pitch - 1 else JAW[1]
        for x in range(c.w):
            c.cv[x, y] = col


ELECTRODE = [(34, 36, 40), (52, 55, 60), (72, 76, 82)]
MOLTEN = [(200, 70, 16), (240, 120, 24), (255, 176, 48), (255, 232, 150)]
COPPER = [(120, 62, 34), (170, 94, 52), (212, 132, 80), (240, 178, 128)]
REFRACTORY = [(150, 132, 112), (176, 158, 136), (198, 182, 160)]


def electrode(c):
    """Graphite electrode column: matt dark grey with a lit edge and a threaded joint band every four model px."""
    band = max(1, c.px(4))
    for y in range(c.h):
        joint = band > 2 and y % band in (0, 1)
        for x in range(c.w):
            col = ELECTRODE[0] if joint else ELECTRODE[2] if x == 0 else ELECTRODE[1]
            c.cv[x, y] = col


def molten(c):
    """White-hot to orange glow (arc, molten metal), all of it emissive."""
    n = fbm(max(c.w, 2), max(c.h, 2), c.rng.randint(0, 9999), [(c.px(2), 1.0), (c.px(1), 0.4)], grain=0.06)
    for y in range(c.h):
        for x in range(c.w):
            v = n[y][x]
            c.cv[x, y] = MOLTEN[0] if v < 0.3 else MOLTEN[1] if v < 0.6 else MOLTEN[2] if v < 0.85 else MOLTEN[3]
            c.glow[x, y] = c.cv[x, y]


def copper(c):
    """Bus bar copper: warm metal with a lit top row and a darker bottom row."""
    for y in range(c.h):
        for x in range(c.w):
            c.cv[x, y] = COPPER[3] if y == 0 else COPPER[0] if y == c.h - 1 else COPPER[2] if (x + y) % 7 else COPPER[1]


def refractory(c):
    """Refractory brick: pale fired clay in a running bond, dark mortar joints a model pixel apart."""
    bh = max(2, c.px(1))
    bw = bh * 2
    for y in range(c.h):
        row = y // bh
        for x in range(c.w):
            xx = x + (bw // 2 if row % 2 else 0)
            joint = y % bh == 0 or xx % bw == 0
            c.cv[x, y] = REFRACTORY[0] if joint else REFRACTORY[2] if (xx // bw + row) % 3 else REFRACTORY[1]


def standard(m):
    """Registers the flagship materials on a sbgeo.Model, with their LabPBR values."""
    m.material('panel', panel(), smooth=150, f0=25)
    m.material('panel_plain', panel(bolts=False), smooth=150, f0=25)
    m.material('offwhite', panel(OFFWHITE, bolts=False), smooth=140, f0=25)
    m.material('aluminium', aluminium, smooth=205, f0=232)
    m.material('foam', foam, smooth=40, f0=10, porosity=60)
    m.material('foil', foil, smooth=215, f0=231)
    m.material('tiles', tiles, smooth=55, f0=12, porosity=40)
    m.material('hazard', hazard, smooth=120, f0=20)
    m.material('graphite', graphite, smooth=170, f0=20)
    m.material('vents', vents, smooth=60, f0=12, porosity=30)
    m.material('glass', glass, smooth=250, f0=30)
    m.material('water', water, smooth=240, f0=20)
    m.material('bubble', bubble, smooth=250, f0=20)
    m.material('band_h2', band((196, 58, 48)), smooth=90, f0=20)
    m.material('band_o2', band((62, 150, 86)), smooth=90, f0=20)
    m.material('lens_dark', lens('cyan', lit=False), smooth=220, f0=30)
    for colour in LENS:
        m.material('lens_' + colour, lens(colour), smooth=220, f0=30)
    m.material('steel_dark', solid((62, 68, 76)), smooth=180, f0=230)
    m.material('steel_frame', steel_frame, smooth=140, f0=25)
    m.material('solar_cells', solar_cells, smooth=235, f0=40)
    m.material('rock', rock, smooth=30, f0=10, porosity=50)
    m.material('jaw', jaw, smooth=150, f0=230)
    m.material('electrode', electrode, smooth=60, f0=20)
    m.material('molten', molten, smooth=200, f0=20)
    m.material('copper', copper, smooth=190, f0=234)
    m.material('refractory', refractory, smooth=40, f0=12, porosity=40)
