"""Flagship look, piloted on the electrolyzer: space-agency hardware rather than a steel box. White painted and
brushed aluminium panels with 1 px screws, orange insulation foam, gold multi-layer foil, black heat tiles,
stencilled gas markings (H2 / O2) and hazard stripes. The lights, the live screen and the "SB-01" paint on the
flanks are drawn by the block entity renderer; these are the surfaces around them. Every texture gets LabPBR maps (_s with metals as hard-coded
f0 values, _n from the height of the drawing)."""
import random

from sbtex.core import Canvas, fbm

# ------------------------------------------------------------------ palette
WHITE = [(178, 184, 192), (206, 211, 217), (226, 229, 233), (244, 246, 248)]   # seam, shade, paint, highlight
SCREW = (96, 102, 112)
ALU = [(122, 130, 140), (150, 158, 168), (176, 184, 192), (204, 210, 216)]
FOAM = [(176, 78, 26), (206, 102, 36), (226, 126, 50), (242, 158, 82)]
FOIL = [(176, 128, 40), (208, 160, 60), (226, 184, 84), (244, 214, 132)]
TILE = [(16, 17, 20), (30, 32, 36), (42, 45, 50), (60, 64, 70)]
HAZ = [(236, 184, 36), (24, 24, 26)]
INK = (44, 48, 56)
H2_BAND = (196, 58, 48)     # hydrogen: red band (industrial gas colour code)
O2_BAND = (62, 150, 86)     # oxygen: green band

# 3 x 5 stencil glyphs ('1' and '-' narrower); '#' = ink
GLYPHS = {
    'S': ['###', '#..', '###', '..#', '###'],
    'B': ['##.', '#.#', '##.', '#.#', '##.'],
    '0': ['###', '#.#', '#.#', '#.#', '###'],
    '1': ['#', '#', '#', '#', '#'],
    '2': ['###', '..#', '###', '#..', '###'],
    'H': ['#.#', '#.#', '###', '#.#', '#.#'],
    'O': ['###', '#.#', '#.#', '#.#', '###'],
    '-': ['.', '.', '#', '.', '.'],
}


def _gap(a, b):
    """Space between two glyphs: none either side of a hyphen (it is narrow and sits low anyway)."""
    return 0 if '-' in (a, b) else 1


def text_width(s):
    return sum(len(GLYPHS[c][0]) for c in s) + sum(_gap(a, b) for a, b in zip(s, s[1:]))


def stencil(cv, s, x, y, c):
    """Stencilled text at (x, y), top-left; returns the width drawn."""
    x0 = x
    for i, ch in enumerate(s):
        g = GLYPHS[ch]
        for gy, row in enumerate(g):
            for gx, p in enumerate(row):
                if p == '#':
                    cv[x + gx, y + gy] = c
        x += len(g[0]) + (_gap(ch, s[i + 1]) if i + 1 < len(s) else 0)
    return x - x0


def white_panel(seed=7, screws=True, seams=True, mottle=True) -> Canvas:
    """Painted aluminium panel: soft vertical shading, a 1 px seam round the edge (the next panel's gap), a lit top
    edge and four 1 px screws a pixel in from the corners."""
    cv = Canvas()
    n = fbm(16, 16, seed, [(8, 1.0), (4, 0.4)], grain=0.15)
    for y in range(16):
        for x in range(16):
            cv[x, y] = WHITE[2] if n[y][x] < 0.78 or not mottle else WHITE[1]
    for i in range(16):
        cv[i, 1] = WHITE[3]
        cv[1, i] = WHITE[3] if 0 < i < 15 else cv[1, i]
    if seams:
        for i in range(16):
            cv[i, 0] = WHITE[0]
            cv[0, i] = WHITE[0]
            cv[i, 15] = WHITE[1] if mottle else WHITE[0]
            cv[15, i] = WHITE[1] if mottle else WHITE[0]
    if screws:
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            cv[x, y] = SCREW
    return cv


def label_panel(text, band) -> Canvas:
    """White panel with a stencilled marking over a coloured band (gas line code) and a thin rule under it."""
    cv = white_panel(11, screws=True, mottle=False)
    for x in range(1, 15):
        cv[x, 10] = band
        cv[x, 11] = band
    w = text_width(text)
    stencil(cv, text, (16 - w) // 2, 3, INK)
    return cv


def brushed_alu(seed=3) -> Canvas:
    """Brushed aluminium: horizontal grain, darker every few rows."""
    cv = Canvas()
    rng = random.Random(seed)
    for y in range(16):
        row = rng.random()
        for x in range(16):
            v = row * 0.6 + rng.random() * 0.4
            cv[x, y] = ALU[3] if v > 0.82 else ALU[2] if v > 0.35 else ALU[1]
    for i in range(16):
        cv[i, 15] = ALU[0]
    return cv


def foam(seed=5) -> Canvas:
    """Sprayed insulation foam: lumpy orange with pits and paler crests."""
    cv = Canvas()
    n = fbm(16, 16, seed, [(4, 1.0), (2, 0.6)], grain=0.3)
    for y in range(16):
        for x in range(16):
            v = n[y][x]
            cv[x, y] = FOAM[0] if v < 0.18 else FOAM[1] if v < 0.5 else FOAM[2] if v < 0.84 else FOAM[3]
    return cv


def foil(seed=9) -> Canvas:
    """Gold multi-layer insulation: crinkled facets catching the light along diagonal creases."""
    cv = Canvas()
    rng = random.Random(seed)
    n = fbm(16, 16, seed, [(4, 1.0), (8, 0.5)], grain=0.2)
    creases = [(rng.randint(-8, 16), rng.choice((1, -1))) for _ in range(3)]
    for y in range(16):
        for x in range(16):
            v = n[y][x]
            c = FOIL[1] if v < 0.4 else FOIL[2]
            for c0, s in creases:
                if (x * s + y - c0) % 16 == 0:
                    c = FOIL[3] if v > 0.5 else FOIL[0]
            cv[x, y] = c
    return cv


def tiles(seed=4) -> Canvas:
    """Black heat tiles, four 8 x 8 blocks with dark gaps, each a shade apart, a soft lit edge on each."""
    cv = Canvas()
    rng = random.Random(seed)
    for ty in range(2):
        for tx in range(2):
            base = TILE[1] if rng.random() < 0.5 else TILE[2]
            for y in range(8):
                for x in range(8):
                    px, py = tx * 8 + x, ty * 8 + y
                    if x == 0 or y == 0:
                        cv[px, py] = TILE[0]
                    elif y == 1 or x == 1:
                        cv[px, py] = TILE[3] if rng.random() < 0.5 else base
                    else:
                        cv[px, py] = base
    return cv


def hazard_band() -> Canvas:
    """Yellow and black diagonal stripes, 4 px period, framed top and bottom in black."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            cv[x, y] = HAZ[0] if ((x + y) // 4) % 2 == 0 else HAZ[1]
    return cv


def bezel() -> Canvas:
    """Screen surround: graphite with a lit inner lip and a screw in each corner (the glass is drawn live)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            cv[x, y] = TILE[1]
    for i in range(16):
        cv[i, 0] = TILE[3]
        cv[0, i] = TILE[3]
        cv[i, 15] = TILE[0]
        cv[15, i] = TILE[0]
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        cv[x, y] = ALU[2]
    return cv


def grille() -> Canvas:
    """Pump grille for the 6 x 5 px bay (drawn in the top-left corner): an aluminium ring, a cross of bars and a
    hub; the openings are see-through so the impeller turning behind it (drawn by the renderer) shows."""
    cv = Canvas()
    for y in range(5):
        for x in range(6):
            dx, dy = x + 0.5 - 3.0, y + 0.5 - 2.5
            d = (dx * dx + dy * dy) ** 0.5
            if d >= 2.35:
                cv[x, y] = ALU[3] if dy < 0 else ALU[1]
            elif d < 0.8 or abs(dy) < 0.5 or abs(dx) < 0.5:
                cv[x, y] = ALU[0]
    return cv


def cell_glass() -> Canvas:
    """Electrolysis cell window for 4 x 5 px faces (top-left corner): aluminium posts left and right, a glint;
    clear in between, where the renderer draws the water and the rising bubbles."""
    cv = Canvas()
    for y in range(5):
        cv[0, y] = ALU[2]
        cv[3, y] = ALU[1]
    for y in range(1, 4):
        cv[1, y] = (236, 246, 252) if y != 2 else cv[1, y]
    return cv


def lamp_strip(lit) -> Canvas:
    """Status light rail: a graphite channel holding eight lenses; lit, the lenses glow cyan (the renderer adds the
    amber chase and the fault blink on top)."""
    cv = Canvas()
    for y in range(16):
        for x in range(16):
            cv[x, y] = TILE[1]
    for x in range(16):
        cv[x, 0] = TILE[3]
        cv[x, 15] = TILE[0]
    lens = (90, 220, 240) if lit else (40, 70, 80)
    hi = (190, 245, 255) if lit else (60, 96, 108)
    for k in range(8):
        for y in range(4, 12):
            cv[k * 2, y] = lens if k * 2 % 4 == 0 or y % 2 else lens
            cv[k * 2 + 1, y] = TILE[0]
        cv[k * 2, 5] = hi
    return cv


def vents() -> Canvas:
    """Rear louvres: black tile with five slots."""
    cv = tiles(6)
    for y in (3, 6, 9, 12):
        for x in range(2, 14):
            cv[x, y] = TILE[0]
            cv[x, y - 1] = TILE[3]
    return cv


# ------------------------------------------------------------------ PBR rules
def paint_rules(c):
    """White paint is a dielectric, the screws bare steel."""
    if c[:3] == SCREW:
        return 190, 230, 0, 255
    return None


def ink_rules(c):
    if c[:3] in (INK, H2_BAND, O2_BAND):
        return 90, 20, 0, 255
    return paint_rules(c)


def lamp_rules(c):
    if c[:3] in ((90, 220, 240), (190, 245, 255)):
        return 200, 30, 0, 200          # glowing lens: emission in the alpha channel (LabPBR)
    return None


def export(save):
    save(white_panel(), 'block', 'flagship_panel', (150, 25, 0, paint_rules))
    save(white_panel(21, screws=False), 'block', 'flagship_panel_plain', (150, 25, 0, paint_rules))
    save(label_panel('H2', H2_BAND), 'block', 'flagship_label_h2', (150, 25, 0, ink_rules))
    save(label_panel('O2', O2_BAND), 'block', 'flagship_label_o2', (150, 25, 0, ink_rules))
    save(brushed_alu(), 'block', 'flagship_aluminium', (205, 232, 0, None))
    save(foam(), 'block', 'flagship_foam', (40, 10, 70, None))
    save(foil(), 'block', 'flagship_foil', (215, 231, 0, None))
    save(tiles(), 'block', 'flagship_tiles', (55, 12, 40, None))
    save(hazard_band(), 'block', 'flagship_hazard', (120, 20, 0, None))
    save(bezel(), 'block', 'flagship_bezel', (170, 20, 0, None))
    save(grille(), 'block', 'flagship_grille', (205, 232, 0, None), normal=False)
    save(cell_glass(), 'block', 'flagship_cell_glass', (250, 30, 0, None), normal=False)
    save(lamp_strip(False), 'block', 'flagship_lamps', (180, 25, 0, None))
    save(lamp_strip(True), 'block', 'flagship_lamps_on', (180, 25, 0, lamp_rules))
    save(vents(), 'block', 'flagship_vents', (55, 12, 40, None))
    # a white pixel for the renderer's flat-coloured quads (screen, water, bubbles, lights)
    px = Canvas()
    for y in range(16):
        for x in range(16):
            px[x, y] = (255, 255, 255)
    save(px, 'block', 'flagship_white', None)
